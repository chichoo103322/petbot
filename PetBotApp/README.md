# 萌宠巡护 PetBotApp (Android Studio)

智能宠物移动看护机器人 Android 客户端，采用 **Kotlin + Jetpack Compose + Material 3** 搭建。

## 已实现页面与功能

1. **实时看护页 (`LiveMonitorScreen`)**
   - **树莓派摄像头实时显示框 (`CameraViewport`)**：支持配置树莓派局域网 MJPEG / HTTP 视频流（IP + 端口 + 路径），内置离线演示模式，顶部带 LIVE 状态与电量 HUD，底部提供「抓拍」与「AI 诊断」快捷入口。
   - **蓝牙遥控 + 一键跟随面板 (`BluetoothControlPanel`)**：位于视频框正下方，左侧为圆形方向盘（前进 / 后退 / 左转 / 右转 / 中心急停），右侧为「一键跟随」开关卡片；内置标准蓝牙 SPP 串口管理 (`RobotBluetoothManager`) 及无硬件模拟模式。

2. **健康动态卡片页 (`HealthEventsScreen`)**
   - 条列式时间轴卡片 (`EventCard`)，展示事件时间（如 `14:20`）、地点标签、风险等级徽章（`异常预警` / `需关注` / `状态良好`）与 AI 摘要，支持按风险等级筛选。

3. **AI 诊断报告详情页 (`EventDetailScreen`)**
   - 点击任意健康卡片进入，展示抓拍图像区域、AI 健康风险评估、视觉画面观察、综合判断说明、护理与就医建议，并内嵌宠物健康大模型 `SYSTEM_ROLE_PROMPT` (`PetHealthPrompt.kt`) 便于后续联调。

## 蓝牙指令协议 (`RobotCommand.kt`)

手机端通过蓝牙 SPP 串口向树莓派或底盘主控发送以换行符结尾的指令：
- `CMD:F`：前进
- `CMD:B`：后退
- `CMD:L`：左转
- `CMD:R`：右转
- `CMD:S`：急停
- `CMD:FOLLOW_ON`：开启一键跟随
- `CMD:FOLLOW_OFF`：关闭一键跟随

## 在 Android Studio 中运行

1. 打开 Android Studio，选择 **Open**，选中本文件夹 `PetBotApp`。
2. 等待 Gradle Sync 完成（首次同步会自动下载依赖）。
3. 连接真机或启动 Android Emulator（API 26+），点击 **Run** 即可预览全部界面与交互。
