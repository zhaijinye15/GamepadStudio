package com.zhaijinye.gamepadstudio;

import android.graphics.Canvas;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** 摇杆 / 扳机校准：零点、行程、死区、漂移过滤、曲线与反向（对应桌面 calibration）。 */
public class CalibrationScreen extends Screen {

    private static final String[] TARGETS = {"左摇杆", "右摇杆", "LT 扳机", "RT 扳机"};
    private int target = 0;
    private final Map<String, float[]> dragRects = new HashMap<>();

    // 采集状态
    private boolean capturing = false;
    private long captureUntil = 0L;
    private float minX = 1f, maxX = -1f, minY = 1f, maxY = -1f;
    private float minT = 1f, maxT = -1f;
    private int captureTarget = 0;

    @Override
    public String key() {
        return "calib";
    }

    @Override
    public String title() {
        return "摇杆校准";
    }

    @Override
    public void tick() {
        if (!capturing) return;
        Pad pad = app.pad;
        boolean stick = captureTarget < 2;
        String kx = captureTarget == 0 ? "lx" : "rx";
        String ky = captureTarget == 0 ? "ly" : "ry";
        if (stick) {
            float vx = pad.axis(kx);
            float vy = pad.axis(ky);
            minX = Math.min(minX, vx);
            maxX = Math.max(maxX, vx);
            minY = Math.min(minY, vy);
            maxY = Math.max(maxY, vy);
        } else {
            float vt = pad.axis(captureTarget == 2 ? "lt" : "rt");
            minT = Math.min(minT, vt);
            maxT = Math.max(maxT, vt);
        }
        if (System.currentTimeMillis() >= captureUntil) finishCapture();
    }

    private void startCapture(int which) {
        captureTarget = which;
        capturing = true;
        captureUntil = System.currentTimeMillis() + 3000;
        minX = 1f; maxX = -1f; minY = 1f; maxY = -1f;
        minT = 1f; maxT = -1f;
    }

    private void finishCapture() {
        capturing = false;
        if (!app.pad.connected) {
            toast("先连接手柄再校准");
            return;
        }
        if (captureTarget < 2) {
            Calib.Stick s = captureTarget == 0 ? app.cal.left : app.cal.right;
            float cx = (minX + maxX) / 2f;
            float cy = (minY + maxY) / 2f;
            float sx = Math.max(0.15f, (maxX - minX) / 2f);
            float sy = Math.max(0.15f, (maxY - minY) / 2f);
            if (maxX - minX < 0.3f || maxY - minY < 0.3f) {
                toast("行程太小：校准期间要把摇杆推到四周极限");
                return;
            }
            s.centerX = cx;
            s.centerY = cy;
            s.spanX = Math.min(1f, sx);
            s.spanY = Math.min(1f, sy);
            s.calibrated = true;
            app.saveCalibration();
            toast(TARGETS[captureTarget] + " 校准完成");
        } else {
            Calib.Trigger t = captureTarget == 2 ? app.cal.lt : app.cal.rt;
            if (maxT - minT < 0.25f) {
                toast("行程太小：先松到底，再踩到底");
                return;
            }
            t.minRaw = Math.max(0f, minT);
            t.maxRaw = Math.min(1f, maxT);
            t.calibrated = true;
            app.saveCalibration();
            toast(TARGETS[captureTarget] + " 校准完成");
        }
    }

    @Override
    public void draw(Canvas c) {
        beginFrame();
        dragRects.clear();
        float p = 12;
        float x = p;
        float ww = w - p * 2;
        float y = 10 - scroll;

        if (!app.pad.connected) {
            Theme.round(c, x, y, ww, 44, 9, 0xFF2A2318, Theme.WARN, 1);
            Theme.text(c, "先连接手柄再校准：蓝牙配对或 USB 直连后回到本页", x + 12, y + 27,
                    11, Theme.WARN, Theme.ALIGN_LEFT);
            y += 54;
        }

        // ---------------------------------------------------------- 目标
        float chipW = (ww - 9) / 4f;
        for (int i = 0; i < 4; i++) {
            float cx = x + i * (chipW + 3);
            boolean on = target == i;
            Theme.round(c, cx, y, chipW, 34, 8, on ? 0xFF1D3A32 : Theme.CARD,
                    on ? Theme.GREEN : Theme.LINE_SOFT, 1);
            Theme.text(c, TARGETS[i], cx + chipW / 2, y + 22, 10.5f, on, on ? Theme.GREEN : Theme.DIM,
                    Theme.ALIGN_CENTER);
            hits.add("t:" + i, cx, y, chipW, 34);
        }
        y += 44;

        // ---------------------------------------------------------- 实时
        boolean stick = target < 2;
        float liveH = stick ? 210 : 150;
        float[] ax = app.pad.processed(app.cal);
        Calib.Stick s = target == 0 ? app.cal.left : app.cal.right;
        Calib.Trigger tr = target == 2 ? app.cal.lt : app.cal.rt;
        String stateNote = stick
                ? (s.calibrated ? "已校准" : "未校准（用默认零点）")
                : (tr.calibrated ? "已校准" : "未校准（按 0~1 全行程）");
        float[] inner = Theme.card(c, x, y, ww, liveH, TARGETS[target] + " 实时",
                stateNote + (stick ? String.format(Locale.US, " · 死区 %.2f · %s", s.deadzone, s.curveLabel()) : ""));

        if (stick) {
            float rx = target == 0 ? pad0("lx") : pad0("rx");
            float ry = target == 0 ? pad0("ly") : pad0("ry");
            float ox = target == 0 ? ax[0] : ax[2];
            float oy = target == 0 ? ax[1] : ax[3];
            float r = Math.min(62f, inner[2] * 0.21f);
            float cxr = inner[0] + r + 4;
            float cyr = inner[1] + r + 2;
            Theme.circle(c, cxr, cyr, r, Theme.CARD2);
            Theme.circleStroke(c, cxr, cyr, r, Theme.LINE_SOFT, 1);
            Theme.line(c, cxr - r, cyr, cxr + r, cyr, Theme.LINE_SOFT, 0.8f);
            Theme.line(c, cxr, cyr - r, cxr, cyr + r, Theme.LINE_SOFT, 0.8f);
            float dz = r * s.deadzone;
            if (dz > 3) Theme.circleStroke(c, cxr, cyr, dz, Theme.LINE, 1);
            Theme.circleStroke(c, cxr + rx * r, cyr - ry * r, 5.5f, Theme.MUTED, 1.4f);
            Theme.circle(c, cxr + ox * r, cyr - oy * r, 6.5f, Theme.GREEN);

            float tx = cxr + r + 14;
            float tw2 = inner[0] + inner[2] - tx;
            Theme.text(c, Theme.ellipsize(String.format(Locale.US, "原始 X %+.2f", rx), 10, false, tw2),
                    tx, inner[1] + 14, 10, Theme.MUTED, Theme.ALIGN_LEFT);
            Theme.text(c, String.format(Locale.US, "原始 Y %+.2f", ry), tx, inner[1] + 32, 10,
                    Theme.MUTED, Theme.ALIGN_LEFT);
            Theme.text(c, String.format(Locale.US, "校准 X %+.2f", ox), tx, inner[1] + 56, 10.5f,
                    Theme.TEXT, Theme.ALIGN_LEFT);
            Theme.text(c, String.format(Locale.US, "校准 Y %+.2f", oy), tx, inner[1] + 74, 10.5f,
                    Theme.TEXT, Theme.ALIGN_LEFT);

            float noteY = cyr + r + 18;
            Theme.text(c, "空心=原始 · 实心=校准后 · 虚线=死区", inner[0], noteY, 9,
                    Theme.MUTED, Theme.ALIGN_LEFT);
            Theme.text(c, String.format(Locale.US, "零点 %.3f / %.3f    行程 %.3f / %.3f",
                            s.centerX, s.centerY, s.spanX, s.spanY),
                    inner[0], noteY + 16, 9, Theme.DIM, Theme.ALIGN_LEFT);
        } else {
            float raw = app.pad.axis(target == 2 ? "lt" : "rt");
            float cal = target == 2 ? ax[4] : ax[5];
            Theme.text(c, "原始", inner[0], inner[1] + 14, 10, Theme.MUTED, Theme.ALIGN_LEFT);
            Theme.bar(c, inner[0] + 40, inner[1] + 4, inner[2] - 60, 10, raw, Theme.LINE, Theme.CARD3);
            Theme.text(c, String.format(Locale.US, "%.2f", raw), inner[0] + inner[2], inner[1] + 14,
                    10, Theme.DIM, Theme.ALIGN_RIGHT);
            Theme.text(c, "校准", inner[0], inner[1] + 40, 10, Theme.MUTED, Theme.ALIGN_LEFT);
            Theme.bar(c, inner[0] + 40, inner[1] + 30, inner[2] - 60, 10, cal, Theme.BLUE, Theme.CARD3);
            Theme.text(c, String.format(Locale.US, "%.2f", cal), inner[0] + inner[2], inner[1] + 40,
                    10, Theme.TEXT, Theme.ALIGN_RIGHT);
            Theme.text(c, String.format(Locale.US, "行程端点 %.2f ~ %.2f", tr.minRaw, tr.maxRaw),
                    inner[0], inner[1] + 68, 10, Theme.DIM, Theme.ALIGN_LEFT);
        }

        // ---------------------------------------------------------- 校准按钮
        y += liveH + 8;
        float bw = (ww - 10) / 2f;
        boolean busy = capturing && captureTarget == target;
        button(c, "cap", x, y, bw, 42, busy ? "校准中…" : "自动校准", true);
        button(c, "reset", x + bw + 10, y, bw, 42, "重置", false);
        y += 50;

        // ---------------------------------------------------------- 参数
        if (stick) {
            float ph = 272;
            inner = Theme.card(c, x, y, ww, ph, "手感参数", "拖动滑块即时生效，自动保存");

            slider(c, inner, 0, "死区", s.deadzone, 0f, 0.95f, "dz", "%.2f");
            slider(c, inner, 1, "漂移过滤", s.drift, 0f, 0.3f, "drift", "%.3f");
            slider(c, inner, 2, "曲线强度", s.power, 1f, 4f, "power", "%.1f");

            float cy = inner[1] + 3 * 44 + 6;
            Theme.text(c, "曲线", inner[0], cy + 12, 10, Theme.MUTED, Theme.ALIGN_LEFT);
            float cxp = inner[0] + 44;
            for (int i = 0; i < Calib.CURVE_KEYS.length; i++) {
                String label = Calib.CURVE_LABELS[i].split("（")[0];
                boolean on = Calib.CURVE_KEYS[i].equals(s.curve);
                float cwid = Theme.measure(label, 10, true) + 16;
                Theme.round(c, cxp, cy, cwid, 26, 13, on ? 0xFF1D3A32 : Theme.CARD2,
                        on ? Theme.GREEN : Theme.LINE_SOFT, 1);
                Theme.text(c, label, cxp + cwid / 2, cy + 17, 10, true,
                        on ? Theme.GREEN : Theme.DIM, Theme.ALIGN_CENTER);
                hits.add("curve:" + i, cxp, cy, cwid, 26);
                cxp += cwid + 5;
            }

            float ty = cy + 36;
            toggle(c, "ix", inner[0], ty, 120, s.invertX, "X 反向");
            toggle(c, "iy", inner[0] + 130, ty, 120, s.invertY, "Y 反向");
            y += ph + 8;
            Theme.text(c, "提示：自动校准会采集 3 秒，期间把摇杆推到四周极限再松开", x, y + 12,
                    9.5f, Theme.MUTED, Theme.ALIGN_LEFT);
            y += 24;
        } else {
            float ph = 92;
            inner = Theme.card(c, x, y, ww, ph, "扳机参数", "单独校准行程端点 · 可反向（赛车油门/刹车互换）");
            slider(c, inner, 0, "死区", tr.deadzone, 0f, 0.9f, "tdz", "%.2f");
            toggle(c, "tinvert", inner[0], inner[1] + 46, 130, tr.invert, "反向");
            y += ph + 8;
            Theme.text(c, "提示：自动校准会采集 3 秒，期间先松到底再踩到底", x, y + 12,
                    9.5f, Theme.MUTED, Theme.ALIGN_LEFT);
            y += 24;
        }

        contentH = y + 30;
        endFrame();
    }

    private float pad0(String key) {
        return app.pad.axis(key);
    }

    private void slider(Canvas c, float[] inner, int index, String label, float value,
                        float lo, float hi, String id, String fmt) {
        float ry = inner[1] + index * 44;
        Theme.text(c, label, inner[0], ry + 12, 10, Theme.MUTED, Theme.ALIGN_LEFT);
        Theme.text(c, String.format(Locale.US, fmt, value), inner[0] + inner[2], ry + 12, 10,
                Theme.DIM, Theme.ALIGN_RIGHT);
        float trackX = inner[0];
        float trackW = inner[2];
        float trackY = ry + 24;
        Theme.bar(c, trackX, trackY, trackW, 6, (value - lo) / (hi - lo), Theme.GREEN, Theme.CARD3);
        float knobX = trackX + trackW * (value - lo) / (hi - lo);
        Theme.circle(c, knobX, trackY + 3, 8, Theme.GREEN);
        hits.add("drag:" + id, trackX, trackY - 10, trackW, 26);
        dragRects.put(id, new float[]{trackX, trackW});
    }

    private void toggle(Canvas c, String id, float x, float y, float w, boolean on, String label) {
        Theme.round(c, x, y, w, 30, 8, on ? 0xFF1D3A32 : Theme.CARD2,
                on ? Theme.GREEN : Theme.LINE, 1);
        Theme.text(c, (on ? "✓ " : "○ ") + label, x + w / 2, y + 19, 11, on,
                on ? Theme.GREEN : Theme.DIM, Theme.ALIGN_CENTER);
        hits.add(id, x, y, w, 30);
    }

    private void button(Canvas c, String id, float x, float y, float w, float h, String label,
                        boolean primary) {
        Theme.round(c, x, y, w, h, 9, primary ? 0xFF1D3A32 : Theme.CARD2,
                primary ? Theme.GREEN : Theme.LINE, 1);
        Theme.text(c, label, x + w / 2, y + h / 2 + 4.5f, 12.5f, true,
                primary ? Theme.GREEN : Theme.DIM, Theme.ALIGN_CENTER);
        hits.add(id, x, y, w, h);
    }

    @Override
    protected void onDrag(String id, float x, float y, boolean down) {
        if (id == null) return;
        String key = id.startsWith("drag:") ? id.substring(5) : id;
        float[] rect = dragRects.get(key);
        if (rect == null) return;
        float pos = Math.max(0f, Math.min(1f, (x - rect[0]) / Math.max(1f, rect[1])));
        if (key.equals("dz")) {
            Calib.Stick s = target == 0 ? app.cal.left : app.cal.right;
            s.deadzone = pos * 0.95f;
        } else if (key.equals("drift")) {
            Calib.Stick s = target == 0 ? app.cal.left : app.cal.right;
            s.drift = pos * 0.3f;
        } else if (key.equals("power")) {
            Calib.Stick s = target == 0 ? app.cal.left : app.cal.right;
            s.power = 1f + pos * 3f;
        } else if (key.equals("tdz")) {
            Calib.Trigger t = target == 2 ? app.cal.lt : app.cal.rt;
            t.deadzone = pos * 0.9f;
        }
        app.saveCalibration();
    }

    @Override
    protected String onAction(String id) {
        if (id.startsWith("t:")) {
            target = Integer.parseInt(id.substring(2));
            return null;
        }
        if (id.startsWith("curve:")) {
            int i = Integer.parseInt(id.substring(6));
            Calib.Stick s = target == 0 ? app.cal.left : app.cal.right;
            s.curve = Calib.CURVE_KEYS[i];
            app.saveCalibration();
            return "曲线：" + Calib.CURVE_LABELS[i];
        }
        if ("ix".equals(id)) {
            Calib.Stick s = target == 0 ? app.cal.left : app.cal.right;
            s.invertX = !s.invertX;
            app.saveCalibration();
            return null;
        }
        if ("iy".equals(id)) {
            Calib.Stick s = target == 0 ? app.cal.left : app.cal.right;
            s.invertY = !s.invertY;
            app.saveCalibration();
            return null;
        }
        if ("tinvert".equals(id)) {
            Calib.Trigger t = target == 2 ? app.cal.lt : app.cal.rt;
            t.invert = !t.invert;
            app.saveCalibration();
            return null;
        }
        if ("cap".equals(id)) {
            if (capturing) return "还在采集，稍等 3 秒";
            if (!app.pad.connected) return "先连接手柄再校准";
            startCapture(target);
            return target < 2 ? "采集 3 秒：把摇杆推到四周极限再松开"
                    : "采集 3 秒：先松到底，再踩到底";
        }
        if ("reset".equals(id)) {
            if (target < 2) {
                Calib.Stick s = target == 0 ? app.cal.left : app.cal.right;
                s.resetAll();
            } else {
                Calib.Trigger t = target == 2 ? app.cal.lt : app.cal.rt;
                t.resetCalibration();
                t.deadzone = 0.05f;
                t.invert = false;
            }
            app.saveCalibration();
            return TARGETS[target] + " 已恢复默认";
        }
        return null;
    }
}
