"""手柄测评：按键、摇杆、扳机的引导式检测与打分.

设计要点
--------
* **不改后端**：只吃 ``PadState``（语义按键）与校准前的原始语义轴，
  因此测的是硬件本身，不会被死区/曲线美化掉。
* **一步步来**：按键 -> 摇杆 -> 扳机 -> 报告，每步都有"达标即自动进下一步"，
  也有手动"下一步 / 跳过"，避免某个键坏了导致整轮卡死。
* **可解释**：总分之外还给出四个分项和缺陷清单，直接能拿去修手柄。
"""
from __future__ import annotations

import math
from dataclasses import dataclass, field
from typing import Dict, List, Optional, Set, Tuple

#: 需要逐个按一遍的按键（LT / RT 属于扳机，放到第三步测）
TEST_BUTTONS: Tuple[str, ...] = (
    "a", "b", "x", "y",
    "lb", "rb",
    "up", "down", "left", "right",
    "back", "start", "guide", "l3", "r3",
)

#: 自动进入下一步时需要按到的键（Guide 常被系统截走，不强制）
REQUIRED_BUTTONS: Tuple[str, ...] = tuple(name for name in TEST_BUTTONS if name != "guide")

#: 摇杆要推到的八个方向（atan2 扇区）
SECTORS = 8

STAGE_TITLES: Dict[str, str] = {
    "idle": "准备",
    "buttons": "按键",
    "sticks": "摇杆",
    "triggers": "扳机",
    "done": "报告",
}

STAGE_HINTS: Dict[str, str] = {
    "idle": "插好手柄，点「开始测评」",
    "buttons": "把每个按键都按一次，按不到的会记为缺陷",
    "sticks": "先松手 1 秒（测回中），再把左右摇杆各绕满一圈",
    "triggers": "把 LT、RT 各按到底一次，慢按能看清行程",
    "done": "测评完成，可以导出报告图发到社区",
}


@dataclass
class StickStats:
    """单个摇杆的采样结果."""

    sectors: Set[int] = field(default_factory=set)
    max_mag: float = 0.0
    max_x: float = 0.0
    min_x: float = 0.0
    max_y: float = 0.0
    min_y: float = 0.0
    rest: List[float] = field(default_factory=list)   # 松手阶段的偏移样本
    history: List[float] = field(default_factory=list)  # 整段偏移，用于兜底判断
    samples: int = 0

    def feed(self, x: float, y: float, settle: bool) -> None:
        self.samples += 1
        magnitude = math.hypot(x, y)
        if len(self.history) < 3000:
            self.history.append(magnitude)
        if settle:
            # 只收"确实没碰摇杆"的样本，用户一上来就推也不影响回中判定
            if magnitude <= 0.28 and len(self.rest) < 400:
                self.rest.append(magnitude)
            return
        self.max_mag = max(self.max_mag, magnitude)
        self.max_x = max(self.max_x, x)
        self.min_x = min(self.min_x, x)
        self.max_y = max(self.max_y, y)
        self.min_y = min(self.min_y, y)
        if magnitude >= 0.72:
            angle = math.degrees(math.atan2(y, x)) % 360.0
            self.sectors.add(int(angle // (360.0 / SECTORS)))

    @property
    def drift(self) -> Optional[float]:
        """回中偏差：优先用松手窗口样本；用户一直不松手时退化成"最安静的 10%"."""
        if len(self.rest) >= 8:
            return _median(self.rest)
        if len(self.history) >= 30:
            ordered = sorted(self.history)
            quiet = ordered[:max(8, len(ordered) // 10)]
            value = _median(quiet)
            # 最安静的时候都还在 0.5 以外，说明用户根本没松手，判不了
            return value if value < 0.5 else None
        return None

    @property
    def coverage(self) -> float:
        return len(self.sectors) / float(SECTORS)

    @property
    def travel(self) -> float:
        """四个方向的"最短板"，比单看最大位移更能暴露偏斜."""
        return min(1.0, max(self.max_x, -self.min_x, self.max_y, -self.min_y))


class CheckupSession:
    """一轮测评的状态机；界面每帧把输入喂进 ``feed``."""

    SETTLE_SECONDS = 1.0

    def __init__(self) -> None:
        self.reset()

    # ------------------------------------------------------------------ 生命周期
    def reset(self) -> None:
        self.stage = "idle"
        self.pressed_names: Set[str] = set()
        self.sticks: Dict[str, StickStats] = {"left": StickStats(), "right": StickStats()}
        self.triggers: Dict[str, List[float]] = {"lt": [0.0, 0.0], "rt": [0.0, 0.0]}
        self.stage_time = 0.0
        self.settle_until = self.SETTLE_SECONDS
        self.total_time = 0.0
        self.poll_hz = 0.0
        self.finished = False
        self.score = 0
        self.grade = ""
        self.grade_note = ""
        self.parts: List[Tuple[str, float, float]] = []
        self.defects: List[str] = []

    def start(self) -> None:
        self.reset()
        self.stage = "buttons"

    def restart(self) -> None:
        self.start()

    def advance(self) -> None:
        """手动 / 自动进入下一步，最后一步结算."""
        if self.stage == "idle":
            self.start()
        elif self.stage == "buttons":
            self.stage = "sticks"
            self.stage_time = 0.0
            self.settle_until = self.SETTLE_SECONDS
        elif self.stage == "sticks":
            self.stage = "triggers"
            self.stage_time = 0.0
        elif self.stage == "triggers":
            self.evaluate()
        elif self.stage == "done":
            self.restart()

    def back(self) -> None:
        if self.stage == "sticks":
            self.stage = "buttons"
        elif self.stage == "triggers":
            self.stage = "sticks"
        self.stage_time = 0.0

    # ------------------------------------------------------------------ 采样
    def feed(self, state, raw_axes: Optional[dict], dt: float, poll_hz: float = 0.0) -> None:
        if self.stage in ("idle", "done"):
            return
        self.poll_hz = poll_hz or self.poll_hz
        self.stage_time += dt
        self.total_time += dt
        if state is None:
            return

        if self.stage == "buttons":
            for name in TEST_BUTTONS:
                if state.button(name):
                    self.pressed_names.add(name)
            # 按键属于"见过就记住"，不支持连按计数，够用且不会被误触骗过
            if all(name in self.pressed_names for name in REQUIRED_BUTTONS):
                self.advance()
        elif self.stage == "sticks":
            axes = raw_axes or {}
            if self.stage_time < self.settle_until:
                moved = any(abs(float(axes.get(name, 0.0))) > 0.3
                            for name in ("lx", "ly", "rx", "ry"))
                if moved:
                    # 还在推杆就把松手窗口往后推一点，最多 3 秒
                    self.settle_until = min(3.0, self.stage_time + 0.6)
            settle = self.stage_time < self.settle_until
            for which, (x_name, y_name) in (("left", ("lx", "ly")), ("right", ("rx", "ry"))):
                x = float(axes.get(x_name, 0.0))
                y = -float(axes.get(y_name, 0.0))   # 原始轴向下为正，翻成屏幕坐标
                self.sticks[which].feed(x, y, settle)
            if not settle and all(
                stats.coverage >= 1.0 and stats.max_mag >= 0.85
                for stats in self.sticks.values()
            ):
                self.advance()
        elif self.stage == "triggers":
            axes = raw_axes or {}
            for key in ("lt", "rt"):
                value = float(axes.get(key, 0.0))
                if value < 0.0 or value > 1.0:
                    value = max(0.0, min(1.0, value))
                low, high = self.triggers[key]
                self.triggers[key] = [min(low, value), max(high, value)]
            if all(self.triggers[key][1] >= 0.9 for key in ("lt", "rt")):
                self.evaluate()

    # ------------------------------------------------------------------ 结算
    def evaluate(self) -> None:
        self.stage = "done"
        self.finished = True

        hit = len([name for name in TEST_BUTTONS if name in self.pressed_names])
        missing = len(TEST_BUTTONS) - hit
        # 基础分按按到的比例给，哑键再额外扣 2 分：哑键比"手感差"严重得多
        button_score = max(0.0, 30.0 * hit / len(TEST_BUTTONS) - 2.0 * missing)

        stick_score = 0.0
        for which in ("left", "right"):
            stats = self.sticks[which]
            stick_score += stats.coverage * 15.0
            stick_score += min(1.0, stats.max_mag / 0.95) * 3.0
            drift = stats.drift
            stick_score += 2.0 if drift is None else 2.0 * max(0.0, 1.0 - drift / 0.15)

        trigger_score = 0.0
        for key in ("lt", "rt"):
            low, high = self.triggers[key]
            trigger_score += 10.0 * min(1.0, (high - low) / 0.9)

        stability = 10.0 * min(1.0, (self.poll_hz or 0.0) / 125.0)

        self.parts = [
            ("按键完整度", round(button_score, 1), 30.0),
            ("摇杆覆盖与精度", round(stick_score, 1), 40.0),
            ("扳机行程", round(trigger_score, 1), 20.0),
            ("轮询稳定性", round(stability, 1), 10.0),
        ]
        self.score = int(round(sum(value for _, value, _ in self.parts)))
        self.grade, self.grade_note = grade_for(self.score)
        self.defects = self._collect_defects()

    def _collect_defects(self) -> List[str]:
        defects: List[str] = []
        missing = [name for name in TEST_BUTTONS if name not in self.pressed_names]
        if missing:
            labels = "、".join(display_name(name) for name in missing)
            defects.append(f"这些按键没有响应：{labels}")
        for which, label in (("left", "左摇杆"), ("right", "右摇杆")):
            stats = self.sticks[which]
            if stats.coverage < 1.0:
                lost = SECTORS - len(stats.sectors)
                defects.append(f"{label}有 {lost}/8 个方向推不到底")
            if stats.max_mag < 0.85:
                defects.append(f"{label}最大行程只有 {stats.max_mag:.0%}")
            drift = stats.drift
            if drift is not None and drift > 0.08:
                defects.append(f"{label}回中偏差 {drift:.2f}（松手后还在飘）")
        for key, label in (("lt", "LT"), ("rt", "RT")):
            low, high = self.triggers[key]
            if high - low < 0.85:
                defects.append(f"{label}行程不足：最低 {low:.2f} / 最高 {high:.2f}")
        if (self.poll_hz or 0.0) and self.poll_hz < 60:
            defects.append(f"轮询只有 {self.poll_hz:.0f} Hz，操作会有明显延迟感")
        if not defects:
            defects.append("没有发现问题，这把手柄状态很干净")
        return defects

    # ------------------------------------------------------------------ 查询
    @property
    def step_index(self) -> int:
        return {"idle": 0, "buttons": 0, "sticks": 1, "triggers": 2, "done": 3}.get(self.stage, 0)

    @property
    def can_next(self) -> bool:
        return self.stage != "idle"

    def button_state(self, name: str) -> str:
        """done 之外：``hit`` 已按到，``miss`` 未按到."""
        return "hit" if name in self.pressed_names else "miss"

    def trigger_travel(self, key: str) -> float:
        low, high = self.triggers[key]
        return max(0.0, high - low)


def display_name(name: str) -> str:
    return {
        "a": "A", "b": "B", "x": "X", "y": "Y",
        "lb": "LB", "rb": "RB",
        "up": "↑", "down": "↓", "left": "←", "right": "→",
        "back": "Back", "start": "Start", "guide": "Guide", "l3": "L3", "r3": "R3",
    }.get(name, name.upper())


def _median(values: List[float]) -> float:
    ordered = sorted(values)
    middle = len(ordered) // 2
    if len(ordered) % 2:
        return ordered[middle]
    return (ordered[middle - 1] + ordered[middle]) / 2.0


def grade_for(score: int) -> Tuple[str, str]:
    if score >= 93:
        return "S", "顶级成色，按键摇杆都很正"
    if score >= 85:
        return "A", "成色良好，日常用没问题"
    if score >= 72:
        return "B", "有点小毛病，建议清一下摇杆或补校准"
    if score >= 58:
        return "C", "明显老化，按键或摇杆开始失灵"
    return "D", "建议拆检，多半是导电胶或摇杆电位器磨损"
