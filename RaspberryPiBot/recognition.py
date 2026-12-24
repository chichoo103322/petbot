"""模型返回值校验，以及识别结果和对应 JPEG 的短期缓存。"""

from __future__ import annotations

import threading
from collections import OrderedDict
from collections.abc import Mapping
from dataclasses import dataclass
from datetime import datetime
from operator import index
from uuid import uuid4

from camera import CameraSample, encode_jpeg


@dataclass(frozen=True)
class Detection:
    bbox: tuple[int, int, int, int]
    label: str | None = None
    confidence: float | None = None

    @classmethod
    def from_output(cls, output, shape: tuple[int, int]) -> "Detection | None":
        if output is None:
            return None
        if isinstance(output, Mapping):
            box = output["bbox"]
            label = output.get("label")
            confidence = output.get("confidence")
        else:
            box, label, confidence = output, None, None

        x, y, width, height = map(index, box)
        frame_height, frame_width = shape
        if not (0 <= x < x + width <= frame_width and 0 <= y < y + height <= frame_height):
            raise ValueError("检测框超出原图")
        if label is not None and not isinstance(label, str):
            raise ValueError("label 必须为字符串")
        if confidence is not None:
            confidence = float(confidence)
            if not 0.0 <= confidence <= 1.0:
                raise ValueError("confidence 必须介于 0 和 1")
        return cls((x, y, width, height), label, confidence)


@dataclass(frozen=True)
class RecognitionResult:
    id: str
    captured_at: datetime
    detection: Detection
    frame_width: int
    frame_height: int
    jpeg: bytes


class RecognitionResults:
    MAX_IMAGES = 30

    def __init__(self, source: str | None):
        self.source = source
        self._state = "unconfigured" if source is None else "waiting"
        self._latest = None
        self._images: OrderedDict[str, bytes] = OrderedDict()
        self._lock = threading.Lock()

    def latest(self) -> tuple[str, RecognitionResult | None]:
        with self._lock:
            return self._state, self._latest

    def image(self, result_id: str) -> bytes | None:
        with self._lock:
            return self._images.get(result_id)

    def update(self, state: str) -> None:
        with self._lock:
            self._state = state
            self._latest = None

    def publish(self, sample: CameraSample, detection: Detection | None) -> None:
        if detection is None:
            self.update("no_target")
            return
        jpeg = encode_jpeg(sample.frame, 90)
        if jpeg is None:
            raise RuntimeError("识别原图 JPEG 编码失败")
        height, width = sample.frame.shape[:2]
        result = RecognitionResult(uuid4().hex, sample.captured_at, detection, width, height, jpeg)

        with self._lock:
            self._images[result.id] = result.jpeg
            if len(self._images) > self.MAX_IMAGES:
                self._images.popitem(last=False)
            self._latest = result
            self._state = "ready"


def demo_detector(frame):
    height, width = frame.shape[:2]
    return {"label": "模拟宠物", "bbox": (width // 3, height // 4, width // 3, height // 2)}
