package com.petbot.app.data.model

/**
 * 蓝牙遥控与一键跟随指令协议（通过蓝牙串口 SPP 发送给树莓派或底盘主控）
 * 树莓派端按换行符读取即可解析，例如收到 "CMD:F\n" 执行前进
 */
enum class RobotCommand(val payload: String, val displayName: String) {
    FORWARD("CMD:F\n", "前进"),
    BACKWARD("CMD:B\n", "后退"),
    TURN_LEFT("CMD:L\n", "左转"),
    TURN_RIGHT("CMD:R\n", "右转"),
    STOP("CMD:S\n", "停止"),
    FOLLOW_ON("CMD:FOLLOW_ON\n", "开启一键跟随"),
    FOLLOW_OFF("CMD:FOLLOW_OFF\n", "关闭一键跟随")
}
