package com.zhaijinye.gamepadstudio;

import android.content.ContentValues;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.KeyEvent;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** 按键映射：方案、来源捕获、动作、绑定列表与导出（对应桌面 mapping）。 */
public class MappingScreen extends Screen {

    private static final String[] TARGETS = {"仅记录", "键盘导出", "不输出"};
    private static final String[] TARGET_KEYS = {"monitor", "keyboard", "none"};

    private static final java.util.List<MapProfile> BUILTINS = MapProfile.builtins();
    private boolean capturing = false;
    private String captured = "";
    private String pendingAction = "keyboard:SPACE";
    private final Map<String, float[]> dragRects = new HashMap<>();

    @Override
    public String key() {
        return "mapping";
    }

    @Override
    public String title() {
        return "按键映射";
    }

    @Override
    public void onKeyEvent(KeyEvent event) {
        if (!capturing || event.getAction() != KeyEvent.ACTION_DOWN) return;
        for (String name : Pad.BUTTONS) {
            if (app.pad.isDown(name)) {
                captured = "button:" + name;
                capturing = false;
                toast("已捕获来源：" + MapProfile.describeSource(captured));
                return;
            }
        }
    }

    @Override
    public void draw(Canvas c) {
        beginFrame();
        dragRects.clear();
        MapProfile prof = app.mapping;
        float p = 12;
        float x = p;
        float ww = w - p * 2;
        float y = 10 - scroll;

        // ---------------------------------------------------------- 方案卡
        float h1 = 212;
        float[] inner = Theme.card(c, x, y, ww, h1, "方案设置", "手机端可编辑并导出，无法向其他应用注入按键");
        Theme.text(c, "名称", inner[0], inner[1] + 12, 10, Theme.MUTED, Theme.ALIGN_LEFT);
        Theme.text(c, Theme.ellipsize(prof.name, 12, true, inner[2] - 50), inner[0] + 40,
                inner[1] + 12, 12, true, Theme.TEXT, Theme.ALIGN_LEFT);
        Theme.text(c, "改", inner[0] + inner[2], inner[1] + 12, 10, Theme.GREEN, Theme.ALIGN_RIGHT);
        hits.add("name", inner[0], inner[1] - 4, inner[2], 24);

        Theme.text(c, "输出目标", inner[0], inner[1] + 40, 10, Theme.MUTED, Theme.ALIGN_LEFT);
        float tx = inner[0] + 64;
        for (int i = 0; i < TARGETS.length; i++) {
            boolean on = TARGET_KEYS[i].equals(prof.target);
            float tw = Theme.measure(TARGETS[i], 10, true) + 18;
            Theme.round(c, tx, inner[1] + 28, tw, 28, 14, on ? 0xFF1D3A32 : Theme.CARD2,
                    on ? Theme.GREEN : Theme.LINE_SOFT, 1);
            Theme.text(c, TARGETS[i], tx + tw / 2, inner[1] + 46, 10, true,
                    on ? Theme.GREEN : Theme.DIM, Theme.ALIGN_CENTER);
            hits.add("target:" + i, tx, inner[1] + 28, tw, 28);
            tx += tw + 6;
        }

        // 死区
        float sy = inner[1] + 74;
        Theme.text(c, "摇杆死区", inner[0], sy + 10, 10, Theme.MUTED, Theme.ALIGN_LEFT);
        Theme.text(c, String.format(Locale.US, "%.2f", prof.deadzone), inner[0] + inner[2],
                sy + 10, 10, Theme.DIM, Theme.ALIGN_RIGHT);
        Theme.bar(c, inner[0], sy + 22, inner[2], 6, prof.deadzone / 0.5f, Theme.GREEN, Theme.CARD3);
        Theme.circle(c, inner[0] + inner[2] * Math.min(1f, prof.deadzone / 0.5f), sy + 25, 8, Theme.GREEN);
        hits.add("drag:deadzone", inner[0], sy + 12, inner[2], 26);
        dragRects.put("deadzone", new float[]{inner[0], inner[2], 0.5f});

        // 反转
        float ty = sy + 42;
        toggle(c, "ily", inner[0], ty, 110, prof.invertLy, "反转 LY");
        toggle(c, "iry", inner[0] + 118, ty, 110, prof.invertRy, "反转 RY");

        // ---------------------------------------------------------- 捕获
        y += h1 + 10;
        float h2 = 152;
        inner = Theme.card(c, x, y, ww, h2, "添加映射", "先捕获手柄来源，再指定输出动作");
        Theme.text(c, "① 来源", inner[0], inner[1] + 12, 10, Theme.MUTED, Theme.ALIGN_LEFT);
        String srcText = capturing ? "监听中… 请按手柄按键"
                : (captured.isEmpty() ? "尚未捕获" : MapProfile.describeSource(captured));
        Theme.text(c, Theme.ellipsize(srcText, 11, true, inner[2] - 88), inner[0] + 52,
                inner[1] + 12, 11, true, capturing ? Theme.WARN : Theme.TEXT, Theme.ALIGN_LEFT);
        float capW = 82;
        Theme.round(c, inner[0] + inner[2] - capW, inner[1] + 0, capW, 26, 13,
                capturing ? 0xFF3A2E18 : Theme.CARD2, capturing ? Theme.WARN : Theme.LINE, 1);
        Theme.text(c, capturing ? "监听中" : "捕获", inner[0] + inner[2] - capW / 2,
                inner[1] + 17, 10, true, capturing ? Theme.WARN : Theme.DIM, Theme.ALIGN_CENTER);
        hits.add("capture", inner[0] + inner[2] - capW, inner[1], capW, 26);

        Theme.text(c, "② 动作", inner[0], inner[1] + 48, 10, Theme.MUTED, Theme.ALIGN_LEFT);
        Theme.text(c, Theme.ellipsize(MapProfile.describeAction(pendingAction), 11, true, inner[2] - 70),
                inner[0] + 52, inner[1] + 48, 11, true, Theme.TEXT, Theme.ALIGN_LEFT);
        Theme.text(c, "编辑", inner[0] + inner[2], inner[1] + 48, 10, Theme.GREEN, Theme.ALIGN_RIGHT);
        hits.add("action", inner[0], inner[1] + 34, inner[2], 26);

        float[] quick = {0};
        String[] quickLabels = {"SPACE", "W", "SHIFT", "ESC", "mouse_left"};
        float qx = inner[0];
        for (int i = 0; i < quickLabels.length; i++) {
            String label = quickLabels[i];
            float qw = Theme.measure(label, 9.5f, true) + 16;
            boolean on = pendingAction.equals("keyboard:" + label);
            Theme.round(c, qx, inner[1] + 64, qw, 24, 12, on ? 0xFF1D3A32 : Theme.CARD2,
                    on ? Theme.GREEN : Theme.LINE_SOFT, 1);
            Theme.text(c, label, qx + qw / 2, inner[1] + 80, 9.5f, true,
                    on ? Theme.GREEN : Theme.DIM, Theme.ALIGN_CENTER);
            hits.add("quick:" + i, qx, inner[1] + 64, qw, 24);
            qx += qw + 5;
        }

        float addW = inner[2];
        Theme.round(c, inner[0], inner[1] + 96, addW, 34, 9, 0xFF1D3A32, Theme.GREEN, 1);
        Theme.text(c, "添加到列表", inner[0] + addW / 2, inner[1] + 118, 12, true, Theme.GREEN,
                Theme.ALIGN_CENTER);
        hits.add("add", inner[0], inner[1] + 96, addW, 34);

        // ---------------------------------------------------------- 列表
        y += h2 + 10;
        float listH = 40 + Math.max(1, prof.bindings.size()) * 38 + 10;
        inner = Theme.card(c, x, y, ww, listH, "映射列表（" + prof.bindings.size() + "）",
                "点右侧 ✕ 删除一条；导出后可在电脑版直接读取");
        if (prof.bindings.isEmpty()) {
            Theme.text(c, "还没有映射，先在上面捕获一个来源", inner[0], inner[1] + 16, 10.5f,
                    Theme.MUTED, Theme.ALIGN_LEFT);
        }
        for (int i = 0; i < prof.bindings.size(); i++) {
            MapProfile.Binding b = prof.bindings.get(i);
            float by = inner[1] + i * 38;
            Theme.round(c, inner[0], by, inner[2], 32, 7, Theme.CARD2);
            Theme.text(c, MapProfile.describeSource(b.source), inner[0] + 8, by + 20, 10,
                    Theme.TEXT, Theme.ALIGN_LEFT);
            Theme.text(c, "→ " + MapProfile.describeAction(b.action), inner[0] + inner[2] - 30,
                    by + 20, 10, Theme.DIM, Theme.ALIGN_RIGHT);
            Theme.text(c, "✕", inner[0] + inner[2] - 14, by + 20, 10, Theme.DANGER, Theme.ALIGN_RIGHT);
            hits.add("del:" + i, inner[0] + inner[2] - 22, by, 22, 32);
        }

        // ---------------------------------------------------------- 预设与导出
        y += listH + 10;
        Theme.text(c, "内置方案", x, y + 12, 10, Theme.MUTED, Theme.ALIGN_LEFT);
        y += 20;
        float px = x;
        for (int i = 0; i < BUILTINS.size(); i++) {
            String label = BUILTINS.get(i).name.split(" · ")[0];
            float pw = Theme.measure(label, 10, true) + 18;
            if (px + pw > x + ww) {
                px = x;
                y += 30;
            }
            Theme.round(c, px, y, pw, 26, 13, Theme.CARD2, Theme.LINE, 1);
            Theme.text(c, label, px + pw / 2, y + 17, 10, true, Theme.DIM, Theme.ALIGN_CENTER);
            hits.add("preset:" + i, px, y, pw, 26);
            px += pw + 6;
        }
        y += 38;

        float bw = (ww - 8) / 2f;
        button(c, "export", x, y, bw, 40, "导出方案文件", true);
        button(c, "clear", x + bw + 8, y, bw, 40, "清空列表", false);
        y += 50;

        Theme.text(c, "说明：Android 普通应用无法向其它应用注入按键，"
                + "本页用于编辑方案并导出，桌面版读取同一份文件即可真按键。",
                x, y + 12, 9.5f, Theme.MUTED, Theme.ALIGN_LEFT);
        y += 30;

        contentH = y + 20;
        endFrame();
    }

    private void toggle(Canvas c, String id, float x, float y, float w, boolean on, String label) {
        Theme.round(c, x, y, w, 30, 8, on ? 0xFF1D3A32 : Theme.CARD2,
                on ? Theme.GREEN : Theme.LINE, 1);
        Theme.text(c, (on ? "✓ " : "○ ") + label, x + w / 2, y + 19, 10.5f, on,
                on ? Theme.GREEN : Theme.DIM, Theme.ALIGN_CENTER);
        hits.add(id, x, y, w, 30);
    }

    private void button(Canvas c, String id, float x, float y, float w, float h, String label,
                        boolean primary) {
        Theme.round(c, x, y, w, h, 9, primary ? 0xFF1D3A32 : Theme.CARD2,
                primary ? Theme.GREEN : Theme.LINE, 1);
        Theme.text(c, label, x + w / 2, y + h / 2 + 4.5f, 12, true,
                primary ? Theme.GREEN : Theme.DIM, Theme.ALIGN_CENTER);
        hits.add(id, x, y, w, h);
    }

    @Override
    protected void onDrag(String id, float x, float y, boolean down) {
        String key = id.startsWith("drag:") ? id.substring(5) : id;
        if (!"deadzone".equals(key)) return;
        float[] rect = dragRects.get("deadzone");
        if (rect == null) return;
        float pos = Math.max(0f, Math.min(1f, (x - rect[0]) / Math.max(1f, rect[1])));
        app.mapping.deadzone = pos * rect[2];
        app.saveMapping();
    }

    @Override
    protected String onAction(String id) {
        MapProfile prof = app.mapping;
        if (id.startsWith("target:")) {
            prof.target = TARGET_KEYS[Integer.parseInt(id.substring(7))];
            app.saveMapping();
            return "输出目标：" + MapProfile.targetLabel(prof.target);
        }
        if (id.startsWith("quick:")) {
            pendingAction = "keyboard:" + new String[]{"SPACE", "W", "SHIFT", "ESC", "mouse_left"}[
                    Integer.parseInt(id.substring(6))];
            return null;
        }
        if (id.startsWith("del:")) {
            int i = Integer.parseInt(id.substring(4));
            if (i >= 0 && i < prof.bindings.size()) {
                prof.bindings.remove(i);
                app.saveMapping();
            }
            return null;
        }
        if (id.startsWith("preset:")) {
            MapProfile preset = BUILTINS.get(Integer.parseInt(id.substring(7)));
            app.mapping = MapProfile.fromText(preset.toText());
            app.saveMapping();
            return "已加载方案：" + preset.name;
        }
        switch (id) {
            case "name":
                askText("方案名称", "例如：赛车 · 键盘", prof.name, 24, false, text -> {
                    if (text == null || text.trim().isEmpty()) return;
                    prof.name = text.trim();
                    app.saveMapping();
                });
                return null;
            case "action":
                askText("输出动作", "按键名，如 W / SPACE / CTRL+S；留空表示不输出",
                        pendingAction.startsWith("keyboard:") ? pendingAction.substring(9) : "",
                        24, false, text -> {
                            if (text == null) return;
                            String t = text.trim();
                            pendingAction = t.isEmpty() ? "none" : "keyboard:" + t.toUpperCase(Locale.US);
                        });
                return null;
            case "capture":
                capturing = true;
                captured = "";
                return "请按手柄上的一个按键";
            case "add":
                if (captured.isEmpty()) return "先点「捕获」按一个手柄按键";
                prof.add(captured, pendingAction);
                app.saveMapping();
                captured = "";
                return "已添加 " + MapProfile.describeSource(prof.bindings.get(prof.bindings.size() - 1).source);
            case "clear":
                prof.bindings.clear();
                app.saveMapping();
                return "映射列表已清空";
            case "export":
                return exportMapping();
            default:
                break;
        }
        if ("ily".equals(id)) {
            prof.invertLy = !prof.invertLy;
            app.saveMapping();
            return null;
        }
        if ("iry".equals(id)) {
            prof.invertRy = !prof.invertRy;
            app.saveMapping();
            return null;
        }
        return null;
    }

    private String exportMapping() {
        String name = "gamepad-mapping-" + System.currentTimeMillis() / 1000 + ".txt";
        String text = "# Gamepad Studio 按键映射方案\n" + app.mapping.toText();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri uri = app.getContext().getContentResolver()
                        .insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) return "写入下载目录失败";
                try (OutputStream os = app.getContext().getContentResolver().openOutputStream(uri)) {
                    if (os == null) return "写入下载目录失败";
                    os.write(text.getBytes(StandardCharsets.UTF_8));
                }
                return "已导出到 下载/" + name;
            }
            java.io.File dir = app.getContext().getExternalFilesDir(null);
            java.io.File out = new java.io.File(dir, name);
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) {
                fos.write(text.getBytes(StandardCharsets.UTF_8));
            }
            return "已导出：" + out.getAbsolutePath();
        } catch (Exception e) {
            return "导出失败：" + e.getMessage();
        }
    }
}
