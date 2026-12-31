package com.zhaijinye.gamepadstudio;

import android.graphics.Canvas;
import android.os.Build;

import org.json.JSONObject;

import java.util.Locale;

/** 关于：版本、功能清单、运行环境自检与服务器连通检查（对应桌面 about）。 */
public class AboutScreen extends Screen {

    private String health = "";
    private boolean checking = false;

    @Override
    public String key() {
        return "about";
    }

    @Override
    public String title() {
        return "关于";
    }

    @Override
    public void draw(Canvas c) {
        beginFrame();
        float p = 12;
        float x = p;
        float ww = w - p * 2;
        float y = 10 - scroll;

        float h0 = 92;
        float[] inner = Theme.card(c, x, y, ww, h0, null, null);
        Theme.text(c, "手柄工作室", inner[0], inner[1] + 22, 20, true, Theme.TEXT, Theme.ALIGN_LEFT);
        Theme.text(c, "2.0.0 · Android 手柄测试与映射", inner[0], inner[1] + 42, 10.5f, Theme.DIM,
                Theme.ALIGN_LEFT);
        Theme.text(c, "电脑版 1.4.0 的十个页面都搬过来了，手机能做的手柄调试一条龙",
                inner[0], inner[1] + 60, 9.5f, Theme.MUTED, Theme.ALIGN_LEFT);

        // ---------------------------------------------------------- 功能一览
        y += h0 + 10;
        String[] features = {
                "测试台：按键、摇杆、扳机、原始通道实时显示",
                "手柄测评：三步体检 + 100 分制打分 + 报告长图",
                "游戏：列出手机里已安装的应用，点一下直接启动",
                "社区：注册登录、发帖、点赞、评论",
                "校准：摇杆零点行程、死区、漂移、曲线、扳机端点",
                "3D：可拖动旋转的手柄模型，按键实时高亮",
                "映射：编辑方案并导出，电脑版读取同一份文件",
                "统计：轮询频率、P99、抖动、卡顿次数，可导出 CSV",
                "震动：预设波形、强度、时长与包络",
        };
        float fh = 30 + features.length * 26;
        inner = Theme.card(c, x, y, ww, fh, "功能一览", "与桌面版一一对应");
        for (int i = 0; i < features.length; i++) {
            Theme.text(c, "·", inner[0], inner[1] + 12 + i * 26, 11, Theme.GREEN, Theme.ALIGN_LEFT);
            Theme.text(c, Theme.ellipsize(features[i], 10.5f, false, inner[2] - 14),
                    inner[0] + 10, inner[1] + 12 + i * 26, 10.5f, Theme.DIM, Theme.ALIGN_LEFT);
        }

        // ---------------------------------------------------------- 环境自检
        y += fh + 10;
        float eh = 40 + 6 * 24 + 62;
        inner = Theme.card(c, x, y, ww, eh, "运行环境自检", "缺失项会影响对应功能");
        String[][] rows = {
                {"系统版本", "Android " + Build.VERSION.RELEASE + "（API " + Build.VERSION.SDK_INT + "）"},
                {"设备型号", Build.MANUFACTURER + " " + Build.MODEL},
                {"CPU 架构", Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "未知"},
                {"手柄连接", app.pad.connected ? app.pad.deviceName : "未连接"},
                {"手柄震动", Build.VERSION.SDK_INT >= 31 ? "可用（Android 12+）" : "不可用（系统过低）"},
                {"按键注入", "不可用（Android 限制，需 root/无障碍）"},
        };
        for (int i = 0; i < rows.length; i++) {
            Theme.text(c, rows[i][0], inner[0], inner[1] + 12 + i * 24, 10, Theme.MUTED,
                    Theme.ALIGN_LEFT);
            Theme.text(c, Theme.ellipsize(rows[i][1], 10, false, inner[2] - 76), inner[0] + 76,
                    inner[1] + 12 + i * 24, 10, Theme.DIM, Theme.ALIGN_LEFT);
        }
        float by = inner[1] + 6 * 24 + 6;
        Theme.round(c, inner[0], by, inner[2], 32, 8, Theme.CARD2, Theme.LINE, 1);
        Theme.text(c, checking ? "检测中…" : "检测社区服务器", inner[0] + inner[2] / 2, by + 21,
                10.5f, true, Theme.GREEN, Theme.ALIGN_CENTER);
        hits.add("health", inner[0], by, inner[2], 32);
        if (!health.isEmpty()) {
            Theme.text(c, Theme.ellipsize(health, 9.5f, false, inner[2]), inner[0], by + 46, 9.5f,
                    Theme.MUTED, Theme.ALIGN_LEFT);
        }

        // ---------------------------------------------------------- 目录与组件
        y += eh + 10;
        float dh = 96;
        inner = Theme.card(c, x, y, ww, dh, "数据与导出", "所有导出文件都在「下载」目录");
        Theme.text(c, "· 测评报告长图：相册 / 手柄测评", inner[0], inner[1] + 14, 10, Theme.DIM,
                Theme.ALIGN_LEFT);
        Theme.text(c, "· 轮询 CSV：下载 / gamepad-poll-*.csv", inner[0], inner[1] + 34, 10,
                Theme.DIM, Theme.ALIGN_LEFT);
        Theme.text(c, "· 映射方案：下载 / gamepad-mapping-*.txt", inner[0], inner[1] + 54, 10,
                Theme.DIM, Theme.ALIGN_LEFT);

        y += dh + 10;
        float sh = 78;
        inner = Theme.card(c, x, y, ww, sh, "开源组件", null);
        Theme.text(c, "Android SDK 原生绘制（Canvas），无第三方依赖", inner[0], inner[1] + 14,
                10, Theme.DIM, Theme.ALIGN_LEFT);
        Theme.text(c, "协议参考：桌面版 core/model.py 的语义按键与评分口径", inner[0],
                inner[1] + 34, 10, Theme.DIM, Theme.ALIGN_LEFT);

        y += sh + 20;
        Theme.text(c, String.format(Locale.US, "构建 %s · 为手机的横竖屏手感重排过布局",
                Build.VERSION.SDK_INT >= 30 ? "v2" : "v2"), x, y + 12, 9.5f, Theme.MUTED,
                Theme.ALIGN_LEFT);

        contentH = y + 30;
        endFrame();
    }

    @Override
    protected String onAction(String id) {
        if ("health".equals(id)) {
            checking = true;
            health = "";
            app.net.get("/api/health", false, (data, err) -> {
                checking = false;
                if (err != null) {
                    health = "检测失败：" + err;
                    return;
                }
                JSONObject d = data;
                health = "服务在线 · 注册用户 " + d.optInt("users", 0) + " 人 · "
                        + app.net.base;
            });
            return null;
        }
        return null;
    }
}
