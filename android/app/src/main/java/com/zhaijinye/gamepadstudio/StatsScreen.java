package com.zhaijinye.gamepadstudio;

import android.content.ContentValues;
import android.graphics.Canvas;
import android.graphics.Path;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/** 轮询统计：频率、间隔分布、抖动、最差帧与卡顿次数（对应桌面 stats）。 */
public class StatsScreen extends Screen {

    @Override
    public String key() {
        return "stats";
    }

    @Override
    public String title() {
        return "轮询统计";
    }

    @Override
    public void draw(Canvas c) {
        beginFrame();
        PollStats st = app.stats;
        float p = 12;
        float x = p;
        float ww = w - p * 2;
        float y = 10 - scroll;

        // ---------------------------------------------------------- 概览
        float gh = 96;
        float[] inner = Theme.card(c, x, y, ww, gh, "轮询质量",
                "每帧采样间隔越均匀越好；P99 与抖动比平均值更能暴露卡顿");
        float hz = st.hz();
        Theme.text(c, String.format(Locale.US, "%.0f", hz), inner[0], inner[1] + 26, 30, true,
                hz > 50 ? Theme.GREEN : (hz > 25 ? Theme.WARN : Theme.DANGER), Theme.ALIGN_LEFT);
        Theme.text(c, "Hz", inner[0] + Theme.measure(String.format(Locale.US, "%.0f", hz), 30, true) + 4,
                inner[1] + 26, 11, Theme.MUTED, Theme.ALIGN_LEFT);
        Theme.text(c, Theme.ellipsize(st.verdict(), 10, false, inner[2] - 78), inner[0] + 78,
                inner[1] + 8, 10, Theme.DIM, Theme.ALIGN_LEFT);
        Theme.text(c, String.format(Locale.US, "采样 %d 帧 · 运行 %.0f 秒 · 窗口 %d",
                        st.totalSamples, st.uptimeSeconds(), st.size()),
                inner[0] + 78, inner[1] + 24, 10, Theme.MUTED, Theme.ALIGN_LEFT);

        // ---------------------------------------------------------- 指标格
        y += gh + 10;
        float cardH = 74;
        String[][] cells = {
                {"平均间隔", String.format(Locale.US, "%.1f ms", st.meanMs())},
                {"P99 间隔", String.format(Locale.US, "%.1f ms", st.percentile(0.99f))},
                {"抖动 σ", String.format(Locale.US, "%.2f ms", st.jitterMs())},
                {"最差一帧", String.format(Locale.US, "%.1f ms", st.worstMs())},
                {"卡顿 / 断流", String.format(Locale.US, "%d / %d", st.stalls, st.gapCount())},
                {"窗口样本", String.format(Locale.US, "%d", st.size())},
        };
        float cw = (ww - 8) / 2f;
        for (int i = 0; i < cells.length; i++) {
            float gx = x + (i % 2) * (cw + 8);
            float gy = y + (i / 2) * (cardH + 8);
            Theme.round(c, gx, gy, cw, cardH, 9, Theme.CARD, Theme.LINE_SOFT, 1);
            Theme.text(c, cells[i][0], gx + 10, gy + 18, 10, Theme.MUTED, Theme.ALIGN_LEFT);
            Theme.text(c, cells[i][1], gx + 10, gy + 44, 16, true, Theme.TEXT, Theme.ALIGN_LEFT);
        }
        y += 3 * (cardH + 8);

        // ---------------------------------------------------------- 走势图
        float ch = 190;
        inner = Theme.card(c, x, y, ww, ch, "间隔走势", "纵轴为每帧间隔（毫秒），虚线是当前平均值");
        List<Float> series = st.series();
        float gx0 = inner[0];
        float gy0 = inner[1];
        float gw = inner[2];
        float ghh = inner[3] - 6;
        if (series.size() < 3) {
            Theme.text(c, "暂无数据：连接手柄后在本页停留几秒", gx0 + gw / 2, gy0 + ghh / 2,
                    11, Theme.MUTED, Theme.ALIGN_CENTER);
        } else {
            float ceiling = Math.max(40f, st.percentile(0.99f) * 2.2f);
            Theme.rect(c, gx0, gy0, gw, ghh, 0xFF10161D);
            for (int i = 1; i < 4; i++) {
                float ly = gy0 + ghh * i / 4f;
                Theme.line(c, gx0, ly, gx0 + gw, ly, 0xFF1A222C, 0.8f);
            }
            float avg = st.meanMs();
            float ay = gy0 + ghh - Math.min(1f, avg / ceiling) * ghh;
            Theme.line(c, gx0, ay, gx0 + gw, ay, Theme.GOLD, 1);

            Path path = new Path();
            boolean first = true;
            for (int i = 0; i < series.size(); i++) {
                float px = gx0 + gw * i / (float) Math.max(1, series.size() - 1);
                float pv = Math.min(1f, series.get(i) / ceiling);
                float py = gy0 + ghh - pv * ghh;
                if (first) {
                    path.moveTo(px, py);
                    first = false;
                } else {
                    path.lineTo(px, py);
                }
            }
            Theme.path(c, path, Theme.GREEN, 1.4f, false);
            Theme.text(c, String.format(Locale.US, "上限 %.0f ms", ceiling),
                    gx0 + gw, gy0 + 10, 9, Theme.MUTED, Theme.ALIGN_RIGHT);
            Theme.text(c, String.format(Locale.US, "%.1f ms 平均", avg), gx0, gy0 + 10, 9,
                    Theme.GOLD, Theme.ALIGN_LEFT);
        }

        // ---------------------------------------------------------- 按钮
        y += ch + 10;
        float bw = (ww - 10) / 2f;
        button(c, "reset", x, y, bw, 40, "清零", false);
        button(c, "export", x + bw + 10, y, bw, 40, "导出 CSV", true);

        contentH = y + 60;
        endFrame();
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
    protected String onAction(String id) {
        if ("reset".equals(id)) {
            app.stats.reset();
            return "统计已清零";
        }
        if ("export".equals(id)) {
            return export();
        }
        return null;
    }

    private String export() {
        String name = "gamepad-poll-" + System.currentTimeMillis() / 1000 + ".csv";
        String csv = app.stats.csv();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, "text/csv");
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri uri = app.getContext().getContentResolver()
                        .insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) return "写入下载目录失败";
                try (OutputStream os = app.getContext().getContentResolver().openOutputStream(uri)) {
                    if (os == null) return "写入下载目录失败";
                    os.write(csv.getBytes(StandardCharsets.UTF_8));
                }
                return "已导出到 下载/" + name;
            }
            File dir = app.getContext().getExternalFilesDir(null);
            File out = new File(dir, name);
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(csv.getBytes(StandardCharsets.UTF_8));
            }
            return "已导出：" + out.getAbsolutePath();
        } catch (Exception e) {
            return "导出失败：" + e.getMessage();
        }
    }
}
