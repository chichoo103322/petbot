"""摄像头采集和 JPEG 编码，视频流、抓拍和跟随共享最新一帧。"""

from __future__ import annotations

import logging
import threading
import time
from contextlib import ExitStack
from dataclasses import dataclass
from datetime import datetime, timezone

import cv2
import numpy as np

logger = logging.getLogger("PetBot.Camera")


@dataclass(frozen=True)
class CameraSample:
    monotonic_time: float
    captured_at: datetime
    frame: np.ndarray


def encode_jpeg(frame: np.ndarray, quality: int) -> bytes | None:
    ok, encoded = cv2.imencode(".jpg", frame, [cv2.IMWRITE_JPEG_QUALITY, quality])
    return encoded.tobytes() if ok else None


class CameraManager:
    MAX_FRAME_AGE = 1.0

    def __init__(self, source: str, camera_index: int, width: int = 640, height: int = 480):
        self.source = source
        self.width = width
        self.height = height
        self._lock = threading.Lock()
        self._jpeg_lock = threading.Lock()
        self._sample = None
        self._stream_jpeg = None
        self._stop = threading.Event()
        self._resources = ExitStack()

        try:
            self._read_frame = self._open_source(camera_index)
            self._worker = threading.Thread(target=self._capture, name="petbot-camera", daemon=True)
            self._worker.start()
        except BaseException:
            self._resources.close()
            raise

    def _open_source(self, camera_index: int):
        if self.source == "mock":
            return self._make_mock_frame
        if self.source == "picamera2":
            from picamera2 import Picamera2

            camera = Picamera2(camera_index)
            self._resources.callback(camera.close)
            camera.configure(camera.create_video_configuration(
                main={"size": (self.width, self.height), "format": "RGB888"},
                controls={"FrameRate": 20},
            ))
            camera.start()
            self._resources.callback(camera.stop)
            return camera.capture_array

        camera = cv2.VideoCapture(camera_index)
        self._resources.callback(camera.release)
        if not camera.isOpened():
            raise RuntimeError(f"无法打开摄像头 #{camera_index}，请检查设备或使用 --mock 联调")
        camera.set(cv2.CAP_PROP_FRAME_WIDTH, self.width)
        camera.set(cv2.CAP_PROP_FRAME_HEIGHT, self.height)
        return lambda: camera.read()[1]

    def _make_mock_frame(self) -> np.ndarray:
        frame = np.full((self.height, self.width, 3), (33, 24, 20), dtype=np.uint8)
        cv2.putText(frame, "PetBot Demo Feed", (40, 210), cv2.FONT_HERSHEY_SIMPLEX,
                    0.9, (69, 122, 255), 2)
        cv2.putText(frame, time.strftime("%Y-%m-%d %H:%M:%S"), (40, 260),
                    cv2.FONT_HERSHEY_SIMPLEX, 0.7, (163, 182, 43), 2)
        return frame

    def _capture(self) -> None:
        try:
            while not self._stop.is_set():
                frame = self._read_frame()
                sample = None
                if frame is not None:
                    sample = CameraSample(time.monotonic(), datetime.now(timezone.utc), frame)
                with self._lock:
                    self._sample = sample
                self._stop.wait(0.1 if frame is None or self.source == "mock" else 0.03)
        except Exception:
            logger.exception("摄像头采集失败")
        finally:
            with self._lock:
                self._sample = None
            self._resources.close()

    def get_sample(self) -> CameraSample | None:
        with self._lock:
            sample = self._sample
        if sample is None or time.monotonic() - sample.monotonic_time > self.MAX_FRAME_AGE:
            return None
        return sample

    def get_jpeg(self, *, stream: bool = False):
        sample = self.get_sample()
        if sample is None:
            return None
        if not stream:
            return encode_jpeg(sample.frame, 90)
        with self._jpeg_lock:
            if self._stream_jpeg is None or self._stream_jpeg[0] < sample.monotonic_time:
                jpeg = encode_jpeg(sample.frame, 75)
                if jpeg is None:
                    return None
                self._stream_jpeg = (sample.monotonic_time, jpeg)
            return self._stream_jpeg

    def release(self) -> None:
        self._stop.set()
        self._worker.join(timeout=2)
