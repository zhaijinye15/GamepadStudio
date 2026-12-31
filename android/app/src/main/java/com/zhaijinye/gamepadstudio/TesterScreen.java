package com.zhaijinye.gamepadstudio;

import android.graphics.Canvas;
import android.graphics.Path;

import java.util.ArrayDeque;
import java.util.Locale;

/** 测试台：设备信息、摇杆轨迹、按键状态、扳机行程与原始通道（对应桌面 tester）。 */
public class TesterScreen extends Screen {

    private final ArrayDeque<float[]> leftTrail = new ArrayDeque<>();
    private final ArrayDeque<float[]> rightTrail = new ArrayDeque<>();
    private final ArrayDeque<Float> ltHistory = new ArrayDeque<>();
    private final ArrayDeque<Float> rtHistory = new ArrayDeque<>();

    @Override
    public String key() {
        return "tester";
    }

    @Override
    public String title() {
        return "测试台";
    }

    @Override
    public void draw(Canvas c) {
        beginFrame();
        float pad16 = 12;
        float x = pad16;
        float ww = w - pad16 * 2;
        float y = 10 - scroll;
        Pad pad = app.pad;

        // ---------------------------------------------------------- 设备卡
        float dh = 100;
        Theme.round(c, x, y, ww, dh, 10, Theme.CARD, Theme.LINE_SOFT, 1);
        boolean online = pad.connected;
        int dot = online ? Theme.GREEN : Theme.MUTED;
        Theme.circle(c, x + 26, y + 27, 11, Theme.mix(Theme.CARD, dot, 0.22f));
        Theme.circle(c, x + 26, y + 27, 6.5f, dot);
        Theme.text(c, online ? pad.deviceName : "等待手柄连接", x + 46, y + 24, 13.5f, true,
                Theme.TEXT, Theme.ALIGN_LEFT);
        Theme.text(c, Theme.ellipsize(online ? pad.deviceDesc
                        : "蓝牙配对或 USB 直连后会自动出现在这里", 10, false, ww - 60),
                x + 46, y + 40, 10, Theme.MUTED, Theme.ALIGN_LEFT);

        float bx = x + 46;
        bx = Theme.badge(c, bx, y + 48, String.format(Locale.US, "轮询 %.0f Hz", app.stats.hz()),
                Theme.DIM, 9.5f) + 6;
        if (online) {
            String t = "Android 输入";
            Theme.badge(c, bx, y + 48, t, Theme.DIM, 9.5f);
        }

        // 两个操作按钮
        float bw = (ww - 26) / 2f;
        button(c, "rumble", x + 12, y + 68, bw - 6, 26, "震动自检", true);
        button(c, "rescan", x + 12 + bw + 6, y + 68, bw - 6, 26, "重新扫描", false);

        // ---------------------------------------------------------- 摇杆
        y += dh + 10;
        float sh = 236;
        float[] inner = Theme.card(c, x, y, ww, sh, "摇杆", "拖动摇杆看圆点是否跟随 · 虚线为死区");
        float cx1 = inner[0] + inner[2] * 0.25f;
        float cx2 = inner[0] + inner[2] * 0.75f;
        float radius = Math.min(inner[2] * 0.23f, 68);
        float cy = inner[1] + radius + 6;
        float[] ax = app.pad.processed(app.cal);
        leftTrail.addLast(new float[]{ax[0], ax[1]});
        rightTrail.addLast(new float[]{ax[2], ax[3]});
        while (leftTrail.size() > 90) leftTrail.pollFirst();
        while (rightTrail.size() > 90) rightTrail.pollFirst();
        drawStick(c, cx1, cy, radius, ax[0], ax[1], leftTrail, "LX / LY", app.cal.left.deadzone);
        drawStick(c, cx2, cy, radius, ax[2], ax[3], rightTrail, "RX / RY", app.cal.right.deadzone);

        // ---------------------------------------------------------- 按键
        y += sh + 10;
        float bh = 6 * 36 + 52;
        inner = Theme.card(c, x, y, ww, bh, "按键状态", "按下手柄按键，对应方块亮起");
        String[][] rows = {
                {"lt", "rt"}, {"lb", "rb"}, {"a", "b", "x", "y"},
                {"up", "left", "down", "right"}, {"back", "start", "guide"}, {"l3", "r3"},
        };
        float gap = 6;
        float chipW = (inner[2] - gap * 3) / 4f;
        float chipH = 30;
        for (int r = 0; r < rows.length; r++) {
            for (int k = 0; k < rows[r].length; k++) {
                float chx = inner[0] + k * (chipW + gap);
                float chy = inner[1] + r * (chipH + 6);
                boolean pressed = pad.isDown(rows[r][k]);
                Theme.round(c, chx, chy, chipW, chipH, 7,
                        pressed ? 0xFF1A3E32 : Theme.CARD2,
                        pressed ? Theme.GREEN : Theme.LINE_SOFT, 1);
                Theme.text(c, Pad.label(rows[r][k]), chx + chipW / 2, chy + chipH / 2 + 4.5f,
                        11.5f, true, pressed ? Theme.GREEN : Theme.TEXT, Theme.ALIGN_CENTER);
            }
        }

        // ---------------------------------------------------------- 扳机
        y += bh + 10;
        float th = 140;
        inner = Theme.card(c, x, y, ww, th, "扳机行程", "0 → 1 线性行程 · 含最近 90 帧波形");
        float v1 = ax[4];
        float v2 = ax[5];
        ltHistory.addLast(v1);
        rtHistory.addLast(v2);
        while (ltHistory.size() > 90) ltHistory.pollFirst();
        while (rtHistory.size() > 90) rtHistory.pollFirst();
        drawTrigger(c, inner, 0, "LT / L2", v1, ltHistory, Theme.BLUE);
        drawTrigger(c, inner, 1, "RT / R2", v2, rtHistory, Theme.PURPLE);

        // ---------------------------------------------------------- 原始通道
        y += th + 10;
        float rh = 40 + 8 * 22 + 46;
        inner = Theme.card(c, x, y, ww, rh, "原始通道", "排查校准 / 死区问题的底层数据");
        String[] names = {"X", "Y", "Z", "RZ", "LT", "RT", "HAT X", "HAT Y"};
        for (int i = 0; i < 8; i++) {
            float ry = inner[1] + i * 22;
            Theme.text(c, names[i], inner[0], ry + 11, 9.5f, Theme.MUTED, Theme.ALIGN_LEFT);
            float norm = (pad.rawAxes[i] + 1f) / 2f;
            Theme.bar(c, inner[0] + 40, ry + 5, inner[2] - 100, 7, norm, Theme.LINE, Theme.CARD3);
            Theme.text(c, String.format(Locale.US, "%+.2f", pad.rawAxes[i]),
                    inner[0] + inner[2], ry + 11, 9.5f, Theme.DIM, Theme.ALIGN_RIGHT);
        }
        float fy = y + rh - 32;
        Theme.line(c, inner[0], fy - 10, inner[0] + inner[2], fy - 10, Theme.LINE_SOFT, 1);
        StringBuilder pressedNames = new StringBuilder();
        for (String name : Pad.BUTTONS) {
            if (pad.isDown(name)) {
                if (pressedNames.length() > 0) pressedNames.append(" · ");
                pressedNames.append(Pad.label(name));
            }
        }
        Theme.text(c, "按下：" + (pressedNames.length() == 0 ? "无" : pressedNames.toString()),
                inner[0], fy + 4, 10, Theme.DIM, Theme.ALIGN_LEFT);
        Theme.text(c, "事件 " + pad.eventCount, inner[0] + inner[2], fy + 4, 10, Theme.MUTED,
                Theme.ALIGN_RIGHT);

        contentH = y + rh + 16;
        endFrame();
    }

    private void drawStick(Canvas c, float cx, float cy, float r, float x, float y,
                           ArrayDeque<float[]> trail, String name, float deadzone) {
        Theme.circle(c, cx, cy, r, Theme.CARD2);
        Theme.circleStroke(c, cx, cy, r, Theme.LINE_SOFT, 1);
        Theme.line(c, cx - r, cy, cx + r, cy, Theme.LINE_SOFT, 0.8f);
        Theme.line(c, cx, cy - r, cx, cy + r, Theme.LINE_SOFT, 0.8f);
        float dz = r * deadzone;
        if (dz > 3) Theme.circleStroke(c, cx, cy, dz, Theme.LINE, 1);

        if (trail.size() > 2) {
            Path p = new Path();
            boolean first = true;
            for (float[] pt : trail) {
                float px = cx + pt[0] * r;
                float py = cy - pt[1] * r;
                if (first) {
                    p.moveTo(px, py);
                    first = false;
                } else {
                    p.lineTo(px, py);
                }
            }
            Theme.path(c, p, 0xFF244E42, 1.6f, false);
        }
        float dotX = cx + x * r;
        float dotY = cy - y * r;
        Theme.circle(c, dotX, dotY, 10, 0xFF121A18);
        Theme.circle(c, dotX, dotY, 7, Theme.GREEN);

        Theme.text(c, name, cx, cy - r + 12, 9, Theme.MUTED, Theme.ALIGN_CENTER);
        Theme.text(c, String.format(Locale.US, "%+.2f / %+.2f", x, y), cx, cy + r + 15,
                11, true, Theme.DIM, Theme.ALIGN_CENTER);
    }

    private void drawTrigger(Canvas c, float[] inner, int index, String label, float value,
                             ArrayDeque<Float> history, int color) {
        float rowH = 46;
        float ry = inner[1] + index * rowH;
        Theme.text(c, label, inner[0], ry + 12, 10, true, Theme.DIM, Theme.ALIGN_LEFT);
        Theme.bar(c, inner[0], ry + 18, inner[2] - 46, 10, value, color, Theme.CARD3);
        Theme.text(c, String.format(Locale.US, "%.2f", value), inner[0] + inner[2], ry + 27,
                12, true, Theme.TEXT, Theme.ALIGN_RIGHT);

        if (history.size() > 2) {
            Path p = new Path();
            float i = 0;
            int total = history.size();
            boolean first = true;
            for (float v : history) {
                float px = inner[0] + (inner[2] - 46) * (i / (float) Math.max(1, total - 1));
                float py = ry + 16 - 8 - v * 9;
                if (first) {
                    p.moveTo(px, py);
                    first = false;
                } else {
                    p.lineTo(px, py);
                }
                i++;
            }
            Theme.path(c, p, 0xFF3C4A5A, 0.9f, false);
        }
    }

    private void button(Canvas c, String id, float x, float y, float w, float h, String label,
                        boolean primary) {
        Theme.round(c, x, y, w, h, 7, primary ? 0xFF1D3A32 : Theme.CARD2,
                primary ? Theme.GREEN : Theme.LINE, 1);
        Theme.text(c, label, x + w / 2, y + h / 2 + 4, 11.5f, true,
                primary ? Theme.GREEN : Theme.DIM, Theme.ALIGN_CENTER);
        hits.add(id, x, y, w, h);
    }

    @Override
    protected String onAction(String id) {
        if ("rescan".equals(id)) {
            android.view.InputDevice dev = Pad.firstGamepad();
            if (dev == null) {
                app.pad.connected = false;
                return "没有扫描到手柄，先蓝牙配对或插上 USB";
            }
            app.pad.refreshDevice(dev);
            return "已重新扫描：" + app.pad.deviceName;
        }
        if ("rumble".equals(id)) {
            boolean ok = app.screen("rumble") instanceof RumbleScreen
                    && ((RumbleScreen) app.screen("rumble")).pulse(160, 0.8f);
            return ok ? "已发送震动指令" : "该手柄没有震动器或系统不允许";
        }
        return null;
    }
}
