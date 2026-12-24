# PetBot 树莓派后端

服务共享一路摄像头，提供识别结果及原图、局域网 MJPEG、JPEG 抓拍、设备状态以及蓝牙 SPP 底盘控制。启动后默认监听本机，底盘默认模拟。

## 本机联调

在本目录运行：

```bash
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
.venv/bin/python petbot_server.py --mock
curl http://127.0.0.1:8080/api/recognition/latest
```

`--mock` 提供模拟画面、识别结果和底盘。需要手机访问本机时，追加 `--host 0.0.0.0`，在 App 的视频设置里填写电脑的局域网 IP、端口 `8080`、路径 `/video_feed`，并打开真实视频流。实时看护页的「树莓派识别」会显示最新结果、目标框和原图。

## 树莓派运行

在 Raspberry Pi OS 上推荐使用系统的 OpenCV 和 NumPy。CSI 排线摄像头使用 Picamera2，与系统相机依赖共用一个 Python 环境。已有本机联调虚拟环境时，请在树莓派上重新创建。[树莓派摄像头官方文档](https://www.raspberrypi.com/documentation/accessories/camera-software.html)

```bash
sudo apt update
sudo apt install python3-venv python3-opencv python3-numpy
python3 -m venv --system-site-packages .venv
.venv/bin/python -m pip install 'Flask>=3.0,<4' 'waitress>=3.0.2,<4'
```

USB 摄像头：

```bash
.venv/bin/python petbot_server.py --host 0.0.0.0 --camera 0
```

CSI 排线摄像头：

```bash
sudo apt install python3-picamera2
.venv/bin/python petbot_server.py --host 0.0.0.0 --camera-source picamera2
```

手机连到同一可信局域网后，在 App 视频设置里填写树莓派 IP、端口 `8080` 和路径 `/video_feed`。开启真实视频流后可以查看画面，App 从同一个地址的 `/snapshot` 抓拍。单机联调时可追加 `--no-bluetooth`。

### 蓝牙与底盘

使用 Android 系统设置先配对树莓派。树莓派上的 BlueZ 需要注册 SPP 服务，并让 SDP 注册的 RFCOMM 通道与 `--bt-channel` 一致。局域网联调可在兼容模式下执行 `sudo sdptool add --channel=1 SP`。用 `/status` 的 `bluetooth_spp_active` 确认程序已监听，再到 App 选择已配对设备进行测试。[BlueZ sdptool 文档](https://github.com/bluez/bluez/wiki/sdptool)

确认底盘驱动、供电和 BCM 接线后，用 `--gpio` 启用实际输出。`motor_controller.py` 现有引脚为 17、27、22、23，使用提供 `RPi.GPIO` 接口且适配本机板型的驱动。默认模拟底盘可先验证前进、后退、左右转、停止以及断开蓝牙时的停车逻辑。

### 本地视觉模型

把模型推理包装成可导入的模块函数，例如 `pet_detector.detect`。传入 OpenCV BGR `numpy.ndarray`，返回包含 `bbox`、可选的 `label` 和 `confidence` 的字典。例如 `{"bbox": (40, 60, 120, 160), "label": "cat", "confidence": 0.94}`。检测框用原图像素坐标 `(x, y, w, h)`，置信度范围为 0 至 1。已有的四元组返回值也可继续使用，无目标时返回 `None`。模块可在加载时初始化模型，并在各帧之间复用推理会话。

```bash
.venv/bin/python petbot_server.py --host 0.0.0.0 --camera-source picamera2 \
  --detector pet_detector:detect
```

加载模型后，后台线程持续取最新画面推理。开启「一键跟随」后，底盘复用该检测结果控制转向与前进。检测丢失、画面失效、结果超过 1 秒或蓝牙断开时停止移动。无模型时，模拟底盘可以用帧差演示，GPIO 模式下跟随不可用。模型权重和运行时由模型模块提供。

## 接口

| 接口 | 用途 |
| --- | --- |
| `GET /status` | 服务状态、摄像头是否有新帧、底盘模式、视觉模式、最近指令和蓝牙状态 |
| `GET /video_feed` | MJPEG，最多 4 路并发连接 |
| `GET /snapshot` | 最新一帧 JPEG |
| `GET /api/recognition/latest` | 当前识别状态，以及结果 ID、拍摄时间、标签、置信度、目标框和原图地址 |
| `GET /api/recognition/{id}/image` | 对应识别 ID 的原始 JPEG |
| `POST /cmd` | 可选调试接口，JSON 请求体形如 `{"cmd":"CMD:S"}` |

识别接口返回 `{"status":"ready","result":{...}}` 时，使用 `result.image_url` 读取同一帧原图。无可用结果时，`result` 为 `null`，`status` 表示等待（`waiting`）、无目标（`no_target`）、未配置模型（`unconfigured`）、摄像头无画面（`camera_unavailable`）或推理异常（`detector_error`）。原图保留最近 30 张在内存中，已淘汰的 ID 返回 404，App 会重新获取最新结果。

HTTP 控制默认关闭。需要调试时，在启动进程的环境里设置 `PETBOT_COMMAND_TOKEN`，请求附带 `Authorization: Bearer <token>`。视频、抓拍和识别接口使用局域网 HTTP，请仅在可信局域网开放。蓝牙仍使用原协议 `CMD:F/B/L/R/S`、`CMD:FOLLOW_ON`、`CMD:FOLLOW_OFF`，每条指令以换行符结束。
