package com.zhaijinye.gamepadstudio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 手柄测评主界面：全部用 Canvas 手绘，暗色风格与桌面版一致。
 */
public class CheckupView extends View {

    private static final int BG = 0xFF0E1116;
    private static final int CARD = 0xFF161B22;
    private static final int BORDER = 0xFF232A35;
    private static final int TEXT = 0xFFE6EDF3;
    private static final int MUT = 0xFF8B95A5;
    private static final int GREEN = 0xFF2EE59D;
    private static final int WARN = 0xFFF5A524;
    private static final int DANGER = 0xFFF4506A;

    private final Checkup session = new Checkup();
    private final Set<String> held = new HashSet<>();

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ps = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pf = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float d;
    private long lastTick;
    private boolean running;
    private final ArrayDeque<Long> eventTimes = new ArrayDeque<>();
    private long lastDeviceScan;
    private final List<InputDevice> pads = new ArrayList<>();

    private float reportScroll = 0f;
    private float reportContentH = 0f;
    private float lastTouchY = -1f;

    /** 可点区域：{left, top, right, bottom} + 动作 id */
    private static class Hot {
        final RectF r = new RectF();
        final String id;
        Hot(String id) { this.id = id; }
    }
    private final List<Hot> hots = new ArrayList<>();

    public CheckupView(Context ctx) {
        super(ctx);
        d = ctx.getResources().getDisplayMetrics().density;
        setFocusable(true);
        setFocusableInTouchMode(true);
        ps.setStyle(Paint.Style.STROKE);
        ps.setStrokeWidth(dp(1.2f));
        pf.setStyle(Paint.Style.FILL);
        scanDevices();
    }

    private float dp(float v) { return v * d; }

    // ------------------------------------------------------------------ 生命周期

    public void resume() {
        running = true;
        lastTick = System.nanoTime();
        postOnAnimation(ticker);
        requestFocus();
    }

    public void pause() {
        running = false;
        removeCallbacks(ticker);
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!running) return;
            long now = System.nanoTime();
            double dt = (now - lastTick) / 1e9;
            lastTick = now;
            if (dt > 0.3) dt = 0.3;

            if (System.currentTimeMillis() - lastDeviceScan > 1000) scanDevices();

            session.lx = lx; session.ly = ly;
            session.rx = rx; session.ry = ry;
            session.lt = lt; session.rt = rt;
            session.deviceConnected = !pads.isEmpty();
            session.deviceName = pads.isEmpty() ? "" : pads.get(0).getName();
            session.feed(held, dt, currentHz());
            invalidate();
            postOnAnimation(this);
        }
    };

    private void scanDevices() {
        lastDeviceScan = System.currentTimeMillis();
        pads.clear();
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice dev = InputDevice.getDevice(id);
            if (dev == null) continue;
            int src = dev.getSources();
            boolean gamepad = (src & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD;
            boolean joystick = (src & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
            if (gamepad || joystick) pads.add(dev);
        }
    }

    // ------------------------------------------------------------------ 轮询率

    private void noteEvent(long eventTime) {
        eventTimes.addLast(eventTime);
        while (eventTimes.size() > 60) eventTimes.removeFirst();
    }

    private double currentHz() {
        if (eventTimes.size() < 8) return 0;
        long[] arr = new long[eventTimes.size()];
        int i = 0;
        for (long t : eventTimes) arr[i++] = t;
        long[] gaps = new long[arr.length - 1];
        for (int k = 1; k < arr.length; k++) gaps[k - 1] = arr[k] - arr[k - 1];
        java.util.Arrays.sort(gaps);
        long median = gaps[gaps.length / 2];
        if (median <= 0) return 0;
        return 1000.0 / median;
    }

    // ------------------------------------------------------------------ 输入

    private float lx, ly, rx, ry, lt, rt;

    public boolean handleKey(KeyEvent e) {
        String name = mapKey(e.getKeyCode());
        if (name == null) return false;
        noteEvent(e.getEventTime());
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (name.equals("lt")) lt = 1f;
            else if (name.equals("rt")) rt = 1f;
            else held.add(name);
        } else if (e.getAction() == KeyEvent.ACTION_UP) {
            if (name.equals("lt")) lt = 0f;
            else if (name.equals("rt")) rt = 0f;
            else held.remove(name);
        }
        invalidate();
        return true;
    }

    private String mapKey(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_A: return "a";
            case KeyEvent.KEYCODE_BUTTON_B: return "b";
            case KeyEvent.KEYCODE_BUTTON_X: return "x";
            case KeyEvent.KEYCODE_BUTTON_Y: return "y";
            case KeyEvent.KEYCODE_BUTTON_L1: return "lb";
            case KeyEvent.KEYCODE_BUTTON_R1: return "rb";
            case KeyEvent.KEYCODE_DPAD_UP: return "up";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "down";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "left";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "right";
            case KeyEvent.KEYCODE_BUTTON_SELECT: return "back";
            case KeyEvent.KEYCODE_BUTTON_START: return "start";
            case KeyEvent.KEYCODE_BUTTON_MODE: return "guide";
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return "l3";
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return "r3";
            case KeyEvent.KEYCODE_BUTTON_L2: return "lt";
            case KeyEvent.KEYCODE_BUTTON_R2: return "rt";
            default: return null;
        }
    }

    public boolean handleMotion(MotionEvent e) {
        if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK
                && (e.getSource() & InputDevice.SOURCE_GAMEPAD) != InputDevice.SOURCE_GAMEPAD) {
            return false;
        }
        noteEvent(e.getEventTime());

        float x = e.getAxisValue(MotionEvent.AXIS_X);
        float y = e.getAxisValue(MotionEvent.AXIS_Y);
        lx = x; ly = y;

        float z = e.getAxisValue(MotionEvent.AXIS_Z);
        float rz = e.getAxisValue(MotionEvent.AXIS_RZ);
        float rxx = e.getAxisValue(MotionEvent.AXIS_RX);
        float ryy = e.getAxisValue(MotionEvent.AXIS_RY);
        if (Math.abs(rxx) + Math.abs(ryy) > Math.abs(z) + Math.abs(rz)) {
            rx = rxx; ry = ryy;
        } else {
            rx = z; ry = rz;
        }

        float l = Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE));
        float r = Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS));
        if (!held.contains("lt")) lt = Math.max(0f, Math.min(1f, l));
        if (!held.contains("rt")) rt = Math.max(0f, Math.min(1f, r));

        float hatX = e.getAxisValue(MotionEvent.AXIS_HAT_X);
        float hatY = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
        setHat(hatX > 0.5f, hatX < -0.5f, hatY < -0.5f, hatY > 0.5f);

        invalidate();
        return true;
    }

    private void setHat(boolean right, boolean left, boolean up, boolean down) {
        if (right) held.add("right"); else held.remove("right");
        if (left) held.add("left"); else held.remove("left");
        if (up) held.add("up"); else held.remove("up");
        if (down) held.add("down"); else held.remove("down");
    }

    // ------------------------------------------------------------------ 绘制

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth(), h = getHeight();
        c.drawColor(BG);
        hots.clear();

        float pad = dp(16);
        float top = dp(26);

        // 标题
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(dp(21));
        p.setColor(TEXT);
        c.drawText("手柄测评", pad, top + dp(20), p);

        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(dp(11));
        p.setColor(MUT);
        String ver = "手机版 v1.0";
        c.drawText(ver, w - pad - p.measureText(ver), top + dp(20), p);

        // 设备状态
        float dy = top + dp(44);
        p.setTextSize(dp(12));
        if (pads.isEmpty()) {
            p.setColor(WARN);
            c.drawText("未检测到手柄 · 用蓝牙或数据线连上手柄后重试", pad, dy, p);
        } else {
            p.setColor(GREEN);
            String name = "● 已连接 " + pads.get(0).getName();
            c.drawText(name, pad, dy, p);
        }

        // 步骤条
        float sy = dy + dp(24);
        drawSteps(c, pad, sy, w - pad * 2);

        float contentTop = sy + dp(46);
        float contentBottom = h - dp(84);
        float contentH = contentBottom - contentTop;

        switch (session.stage) {
            case Checkup.STAGE_IDLE:
                drawIdle(c, pad, contentTop, w - pad * 2, contentH);
                break;
            case Checkup.STAGE_BUTTONS:
                drawButtons(c, pad, contentTop, w - pad * 2, contentH);
                break;
            case Checkup.STAGE_STICKS:
                drawSticks(c, pad, contentTop, w - pad * 2, contentH);
                break;
            case Checkup.STAGE_TRIGGERS:
                drawTriggers(c, pad, contentTop, w - pad * 2, contentH);
                break;
            default:
                drawReport(c, pad, contentTop, w - pad * 2, contentH);
                break;
        }

        drawActions(c, pad, h - dp(72), w - pad * 2);
    }

    private void drawSteps(Canvas c, float x, float y, float width) {
        String[] labels = {"按键", "摇杆", "扳机", "报告"};
        int active = Checkup.STAGE_IDLE.equals(session.stage) ? -1 : session.stepIndex();
        float gap = width / 4f;
        for (int i = 0; i < 4; i++) {
            float cx = x + gap * i + gap / 2f;
            boolean on = i <= active;
            float r = dp(11);
            pf.setColor(on ? GREEN : CARD);
            c.drawCircle(cx, y + r, r, pf);
            if (!on) {
                ps.setColor(BORDER);
                c.drawCircle(cx, y + r, r, ps);
            }
            p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            p.setTextSize(dp(12));
            p.setColor(on ? 0xFF0E1116 : MUT);
            String num = String.valueOf(i + 1);
            c.drawText(num, cx - p.measureText(num) / 2f, y + r + dp(4.4f), p);
            p.setTypeface(Typeface.DEFAULT);
            p.setTextSize(dp(11));
            p.setColor(on ? TEXT : MUT);
            c.drawText(labels[i], cx - p.measureText(labels[i]) / 2f, y + dp(32), p);
        }
        // 已完成步骤之间的连接线
        ps.setColor(BORDER);
        ps.setStrokeWidth(dp(1));
        if (active >= 0) {
            float lx0 = x + gap * 0f + gap / 2f + dp(14);
            float lx1 = x + gap * 3 + gap / 2f - dp(14);
            c.drawLine(lx0, y + dp(11), lx1, y + dp(11), ps);
        }
        ps.setStrokeWidth(dp(1.2f));
    }

    private void card(Canvas c, float l, float t, float r, float b, int stroke, int fill) {
        pf.setColor(fill);
        c.drawRoundRect(l, t, r, b, dp(12), dp(12), pf);
        ps.setColor(stroke);
        c.drawRoundRect(l, t, r, b, dp(12), dp(12), ps);
    }

    private void drawIdle(Canvas c, float x, float top, float w, float hh) {
        float cardH = Math.min(hh - dp(8), dp(300));
        card(c, x, top, x + w, top + cardH, BORDER, CARD);

        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(dp(20));
        p.setColor(TEXT);
        String t1 = "把手柄测一遍";
        c.drawText(t1, x + w / 2f - p.measureText(t1) / 2f, top + dp(48), p);

        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(dp(13));
        p.setColor(MUT);
        String[] lines = {
                "三步体检：按键 → 摇杆 → 扳机",
                "测完自动出 100 分制评分与 S/A/B/C/D 评级",
                "同时列出扣分原因，直接知道哪儿有问题",
        };
        float ly = top + dp(84);
        for (String s : lines) {
            c.drawText(s, x + w / 2f - p.measureText(s) / 2f, ly, p);
            ly += dp(22);
        }

        p.setTextSize(dp(11.5f));
        p.setColor(0xFF6B7685);
        String tip = "建议先松手 1 秒让摇杆回中，再开始";
        c.drawText(tip, x + w / 2f - p.measureText(tip) / 2f, top + cardH - dp(24), p);
    }

    private void drawButtons(Canvas c, float x, float top, float w, float hh) {
        p.setTextSize(dp(12.5f));
        p.setColor(MUT);
        String hint = "把每个按键都按一次，按不到的会算缺陷";
        c.drawText(hint, x, top + dp(2), p);

        int cols = 5, rows = 3;
        float gap = dp(9);
        float cw = (w - gap * (cols - 1)) / cols;
        float ch = Math.min(dp(66), (hh - dp(96) - gap * (rows - 1)) / rows);
        float blockH = rows * ch + gap * (rows - 1) + dp(78);
        float gy = top + Math.max(dp(14), (hh - blockH) / 2f);

        for (int i = 0; i < Checkup.TEST_BUTTONS.length; i++) {
            String key = Checkup.TEST_BUTTONS[i];
            int col = i % cols, row = i / cols;
            float l = x + col * (cw + gap);
            float t = gy + row * (ch + gap);
            boolean now = held.contains(key);
            boolean done = session.pressed.contains(key);

            int stroke = now ? GREEN : (done ? 0x552EE59D : BORDER);
            int fill = now ? 0x332EE59D : CARD;
            card(c, l, t, l + cw, t + ch, stroke, fill);

            p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            p.setTextSize(dp(13));
            p.setColor(now ? GREEN : (done ? GREEN : MUT));
            String label = Checkup.displayName(key);
            float tw = p.measureText(label);
            c.drawText(label, l + cw / 2f - tw / 2f, t + ch / 2f + dp(4.6f), p);
            p.setTypeface(Typeface.DEFAULT);

            Hot hot = new Hot("key:" + key);
            hot.r.set(l, t, l + cw, t + ch);
            hots.add(hot);
        }

        // 进度
        int total = Checkup.REQUIRED_BUTTONS.length;
        int hit = 0;
        StringBuilder missing = new StringBuilder();
        for (String k : Checkup.REQUIRED_BUTTONS) {
            if (session.pressed.contains(k)) hit++;
            else {
                if (missing.length() > 0) missing.append(" ");
                missing.append(Checkup.displayName(k));
            }
        }
        float barY = gy + rows * ch + (rows - 1) * gap + dp(18);
        float barW = w;
        pf.setColor(0xFF1B222B);
        c.drawRoundRect(x, barY, x + barW, barY + dp(6), dp(3), dp(3), pf);
        pf.setColor(GREEN);
        c.drawRoundRect(x, barY, x + barW * (hit / (float) total), barY + dp(6), dp(3), dp(3), pf);

        p.setTextSize(dp(12));
        p.setColor(TEXT);
        String prog = "已按 " + hit + "/" + total;
        c.drawText(prog, x, barY + dp(24), p);

        p.setColor(MUT);
        p.setTextSize(dp(11.5f));
        String rest = missing.length() == 0 ? "全部按到了" : "还差：" + missing;
        c.drawText(rest, x, barY + dp(44), p);
    }

    private void drawSticks(Canvas c, float x, float top, float w, float hh) {
        boolean settling = session.stageTime < session.settleUntil;
        p.setTextSize(dp(12.5f));
        p.setColor(settling ? WARN : MUT);
        String hint = settling
                ? String.format(Locale.US, "先松手 %.1f 秒，正在测回中…", Math.max(0, session.settleUntil - session.stageTime))
                : "左右摇杆各绕满一圈，八向都要推到边";
        c.drawText(hint, x, top + dp(2), p);

        float r = Math.min((w - dp(24)) / 4f, dp(84));
        float blockH = r * 2 + dp(62);
        float cy = top + Math.max(dp(16), (hh - blockH) / 2f) + r;
        float cx1 = x + w / 4f;
        float cx2 = x + w * 3 / 4f;

        drawDial(c, cx1, cy, r, session.left, lx, -ly, "左摇杆");
        drawDial(c, cx2, cy, r, session.right, rx, -ry, "右摇杆");
    }

    private void drawDial(Canvas c, float cx, float cy, float r, Checkup.StickStats st, float vx, float vy, String label) {
        pf.setColor(CARD);
        c.drawCircle(cx, cy, r, pf);
        ps.setColor(BORDER);
        c.drawCircle(cx, cy, r, ps);

        // 十字
        ps.setColor(0xFF222B36);
        c.drawLine(cx - r, cy, cx + r, cy, ps);
        c.drawLine(cx, cy - r, cx, cy + r, ps);
        c.drawCircle(cx, cy, r * 0.5f, ps);

        // 八向点
        for (int i = 0; i < 8; i++) {
            double ang = Math.toRadians(i * 45 + 22.5);
            float px = cx + (float) Math.cos(ang) * r * 0.72f;
            float py = cy + (float) Math.sin(ang) * r * 0.72f;
            if (st.sectors.contains(i)) {
                pf.setColor(GREEN);
                c.drawCircle(px, py, dp(3.6f), pf);
            } else {
                ps.setColor(0xFF2C3644);
                c.drawCircle(px, py, dp(3.6f), ps);
            }
        }

        // 实时点
        float dx = cx + vx * r;
        float dyy = cy - vy * r;
        float mag = (float) Math.hypot(vx, vy);
        if (mag > 1f) {
            dx = cx + vx / mag * r;
            dyy = cy - vy / mag * r;
        }
        pf.setColor(GREEN);
        c.drawCircle(dx, dyy, dp(7), pf);
        pf.setColor(0x332EE59D);
        c.drawCircle(dx, dyy, dp(13), pf);

        // 文字
        p.setTextSize(dp(12.5f));
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setColor(TEXT);
        c.drawText(label, cx - p.measureText(label) / 2f, cy + r + dp(20), p);
        p.setTypeface(Typeface.DEFAULT);

        Float drift = st.drift();
        String info = "覆盖 " + st.sectors.size() + "/8 · 行程 " + Math.round(st.travel() * 100) + "%";
        p.setTextSize(dp(11));
        p.setColor(MUT);
        c.drawText(info, cx - p.measureText(info) / 2f, cy + r + dp(37), p);

        String dtext = "回中 " + (drift == null ? "--" : String.format(Locale.US, "%.2f", drift));
        p.setColor(drift == null ? MUT : (drift > 0.08f ? DANGER : 0xFF6B7685));
        c.drawText(dtext, cx - p.measureText(dtext) / 2f, cy + r + dp(53), p);
    }

    private void drawTriggers(Canvas c, float x, float top, float w, float hh) {
        p.setTextSize(dp(12.5f));
        p.setColor(MUT);
        c.drawText("把 LT、RT 各按到底一次，慢按能看清行程", x, top + dp(2), p);

        float rowH = Math.min(dp(118), (hh - dp(24)) / 2f);
        float blockH = rowH * 2;
        float ty = top + Math.max(dp(14), (hh - blockH) / 2f);
        drawTrigger(c, x, ty, w, rowH, "LT", session.triggers[0], session.triggers[1], lt);
        drawTrigger(c, x, ty + rowH, w, rowH, "RT", session.triggers[2], session.triggers[3], rt);
    }

    private void drawTrigger(Canvas c, float x, float top, float w, float rowH, String label, float low, float high, float now) {
        float cardH = Math.min(dp(84), rowH - dp(6));
        card(c, x, top, x + w, top + cardH, BORDER, CARD);

        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(dp(14));
        p.setColor(TEXT);
        c.drawText(label, x + dp(14), top + dp(24), p);
        p.setTypeface(Typeface.DEFAULT);

        p.setTextSize(dp(11));
        p.setColor(MUT);
        String range = String.format(Locale.US, "区间 %.2f ~ %.2f", low, high);
        c.drawText(range, x + w - dp(14) - p.measureText(range), top + dp(24), p);

        float bl = x + dp(14);
        float br = x + w - dp(14);
        float bt = top + dp(38);
        float bh = dp(22);

        pf.setColor(0xFF1B222B);
        c.drawRoundRect(bl, bt, br, bt + bh, dp(6), dp(6), pf);

        float fl = bl + (br - bl) * low;
        float fr = bl + (br - bl) * high;
        int travelColor = (high - low) >= 0.85f ? GREEN : ((high - low) >= 0.3f ? WARN : DANGER);
        pf.setColor(travelColor);
        if (fr - fl > dp(4)) c.drawRoundRect(fl, bt, fr, bt + bh, dp(6), dp(6), pf);

        // 当前值竖线
        float nx = bl + (br - bl) * Math.max(0f, Math.min(1f, now));
        ps.setColor(TEXT);
        ps.setStrokeWidth(dp(2));
        c.drawLine(nx, bt - dp(3), nx, bt + bh + dp(3), ps);
        ps.setStrokeWidth(dp(1.2f));

        p.setTextSize(dp(11));
        p.setColor(MUT);
        String pct = Math.round((high - low) * 100) + "% 行程";
        c.drawText(pct, x + dp(14), top + cardH - dp(8), p);
    }

    private void drawReport(Canvas c, float x, float top, float w, float hh) {
        c.save();
        c.clipRect(x, top, x + w, top + hh);
        c.translate(0, -reportScroll);

        float y = top + dp(4);

        // 圆环
        float rr = dp(48);
        float cx = x + w / 2f;
        RectF ring = new RectF(cx - rr, y, cx + rr, y + rr * 2);
        ps.setStrokeWidth(dp(9));
        ps.setColor(0xFF1B222B);
        c.drawArc(ring, 0, 360, false, ps);
        int ringColor = session.score >= 85 ? GREEN : (session.score >= 72 ? WARN : DANGER);
        ps.setColor(ringColor);
        c.drawArc(ring, -90, 360f * session.score / 100f, false, ps);
        ps.setStrokeWidth(dp(1.2f));

        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(dp(38));
        p.setColor(TEXT);
        String sc = String.valueOf(session.score);
        c.drawText(sc, cx - p.measureText(sc) / 2f, y + rr + dp(8), p);

        p.setTextSize(dp(11));
        p.setColor(MUT);
        String unit = "分";
        c.drawText(unit, cx - p.measureText(unit) / 2f, y + rr + dp(34), p);

        y += rr * 2 + dp(14);

        // 评级
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(dp(17));
        p.setColor(ringColor);
        String g = session.grade + " 级";
        c.drawText(g, cx - p.measureText(g) / 2f, y, p);
        y += dp(20);

        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(dp(11.5f));
        p.setColor(MUT);
        String note = session.gradeNote;
        c.drawText(note, cx - p.measureText(note) / 2f, y, p);
        y += dp(18);

        // 四个分项
        float barW = w - dp(96);
        for (int i = 0; i < 4; i++) {
            p.setTextSize(dp(12));
            p.setColor(TEXT);
            c.drawText(session.partNames[i], x, y + dp(10), p);

            String val = String.format(Locale.US, "%.0f/%.0f", session.partScores[i], session.partMax[i]);
            p.setTextSize(dp(11));
            p.setColor(MUT);
            c.drawText(val, x + w - p.measureText(val), y + dp(10), p);

            float bl = x;
            float br = x + w;
            float bt = y + dp(16);
            pf.setColor(0xFF1B222B);
            c.drawRoundRect(bl, bt, br, bt + dp(6), dp(3), dp(3), pf);
            float pct = Math.min(1f, session.partScores[i] / session.partMax[i]);
            pf.setColor(pct >= 0.85f ? GREEN : (pct >= 0.6f ? WARN : DANGER));
            if (pct > 0.01f) c.drawRoundRect(bl, bt, bl + (br - bl) * pct, bt + dp(6), dp(3), dp(3), pf);
            y += dp(34);
        }

        y += dp(12);

        // 缺陷清单
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(dp(13));
        p.setColor(TEXT);
        c.drawText("体检结论", x, y, p);
        y += dp(14);
        p.setTypeface(Typeface.DEFAULT);

        boolean clean = session.defects.size() == 1 && session.defects.get(0).startsWith("没有发现");
        for (String line : session.defects) {
            p.setTextSize(dp(11.5f));
            p.setColor(clean ? GREEN : 0xFFD2DAE5);
            List<String> wrapped = wrap(line, w - dp(14), p);
            for (int i = 0; i < wrapped.size(); i++) {
                String s = (i == 0 ? "· " : "  ") + wrapped.get(i);
                c.drawText(s, x, y, p);
                y += dp(17);
            }
            y += dp(3);
        }

        y += dp(6);
        p.setTextSize(dp(10.5f));
        p.setColor(0xFF566070);
        String foot = "Gamepad Studio · 手柄测评 · 手机版";
        c.drawText(foot, cx - p.measureText(foot) / 2f, y, p);

        reportContentH = (y + reportScroll) - top + dp(10);
        c.restore();

        // 滚动条
        if (reportContentH > hh) {
            float trackT = top + dp(6);
            float trackB = top + hh - dp(6);
            float ratio = hh / reportContentH;
            float barH = Math.max(dp(28), (trackB - trackT) * ratio);
            float maxScroll = reportContentH - hh;
            float barT = trackT + (trackB - trackT - barH) * (reportScroll / Math.max(1f, maxScroll));
            pf.setColor(0x332EE59D);
            c.drawRoundRect(x + w - dp(4), barT, x + w - dp(1), barT + barH, dp(2), dp(2), pf);
        }
    }

    private List<String> wrap(String text, float maxW, Paint paint) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            line.append(ch);
            if (paint.measureText(line.toString()) > maxW) {
                line.deleteCharAt(line.length() - 1);
                out.add(line.toString());
                line = new StringBuilder();
                line.append(ch);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    private void drawActions(Canvas c, float x, float top, float w) {
        boolean idle = Checkup.STAGE_IDLE.equals(session.stage);
        boolean done = Checkup.STAGE_DONE.equals(session.stage);

        float bh = dp(48);
        float by = top + dp(8);
        float gap = dp(10);

        String primary;
        if (idle) primary = "开始测评";
        else if (done) primary = "保存报告图";
        else primary = "下一步";

        float pw = idle ? w : w * 0.62f;
        card(c, x, by, x + pw, by + bh, GREEN, GREEN);
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(dp(15));
        p.setColor(0xFF07120D);
        c.drawText(primary, x + pw / 2f - p.measureText(primary) / 2f, by + bh / 2f + dp(5.2f), p);

        Hot hp = new Hot(done ? "save" : (idle ? "start" : "next"));
        hp.r.set(x, by, x + pw, by + bh);
        hots.add(hp);

        if (!idle) {
            float sx = x + pw + gap;
            float sw = x + w - sx;
            card(c, sx, by, sx + sw, by + bh, BORDER, CARD);
            p.setColor(TEXT);
            String second = done ? "再测一次" : "重测";
            c.drawText(second, sx + sw / 2f - p.measureText(second) / 2f, by + bh / 2f + dp(5.2f), p);

            Hot hs = new Hot("restart");
            hs.r.set(sx, by, sx + sw, by + bh);
            hots.add(hs);
        }
        p.setTypeface(Typeface.DEFAULT);
    }

    // ------------------------------------------------------------------ 触摸与动作

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (Checkup.STAGE_DONE.equals(session.stage)) {
            float hh = getHeight() - dp(84) - (dp(26) + dp(44) + dp(24) + dp(46));
            boolean scrollable = reportContentH > hh;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastTouchY = e.getY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (scrollable && lastTouchY >= 0) {
                        float dy = lastTouchY - e.getY();
                        reportScroll = Math.max(0f, Math.min(reportContentH - hh, reportScroll + dy));
                        lastTouchY = e.getY();
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    float moved = Math.abs(e.getY() - (lastTouchY < 0 ? e.getY() : lastTouchY));
                    lastTouchY = -1f;
                    if (moved > dp(12)) return true;
                    break;
            }
        }

        if (e.getActionMasked() == MotionEvent.ACTION_UP) {
            float x = e.getX(), y = e.getY();
            for (int i = hots.size() - 1; i >= 0; i--) {
                Hot hot = hots.get(i);
                if (hot.r.contains(x, y)) {
                    fire(hot.id);
                    invalidate();
                    return true;
                }
            }
        }
        return true;
    }

    private void fire(String id) {
        if (id.startsWith("key:")) return;
        switch (id) {
            case "start":
            case "next":
                if (Checkup.STAGE_IDLE.equals(session.stage)) session.start();
                else session.advance();
                reportScroll = 0f;
                break;
            case "restart":
                session.start();
                reportScroll = 0f;
                break;
            case "save":
                saveReport();
                break;
        }
    }

    public boolean handleBack() {
        if (Checkup.STAGE_BUTTONS.equals(session.stage)
                || Checkup.STAGE_STICKS.equals(session.stage)
                || Checkup.STAGE_TRIGGERS.equals(session.stage)) {
            session.back();
            if (Checkup.STAGE_BUTTONS.equals(session.stage)) session.reset();
            invalidate();
            return true;
        }
        return false;
    }

    private void saveReport() {
        try {
            String path = ReportRenderer.saveToGallery(getContext(), session);
            Toast.makeText(getContext(), "报告图已保存：" + path, Toast.LENGTH_LONG).show();
        } catch (Exception ex) {
            Toast.makeText(getContext(), "保存失败：" + ex.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
