# 萌宠巡护 PetBot

PetBot 是一套宠物看护机器人软件。Android App 通过局域网看实时画面、抓拍和接收识别结果，通过蓝牙 SPP 遥控底盘。树莓派从摄像头取帧，把识别结果和对应原图发给 App，并为宠物跟随提供目标位置。

| 目录 | 用途 |
| --- | --- |
| [PetBotApp](PetBotApp/README.md) | Kotlin / Jetpack Compose Android 客户端 |
| [RaspberryPiBot](RaspberryPiBot/README.md) | Python 后端、摄像头、蓝牙、底盘与视觉模型接入口 |

## 本机启动后端

```bash
cd RaspberryPiBot
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
.venv/bin/python petbot_server.py --mock
```

打开 [模拟识别结果](http://127.0.0.1:8080/api/recognition/latest)、[实时视频](http://127.0.0.1:8080/video_feed) 或 [抓拍](http://127.0.0.1:8080/snapshot)。

## 部署分工

把设备后端部署到树莓派，让视频、抓拍、蓝牙遥控和本地视觉跟随在机器人上运行。电脑用于开发、构建 Android 工程和模拟联调。视觉模型接入后，在实机上同时测推理耗时、视频帧率和温度，再决定模型输入尺寸和推理频率。Android 的健康诊断仍使用客户端已有的云端调用路径，与底盘跟随是两条流程。
