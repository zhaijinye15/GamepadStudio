"""手柄测评页：按键 -> 摇杆 -> 扳机 -> 评分报告."""
from __future__ import annotations

import math
import time
from typing import List, Optional

import pygame

from .. import theme
from ...core.checkup import STAGE_HINTS, TEST_BUTTONS, CheckupSession, display_name


class CheckupScreen:
    def __init__(self, app) -> None:
        self.app = app
        self.session = CheckupSession()
        self.message = ""
        self._flash_until = 0.0

    # ------------------------------------------------------------------ 状态
    def update(self, dt: float) -> None:
        self.session.feed(self.app.pad_state, self.app.raw_semantic, dt, self.app.poll_rate)

    def notify(self, text: str) -> None:
        self.message = text
        self._flash_until = time.monotonic() + 3.0

    def start(self) -> None:
        if self.app.device is None:
            self.notify("没有检测到手柄，先插上或配对")
            return
        self.session.start()
        self.notify("开始测评，按提示操作")

    def export_report(self, path) -> bool:
        try:
            surface = render_report(self.app, self.session)
            pygame.image.save(surface, str(path))
            return True
        except Exception as exc:  # pragma: no cover - 磁盘/权限异常
            self.notify(f"报告导出失败：{exc}")
            return False

    # ------------------------------------------------------------------ 绘制
    def draw(self, ui, rect: pygame.Rect) -> None:
        gap = 12
        steps_h = 60
        bottom_h = 46
        steps = pygame.Rect(rect.x, rect.y, rect.width, steps_h)
        self._draw_steps(ui, steps)

        main = pygame.Rect(rect.x, steps.bottom + gap, rect.width,
                           rect.height - steps_h - gap - bottom_h - gap)
        stage = self.session.stage
        if stage == "idle":
            self._draw_intro(ui, main)
        elif stage == "buttons":
            self._draw_buttons(ui, main)
        elif stage == "sticks":
            self._draw_sticks(ui, main)
        elif stage == "triggers":
            self._draw_triggers(ui, main)
        else:
            self._draw_report(ui, main)

        bar = pygame.Rect(rect.x, main.bottom + gap, rect.width, bottom_h)
        self._draw_actions(ui, bar)

    # ---------------------------------------------------------------- 步骤条
    def _draw_steps(self, ui, rect: pygame.Rect) -> None:
        surface = ui.surface
        session = self.session
        current = -1 if session.stage == "idle" else session.step_index
        labels = (("1", "按键"), ("2", "摇杆"), ("3", "扳机"), ("4", "报告"))
        gap = 10
        width = (rect.width - gap * 3) // 4
        for index, (number, label) in enumerate(labels):
            card = pygame.Rect(rect.x + index * (width + gap), rect.y, width, rect.height)
            if index < current:
                bg, border, color = (22, 44, 38), theme.ACCENT_DIM, theme.ACCENT
                mark = "✓"
            elif index == current:
                bg, border, color = theme.PANEL_ALT, theme.ACCENT, theme.TEXT
                mark = number
            else:
                bg, border, color = theme.PANEL, theme.BORDER_SOFT, theme.TEXT_MUTED
                mark = number
            theme.rounded_rect(surface, card, bg, radius=12, border=border)
            circle = (card.x + 26, card.centery)
            pygame.draw.circle(surface, border, circle, 14)
            theme.draw_text(surface, ui.fonts.get(13, bold=True), mark, circle, color, align="center")
            theme.draw_text(surface, ui.fonts.get(14, bold=index == current), label,
                            (card.x + 48, card.centery), theme.TEXT if index <= current else theme.TEXT_MUTED,
                            align="midleft")
            if index == current and session.stage != "idle":
                progress = self._stage_progress()
                track = pygame.Rect(card.x + 48, card.bottom - 14, card.width - 64, 3)
                pygame.draw.rect(surface, theme.PANEL, track, border_radius=2)
                filled = track.copy()
                filled.width = int(track.width * progress)
                if filled.width > 0:
                    pygame.draw.rect(surface, theme.ACCENT, filled, border_radius=2)

    def _stage_progress(self) -> float:
        session = self.session
        if session.stage == "buttons":
            hit = len([n for n in TEST_BUTTONS if n in session.pressed_names])
            return hit / float(len(TEST_BUTTONS))
        if session.stage == "sticks":
            total = sum(stats.coverage for stats in session.sticks.values()) / 2.0
            return min(1.0, total)
        if session.stage == "triggers":
            total = sum(min(1.0, session.triggers[k][1]) for k in ("lt", "rt")) / 2.0
            return min(1.0, total)
        return 1.0 if session.finished else 0.0

    # ---------------------------------------------------------------- 开始页
    def _draw_intro(self, ui, rect: pygame.Rect) -> None:
        surface = ui.surface
        inner = ui.card(rect, "手柄体检", "三步测完，给这把手柄打一个能拿去修机器的分数")
        device = self.app.device
        rows = (
            ("① 按键", "15 个按键逐个按一遍，看有没有哑键、连击、回弹慢"),
            ("② 摇杆", "先松手测回中，再把左右摇杆各绕满一圈，看死区外的八个方向"),
            ("③ 扳机", "LT、RT 各按到底，看行程有没有被磨短"),
        )
        block_h, block_gap = 66, 10
        group_h = block_h * len(rows) + block_gap * (len(rows) - 1)
        y = inner.y + max(0, (inner.height - group_h - 34) // 3)
        for title, detail in rows:
            theme.rounded_rect(surface, pygame.Rect(inner.x, y, inner.width, block_h),
                               theme.PANEL_ALT, radius=10, border=theme.BORDER_SOFT)
            theme.draw_text(surface, ui.fonts.get(14, bold=True), title, (inner.x + 16, y + 13), theme.TEXT)
            theme.draw_text(surface, ui.fonts.get(12), detail, (inner.x + 16, y + 37), theme.TEXT_MUTED)
            y += block_h + block_gap

        meta = device.name if device is not None else "等待手柄连接"
        theme.draw_text(surface, ui.fonts.get(12),
                        f"当前设备：{meta} · 测的是校准前的原始数据",
                        (inner.x, inner.bottom - 20), theme.TEXT_MUTED)

    # ---------------------------------------------------------------- 按键
    def _draw_buttons(self, ui, rect: pygame.Rect) -> None:
        surface = ui.surface
        session = self.session
        hit = len([n for n in TEST_BUTTONS if n in session.pressed_names])
        inner = ui.card(rect, "第一步 · 按键",
                        f"按到就变绿 · 已按 {hit} / {len(TEST_BUTTONS)}（Guide 键不强制）")

        columns, rows = 6, 3
        gap = 8
        chip_w = (inner.width - gap * (columns - 1)) // columns
        chip_h = min(112, (inner.height - gap * (rows - 1)) // rows)
        grid_top = inner.y + max(0, (inner.height - (chip_h * rows + gap * (rows - 1))) // 2)
        for index, name in enumerate(TEST_BUTTONS):
            column = index % columns
            row = index // columns
            chip = pygame.Rect(inner.x + column * (chip_w + gap),
                               grid_top + row * (chip_h + gap), chip_w, chip_h)
            pressed_now = bool(self.app.pad_state and self.app.pad_state.button(name))
            tested = name in session.pressed_names
            if pressed_now:
                bg, border, color = (26, 62, 50), theme.ACCENT, theme.ACCENT
            elif tested:
                bg, border, color = (20, 40, 35), theme.ACCENT_DIM, (150, 220, 190)
            else:
                bg, border, color = theme.PANEL_ALT, theme.BORDER_SOFT, theme.TEXT_DIM
            theme.rounded_rect(surface, chip, bg, radius=10, border=border)
            theme.draw_text(surface, ui.fonts.get(15, bold=True), display_name(name),
                            (chip.centerx, chip.centery - 6), color, align="center")
            status = "按下中" if pressed_now else ("已测" if tested else "未测")
            theme.draw_text(surface, ui.fonts.get(10), status, (chip.centerx, chip.centery + 18),
                            theme.ACCENT if (pressed_now or tested) else theme.TEXT_MUTED, align="center")

    # ---------------------------------------------------------------- 摇杆
    def _draw_sticks(self, ui, rect: pygame.Rect) -> None:
        surface = ui.surface
        session = self.session
        settling = session.stage_time < CheckupSession.SETTLE_SECONDS
        subtitle = ("松手别碰，正在测回中…" if settling
                    else "把两个摇杆各绕满一圈，八个方向都要推到边")
        inner = ui.card(rect, "第二步 · 摇杆", subtitle)

        half = inner.width // 2
        radius = max(56, min((inner.height - 84) // 2, half // 2 - 30))
        axes = self.app.raw_semantic or {}
        for index, (which, label, x_name, y_name) in enumerate((
            ("left", "左摇杆", "lx", "ly"),
            ("right", "右摇杆", "rx", "ry"),
        )):
            center = (inner.x + half // 2 + index * half, inner.y + 14 + radius)
            stats = session.sticks[which]
            pygame.draw.circle(surface, theme.PANEL_ALT, center, radius)
            pygame.draw.circle(surface, theme.BORDER_SOFT, center, radius, 1)
            pygame.draw.line(surface, theme.BORDER_SOFT, (center[0] - radius, center[1]),
                             (center[0] + radius, center[1]), 1)
            pygame.draw.line(surface, theme.BORDER_SOFT, (center[0], center[1] - radius),
                             (center[0], center[1] + radius), 1)
            pygame.draw.circle(surface, theme.BORDER_SOFT, center, int(radius * 0.5), 1)

            # 八个方向：推到了就点亮
            for sector in range(8):
                angle = math.radians(sector * 45 + 22.5)
                pos = (center[0] + int(math.cos(angle) * radius * 0.9),
                       center[1] - int(math.sin(angle) * radius * 0.9))
                done = sector in stats.sectors
                if done:
                    pygame.draw.circle(surface, theme.ACCENT, pos, 5)
                else:
                    pygame.draw.circle(surface, theme.BORDER, pos, 5, 1)

            x = float(axes.get(x_name, 0.0))
            y = -float(axes.get(y_name, 0.0))
            dot = (center[0] + int(x * radius), center[1] + int(y * radius))
            pygame.draw.circle(surface, (18, 24, 22), dot, 10)
            pygame.draw.circle(surface, theme.ACCENT, dot, 7)

            drift = stats.drift
            drift_text = "—" if drift is None else f"{drift:.2f}"
            meta = (f"{label} · 方向 {len(stats.sectors)}/8 · 行程 {stats.max_mag:.0%} · "
                    f"回中 {drift_text}")
            theme.draw_text(surface, ui.fonts.get(12), meta,
                            (center[0], center[1] + radius + 12), theme.TEXT_DIM, align="midtop")

    # ---------------------------------------------------------------- 扳机
    def _draw_triggers(self, ui, rect: pygame.Rect) -> None:
        surface = ui.surface
        session = self.session
        inner = ui.card(rect, "第三步 · 扳机", "慢慢按到底，看行程范围有没有被压短")
        axes = self.app.raw_semantic or {}
        row_h = min(132, (inner.height - 12) // 2)
        top = inner.y + max(0, (inner.height - row_h * 2) // 2)
        for index, (key, label, color) in enumerate((("lt", "LT / L2", theme.BLUE),
                                                     ("rt", "RT / R2", theme.PURPLE))):
            row = pygame.Rect(inner.x, top + index * row_h, inner.width, row_h - 10)
            low, high = session.triggers[key]
            live = max(0.0, min(1.0, float(axes.get(key, 0.0))))
            theme.draw_text(surface, ui.fonts.get(14, bold=True), label, (row.x, row.y + 6), theme.TEXT)

            track = pygame.Rect(row.x, row.y + 34, row.width - 130, 16)
            theme.rounded_rect(surface, track, theme.PANEL_ALT, radius=8, border=theme.BORDER_SOFT)
            span = pygame.Rect(track.x + int(track.width * low), track.y,
                               max(2, int(track.width * (high - low))), track.height)
            theme.rounded_rect(surface, span, color, radius=8)
            marker = track.x + int(track.width * live)
            pygame.draw.line(surface, theme.TEXT, (marker, track.y - 6), (marker, track.bottom + 6), 2)

            travel = session.trigger_travel(key)
            theme.draw_text(surface, ui.fonts.get(12), f"行程 {travel:.0%}",
                            (track.right + 16, track.centery),
                            theme.TEXT if travel >= 0.85 else (theme.WARN if travel > 0.3 else theme.DANGER),
                            align="midleft")
            theme.draw_text(surface, ui.fonts.get(11),
                            f"最低 {low:.2f} · 最高 {high:.2f} · 当前 {live:.2f}",
                            (row.x, track.bottom + 10), theme.TEXT_MUTED)

    # ---------------------------------------------------------------- 报告
    def _draw_report(self, ui, rect: pygame.Rect) -> None:
        surface = ui.surface
        session = self.session
        left_w = int(rect.width * 0.36)
        left = pygame.Rect(rect.x, rect.y, left_w, rect.height)
        right = pygame.Rect(left.right + 12, rect.y, rect.width - left_w - 12, rect.height)

        inner = ui.card(left, "总分")
        grade_color = {"S": theme.ACCENT, "A": theme.ACCENT, "B": theme.BLUE,
                       "C": theme.WARN, "D": theme.DANGER}.get(session.grade, theme.TEXT)
        ring_center = (inner.centerx, inner.y + max(78, inner.height // 2 - 96))
        pygame.draw.circle(surface, theme.PANEL_ALT, ring_center, 64)
        pygame.draw.circle(surface, grade_color, ring_center, 64, 3)
        theme.draw_text(surface, ui.fonts.get(40, bold=True), str(session.score),
                        (ring_center[0], ring_center[1] - 6), grade_color, align="center")
        theme.draw_text(surface, ui.fonts.get(11), "分 / 100",
                        (ring_center[0], ring_center[1] + 26), theme.TEXT_MUTED, align="center")
        theme.draw_text(surface, ui.fonts.get(26, bold=True), session.grade,
                        (inner.centerx, ring_center[1] + 92), grade_color, align="center")
        note_font = ui.fonts.get(12)
        lines = wrap_text(note_font, session.grade_note, inner.width)
        yy = ring_center[1] + 124
        for line in lines[:3]:
            theme.draw_text(surface, note_font, line, (inner.centerx, yy), theme.TEXT_DIM, align="center")
            yy += 19
        device = self.app.device
        theme.draw_text(surface, ui.fonts.get(10),
                        (device.name if device else "未连接"),
                        (inner.centerx, inner.bottom - 8), theme.TEXT_MUTED, align="center")

        inner = ui.card(right, "分项", "每一项都能单独拿去对照故障")
        y = inner.y + 2
        for label, value, maximum in session.parts:
            ratio = value / maximum if maximum else 0.0
            color = theme.ACCENT if ratio >= 0.85 else (theme.WARN if ratio >= 0.6 else theme.DANGER)
            theme.draw_text(surface, ui.fonts.get(12), label, (inner.x, y), theme.TEXT_DIM)
            theme.draw_text(surface, ui.fonts.get(12, bold=True), f"{value:.0f}/{maximum:.0f}",
                            (inner.right, y), color, align="topright")
            bar = pygame.Rect(inner.x, y + 20, inner.width, 8)
            ui.progress_bar(bar, ratio, color=color, show_value=False, height=8)
            y += 44

        y += 4
        theme.draw_text(surface, ui.fonts.get(12, bold=True), "缺陷清单", (inner.x, y), theme.TEXT)
        y += 22
        for defect in session.defects[:5]:
            color = theme.TEXT_MUTED if "没有发现问题" in defect else theme.WARN
            theme.draw_text(surface, ui.fonts.get(11), "· " + defect, (inner.x, y), color)
            y += 20
        if len(session.defects) > 5:
            theme.draw_text(surface, ui.fonts.get(11), f"…另外还有 {len(session.defects) - 5} 条",
                            (inner.x, y), theme.TEXT_MUTED)

    # ---------------------------------------------------------------- 操作条
    def _draw_actions(self, ui, bar: pygame.Rect) -> None:
        surface = ui.surface
        session = self.session
        app = self.app
        message = self.message if time.monotonic() < self._flash_until else STAGE_HINTS.get(session.stage, "")
        if message:
            theme.draw_text(surface, ui.fonts.get(12), message,
                            (bar.x, bar.centery), theme.ACCENT if time.monotonic() < self._flash_until
                            else theme.TEXT_MUTED, align="midleft")

        right = bar.right
        if session.stage == "idle":
            if ui.button("checkup_start", pygame.Rect(right - 148, bar.y + 4, 148, 38),
                         "开始测评", kind="primary"):
                self.start()
            return
        if session.stage == "done":
            if ui.button("checkup_export", pygame.Rect(right - 148, bar.y + 4, 148, 38),
                         "导出报告图", kind="primary"):
                app.export_checkup_report()
            if ui.button("checkup_again", pygame.Rect(right - 274, bar.y + 4, 118, 38),
                         "重新测评", kind="default"):
                self.session.restart()
                self.notify("已重置，重新开始")
            return

        if ui.button("checkup_next", pygame.Rect(right - 118, bar.y + 4, 118, 38),
                     "下一步", kind="primary"):
            self.session.advance()
        if ui.button("checkup_skip", pygame.Rect(right - 236, bar.y + 4, 110, 38),
                     "跳过本步", kind="ghost"):
            self.session.advance()
            self.notify("已跳过本步，缺的数据会直接算进扣分")
        if session.stage != "buttons":
            if ui.button("checkup_back", pygame.Rect(right - 342, bar.y + 4, 98, 38),
                         "上一步", kind="ghost"):
                self.session.back()


# ---------------------------------------------------------------------- 报告图
def wrap_text(font, text: str, max_width: int) -> List[str]:
    lines: List[str] = []
    current = ""
    for char in text:
        if font.size(current + char)[0] > max_width and current:
            lines.append(current)
            current = char
        else:
            current += char
    if current:
        lines.append(current)
    return lines


def render_report(app, session: CheckupSession) -> pygame.Surface:
    """把一轮测评渲染成可分享的竖版长图，高度跟着内容走."""
    width, temp_height = 900, 1700
    surface = pygame.Surface((width, temp_height))
    surface.fill(theme.BG)
    fonts = app.fonts
    device = app.device
    device_name = device.name if device is not None else "未连接设备"
    grade_color = {"S": theme.ACCENT, "A": theme.ACCENT, "B": theme.BLUE,
                   "C": theme.WARN, "D": theme.DANGER}.get(session.grade, theme.TEXT)

    # 顶部
    pygame.draw.rect(surface, theme.ACCENT, pygame.Rect(0, 0, width, 8))
    theme.draw_text(surface, fonts.get(30, bold=True), "手柄体检报告", (48, 52), theme.TEXT)
    theme.draw_text(surface, fonts.get(14),
                    f"{device_name} · 测于 {time.strftime('%Y-%m-%d %H:%M')}",
                    (48, 96), theme.TEXT_MUTED)

    # 分数区
    card = pygame.Rect(48, 140, width - 96, 250)
    theme.rounded_rect(surface, card, theme.PANEL, radius=18, border=theme.BORDER_SOFT)
    center = (card.x + 160, card.centery)
    pygame.draw.circle(surface, theme.PANEL_ALT, center, 92)
    pygame.draw.circle(surface, grade_color, center, 92, 4)
    theme.draw_text(surface, fonts.get(58, bold=True), str(session.score),
                    (center[0], center[1] - 8), grade_color, align="center")
    theme.draw_text(surface, fonts.get(14), "分 / 100", (center[0], center[1] + 44),
                    theme.TEXT_MUTED, align="center")
    theme.draw_text(surface, fonts.get(52, bold=True), session.grade,
                    (card.x + 300, card.y + 52), grade_color, align="topleft")
    yy = card.y + 128
    for line in wrap_text(fonts.get(16), session.grade_note, card.width - 360)[:3]:
        theme.draw_text(surface, fonts.get(16), line, (card.x + 300, yy), theme.TEXT_DIM)
        yy += 26

    # 分项
    y = card.bottom + 28
    theme.draw_text(surface, fonts.get(18, bold=True), "分项得分", (48, y), theme.TEXT)
    y += 36
    for label, value, maximum in session.parts:
        ratio = value / maximum if maximum else 0.0
        color = theme.ACCENT if ratio >= 0.85 else (theme.WARN if ratio >= 0.6 else theme.DANGER)
        theme.draw_text(surface, fonts.get(15), label, (48, y), theme.TEXT_DIM)
        theme.draw_text(surface, fonts.get(15, bold=True), f"{value:.0f} / {maximum:.0f}",
                        (width - 48, y), color, align="topright")
        bar = pygame.Rect(48, y + 26, width - 96, 12)
        theme.rounded_rect(surface, bar, theme.PANEL_ALT, radius=6, border=theme.BORDER_SOFT)
        filled = bar.copy()
        filled.width = max(2, int(bar.width * ratio))
        theme.rounded_rect(surface, filled, color, radius=6)
        y += 62

    # 缺陷清单
    y += 8
    theme.draw_text(surface, fonts.get(18, bold=True), "缺陷清单", (48, y), theme.TEXT)
    y += 36
    for defect in session.defects[:6]:
        color = theme.TEXT_MUTED if "没有发现问题" in defect else theme.WARN
        lines = wrap_text(fonts.get(15), "· " + defect, width - 120)[:2]
        for line in lines:
            theme.draw_text(surface, fonts.get(15), line, (48, y), color)
            y += 26
        y += 6

    # 页脚 + 按内容裁剪
    footer_y = y + 44
    pygame.draw.line(surface, theme.BORDER_SOFT, (48, footer_y - 16), (width - 48, footer_y - 16), 1)
    theme.draw_text(surface, fonts.get(13), "Gamepad Studio · 手柄测试与映射",
                    (48, footer_y), theme.TEXT_MUTED)
    from ... import __version__

    theme.draw_text(surface, fonts.get(13), f"v{__version__} · zhaijinye.qd.je",
                    (width - 48, footer_y), theme.TEXT_MUTED, align="topright")

    final_height = min(temp_height, footer_y + 52)
    return surface.subsurface(pygame.Rect(0, 0, width, final_height)).copy()
