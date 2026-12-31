package com.zhaijinye.gamepadstudio;

import android.graphics.Canvas;
import android.view.MotionEvent;

/**
 * 页面基类：统一负责命中区回收、滚动与拖拽分发。
 * 各页面只管在 draw() 里把内容画出来并调 hits.add() 注册可点区域，
 * 点击后由 onAction(id) 处理。
 */
public abstract class Screen {

    protected AppView app;
    protected float w;
    protected float h;
    protected float scroll = 0f;
    protected float contentH = 0f;
    protected final Theme.Hits hits = new Theme.Hits();

    private String activeDrag = null;
    private String pendingTap = null;
    private float downY = 0f;
    private float downScroll = 0f;
    private boolean moved = false;

    public void attach(AppView a) {
        this.app = a;
    }

    public abstract String key();

    public abstract String title();

    public void layout(float width, float height) {
        this.w = width;
        this.h = height;
    }

    public abstract void draw(Canvas c);

    public void onShow() {
        scroll = 0f;
    }

    public void onHide() {
    }

    /** 每帧回调，用于刷新实时数据 */
    public void tick() {
    }

    /** 手柄按键事件（ACTION_DOWN / UP 都会进来），供映射页捕获来源 */
    public void onKeyEvent(android.view.KeyEvent event) {
    }

    public boolean onBack() {
        return false;
    }

    protected void beginFrame() {
        hits.clear();
    }

    protected void endFrame() {
        if (contentH > h) {
            scroll = Math.max(0f, Math.min(scroll, contentH - h + 12f));
        } else {
            scroll = 0f;
        }
    }

    // ------------------------------------------------------------------ 触摸
    public boolean onTouch(MotionEvent e, float x, float y) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = y;
                downScroll = scroll;
                moved = false;
                activeDrag = null;
                pendingTap = hits.pick(x, y);
                if (pendingTap != null && pendingTap.startsWith("drag:")) {
                    activeDrag = pendingTap;
                    pendingTap = null;
                    onDrag(activeDrag, x, y, true);
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (activeDrag != null) {
                    onDrag(activeDrag, x, y, false);
                    return true;
                }
                float dy = downY - y;
                if (Math.abs(dy) > 6f) moved = true;
                if (contentH > h) {
                    scroll = Math.max(0f, Math.min(downScroll + dy, contentH - h + 12f));
                }
                return true;

            case MotionEvent.ACTION_UP:
                if (activeDrag != null) {
                    String id = activeDrag;
                    activeDrag = null;
                    onDragEnd(id);
                    return true;
                }
                if (!moved && pendingTap != null && pendingTap.equals(hits.pick(x, y))) {
                    handleAction(pendingTap);
                }
                pendingTap = null;
                return true;

            case MotionEvent.ACTION_CANCEL:
                activeDrag = null;
                pendingTap = null;
                return true;

            default:
                return true;
        }
    }

    protected void onDrag(String id, float x, float y, boolean down) {
    }

    protected void onDragEnd(String id) {
    }

    private void handleAction(String id) {
        String toast = onAction(id);
        if (toast != null && !toast.isEmpty() && app != null) app.toast(toast);
    }

    protected abstract String onAction(String id);

    // ------------------------------------------------------------------ 小工具
    protected void toast(String text) {
        if (app != null) app.toast(text);
    }

    protected void askText(String label, String hint, String initial, int maxLen, boolean multiline,
                           AppView.TextResult cb) {
        if (app != null) app.askText(label, hint, initial, maxLen, multiline, cb);
    }
}
