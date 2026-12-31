package com.zhaijinye.gamepadstudio;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.List;

/**
 * 全局配色、画笔与绘制辅助。
 *
 * 坐标系约定：AppView 在 onDraw 里已经 canvas.scale(density)，所以这里所有
 * 坐标、字号都用「dp」直接写，不用再乘密度；触摸事件进来时除以 density 即可。
 */
public final class Theme {

    public static final int BG = 0xFF0E1116;
    public static final int CARD = 0xFF161B22;
    public static final int CARD2 = 0xFF1B222C;
    public static final int CARD3 = 0xFF212A36;
    public static final int LINE = 0xFF243040;
    public static final int LINE_SOFT = 0xFF1E2834;

    public static final int TEXT = 0xFFE6EDF3;
    public static final int DIM = 0xFF9AA7B4;
    public static final int MUTED = 0xFF6E7B8A;

    public static final int GREEN = 0xFF2EE59D;
    public static final int BLUE = 0xFF4A9EE0;
    public static final int PURPLE = 0xFFA66BD4;
    public static final int GOLD = 0xFFD4A84A;
    public static final int WARN = 0xFFF5A524;
    public static final int DANGER = 0xFFF4506A;

    public static final int ALIGN_LEFT = 0;
    public static final int ALIGN_CENTER = 1;
    public static final int ALIGN_RIGHT = 2;

    private static final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private static final Typeface TF_REG = Typeface.create("sans-serif", Typeface.NORMAL);
    private static final Typeface TF_BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    private Theme() {
    }

    // ------------------------------------------------------------------ 基础图形
    public static void rect(Canvas c, float x, float y, float w, float h, int color) {
        fill.setColor(color);
        fill.setStyle(Paint.Style.FILL);
        c.drawRect(x, y, x + w, y + h, fill);
    }

    public static void round(Canvas c, float x, float y, float w, float h, float r,
                             int fillColor, int strokeColor, float strokeW) {
        RectF rf = new RectF(x, y, x + w, y + h);
        if (fillColor != 0) {
            fill.setColor(fillColor);
            fill.setStyle(Paint.Style.FILL);
            c.drawRoundRect(rf, r, r, fill);
        }
        if (strokeColor != 0 && strokeW > 0) {
            stroke.setColor(strokeColor);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(strokeW);
            c.drawRoundRect(rf, r, r, stroke);
        }
    }

    public static void round(Canvas c, float x, float y, float w, float h, float r, int fillColor) {
        round(c, x, y, w, h, r, fillColor, 0, 0);
    }

    public static void circle(Canvas c, float cx, float cy, float radius, int color) {
        fill.setColor(color);
        fill.setStyle(Paint.Style.FILL);
        c.drawCircle(cx, cy, radius, fill);
    }

    public static void circleStroke(Canvas c, float cx, float cy, float radius, int color, float w) {
        stroke.setColor(color);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(w);
        c.drawCircle(cx, cy, radius, stroke);
    }

    public static void line(Canvas c, float x1, float y1, float x2, float y2, int color, float w) {
        stroke.setColor(color);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(w);
        c.drawLine(x1, y1, x2, y2, stroke);
    }

    public static void path(Canvas c, android.graphics.Path p, int color, float w, boolean fillIt) {
        fill.setColor(color);
        fill.setStyle(fillIt ? Paint.Style.FILL : Paint.Style.STROKE);
        if (!fillIt) {
            fill.setStrokeWidth(w);
            fill.setStrokeJoin(Paint.Join.ROUND);
            fill.setStrokeCap(Paint.Cap.ROUND);
        }
        c.drawPath(p, fill);
    }

    // ------------------------------------------------------------------ 文字
    public static Paint textPaint(float size, boolean bold, int color) {
        textPaint.setTextSize(size);
        textPaint.setTypeface(bold ? TF_BOLD : TF_REG);
        textPaint.setColor(color);
        textPaint.setStyle(Paint.Style.FILL);
        return textPaint;
    }

    /** align: 0 左对齐（x 为左边缘），1 居中，2 右对齐（x 为右边缘） */
    public static void text(Canvas c, String s, float x, float y, float size, boolean bold,
                            int color, int align) {
        if (s == null) return;
        Paint p = textPaint(size, bold, color);
        p.setTextAlign(align == ALIGN_CENTER ? Paint.Align.CENTER
                : align == ALIGN_RIGHT ? Paint.Align.RIGHT : Paint.Align.LEFT);
        c.drawText(s, x, y, p);
    }

    public static void text(Canvas c, String s, float x, float y, float size, int color) {
        text(c, s, x, y, size, false, color, ALIGN_LEFT);
    }

    public static void text(Canvas c, String s, float x, float y, float size, int color, int align) {
        text(c, s, x, y, size, false, color, align);
    }

    public static float measure(String s, float size, boolean bold) {
        if (s == null) return 0;
        Paint p = textPaint(size, bold, TEXT);
        return p.measureText(s);
    }

    public static String ellipsize(String s, float size, boolean bold, float maxWidth) {
        if (s == null) return "";
        if (measure(s, size, bold) <= maxWidth) return s;
        String out = s;
        while (out.length() > 1 && measure(out + "…", size, bold) > maxWidth) {
            out = out.substring(0, out.length() - 1);
        }
        return out + "…";
    }

    /** 按宽度自动折行，返回占用的总高度；limitLines<=0 表示不限行数 */
    public static float wrap(Canvas c, String s, float x, float y, float maxWidth, float size,
                            boolean bold, int color, float lineHeight, int limitLines) {
        if (s == null || s.isEmpty()) return 0;
        Paint p = textPaint(size, bold, color);
        p.setTextAlign(Paint.Align.LEFT);
        float cursor = y;
        int lines = 0;
        StringBuilder buf = new StringBuilder();
        boolean drawnEllipsis = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\n') {
                c.drawText(buf.toString(), x, cursor, p);
                buf.setLength(0);
                cursor += lineHeight;
                lines++;
                if (limitLines > 0 && lines >= limitLines) return cursor - y;
                continue;
            }
            buf.append(ch);
            if (p.measureText(buf.toString()) > maxWidth && buf.length() > 1) {
                int keep = buf.length() - 1;
                String head = buf.substring(0, keep);
                buf.setLength(0);
                buf.append(ch);
                c.drawText(head, x, cursor, p);
                cursor += lineHeight;
                lines++;
                if (limitLines > 0 && lines >= limitLines) {
                    String rest = buf.toString() + s.substring(Math.min(s.length(), i + 1));
                    String ell = ellipsize(rest, size, bold, maxWidth);
                    c.drawText(ell, x, cursor, p);
                    return cursor - y + lineHeight;
                }
            }
        }
        if (buf.length() > 0) {
            c.drawText(buf.toString(), x, cursor, p);
            cursor += lineHeight;
            lines++;
        }
        return cursor - y;
    }

    /** 只算折行后的高度，不真正绘制（用于先算卡片高度） */
    public static float wrapHeight(String s, float maxWidth, float size, boolean bold,
                                   float lineHeight, int limitLines) {
        if (s == null || s.isEmpty()) return lineHeight;
        Paint p = textPaint(size, bold, TEXT);
        float lines = 0f;
        for (String para : s.split("\n")) {
            if (para.isEmpty()) {
                lines += 1;
                continue;
            }
            float acc = 0f;
            int count = 1;
            for (int i = 0; i < para.length(); i++) {
                float chW = p.measureText(String.valueOf(para.charAt(i)));
                if (acc + chW > maxWidth) {
                    count++;
                    acc = chW;
                } else {
                    acc += chW;
                }
            }
            lines += count;
        }
        if (limitLines > 0 && lines > limitLines) lines = limitLines;
        return lines * lineHeight;
    }

    // ------------------------------------------------------------------ 组件
    /** 卡片：返回内容区左/上/宽/高（dp） */
    public static float[] card(Canvas c, float x, float y, float w, float h, String title, String sub) {
        round(c, x, y, w, h, 10, CARD, LINE_SOFT, 1);
        float top = y + 12;
        if (title != null) {
            text(c, title, x + 14, top + 12, 13, true, TEXT, ALIGN_LEFT);
            top += 18;
        }
        if (sub != null && !sub.isEmpty()) {
            text(c, ellipsize(sub, 10.5f, false, w - 28), x + 14, top + 9, 10.5f, DIM, ALIGN_LEFT);
            top += 15;
        }
        return new float[]{x + 14, top + 4, w - 28, y + h - top - 14};
    }

    public static void bar(Canvas c, float x, float y, float w, float h, float value, int color, int bgColor) {
        float v = Math.max(0f, Math.min(1f, value));
        round(c, x, y, w, h, h / 2f, bgColor == 0 ? CARD3 : bgColor);
        if (v > 0.001f) round(c, x, y, Math.max(h, w * v), h, h / 2f, color);
    }

    /** 胶囊标签，返回右边缘 x */
    public static float badge(Canvas c, float x, float y, String label, int color, float size) {
        float tw = measure(label, size, false);
        float w = tw + 16;
        round(c, x, y, w, size + 9, (size + 9) / 2f, 0, color, 1);
        text(c, label, x + w / 2, y + size + 2.4f, size, color, ALIGN_CENTER);
        return x + w;
    }

    /** 实心小标签 */
    public static float badgeSolid(Canvas c, float x, float y, String label, int bg, int fg, float size) {
        float tw = measure(label, size, true);
        float w = tw + 14;
        round(c, x, y, w, size + 9, (size + 9) / 2f, bg);
        text(c, label, x + w / 2, y + size + 2.4f, size, true, fg, ALIGN_CENTER);
        return x + w;
    }

    // ------------------------------------------------------------------ 交互命中区
    public static class Hit {
        public final String id;
        public final RectF box;

        Hit(String id, float x, float y, float w, float h) {
            this.id = id;
            this.box = new RectF(x, y, x + w, y + h);
        }

        boolean inside(float px, float py) {
            return box.contains(px, py);
        }
    }

    public static class Hits {
        public final List<Hit> list = new ArrayList<>();

        public void clear() {
            list.clear();
        }

        public void add(String id, float x, float y, float w, float h) {
            list.add(new Hit(id, x, y, w, h));
        }

        public String pick(float px, float py) {
            for (int i = list.size() - 1; i >= 0; i--) {
                if (list.get(i).inside(px, py)) return list.get(i).id;
            }
            return null;
        }
    }

    public static int alpha(int color, float ratio) {
        int a = (int) (255 * Math.max(0f, Math.min(1f, ratio)));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    public static int mix(int a, int b, float t) {
        float k = Math.max(0f, Math.min(1f, t));
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = (int) (ar + (br - ar) * k);
        int g = (int) (ag + (bg - ag) * k);
        int bl = (int) (ab + (bb - ab) * k);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
