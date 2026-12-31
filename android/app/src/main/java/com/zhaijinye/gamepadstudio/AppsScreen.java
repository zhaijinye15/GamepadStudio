package com.zhaijinye.gamepadstudio;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 游戏 / 应用：手机上没有注册表和 Steam 库，这里列出已安装的可启动应用，
 * 点一下直接启动——用手柄玩哪个就点哪个，比翻桌面快。
 */
public class AppsScreen extends Screen {

    private static class AppEntry {
        String label;
        String pkg;
        ComponentName component;
        Bitmap icon;
    }

    private final List<AppEntry> entries = new ArrayList<>();
    private final Map<String, Bitmap> iconCache = new HashMap<>();
    private boolean loading = false;
    private boolean loaded = false;
    private String filter = "";

    @Override
    public String key() {
        return "apps";
    }

    @Override
    public String title() {
        return "游戏 / 应用";
    }

    @Override
    public void onShow() {
        super.onShow();
        if (!loaded && !loading) load();
    }

    private void load() {
        loading = true;
        new Thread(() -> {
            List<AppEntry> out = new ArrayList<>();
            PackageManager pm = app.getContext().getPackageManager();
            Intent intent = new Intent(Intent.ACTION_MAIN, null);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> list = pm.queryIntentActivities(intent, 0);
            for (ResolveInfo ri : list) {
                if (ri.activityInfo == null) continue;
                AppEntry e = new AppEntry();
                e.label = ri.loadLabel(pm).toString();
                e.pkg = ri.activityInfo.packageName;
                e.component = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
                out.add(e);
            }
            Collections.sort(out, (a, b) -> a.label.compareToIgnoreCase(b.label));
            iconCache.clear();
            for (AppEntry e : out) {
                try {
                    Drawable d = pm.getApplicationIcon(e.pkg);
                    Bitmap bmp;
                    if (d instanceof BitmapDrawable) {
                        bmp = ((BitmapDrawable) d).getBitmap();
                    } else {
                        bmp = Bitmap.createBitmap(Math.max(1, d.getIntrinsicWidth()),
                                Math.max(1, d.getIntrinsicHeight()), Bitmap.Config.ARGB_8888);
                        Canvas cc = new Canvas(bmp);
                        d.setBounds(0, 0, bmp.getWidth(), bmp.getHeight());
                        d.draw(cc);
                    }
                    if (iconCache.size() < 200) iconCache.put(e.pkg, bmp);
                    e.icon = bmp;
                } catch (Exception ignored) {
                }
            }
            app.post(() -> {
                entries.clear();
                entries.addAll(out);
                loading = false;
                loaded = true;
            });
        }).start();
    }

    @Override
    public void draw(Canvas c) {
        beginFrame();
        float p = 12;
        float x = p;
        float ww = w - p * 2;
        float y = 10 - scroll;

        // ---------------------------------------------------------- 搜索/操作
        Theme.round(c, x, y, ww - 96, 38, 9, Theme.CARD2, Theme.LINE_SOFT, 1);
        Theme.text(c, filter.isEmpty() ? "搜索应用名…" : filter, x + 12, y + 24, 10.5f,
                filter.isEmpty() ? Theme.MUTED : Theme.TEXT, Theme.ALIGN_LEFT);
        hits.add("search", x, y, ww - 96, 38);
        Theme.round(c, x + ww - 90, y, 90, 38, 9, Theme.CARD2, Theme.LINE, 1);
        Theme.text(c, loading ? "扫描中…" : "重新扫描", x + ww - 45, y + 24, 10, Theme.GREEN,
                Theme.ALIGN_CENTER);
        hits.add("rescan", x + ww - 90, y, 90, 38);
        y += 48;

        Theme.text(c, "已安装 " + entries.size() + " 个可启动应用", x + 2, y + 14, 10, Theme.MUTED,
                Theme.ALIGN_LEFT);
        if (!filter.isEmpty()) {
            Theme.text(c, "筛选：" + filter, x + ww - 2, y + 14, 10, Theme.GREEN, Theme.ALIGN_RIGHT);
        }
        y += 28;

        if (loading && entries.isEmpty()) {
            Theme.text(c, "正在扫描…", x + ww / 2, y + 40, 11, Theme.MUTED, Theme.ALIGN_CENTER);
            contentH = y + 80;
            endFrame();
            return;
        }

        String needle = filter.toLowerCase(Locale.US);
        int shown = 0;
        for (AppEntry e : entries) {
            if (!needle.isEmpty() && !e.label.toLowerCase(Locale.US).contains(needle)) continue;
            shown++;
            float hh = 52;
            Theme.round(c, x, y, ww, hh, 9, Theme.CARD, Theme.LINE_SOFT, 1);
            Bitmap icon = iconCache.get(e.pkg);
            if (icon != null) {
                c.drawBitmap(icon, null, new android.graphics.RectF(x + 10, y + 10, x + 42, y + 42),
                        null);
            } else {
                Theme.round(c, x + 10, y + 10, 32, 32, 8, Theme.CARD3);
            }
            Theme.text(c, Theme.ellipsize(e.label, 11.5f, true, ww - 130), x + 50, y + 24, 11.5f,
                    true, Theme.TEXT, Theme.ALIGN_LEFT);
            Theme.text(c, Theme.ellipsize(e.pkg, 9, false, ww - 130), x + 50, y + 40, 9,
                    Theme.MUTED, Theme.ALIGN_LEFT);
            Theme.text(c, "启动", x + ww - 12, y + 32, 10.5f, Theme.GREEN, Theme.ALIGN_RIGHT);
            hits.add("launch:" + e.component.flattenToString(), x, y, ww, hh);
            y += hh + 6;
        }
        if (shown == 0) {
            Theme.text(c, "没有匹配的应用，换个关键词试试", x + ww / 2, y + 30, 10.5f, Theme.MUTED,
                    Theme.ALIGN_CENTER);
            y += 60;
        }

        contentH = y + 20;
        endFrame();
    }

    @Override
    protected String onAction(String id) {
        if ("search".equals(id)) {
            askText("搜索应用", "输入应用名的一部分", filter, 30, false, text -> {
                filter = text == null ? "" : text.trim();
                scroll = 0;
            });
            return null;
        }
        if ("rescan".equals(id)) {
            loaded = false;
            load();
            return "重新扫描中…";
        }
        if (id.startsWith("launch:")) {
            String flat = id.substring(7);
            ComponentName cn = ComponentName.unflattenFromString(flat);
            if (cn == null) return null;
            try {
                Intent i = new Intent(Intent.ACTION_MAIN);
                i.addCategory(Intent.CATEGORY_LAUNCHER);
                i.setComponent(cn);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                app.getContext().startActivity(i);
                return "正在启动…";
            } catch (Exception e) {
                return "启动失败：" + e.getMessage();
            }
        }
        return null;
    }
}
