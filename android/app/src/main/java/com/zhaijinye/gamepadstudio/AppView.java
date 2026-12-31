package com.zhaijinye.gamepadstudio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 应用外壳：顶部状态条 + 可横向滚动的标签条 + 页面容器。
 * 桌面版 1.4.0 的 10 个页面在这里一一对应。
 */
public class AppView extends FrameLayout {

    public interface TextResult {
        void onText(String text);
    }

    public interface Host {
        void askText(String label, String hint, String initial, int maxLen, boolean multiline,
                     TextResult cb);
    }

    public static final String[][] TABS = {
            {"tester", "测试台"}, {"checkup", "测评"}, {"apps", "游戏"}, {"community", "社区"},
            {"calib", "校准"}, {"model", "3D"}, {"mapping", "映射"}, {"stats", "统计"},
            {"rumble", "震动"}, {"about", "关于"},
    };

    public final float density;
    public final Pad pad = new Pad();
    public final Calib.Device cal = new Calib.Device();
    public final PollStats stats = new PollStats();
    public final Net net = new Net();
    public MapProfile mapping = new MapProfile();
    public String status = "";

    private final Map<String, Screen> screens = new LinkedHashMap<>();
    private CheckupView checkupView;
    private boolean checkupRunning = false;
    private String tab = "tester";
    private float tabScroll = 0f;
    private float downX = 0f, downTabScroll = 0f;
    private boolean tabDragging = false;
    private String pendingTab = null;
    private long lastFrameAt = 0L;
    private final int headerH;
    private final int tabH;
    private Toast toast;

    public AppView(Context ctx) {
        super(ctx);
        density = ctx.getResources().getDisplayMetrics().density;
        headerH = 42;
        tabH = 44;
        setWillNotDraw(false);
        setFocusable(true);
        setFocusableInTouchMode(true);

        screens.put("tester", new TesterScreen());
        screens.put("apps", new AppsScreen());
        screens.put("community", new CommunityScreen());
        screens.put("calib", new CalibrationScreen());
        screens.put("model", new ModelScreen());
        screens.put("mapping", new MappingScreen());
        screens.put("stats", new StatsScreen());
        screens.put("rumble", new RumbleScreen());
        screens.put("about", new AboutScreen());
        for (Screen s : screens.values()) s.attach(this);

        checkupView = new CheckupView(ctx);
        addView(checkupView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        if ("checkup".equals(tab)) resumeCheckup();

        loadPrefs();
        InputDevice dev = Pad.firstGamepad();
        if (dev != null) pad.refreshDevice(dev);
        startTicker();
    }

    // ------------------------------------------------------------------ 数据
    public void loadPrefs() {
        Context c = getContext();
        net.base = Store.get(c, Store.KEY_BASE, Net.DEFAULT_BASE);
        net.token = Store.get(c, Store.KEY_TOKEN, "");
        String u = Store.get(c, Store.KEY_USER, "");
        if (!u.isEmpty()) {
            try {
                net.user = new JSONObject(u);
            } catch (Exception ignored) {
            }
        }
        cal.left.fromMap(parse(Store.get(c, Store.KEY_CALIB, "")), "l");
        cal.right.fromMap(parse(Store.get(c, Store.KEY_CALIB, "")), "r");
        cal.lt.fromMap(parse(Store.get(c, Store.KEY_CALIB, "")), "lt");
        cal.rt.fromMap(parse(Store.get(c, Store.KEY_CALIB, "")), "rt");
        String m = Store.get(c, Store.KEY_MAPPING, "");
        if (!m.isEmpty()) mapping = MapProfile.fromText(m);
        tab = Store.get(c, Store.KEY_TAB, "tester");
    }

    private static Map<String, String> parse(String text) {
        Map<String, String> map = new LinkedHashMap<>();
        if (text == null) return map;
        for (String line : text.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            map.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
        }
        return map;
    }

    public void saveCalibration() {
        Store.set(getContext(), Store.KEY_CALIB, cal.toText());
    }

    public void saveMapping() {
        Store.set(getContext(), Store.KEY_MAPPING, mapping.toText());
    }

    public void saveSession() {
        Store.set(getContext(), Store.KEY_BASE, net.base);
        Store.set(getContext(), Store.KEY_TOKEN, net.token);
        Store.set(getContext(), Store.KEY_USER, net.user == null ? "" : net.user.toString());
    }

    public Screen screen(String key) {
        return screens.get(key);
    }

    public String currentTab() {
        return tab;
    }

    public void selectTab(String key) {
        if (key == null) return;
        if (key.equals(tab)) return;
        Screen old = screens.get(tab);
        if (old != null) old.onHide();
        tab = key;
        Store.set(getContext(), Store.KEY_TAB, tab);
        Screen now = screens.get(key);
        if (now != null) now.onShow();
        if (checkupView != null) {
            checkupView.setVisibility("checkup".equals(tab) ? VISIBLE : GONE);
            if ("checkup".equals(tab)) resumeCheckup();
            else pauseCheckup();
        }
        invalidate();
    }

    private void resumeCheckup() {
        if (checkupView == null || checkupRunning) return;
        checkupRunning = true;
        checkupView.resume();
    }

    private void pauseCheckup() {
        if (checkupView == null || !checkupRunning) return;
        checkupRunning = false;
        checkupView.pause();
    }

    public void toast(String text) {
        status = text;
        if (toast != null) toast.cancel();
        toast = Toast.makeText(getContext(), text, Toast.LENGTH_SHORT);
        toast.show();
    }

    public void askText(String label, String hint, String initial, int maxLen, boolean multiline,
                        TextResult cb) {
        if (getContext() instanceof Host) {
            ((Host) getContext()).askText(label, hint, initial, maxLen, multiline, cb);
        }
    }

    // ------------------------------------------------------------------ 帧循环
    private void startTicker() {
        postOnAnimation(new Runnable() {
            @Override
            public void run() {
                long now = System.nanoTime();
                if (lastFrameAt != 0L) {
                    float ms = (now - lastFrameAt) / 1_000_000f;
                    stats.record(ms);
                }
                lastFrameAt = now;
                Screen s = screens.get(tab);
                if (s != null) s.tick();
                invalidate();
                postOnAnimation(this);
            }
        });
    }

    // ------------------------------------------------------------------ 布局
    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        int top = (int) ((headerH + tabH) * density);
        if (checkupView != null) {
            checkupView.layout(0, top, getWidth(), getHeight());
        }
    }

    @Override
    public void onViewAdded(android.view.View child) {
        super.onViewAdded(child);
        if (child instanceof CheckupView) {
            child.setVisibility("checkup".equals(tab) ? VISIBLE : GONE);
        }
    }

    // ------------------------------------------------------------------ 绘制
    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float wDp = getWidth() / density;
        float hDp = getHeight() / density;

        canvas.save();
        canvas.scale(density, density);
        Theme.rect(canvas, 0, 0, wDp, hDp, Theme.BG);

        drawHeader(canvas, wDp);
        drawTabs(canvas, wDp);

        if (!"checkup".equals(tab)) {
            Screen s = screens.get(tab);
            if (s != null) {
                s.layout(wDp, Math.max(1, hDp - headerH - tabH));
                canvas.save();
                canvas.translate(0, headerH + tabH);
                s.draw(canvas);
                canvas.restore();
            }
        }
        canvas.restore();
    }

    private void drawHeader(Canvas c, float wDp) {
        Theme.rect(c, 0, 0, wDp, headerH, 0xFF0B0F14);
        boolean online = pad.connected;
        int dot = online ? Theme.GREEN : Theme.MUTED;
        Theme.circle(c, 16, headerH / 2f, 4.5f, dot);
        Theme.text(c, "手柄工作室", 27, headerH / 2f + 5, 14, true, Theme.TEXT, Theme.ALIGN_LEFT);
        String ver = "2.0.0";
        float vw = Theme.measure(ver, 9, false);
        Theme.text(c, ver, 27 + Theme.measure("手柄工作室", 14, true) + 6, headerH / 2f + 4, 9,
                Theme.MUTED, Theme.ALIGN_LEFT);

        String right;
        if (online) {
            right = pad.deviceName;
            if (right == null || right.isEmpty()) right = "手柄已连接";
        } else {
            right = "等待手柄连接";
        }
        right = Theme.ellipsize(right, 10.5f, false, wDp - 130 - vw);
        Theme.text(c, right, wDp - 14, headerH / 2f + 4, 10.5f, online ? Theme.DIM : Theme.MUTED,
                Theme.ALIGN_RIGHT);
        Theme.line(c, 0, headerH, wDp, headerH, Theme.LINE_SOFT, 1);
    }

    private void drawTabs(Canvas c, float wDp) {
        Theme.rect(c, 0, headerH, wDp, tabH, 0xFF0B0F14);
        float x = 8 - tabScroll;
        float chipH = 30;
        float y = headerH + (tabH - chipH) / 2f;
        for (String[] item : TABS) {
            String key = item[0];
            String label = item[1];
            float tw = Theme.measure(label, 12.5f, true);
            float chipW = tw + 22;
            boolean active = key.equals(tab);
            Theme.round(c, x, y, chipW, chipH, chipH / 2f,
                    active ? 0xFF1D3A32 : Theme.CARD, active ? Theme.GREEN : 0, 1);
            Theme.text(c, label, x + chipW / 2, y + chipH / 2 + 4.5f, 12.5f, true,
                    active ? Theme.GREEN : Theme.DIM, Theme.ALIGN_CENTER);
            x += chipW + 7;
        }
        tabScroll = Math.max(0f, Math.min(tabScroll, Math.max(0f, x + tabScroll - wDp + 8)));
        Theme.line(c, 0, headerH + tabH - 0.5f, wDp, headerH + tabH - 0.5f, Theme.LINE, 1);
    }

    // ------------------------------------------------------------------ 触摸
    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        float y = e.getY() / density;
        return y < headerH + tabH;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX() / density;
        float y = e.getY() / density;
        if (y < headerH) return true;

        if (y < headerH + tabH) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = x;
                    downTabScroll = tabScroll;
                    tabDragging = false;
                    pendingTab = tabAt(x, y);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = downX - x;
                    if (Math.abs(dx) > 6f) tabDragging = true;
                    if (tabDragging) {
                        tabScroll = Math.max(0f, downTabScroll + dx);
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!tabDragging && pendingTab != null) selectTab(pendingTab);
                    pendingTab = null;
                    return true;
                default:
                    pendingTab = null;
                    return true;
            }
        }

        if ("checkup".equals(tab)) return false;
        Screen s = screens.get(tab);
        if (s == null) return true;
        return s.onTouch(e, x, y - headerH - tabH);
    }

    private String tabAt(float x, float y) {
        float cx = 8 - tabScroll;
        float y0 = headerH + (tabH - 30) / 2f;
        for (String[] item : TABS) {
            float tw = Theme.measure(item[1], 12.5f, true);
            float chipW = tw + 22;
            if (x >= cx && x <= cx + chipW && y >= y0 && y <= y0 + 30) return item[0];
            cx += chipW + 7;
        }
        return null;
    }

    // ------------------------------------------------------------------ 输入转发
    public boolean handleKey(KeyEvent event) {
        if ("checkup".equals(tab) && checkupView != null) {
            if (checkupView.handleKey(event)) return true;
        }
        if (pad.handleKey(event)) {
            Screen s = screens.get(tab);
            if (s != null) s.onKeyEvent(event);
            invalidate();
            return true;
        }
        return false;
    }

    public boolean handleMotion(MotionEvent event) {
        if ("checkup".equals(tab) && checkupView != null) {
            if (checkupView.handleMotion(event)) return true;
        }
        if (pad.handleMotion(event)) {
            invalidate();
            return true;
        }
        return false;
    }

    public boolean handleBack() {
        if ("checkup".equals(tab) && checkupView != null && checkupView.handleBack()) return true;
        Screen s = screens.get(tab);
        if (s != null && s.onBack()) return true;
        return false;
    }

    public void onResume() {
        if ("checkup".equals(tab)) resumeCheckup();
    }

    public void onPause() {
        pauseCheckup();
        saveSession();
    }
}
