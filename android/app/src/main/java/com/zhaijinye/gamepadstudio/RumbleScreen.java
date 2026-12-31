package com.zhaijinye.gamepadstudio;

import android.graphics.Canvas;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.InputDevice;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 震动测试：波形预设、强度、时长与实时包络。
 * Android 只能整机震动（Gamepad 的 Vibrator 不支持左右马达分离），
 * 因此低频/高频两路在这里合并成一个总强度，界面会写明这个差异。
 */
public class RumbleScreen extends Screen {

    private static final String[] PRESETS = {"单次脉冲", "长震", "双响", "三连"};
    private int preset = 0;
    private float strength = 0.7f;
    private int duration = 220;
    private long lastAt = 0L;
    private boolean supported = true;
    private final Map<String, float[]> dragRects = new HashMap<>();

    @Override
    public String key() {
        return "rumble";
    }

    @Override
    public String title() {
        return "震动测试";
    }

    /** 供测试台的「震动自检」调用 */
    public boolean pulse(int ms, float amp) {
        Vibrator v = vibrator();
        if (v == null || !v.hasVibrator()) {
            supported = false;
            return false;
        }
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                int a = Math.max(1, Math.min(255, (int) (amp * 255)));
                v.vibrate(VibrationEffect.createOneShot(ms, a));
            } else {
                v.vibrate(ms);
            }
            lastAt = System.currentTimeMillis();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private Vibrator vibrator() {
        if (Build.VERSION.SDK_INT < 31) return null;
        InputDevice dev = Pad.firstGamepad();
        if (dev == null) return null;
        try {
            return dev.getVibrator();
        } catch (Throwable t) {
            supported = false;
            return null;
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

        boolean hasVib = Build.VERSION.SDK_INT >= 31;
        String state = !app.pad.connected ? "未选择手柄" : (hasVib ? "已就绪" : "系统版本不支持");
        float h1 = 96;
        float[] inner = Theme.card(c, x, y, ww, h1, "震动通道",
                "Android 通过手柄自带的震动器；左右马达会同时震，无法分开调");
        Theme.text(c, state, inner[0], inner[1] + 16, 12, true,
                app.pad.connected ? Theme.GREEN : Theme.MUTED, Theme.ALIGN_LEFT);
        Theme.text(c, app.pad.connected ? app.pad.deviceName : "先连接一个带震动的手柄", inner[0],
                inner[1] + 34, 10, Theme.DIM, Theme.ALIGN_LEFT);
        long ago = lastAt == 0 ? -1 : (System.currentTimeMillis() - lastAt);
        Theme.text(c, ago < 0 ? "最近指令：无" : String.format(Locale.US, "最近指令：%d 秒前", ago / 1000),
                inner[0], inner[1] + 52, 9.5f, Theme.MUTED, Theme.ALIGN_LEFT);

        // ---------------------------------------------------------- 预设
        y += h1 + 10;
        float h2 = 186;
        inner = Theme.card(c, x, y, ww, h2, "预设波形", "先选波形，再调强度与时长");
        float px = inner[0];
        for (int i = 0; i < PRESETS.length; i++) {
            boolean on = preset == i;
            float pw = Theme.measure(PRESETS[i], 10, true) + 18;
            Theme.round(c, px, inner[1], pw, 28, 14, on ? 0xFF1D3A32 : Theme.CARD2,
                    on ? Theme.GREEN : Theme.LINE_SOFT, 1);
            Theme.text(c, PRESETS[i], px + pw / 2, inner[1] + 18, 10, true,
                    on ? Theme.GREEN : Theme.DIM, Theme.ALIGN_CENTER);
            hits.add("preset:" + i, px, inner[1], pw, 28);
            px += pw + 6;
        }

        // 强度
        float sy = inner[1] + 44;
        Theme.text(c, "强度", inner[0], sy + 10, 10, Theme.MUTED, Theme.ALIGN_LEFT);
        Theme.text(c, String.format(Locale.US, "%d%%", (int) (strength * 100)), inner[0] + inner[2],
                sy + 10, 10, Theme.DIM, Theme.ALIGN_RIGHT);
        Theme.bar(c, inner[0], sy + 22, inner[2], 6, strength, Theme.GREEN, Theme.CARD3);
        Theme.circle(c, inner[0] + inner[2] * strength, sy + 25, 8, Theme.GREEN);
        hits.add("drag:strength", inner[0], sy + 12, inner[2], 26);
        dragRects.put("strength", new float[]{inner[0], inner[2]});

        // 时长
        float dy = sy + 44;
        Theme.text(c, "时长", inner[0], dy + 10, 10, Theme.MUTED, Theme.ALIGN_LEFT);
        Theme.text(c, duration + " ms", inner[0] + inner[2], dy + 10, 10, Theme.DIM, Theme.ALIGN_RIGHT);
        Theme.bar(c, inner[0], dy + 22, inner[2], 6, (duration - 60) / 940f, Theme.BLUE, Theme.CARD3);
        Theme.circle(c, inner[0] + inner[2] * (duration - 60) / 940f, dy + 25, 8, Theme.BLUE);
        hits.add("drag:duration", inner[0], dy + 12, inner[2], 26);
        dragRects.put("duration", new float[]{inner[0], inner[2]});

        // ---------------------------------------------------------- 按钮
        y += h2 + 10;
        float bw = (ww - 10) / 2f;
        button(c, "go", x, y, bw, 44, "开始震动", true);
        button(c, "stop", x + bw + 10, y, bw, 44, "停止", false);

        // ---------------------------------------------------------- 包络
        y += 54;
        float h3 = 120;
        inner = Theme.card(c, x, y, ww, h3, "输出包络", "按下开始后按波形画出强度随时间的变化");
        float gx = inner[0];
        float gy = inner[1];
        float gw = inner[2];
        float gh = inner[3] - 8;
        Theme.rect(c, gx, gy, gw, gh, 0xFF10161D);
        long since = lastAt == 0 ? -1 : System.currentTimeMillis() - lastAt;
        float progress = since < 0 ? 1f : Math.min(1f, since / (float) Math.max(1, duration));
        for (int i = 0; i < 60; i++) {
            float t = i / 59f;
            float amp = envelope(t);
            float bx = gx + gw * t;
            float bh = gh * amp * (t <= progress ? 1f : 0.35f);
            Theme.rect(c, bx, gy + gh - bh, gw / 66f, bh, t <= progress ? Theme.GREEN : 0xFF2A3644);
        }

        y += h3 + 10;
        Theme.text(c, "① 先连接手柄 ② 选波形 ③ 点开始 ④ 没反应多半是手柄没有马达",
                x, y + 12, 9.5f, Theme.MUTED, Theme.ALIGN_LEFT);
        y += 26;

        contentH = y + 20;
        endFrame();
    }

    private float envelope(float t) {
        switch (preset) {
            case 1:
                return 1f;
            case 2:
                return t < 0.45f ? 1f : (t < 0.6f ? 0f : 1f);
            case 3:
                return (t < 0.3f || (t > 0.4f && t < 0.7f) || t > 0.8f) ? 1f : 0f;
            default:
                return (float) Math.sin(Math.PI * Math.min(1f, t));
        }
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
        String key = id.startsWith("drag:") ? id.substring(5) : id;
        float[] rect = dragRects.get(key);
        if (rect == null) return;
        float pos = Math.max(0f, Math.min(1f, (x - rect[0]) / Math.max(1f, rect[1])));
        if ("strength".equals(key)) strength = Math.max(0.05f, pos);
        else if ("duration".equals(key)) duration = (int) (60 + pos * 940);
    }

    @Override
    protected String onAction(String id) {
        if (id.startsWith("preset:")) {
            preset = Integer.parseInt(id.substring(7));
            duration = new int[]{220, 900, 620, 900}[preset];
            return null;
        }
        if ("go".equals(id)) {
            if (!app.pad.connected) return "先连接手柄";
            boolean ok = pulse(duration, strength);
            if (!ok) return "这个手柄没有震动器，或系统版本低于 Android 12";
            return "已发送震动 " + duration + "ms";
        }
        if ("stop".equals(id)) {
            Vibrator v = vibrator();
            if (v != null) v.cancel();
            return "已停止";
        }
        return null;
    }
}
