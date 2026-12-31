package com.zhaijinye.gamepadstudio;

import android.graphics.Canvas;
import android.graphics.Color;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 社区：登录注册、个性资料、发帖、点赞、看评论（对应桌面 community）。 */
public class CommunityScreen extends Screen {

    private static final String[] PALETTE = {
            "", "#D4A84A", "#4A9EE0", "#43C08A", "#E0685E", "#A66BD4", "#E08CB4", "#E0A33C", "#5FB7C7"
    };

    private String notice = "";
    private boolean loading = false;
    private String error = "";
    private JSONObject detail = null;
    private int detailId = 0;
    private JSONObject me = null;

    @Override
    public String key() {
        return "community";
    }

    @Override
    public String title() {
        return "社区";
    }

    @Override
    public void onShow() {
        super.onShow();
        if (app.net.loggedIn()) refreshMe();
    }

    @Override
    public boolean onBack() {
        if (detail != null || detailId > 0) {
            detail = null;
            detailId = 0;
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ 网络
    private void refreshMe() {
        app.net.get("/api/me", true, (data, err) -> {
            if (err != null) {
                if (err.contains("401") || err.contains("HTTP 401")) {
                    app.net.logout();
                    app.saveSession();
                    toast("登录已过期，请重新登录");
                }
                error = err;
                return;
            }
            me = data;
            app.net.user = data;
            app.saveSession();
        });
    }

    private void loadPosts() {
        loading = true;
        error = "";
        app.net.get("/api/posts?limit=30", false, (data, err) -> {
            loading = false;
            if (err != null) {
                error = err;
                return;
            }
            posts = data.optJSONArray("items");
            JSONObject n = data.optJSONObject("notice");
            notice = n == null ? "" : n.optString("text", "");
        });
    }

    private JSONArray posts = null;

    // ------------------------------------------------------------------ 绘制
    @Override
    public void draw(Canvas c) {
        beginFrame();
        if (detailId > 0) {
            drawDetail(c);
            endFrame();
            return;
        }
        if (posts == null && !loading && error.isEmpty() && app.net.loggedIn()) loadPosts();
        if (posts == null && !loading && error.isEmpty() && !app.net.loggedIn()) loadPosts();

        float p = 12;
        float x = p;
        float ww = w - p * 2;
        float y = 10 - scroll;

        if (error != null && !error.isEmpty()) {
            Theme.round(c, x, y, ww, 40, 8, 0xFF2A1A1E, Theme.DANGER, 1);
            Theme.text(c, Theme.ellipsize(error, 10, false, ww - 24), x + 12, y + 25, 10,
                    Theme.DANGER, Theme.ALIGN_LEFT);
            y += 48;
        }

        if (!app.net.loggedIn()) {
            y = drawAuth(c, x, y, ww);
        } else {
            y = drawProfile(c, x, y, ww);
            y = drawCompose(c, x, y, ww);
        }
        y = drawFeed(c, x, y, ww);
        contentH = y + 20;
        endFrame();
    }

    // ------------------------------------------------------------------ 登录注册
    private float drawAuth(Canvas c, float x, float y, float ww) {
        float h = 214;
        float[] inner = Theme.card(c, x, y, ww, h, "登录社区",
                "用桌面版同一个账号即可，没账号就先注册");
        Theme.text(c, "服务器", inner[0], inner[1] + 12, 10, Theme.MUTED, Theme.ALIGN_LEFT);
        Theme.text(c, Theme.ellipsize(app.net.base, 10.5f, false, inner[2] - 48), inner[0] + 48,
                inner[1] + 12, 10.5f, Theme.DIM, Theme.ALIGN_LEFT);
        Theme.text(c, "改", inner[0] + inner[2], inner[1] + 12, 10, Theme.GREEN, Theme.ALIGN_RIGHT);
        hits.add("base", inner[0], inner[1] - 4, inner[2], 24);

        field(c, "user", inner[0], inner[1] + 28, inner[2], "用户名", loginName, "2–20 个字符");
        StringBuilder masked = new StringBuilder();
        for (int i = 0; i < loginPass.length(); i++) masked.append('•');
        field(c, "pass", inner[0], inner[1] + 72, inner[2], "密码", masked.toString(), "至少 6 位");

        float bw = (inner[2] - 10) / 2f;
        button(c, "login", inner[0], inner[1] + 116, bw, 40, loading ? "登录中…" : "登录", true);
        button(c, "register", inner[0] + bw + 10, inner[1] + 116, bw, 40, "注册新账号", false);
        Theme.text(c, "注册后 UID 就是你在社区里的编号；称号、配色、签名登录后可改",
                inner[0], inner[1] + 170, 9.5f, Theme.MUTED, Theme.ALIGN_LEFT);
        return y + h + 10;
    }

    private void field(Canvas c, String id, float x, float y, float w, String label,
                       String value, String hint) {
        Theme.round(c, x, y, w, 38, 8, Theme.CARD2, Theme.LINE_SOFT, 1);
        Theme.text(c, label, x + 10, y + 24, 11, Theme.TEXT, Theme.ALIGN_LEFT);
        String show = (value == null || value.isEmpty()) ? hint : value;
        Theme.text(c, Theme.ellipsize(show, 10.5f, false, w - 80), x + 68, y + 24, 10.5f,
                (value == null || value.isEmpty()) ? Theme.MUTED : Theme.TEXT, Theme.ALIGN_LEFT);
        hits.add(id, x, y, w, 38);
    }

    // ------------------------------------------------------------------ 我的资料
    private float drawProfile(Canvas c, float x, float y, float ww) {
        JSONObject u = me != null ? me : app.net.user;
        String username = u == null ? "…" : u.optString("username", "");
        int uid = u == null ? 0 : u.optInt("uid", 0);
        String badge = u == null ? "normal" : u.optString("badge", "normal");
        String title = u == null ? "" : u.optString("title", "");
        String bio = u == null ? "" : u.optString("bio", "");
        String color = u == null ? "" : u.optString("color", "");

        float h = 232;
        float[] inner = Theme.card(c, x, y, ww, h, "我的资料",
                "称号、配色、签名都能自己改，发帖后所有人可见");

        int tone = parseColor(color, Theme.LINE);
        float avatarX = inner[0] + 24;
        float avatarY = inner[1] + 24;
        Theme.circle(c, avatarX, avatarY, 22, Theme.mix(Theme.CARD, tone, 0.85f));
        Theme.text(c, username.isEmpty() ? "?" : username.substring(0, 1), avatarX, avatarY + 7,
                18, true, 0xFF0E1116, Theme.ALIGN_CENTER);

        Theme.text(c, username, inner[0] + 56, inner[1] + 18, 14, true, Theme.TEXT, Theme.ALIGN_LEFT);
        float bx = inner[0] + 56;
        if ("black".equals(badge)) {
            bx = Theme.badgeSolid(c, bx, inner[1] + 26, "认证", Theme.GOLD, 0xFF171208, 9) + 6;
        } else if ("gold".equals(badge)) {
            bx = Theme.badge(c, bx, inner[1] + 26, "靓号", Theme.GOLD, 9) + 6;
        }
        Theme.text(c, "UID " + uid, bx, inner[1] + 37, 9.5f, Theme.MUTED, Theme.ALIGN_LEFT);
        if (!title.isEmpty()) {
            Theme.text(c, Theme.ellipsize(title, 10, false, inner[2] - 60), inner[0] + 56,
                    inner[1] + 52, 10, Theme.GOLD, Theme.ALIGN_LEFT);
        }

        Theme.text(c, "称号", inner[0], inner[1] + 86, 10, Theme.MUTED, Theme.ALIGN_LEFT);
        Theme.text(c, title.isEmpty() ? "点这里设置（最多 8 字）" : title, inner[0] + 40,
                inner[1] + 86, 10.5f, title.isEmpty() ? Theme.MUTED : Theme.TEXT, Theme.ALIGN_LEFT);
        Theme.text(c, "改", inner[0] + inner[2], inner[1] + 86, 10, Theme.GREEN, Theme.ALIGN_RIGHT);
        hits.add("title", inner[0], inner[1] + 72, inner[2], 24);

        Theme.text(c, "签名", inner[0], inner[1] + 112, 10, Theme.MUTED, Theme.ALIGN_LEFT);
        Theme.text(c, Theme.ellipsize(bio.isEmpty() ? "给自己一句话（最多 40 字）" : bio, 10, false,
                        inner[2] - 60), inner[0] + 40, inner[1] + 112, 10, bio.isEmpty() ? Theme.MUTED : Theme.TEXT,
                Theme.ALIGN_LEFT);
        Theme.text(c, "改", inner[0] + inner[2], inner[1] + 112, 10, Theme.GREEN, Theme.ALIGN_RIGHT);
        hits.add("bio", inner[0], inner[1] + 98, inner[2], 24);

        // 配色
        float cx = inner[0];
        Theme.text(c, "配色", cx, inner[1] + 142, 10, Theme.MUTED, Theme.ALIGN_LEFT);
        cx += 40;
        for (int i = 0; i < PALETTE.length; i++) {
            int col = PALETTE[i].isEmpty() ? Theme.LINE : parseColor(PALETTE[i], Theme.LINE);
            boolean on = PALETTE[i].equalsIgnoreCase(color == null ? "" : color);
            Theme.circle(c, cx + 11, inner[1] + 138, 11, col);
            if (on) Theme.circleStroke(c, cx + 11, inner[1] + 138, 14, Theme.TEXT, 1.6f);
            else Theme.circleStroke(c, cx + 11, inner[1] + 138, 11, Theme.LINE, 1);
            hits.add("color:" + i, cx, inner[1] + 126, 22, 24);
            cx += 26;
        }

        float bw = (inner[2] - 10) / 2f;
        button(c, "refresh", inner[0], inner[1] + 160, bw * 0.68f, 34, "刷新", false);
        button(c, "logout", inner[0] + inner[2] - bw, inner[1] + 160, bw, 34, "退出登录", false);
        return y + h + 10;
    }

    // ------------------------------------------------------------------ 发帖
    private float drawCompose(Canvas c, float x, float y, float ww) {
        float h = 96;
        float[] inner = Theme.card(c, x, y, ww, h, "发帖", "标题写清楚是什么手柄 / 什么问题");
        Theme.round(c, inner[0], inner[1], inner[2], 34, 8, Theme.CARD2, Theme.LINE_SOFT, 1);
        Theme.text(c, draftTitle.isEmpty() ? "标题…" : draftTitle, inner[0] + 10, inner[1] + 22,
                10.5f, draftTitle.isEmpty() ? Theme.MUTED : Theme.TEXT, Theme.ALIGN_LEFT);
        hits.add("postTitle", inner[0], inner[1], inner[2], 34);

        Theme.round(c, inner[0], inner[1] + 40, inner[2], 34, 8, Theme.CARD2, Theme.LINE_SOFT, 1);
        Theme.text(c, draftBody.isEmpty() ? "正文…" : Theme.ellipsize(draftBody, 10.5f, false, inner[2] - 20),
                inner[0] + 10, inner[1] + 62, 10.5f, draftBody.isEmpty() ? Theme.MUTED : Theme.TEXT,
                Theme.ALIGN_LEFT);
        hits.add("postBody", inner[0], inner[1] + 40, inner[2], 34);
        Theme.text(c, "发布", inner[0] + inner[2], inner[1] + 88, 11, true, Theme.GREEN,
                Theme.ALIGN_RIGHT);
        hits.add("publish", inner[0] + inner[2] - 60, inner[1] + 76, 60, 20);
        return y + h + 10;
    }

    private String draftTitle = "";
    private String draftBody = "";

    // ------------------------------------------------------------------ 列表
    private float drawFeed(Canvas c, float x, float y, float ww) {
        float headH = 42;
        Theme.text(c, "最新帖子", x + 2, y + 22, 12.5f, true, Theme.TEXT, Theme.ALIGN_LEFT);
        Theme.text(c, loading ? "刷新中…" : (error.isEmpty() ? "点一条看评论" : error),
                x + ww - 2, y + 22, 9.5f, Theme.MUTED, Theme.ALIGN_RIGHT);
        hits.add("refresh", x + ww - 80, y + 6, 80, 24);
        y += headH;

        if (!notice.isEmpty()) {
            Theme.round(c, x, y, ww, 34, 8, 0xFF2A2318, Theme.GOLD, 1);
            Theme.text(c, Theme.ellipsize(notice, 10, false, ww - 24), x + 12, y + 22, 10,
                    Theme.GOLD, Theme.ALIGN_LEFT);
            y += 42;
        }

        if (posts == null) {
            Theme.text(c, "正在加载…", x + ww / 2, y + 30, 11, Theme.MUTED, Theme.ALIGN_CENTER);
            return y + 60;
        }
        if (posts.length() == 0) {
            Theme.text(c, "还没有帖子，发第一条吧", x + ww / 2, y + 30, 11, Theme.MUTED, Theme.ALIGN_CENTER);
            return y + 60;
        }
        for (int i = 0; i < posts.length(); i++) {
            JSONObject p = posts.optJSONObject(i);
            if (p == null) continue;
            int id = p.optInt("id", 0);
            String title = p.optString("title", "");
            String content = p.optString("content", "");
            JSONObject author = p.optJSONObject("author");
            String name = author == null ? "?" : author.optString("username", "?");
            int uid = author == null ? 0 : author.optInt("uid", 0);
            String badge = author == null ? "normal" : author.optString("badge", "normal");
            int likes = p.optInt("likes", 0);
            int comments = p.optInt("comments", 0);

            float ih = 86 + (content.isEmpty() ? 0 : 18);
            Theme.round(c, x, y, ww, ih, 9, Theme.CARD, Theme.LINE_SOFT, 1);
            float tx = x + 12;
            if ("black".equals(badge)) {
                tx = Theme.badgeSolid(c, tx, y + 10, "认证", Theme.GOLD, 0xFF171208, 8.5f) + 5;
            } else if ("gold".equals(badge)) {
                tx = Theme.badge(c, tx, y + 10, "靓号", Theme.GOLD, 8.5f) + 5;
            }
            Theme.text(c, Theme.ellipsize(title, 12, true, x + ww - 12 - tx), tx, y + 24, 12, true,
                    Theme.TEXT, Theme.ALIGN_LEFT);
            Theme.text(c, name + " · UID " + uid + " · 赞 " + likes + " · 评论 " + comments,
                    x + 12, y + 44, 9.5f, Theme.MUTED, Theme.ALIGN_LEFT);
            if (!content.isEmpty()) {
                Theme.text(c, Theme.ellipsize(content, 10, false, ww - 24), x + 12, y + 61, 10,
                        Theme.DIM, Theme.ALIGN_LEFT);
            }
            // 点赞按钮
            float likeW = 56;
            float likeY = y + ih - 30;
            Theme.round(c, x + ww - likeW - 10, likeY, likeW, 24, 12, Theme.CARD2, Theme.LINE, 1);
            Theme.text(c, "♡ 赞", x + ww - likeW - 10 + likeW / 2, likeY + 16, 10, Theme.DIM,
                    Theme.ALIGN_CENTER);
            if (id != 0) {
                hits.add("like:" + id, x + ww - likeW - 10, likeY, likeW, 24);
                hits.add("open:" + id, x, y, ww - likeW - 16, ih);
            }
            y += ih + 8;
        }
        return y + 6;
    }

    // ------------------------------------------------------------------ 详情
    private void drawDetail(Canvas c) {
        float p = 12;
        float x = p;
        float ww = w - p * 2;
        float y = 10 - scroll;

        Theme.text(c, "‹ 返回", x, y + 16, 12, true, Theme.GREEN, Theme.ALIGN_LEFT);
        hits.add("detailback", x, y, 80, 30);
        y += 34;

        if (detail == null) {
            Theme.text(c, loading ? "加载中…" : "帖子不存在", x + ww / 2, y + 40, 11, Theme.MUTED,
                    Theme.ALIGN_CENTER);
            contentH = y + 80;
            return;
        }
        String title = detail.optString("title", "");
        String content = detail.optString("content", "");
        int likes = detail.optInt("likes", 0);
        JSONObject author = detail.optJSONObject("author");
        String name = author == null ? "?" : author.optString("username", "?");

        float hh = 92;
        Theme.round(c, x, y, ww, hh, 10, Theme.CARD, Theme.LINE_SOFT, 1);
        Theme.wrap(c, title, x + 12, y + 24, ww - 24, 13, true, Theme.TEXT, 18, 2);
        Theme.text(c, name + " · 赞 " + likes, x + 12, y + hh - 14, 9.5f, Theme.MUTED, Theme.ALIGN_LEFT);
        Theme.text(c, "♡ 赞", x + ww - 12, y + hh - 14, 10, Theme.GREEN, Theme.ALIGN_RIGHT);
        hits.add("detaillike:" + detailId, x + ww - 60, y + hh - 28, 60, 24);
        y += hh + 8;

        if (!content.isEmpty()) {
            float bw2 = 20 + Theme.wrapHeight(content, ww - 24, 11, false, 17, 0) + 16;
            Theme.round(c, x, y, ww, bw2, 10, Theme.CARD, Theme.LINE_SOFT, 1);
            Theme.wrap(c, content, x + 12, y + 22, ww - 24, 11, false, Theme.TEXT, 17, 0);
            y += bw2 + 8;
        }

        Theme.text(c, "评论", x + 2, y + 18, 12, true, Theme.TEXT, Theme.ALIGN_LEFT);
        y += 30;
        JSONArray cs = detail.optJSONArray("comments");
        if (cs == null || cs.length() == 0) {
            Theme.text(c, "还没有评论", x + 2, y + 12, 10.5f, Theme.MUTED, Theme.ALIGN_LEFT);
            y += 28;
        } else {
            for (int i = 0; i < cs.length(); i++) {
                JSONObject cm = cs.optJSONObject(i);
                if (cm == null) continue;
                JSONObject ca = cm.optJSONObject("author");
                String cn = ca == null ? "?" : ca.optString("username", "?");
                String body = cm.optString("content", "");
                float chh = 40 + Theme.wrapHeight(body, ww - 20, 10.5f, false, 16, 3);
                Theme.round(c, x, y, ww, chh, 8, Theme.CARD2);
                Theme.text(c, cn, x + 10, y + 16, 10, true, Theme.BLUE, Theme.ALIGN_LEFT);
                Theme.wrap(c, body, x + 10, y + 32, ww - 20, 10.5f, false, Theme.TEXT, 16, 3);
                y += chh + 6;
            }
        }

        y += 6;
        Theme.round(c, x, y, ww, 40, 9, Theme.CARD2, Theme.LINE, 1);
        Theme.text(c, "写评论…", x + 12, y + 25, 10.5f, Theme.MUTED, Theme.ALIGN_LEFT);
        hits.add("comment", x, y, ww, 40);
        y += 50;
        contentH = y;
    }

    // ------------------------------------------------------------------ 交互
    private void button(Canvas c, String id, float x, float y, float w, float h, String label,
                        boolean primary) {
        Theme.round(c, x, y, w, h, 9, primary ? 0xFF1D3A32 : Theme.CARD2,
                primary ? Theme.GREEN : Theme.LINE, 1);
        Theme.text(c, label, x + w / 2, y + h / 2 + 4.5f, 11.5f, true,
                primary ? Theme.GREEN : Theme.DIM, Theme.ALIGN_CENTER);
        hits.add(id, x, y, w, h);
    }

    private static int parseColor(String hex, int fallback) {
        if (hex == null || hex.isEmpty()) return fallback;
        try {
            return Color.parseColor(hex);
        } catch (Exception e) {
            return fallback;
        }
    }

    private String loginName = "";
    private String loginPass = "";

    @Override
    protected String onAction(String id) {
        if (id.startsWith("open:")) {
            detailId = Integer.parseInt(id.substring(5));
            detail = null;
            loading = true;
            app.net.get("/api/posts/" + detailId, false, (data, err) -> {
                loading = false;
                if (err != null) {
                    error = err;
                    toast(err);
                    return;
                }
                detail = data;
            });
            scroll = 0;
            return null;
        }
        if ("detailback".equals(id)) {
            detailId = 0;
            detail = null;
            scroll = 0;
            return null;
        }
        if (id.startsWith("detaillike:")) {
            int pid = Integer.parseInt(id.substring(11));
            app.net.post("/api/posts/" + pid + "/like", null, true, (data, err) -> {
                if (err != null) {
                    toast(err);
                    return;
                }
                toast(data.optBoolean("liked") ? "已点赞" : "已取消赞");
                openDetailSilently(pid);
            });
            return null;
        }
        if (id.startsWith("like:")) {
            if (!app.net.loggedIn()) return "先登录才能点赞";
            int pid = Integer.parseInt(id.substring(5));
            app.net.post("/api/posts/" + pid + "/like", null, true, (data, err) -> {
                if (err != null) {
                    toast(err);
                    return;
                }
                toast(data.optBoolean("liked") ? "已点赞" : "已取消赞");
                loadPosts();
            });
            return null;
        }
        if (id.startsWith("color:")) {
            int i = Integer.parseInt(id.substring(6));
            saveProfile("color", PALETTE[i]);
            return null;
        }
        switch (id) {
            case "base":
                askText("服务器地址", "https://zhaijinye.qd.je", app.net.base, 120, false, text -> {
                    if (text == null || text.trim().isEmpty()) return;
                    app.net.base = Net.trimBase(text);
                    app.saveSession();
                    loadPosts();
                    toast("服务器已切到 " + app.net.base);
                });
                return null;
            case "user":
                askText("用户名", "2–20 个字符", loginName, 20, false, text -> {
                    if (text != null) loginName = text.trim();
                });
                return null;
            case "pass":
                askText("密码", "至少 6 位", loginPass, 32, false, text -> {
                    if (text != null) loginPass = text;
                });
                return null;
            case "login":
                doAuth(false);
                return null;
            case "register":
                doAuth(true);
                return null;
            case "logout":
                app.net.logout();
                app.saveSession();
                me = null;
                return "已退出登录";
            case "refresh":
                loadPosts();
                return null;
            case "title":
                askText("称号", "最多 8 个字", me == null ? "" : me.optString("title", ""), 8, false,
                        text -> saveProfile("title", text == null ? "" : text.trim()));
                return null;
            case "bio":
                askText("签名", "最多 40 个字", me == null ? "" : me.optString("bio", ""), 40, false,
                        text -> saveProfile("bio", text == null ? "" : text.trim()));
                return null;
            case "postTitle":
                askText("帖子标题", "例如：这个摇杆漂移了怎么办", draftTitle, 60, false,
                        text -> draftTitle = text == null ? "" : text.trim());
                return null;
            case "postBody":
                askText("正文", "说点什么…", draftBody, 800, true,
                        text -> draftBody = text == null ? "" : text.trim());
                return null;
            case "publish":
                publish();
                return null;
            case "comment":
                if (detailId == 0) return null;
                askText("写评论", "最多 200 字", "", 200, true, text -> {
                    if (text == null || text.trim().isEmpty()) return;
                    app.net.post("/api/posts/" + detailId + "/comments",
                            jsonOf("content", text.trim()), true, (data, err) -> {
                                if (err != null) {
                                    toast(err);
                                    return;
                                }
                                toast("评论已发布");
                                openDetailSilently(detailId);
                            });
                });
                return null;
            default:
                return null;
        }
    }

    private void openDetailSilently(int pid) {
        app.net.get("/api/posts/" + pid, false, (data, err) -> {
            if (err == null) detail = data;
        });
    }

    private void doAuth(boolean register) {
        if (loginName.isEmpty()) {
            toast("先填用户名");
            return;
        }
        if (loginPass.length() < 6) {
            toast("密码至少 6 位");
            return;
        }
        loading = true;
        String path = register ? "/api/register" : "/api/login";
        app.net.post(path, jsonOf2("username", loginName, "password", loginPass), false, (data, err) -> {
            loading = false;
            if (err != null) {
                error = err;
                toast(err);
                return;
            }
            app.net.token = data.optString("token", "");
            app.net.user = data.optJSONObject("user");
            me = app.net.user;
            app.saveSession();
            error = "";
            loadPosts();
            toast(register ? "注册成功，欢迎" : "登录成功");
        });
    }

    private void publish() {
        if (draftTitle.isEmpty()) {
            toast("先写个标题");
            return;
        }
        app.net.post("/api/posts", jsonOf2("title", draftTitle, "content", draftBody), true, (data, err) -> {
            if (err != null) {
                toast(err);
                return;
            }
            draftTitle = "";
            draftBody = "";
            toast("已发布");
            loadPosts();
        });
    }

    private void saveProfile(String key, String value) {
        if (!app.net.loggedIn()) {
            toast("先登录");
            return;
        }
        app.net.patch("/api/me", jsonOf(key, value), true, (data, err) -> {
            if (err != null) {
                toast(err);
                return;
            }
            me = data;
            app.net.user = data;
            app.saveSession();
            toast("已保存");
        });
    }

    private static JSONObject jsonOf(String k, String v) {
        JSONObject o = new JSONObject();
        try {
            o.put(k, v);
        } catch (Exception ignored) {
        }
        return o;
    }

    private static JSONObject jsonOf2(String k1, String v1, String k2, String v2) {
        JSONObject o = jsonOf(k1, v1);
        try {
            o.put(k2, v2);
        } catch (Exception ignored) {
        }
        return o;
    }

    static String timeText(long epochSeconds) {
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm", Locale.US);
        return f.format(new Date(epochSeconds * 1000L));
    }
}
