"""PetBot 局域网视频、抓拍和蓝牙底盘服务。"""

import argparse
import hmac
import logging
import os
import signal
import socket
import threading
from contextlib import ExitStack
from importlib import import_module

from flask import Flask, Response, jsonify, request, url_for
from waitress import create_server

from camera import CameraManager
from motor_controller import MotorController
from pet_follower import PetFollowController
from recognition import demo_detector

logger = logging.getLogger("PetBot.Server")


class CommandDispatcher:
    def __init__(self, motor: MotorController, follower: PetFollowController):
        self.motor = motor
        self.follower = follower
        self.last_command = "NONE"
        self._lock = threading.Lock()
        self._manual = {
            "CMD:F": motor.forward,
            "CMD:B": motor.backward,
            "CMD:L": motor.turn_left,
            "CMD:R": motor.turn_right,
            "CMD:S": motor.stop,
        }

    def handle(self, raw_cmd: str) -> str:
        cmd = raw_cmd.strip().upper()
        with self._lock:
            if cmd == "CMD:FOLLOW_ON":
                if not self.follower.start_following():
                    return "FOLLOW_UNAVAILABLE"
            elif cmd == "CMD:FOLLOW_OFF":
                self.follower.stop_following()
            elif cmd in self._manual:
                self.follower.stop_following()
                self._manual[cmd]()
            else:
                return f"UNKNOWN:{cmd}" if cmd else "EMPTY"
            self.last_command = cmd
            return f"OK:{cmd}"


class BluetoothSppServer:
    """Linux RFCOMM 串口服务端。"""

    def __init__(self, dispatcher: CommandDispatcher, channel: int, enabled: bool):
        self.dispatcher = dispatcher
        self.channel = channel
        self.is_active = False
        self._stop = threading.Event()
        self._thread = None
        if enabled:
            self._thread = threading.Thread(target=self._serve, name="petbot-bluetooth", daemon=True)
            self._thread.start()

    def _serve(self) -> None:
        if not hasattr(socket, "AF_BLUETOOTH") or not hasattr(socket, "BTPROTO_RFCOMM"):
            logger.warning("当前系统不支持 RFCOMM，蓝牙服务未启动")
            return

        try:
            with socket.socket(socket.AF_BLUETOOTH, socket.SOCK_STREAM, socket.BTPROTO_RFCOMM) as server:
                server.bind(("00:00:00:00:00:00", self.channel))
                server.listen(1)
                server.settimeout(0.5)
                self.is_active = True
                logger.info("蓝牙 SPP 正在监听 RFCOMM 通道 %d", self.channel)
                while not self._stop.is_set():
                    try:
                        client, address = server.accept()
                    except socket.timeout:
                        continue
                    logger.info("蓝牙已连接：%s", address)
                    self._serve_client(client)
        except OSError as exc:
            logger.warning("蓝牙 SPP 服务结束：%s", exc)
        finally:
            self.is_active = False

    def _serve_client(self, client: socket.socket) -> None:
        try:
            with client:
                client.settimeout(0.5)
                buffer = b""
                while not self._stop.is_set():
                    try:
                        data = client.recv(1024)
                    except socket.timeout:
                        continue
                    if not data:
                        break
                    buffer += data
                    while b"\n" in buffer:
                        line, buffer = buffer.split(b"\n", 1)
                        if len(line) > 256:
                            return
                        reply = self.dispatcher.handle(line.decode("utf-8"))
                        client.sendall((reply + "\n").encode("utf-8"))
                    if len(buffer) > 256:
                        break
        except (OSError, UnicodeError) as exc:
            logger.warning("蓝牙连接异常：%s", exc)
        finally:
            self.dispatcher.handle("CMD:S")

    def shutdown(self) -> None:
        self._stop.set()
        if self._thread is not None:
            self._thread.join(timeout=2)


def create_app(camera, dispatcher, follower, bt_server, stopping, command_token="") -> Flask:
    app = Flask(__name__)
    streams = threading.BoundedSemaphore(4)

    @app.get("/video_feed")
    def video_feed():
        first = camera.get_jpeg(stream=True)
        if first is None:
            return jsonify(error="camera_unavailable"), 503
        if not streams.acquire(blocking=False):
            return jsonify(error="too_many_streams"), 503

        def generate():
            current = first
            while current is not None and not stopping.is_set():
                last_frame, jpeg = current
                yield b"--frame\r\nContent-Type: image/jpeg\r\n\r\n" + jpeg + b"\r\n"
                while not stopping.wait(0.05):
                    current = camera.get_jpeg(stream=True)
                    if current is None or current[0] != last_frame:
                        break

        response = Response(generate(), mimetype="multipart/x-mixed-replace; boundary=frame")
        response.headers["Cache-Control"] = "no-store"
        response.call_on_close(streams.release)
        return response

    @app.get("/snapshot")
    def snapshot():
        jpeg = camera.get_jpeg()
        if jpeg is None:
            return jsonify(error="camera_unavailable"), 503
        return Response(jpeg, mimetype="image/jpeg", headers={"Cache-Control": "no-store"})

    @app.get("/status")
    def status():
        return jsonify(
            status="online",
            camera_source=camera.source,
            camera_ready=camera.get_sample() is not None,
            motor_mode="simulated" if dispatcher.motor.simulate else "gpio",
            vision_mode=follower.mode,
            is_following=follower.is_enabled,
            last_command=dispatcher.last_command,
            motor_action=dispatcher.motor.last_action,
            bluetooth_spp_active=bt_server.is_active,
        )

    @app.get("/api/recognition/latest")
    def latest_recognition():
        status, result = follower.recognition.latest()
        payload = None
        if result is not None:
            x, y, width, height = result.detection.bbox
            payload = {
                "id": result.id,
                "captured_at": result.captured_at.isoformat(timespec="milliseconds"),
                "source": follower.recognition.source,
                "label": result.detection.label,
                "confidence": result.detection.confidence,
                "bbox": {"x": x, "y": y, "width": width, "height": height},
                "frame_width": result.frame_width,
                "frame_height": result.frame_height,
                "image_url": url_for("recognition_image", result_id=result.id),
            }
        response = jsonify(status=status, result=payload)
        response.headers["Cache-Control"] = "no-store"
        return response

    @app.get("/api/recognition/<result_id>/image")
    def recognition_image(result_id):
        jpeg = follower.recognition.image(result_id)
        if jpeg is None:
            return jsonify(error="recognition_image_not_found"), 404
        return Response(jpeg, mimetype="image/jpeg", headers={"Cache-Control": "no-store"})

    @app.post("/cmd")
    def http_command():
        if not command_token:
            return jsonify(error="http_commands_disabled"), 403
        authorization = request.headers.get("Authorization", "").encode("utf-8")
        if not hmac.compare_digest(authorization, b"Bearer " + command_token.encode("utf-8")):
            return jsonify(error="unauthorized"), 401

        payload = request.get_json(silent=True)
        cmd = payload.get("cmd") if isinstance(payload, dict) else None
        if not isinstance(cmd, str) or not cmd.strip():
            return jsonify(error="invalid_command"), 400
        result = dispatcher.handle(cmd)
        code = 200 if result.startswith("OK:") else 409 if result == "FOLLOW_UNAVAILABLE" else 400
        return jsonify(result=result, is_following=follower.is_enabled), code

    return app


def load_detector(spec: str):
    module_name, separator, function_name = spec.partition(":")
    if not separator or not module_name or not function_name:
        raise ValueError("--detector 的格式为 模块名:函数名")
    detector = getattr(import_module(module_name), function_name)
    if not callable(detector):
        raise ValueError("--detector 指定的对象必须可调用")
    return detector


def main() -> None:
    parser = argparse.ArgumentParser(description="PetBot 视频、抓拍和底盘服务")
    parser.add_argument("--host", default="127.0.0.1", help="HTTP 监听地址（默认 127.0.0.1）")
    parser.add_argument("--port", type=int, default=8080, help="HTTP 端口（默认 8080）")
    parser.add_argument("--camera", type=int, default=0, help="摄像头索引（默认 0）")
    parser.add_argument("--camera-source", choices=("opencv", "picamera2"), default="opencv")
    parser.add_argument("--mock", action="store_true", help="使用模拟画面和底盘，关闭蓝牙")
    parser.add_argument("--gpio", action="store_true", help="启用树莓派底盘 GPIO")
    parser.add_argument("--no-bluetooth", action="store_true", help="关闭蓝牙 SPP")
    parser.add_argument("--bt-channel", type=int, default=1, help="蓝牙 RFCOMM 通道（默认 1）")
    parser.add_argument("--detector", help="视觉模型检测回调（模块名:函数名）")
    args = parser.parse_args()
    if args.mock and args.gpio:
        parser.error("--mock 和 --gpio 不能同时使用")
    if not 1 <= args.port <= 65535 or not 1 <= args.bt_channel <= 30 or args.camera < 0:
        parser.error("请检查端口、RFCOMM 通道和摄像头索引的范围")

    logging.basicConfig(level=logging.INFO, format="%(asctime)s [%(levelname)s] %(name)s: %(message)s")
    stopping = threading.Event()

    def terminate(signum, frame):
        stopping.set()
        raise KeyboardInterrupt

    signal.signal(signal.SIGTERM, terminate)
    signal.signal(signal.SIGINT, terminate)
    try:
        demo = args.mock and not args.detector
        detector = load_detector(args.detector) if args.detector else demo_detector if demo else None
        with ExitStack() as resources:
            camera = CameraManager("mock" if args.mock else args.camera_source, args.camera)
            resources.callback(camera.release)
            motor = MotorController(simulate=not args.gpio)
            resources.callback(motor.cleanup)
            follower = PetFollowController(motor, camera.get_sample, detector, demo=demo)
            resources.callback(follower.shutdown)
            dispatcher = CommandDispatcher(motor, follower)
            bt_server = BluetoothSppServer(dispatcher, args.bt_channel, not (args.mock or args.no_bluetooth))
            resources.callback(bt_server.shutdown)
            app = create_app(camera, dispatcher, follower, bt_server, stopping,
                             os.environ.get("PETBOT_COMMAND_TOKEN", ""))
            server = create_server(app, host=args.host, port=args.port, threads=8,
                                   max_request_body_size=4096)
            resources.callback(server.close)
            logger.info("HTTP 已启动：http://%s:%d", args.host, args.port)
            server.run()
    except KeyboardInterrupt:
        pass
    except (AttributeError, ImportError, OSError, RuntimeError, ValueError) as exc:
        parser.exit(1, f"PetBot 启动失败：{exc}\n")


if __name__ == "__main__":
    main()
