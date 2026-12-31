package com.zhaijinye.gamepadstudio;

import android.graphics.Canvas;
import android.graphics.Path;

import java.util.Locale;

/**
 * 3D 模型：可拖动旋转的手柄，按键按下会实时高亮。
 * 手机端用轻量投影自绘（无 OpenGL 依赖），结构对应桌面 model3d。
 */
public class ModelScreen extends Screen {

    private float rotX = -16f;
    private float rotY = 16f;
    private boolean autoRotate = true;
    private float lastX = 0f;
    private float lastY = 0f;
    private final java.util.Map<String, float[]> dragRects = new java.util.HashMap<>();

    @Override
    public String key() {
        return "model";
    }

    @Override
    public String title() {
        return "3D 模型";
    }

    @Override
    public void tick() {
        if (autoRotate) rotY += 0.35f;
    }

    @Override
    public void draw(Canvas c) {
        beginFrame();
        dragRects.clear();
        float p = 12;
        float x = p;
        float ww = w - p * 2;
        float y = 10 - scroll;

        // ---------------------------------------------------------- 顶部操作
        Theme.round(c, x, y, ww * 0.52f, 34, 8, Theme.CARD2, Theme.LINE, 1);
        Theme.text(c, autoRotate ? "自动旋转：开" : "自动旋转：关", x + ww * 0.26f, y + 22, 10.5f,
                true, autoRotate ? Theme.GREEN : Theme.DIM, Theme.ALIGN_CENTER);
        hits.add("auto", x, y, ww * 0.52f, 34);
        Theme.round(c, x + ww * 0.54f, y, ww * 0.46f, 34, 8, Theme.CARD2, Theme.LINE, 1);
        Theme.text(c, "复位视角", x + ww * 0.77f, y + 22, 10.5f, true, Theme.DIM, Theme.ALIGN_CENTER);
        hits.add("reset", x + ww * 0.54f, y, ww * 0.46f, 34);
        y += 44;

        // ---------------------------------------------------------- 模型区
        float vh = Math.min(320, h * 0.52f);
        Theme.round(c, x, y, ww, vh, 10, 0xFF10161D, Theme.LINE_SOFT, 1);
        hits.add("drag:rotate", x, y, ww, vh);
        float cx = x + ww / 2f;
        float cy = y + vh / 2f;
        float scale = Math.min(ww / 360f, vh / 240f);
        drawPad(c, cx, cy, scale, Math.toRadians(rotX), Math.toRadians(rotY));

        Theme.text(c, "拖动机身可旋转 · 按下手柄按键会实时高亮", x + ww / 2, y + vh - 10, 9.5f,
                Theme.MUTED, Theme.ALIGN_CENTER);
        y += vh + 10;

        // ---------------------------------------------------------- 数值
        float[] ax = app.pad.processed(app.cal);
        float hh = 84;
        float[] inner = Theme.card(c, x, y, ww, hh, "实时数值", null);
        Theme.text(c, String.format(Locale.US, "左摇杆 %+.2f / %+.2f", ax[0], ax[1]), inner[0],
                inner[1] + 14, 10.5f, Theme.DIM, Theme.ALIGN_LEFT);
        Theme.text(c, String.format(Locale.US, "右摇杆 %+.2f / %+.2f", ax[2], ax[3]),
                inner[0] + inner[2] / 2, inner[1] + 14, 10.5f, Theme.DIM, Theme.ALIGN_LEFT);
        StringBuilder sb = new StringBuilder();
        for (String name : Pad.BUTTONS) {
            if (app.pad.isDown(name)) {
                if (sb.length() > 0) sb.append(" ");
                sb.append(Pad.label(name));
            }
        }
        Theme.text(c, sb.length() == 0 ? "等待手柄数据…" : "按下：" + sb, inner[0],
                inner[1] + 36, 10.5f, sb.length() == 0 ? Theme.MUTED : Theme.GREEN, Theme.ALIGN_LEFT);
        Theme.text(c, String.format(Locale.US, "视角 %.0f° / %.0f°",
                        (rotY * 180 / Math.PI) % 360, rotX * 180 / Math.PI),
                inner[0] + inner[2], inner[1] + 36, 9.5f, Theme.MUTED, Theme.ALIGN_RIGHT);

        contentH = y + hh + 20;
        endFrame();
    }

    // ------------------------------------------------------------------ 投影
    private float[] proj(float px, float py, float pz, float cx, float cy, float scale,
                         double rx, double ry) {
        double x1 = px * Math.cos(ry) + pz * Math.sin(ry);
        double z1 = -px * Math.sin(ry) + pz * Math.cos(ry);
        double y1 = py * Math.cos(rx) - z1 * Math.sin(rx);
        double z2 = py * Math.sin(rx) + z1 * Math.cos(rx);
        double persp = 1.0 / (1.0 + z2 * 0.0022);
        return new float[]{cx + (float) (x1 * scale * persp), cy + (float) (y1 * scale * persp)};
    }

    private void poly(Canvas c, float cx, float cy, float scale, double rx, double ry,
                      float[][] pts, int fillColor) {
        Path path = new Path();
        for (int i = 0; i < pts.length; i++) {
            float[] q = proj(pts[i][0], pts[i][1], pts[i].length > 2 ? pts[i][2] : 0f,
                    cx, cy, scale, rx, ry);
            if (i == 0) path.moveTo(q[0], q[1]);
            else path.lineTo(q[0], q[1]);
        }
        path.close();
        Theme.path(c, path, fillColor, 1f, true);
    }

    private void drawPad(Canvas c, float cx, float cy, float scale, double rx, double ry) {
        Pad pad = app.pad;

        // 机身
        float[][] body = {{-150, -52}, {150, -52}, {162, 10}, {120, 62}, {-120, 62}, {-162, 10}};
        poly(c, cx, cy, scale, rx, ry, body, 0xFF2A3442);
        // 上表面（略高亮）
        float[][] top = {{-148, -50, 14}, {148, -50, 14}, {158, 8, 14}, {118, 58, 14},
                {-118, 58, 14}, {-158, 8, 14}};
        poly(c, cx, cy, scale, rx, ry, top, 0xFF39485A);

        // 握把
        circle3(c, cx, cy, scale, rx, ry, -138, 54, 10, 26, 0xFF33414F);
        circle3(c, cx, cy, scale, rx, ry, 138, 54, 10, 26, 0xFF33414F);

        // 扳机
        poly(c, cx, cy, scale, rx, ry, new float[][]{{-150, -66}, {-96, -66}, {-96, -52}, {-150, -52}},
                pad.isDown("lt") ? Theme.GREEN : 0xFF4A5A6C);
        poly(c, cx, cy, scale, rx, ry, new float[][]{{96, -66}, {150, -66}, {150, -52}, {96, -52}},
                pad.isDown("rt") ? Theme.GREEN : 0xFF4A5A6C);

        // 肩键
        poly(c, cx, cy, scale, rx, ry, new float[][]{{-152, -52}, {-104, -52}, {-104, -40}, {-152, -40}},
                pad.isDown("lb") ? Theme.GREEN : 0xFF42505F);
        poly(c, cx, cy, scale, rx, ry, new float[][]{{104, -52}, {152, -52}, {152, -40}, {104, -40}},
                pad.isDown("rb") ? Theme.GREEN : 0xFF42505F);

        // 左摇杆
        stick(c, cx, cy, scale, rx, ry, -78, 6, pad.axis("lx"), pad.axis("ly"), pad.isDown("l3"));
        // 十字键
        drawDpad(c, cx, cy, scale, rx, ry, -16, 22);

        // 右摇杆
        stick(c, cx, cy, scale, rx, ry, 74, 30, pad.axis("rx"), pad.axis("ry"), pad.isDown("r3"));

        // ABXY
        float[][] keys = {{54, -12, 1}, {80, 4, 2}, {66, 26, 3}, {40, 6, 0}};
        String[] names = {"x", "b", "a", "y"};
        String[] labels = {"X", "B", "A", "Y"};
        for (int i = 0; i < keys.length; i++) {
            boolean on = pad.isDown(names[i]);
            float[] q = proj(keys[i][0], keys[i][1], 16, cx, cy, scale, rx, ry);
            Theme.circle(c, q[0], q[1], 13 * scale, on ? Theme.GREEN : 0xFF1E2731);
            Theme.circleStroke(c, q[0], q[1], 13 * scale, 0xFF5A6A7A, 1);
            Theme.text(c, labels[i], q[0], q[1] + 3.2f * scale, 8.5f, on, on ? 0xFF0E1116 : Theme.DIM,
                    Theme.ALIGN_CENTER);
        }

        // 中键
        float[] g1 = proj(-14, -34, 16, cx, cy, scale, rx, ry);
        float[] g2 = proj(0, -34, 16, cx, cy, scale, rx, ry);
        float[] g3 = proj(14, -34, 16, cx, cy, scale, rx, ry);
        Theme.circle(c, g1[0], g1[1], 5 * scale, pad.isDown("back") ? Theme.GREEN : 0xFF4A5A6C);
        Theme.circle(c, g2[0], g2[1], 6 * scale, pad.isDown("guide") ? Theme.GOLD : 0xFF5A6A7A);
        Theme.circle(c, g3[0], g3[1], 5 * scale, pad.isDown("start") ? Theme.GREEN : 0xFF4A5A6C);
    }

    private void circle3(Canvas c, float cx, float cy, float scale, double rx, double ry,
                         float px, float py, float pz, float r, int color) {
        float[] q = proj(px, py, pz, cx, cy, scale, rx, ry);
        Theme.circle(c, q[0], q[1], r * scale, color);
    }

    private void stick(Canvas c, float cx, float cy, float scale, double rx, double ry,
                       float px, float py, float ax, float ay, boolean pressed) {
        float[] q = proj(px, py, 12, cx, cy, scale, rx, ry);
        Theme.circle(c, q[0], q[1], 22 * scale, pressed ? Theme.GREEN : 0xFF1A222C);
        Theme.circleStroke(c, q[0], q[1], 22 * scale, 0xFF54677A, 1.2f);
        float[] cap = proj(px + ax * 12, py + ay * 12, 14, cx, cy, scale, rx, ry);
        Theme.circle(c, cap[0], cap[1], 11 * scale, pressed ? Theme.GREEN : 0xFF465868);
    }

    private void drawDpad(Canvas c, float cx, float cy, float scale, double rx, double ry,
                          float px, float py) {
        boolean up = app.pad.isDown("up");
        boolean down = app.pad.isDown("down");
        boolean left = app.pad.isDown("left");
        boolean right = app.pad.isDown("right");
        poly(c, cx, cy, scale, rx, ry, new float[][]{
                {px - 5, py - 20}, {px + 5, py - 20}, {px + 5, py - 5}, {px + 20, py - 5},
                {px + 20, py + 5}, {px + 5, py + 5}, {px + 5, py + 20}, {px - 5, py + 20},
                {px - 5, py + 5}, {px - 20, py + 5}, {px - 20, py - 5}, {px - 5, py - 5}
        }, 0xFF1A222C);
        // 高亮方向
        if (up) poly(c, cx, cy, scale, rx, ry, new float[][]{{px - 5, py - 20}, {px + 5, py - 20},
                {px + 5, py - 5}, {px - 5, py - 5}}, Theme.GREEN);
        if (down) poly(c, cx, cy, scale, rx, ry, new float[][]{{px - 5, py + 20}, {px + 5, py + 20},
                {px + 5, py + 5}, {px - 5, py + 5}}, Theme.GREEN);
        if (left) poly(c, cx, cy, scale, rx, ry, new float[][]{{px - 20, py - 5}, {px - 5, py - 5},
                {px - 5, py + 5}, {px - 20, py + 5}}, Theme.GREEN);
        if (right) poly(c, cx, cy, scale, rx, ry, new float[][]{{px + 20, py - 5}, {px + 5, py - 5},
                {px + 5, py + 5}, {px + 20, py + 5}}, Theme.GREEN);
    }

    @Override
    protected void onDrag(String id, float x, float y, boolean down) {
        if (down) {
            lastX = x;
            lastY = y;
            autoRotate = false;
            return;
        }
        rotY += (x - lastX) * 0.55f;
        rotX -= (y - lastY) * 0.35f;
        rotX = Math.max(-60f, Math.min(60f, rotX));
        lastX = x;
        lastY = y;
    }

    @Override
    protected String onAction(String id) {
        if ("auto".equals(id)) {
            autoRotate = !autoRotate;
            return autoRotate ? "自动旋转已打开" : "自动旋转已关闭";
        }
        if ("reset".equals(id)) {
            rotX = -16f;
            rotY = 16f;
            return "视角已复位";
        }
        return null;
    }
}
