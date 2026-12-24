"""
底盘电机驱动封装（支持树莓派 GPIO 实机驱动 + 无硬件模拟模式）
默认采用常见双路电机驱动（如 L298N / TB6612），引脚按 BCM 编号，可根据实际接线修改。
"""

import logging

logger = logging.getLogger("PetBot.Motor")

class MotorController:
    # 默认 BCM 引脚定义（可按实际底盘接线调整）
    LEFT_IN1 = 17
    LEFT_IN2 = 27
    RIGHT_IN1 = 22
    RIGHT_IN2 = 23

    def __init__(self, simulate: bool = True):
        self.simulate = simulate
        self.last_action = "STOP"

        if not self.simulate:
            import RPi.GPIO as GPIO

            self._gpio = GPIO
            self._pins = (self.LEFT_IN1, self.LEFT_IN2, self.RIGHT_IN1, self.RIGHT_IN2)
            GPIO.setmode(GPIO.BCM)
            GPIO.setup(self._pins, GPIO.OUT, initial=GPIO.LOW)
            logger.info("底盘 GPIO 电机驱动初始化完成（实机模式）")
        else:
            logger.info("未检测到 RPi.GPIO 或已启用模拟模式，电机指令将以日志形式输出")

    def _set_pins(self, l1: int, l2: int, r1: int, r2: int) -> None:
        if self.simulate:
            return
        self._gpio.output(self._pins, self._gpio.LOW)
        if any((l1, l2, r1, r2)):
            self._gpio.output(self._pins, (l1, l2, r1, r2))

    def forward(self) -> None:
        self._set_pins(1, 0, 1, 0)
        self.last_action = "FORWARD"
        logger.info("[底盘动作] 前进 (CMD:F)")

    def backward(self) -> None:
        self._set_pins(0, 1, 0, 1)
        self.last_action = "BACKWARD"
        logger.info("[底盘动作] 后退 (CMD:B)")

    def turn_left(self) -> None:
        self._set_pins(0, 1, 1, 0)
        self.last_action = "TURN_LEFT"
        logger.info("[底盘动作] 左转 (CMD:L)")

    def turn_right(self) -> None:
        self._set_pins(1, 0, 0, 1)
        self.last_action = "TURN_RIGHT"
        logger.info("[底盘动作] 右转 (CMD:R)")

    def stop(self) -> None:
        self._set_pins(0, 0, 0, 0)
        self.last_action = "STOP"
        logger.info("[底盘动作] 急停 (CMD:S)")

    def cleanup(self) -> None:
        try:
            self.stop()
        finally:
            if not self.simulate:
                self._gpio.cleanup(self._pins)
