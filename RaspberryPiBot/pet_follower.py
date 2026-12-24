"""视觉检测与底盘跟随。检测线程可阻塞，控制线程独立检查目标是否过期。"""

import logging
import threading
import time
from typing import Callable, Mapping, Optional, Tuple, Union

import cv2
import numpy as np

from camera import CameraSample
from motor_controller import MotorController
from recognition import Detection, RecognitionResults

logger = logging.getLogger("PetBot.Follower")
TargetBox = Tuple[int, int, int, int]
Detector = Callable[[np.ndarray], Optional[Union[TargetBox, Mapping[str, object]]]]


class MotionDetector:
    """模拟模式下用帧差演示跟随。"""

    def __init__(self):
        self._prev_gray = None

    def __call__(self, frame: np.ndarray) -> Optional[TargetBox]:
        gray = cv2.cvtColor(frame, cv2.COLOR_BGR2GRAY)
        gray = cv2.GaussianBlur(gray, (15, 15), 0)
        previous, self._prev_gray = self._prev_gray, gray
        if previous is None:
            return None

        diff = cv2.absdiff(previous, gray)
        _, thresh = cv2.threshold(diff, 25, 255, cv2.THRESH_BINARY)
        thresh = cv2.dilate(thresh, None, iterations=2)
        contours, _ = cv2.findContours(thresh, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
        largest = max(contours, key=cv2.contourArea, default=None)
        if largest is None or cv2.contourArea(largest) < 1500:
            return None
        return cv2.boundingRect(largest)


class PetFollowController:
    MAX_TARGET_AGE = 1.0

    def __init__(
        self,
        motor: MotorController,
        get_sample: Callable[[], Optional[CameraSample]],
        detector: Optional[Detector] = None,
        *,
        demo: bool = False,
    ):
        self.motor = motor
        self.get_sample = get_sample
        self.detector = detector
        if detector is not None:
            self.mode = "recognition_demo" if demo else "model"
        else:
            self.mode = "motion_demo" if motor.simulate else "disabled"
        self.recognition = RecognitionResults(self.mode if detector is not None else None)
        self._enabled = False
        self._generation = 0
        self._target = None
        self._lock = threading.Lock()
        self._stop = threading.Event()
        self._workers = (
            threading.Thread(target=self._detect_loop, name="petbot-detect", daemon=True),
            threading.Thread(target=self._control_loop, name="petbot-follow", daemon=True),
        )
        for worker in self._workers:
            worker.start()

    @property
    def is_enabled(self) -> bool:
        with self._lock:
            return self._enabled

    def start_following(self) -> bool:
        with self._lock:
            if self.mode == "disabled":
                return False
            self.motor.stop()
            self._generation += 1
            self._target = None
            self._enabled = True
            return True

    def stop_following(self) -> None:
        with self._lock:
            if self._enabled:
                self._enabled = False
                self._target = None
                self.motor.stop()

    def shutdown(self) -> None:
        self._stop.set()
        self.stop_following()
        for worker in self._workers:
            worker.join(timeout=1)

    def _detect_loop(self) -> None:
        motion_generation = None
        last_frame = None
        detector = self.detector
        failed = False
        while not self._stop.wait(0.2):
            with self._lock:
                generation = self._generation if self._enabled else None
            if self.detector is None:
                if generation is None:
                    continue
                if motion_generation != generation:
                    motion_generation = generation
                    last_frame = None
                    detector = MotionDetector()

            sample = self.get_sample()
            if sample is None:
                if self.detector is not None:
                    self.recognition.update("camera_unavailable")
                continue
            if sample.monotonic_time == last_frame:
                continue
            last_frame = sample.monotonic_time
            try:
                shape = sample.frame.shape[:2]
                detection = Detection.from_output(detector(sample.frame.copy()), shape)
                action = self._action_for(detection.bbox if detection else None, shape)
                if self.detector is not None:
                    self.recognition.publish(sample, detection)
                failed = False
            except Exception:
                if not failed:
                    logger.exception("视觉检测失败，底盘停止跟随移动")
                failed = True
                action = "STOP"
                if self.detector is not None:
                    self.recognition.update("detector_error")

            with self._lock:
                if self._enabled and generation == self._generation:
                    self._target = (sample.monotonic_time, action)

    @staticmethod
    def _action_for(box: Optional[TargetBox], shape: Tuple[int, int]) -> str:
        if box is None:
            return "STOP"
        x, _, width, height = box
        frame_height, frame_width = shape
        offset = (2 * x + width - frame_width) / frame_width
        if offset < -0.22:
            return "TURN_LEFT"
        if offset > 0.22:
            return "TURN_RIGHT"
        if width * height < 0.28 * frame_width * frame_height:
            return "FORWARD"
        return "STOP"

    def _control_loop(self) -> None:
        moves = {
            "FORWARD": self.motor.forward,
            "TURN_LEFT": self.motor.turn_left,
            "TURN_RIGHT": self.motor.turn_right,
            "STOP": self.motor.stop,
        }
        while not self._stop.wait(0.1):
            with self._lock:
                if not self._enabled:
                    continue
                action = "STOP"
                if self._target is not None and self.get_sample() is not None:
                    captured_at, target_action = self._target
                    if time.monotonic() - captured_at <= self.MAX_TARGET_AGE:
                        action = target_action
                if self.motor.last_action != action:
                    moves[action]()
