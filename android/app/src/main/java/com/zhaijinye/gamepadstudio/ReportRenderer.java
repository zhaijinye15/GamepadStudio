package com.zhaijinye.gamepadstudio;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 把测评结果画成一张竖版长图（1080 宽），存进相册，可以直接发给别人。
 */
public class ReportRenderer {

    private static final int BG = 0xFF0E1116;
    private static final int CARD = 0xFF161B22;
    private static final int BORDER = 0xFF232A35;
    private static final int TEXT = 0xFFE6EDF3;
    private static final int MUT = 0xFF8B95A5;
    private static final int GREEN = 0xFF2EE59D;
    private static final int WARN = 0xFFF5A524;
    private static final int DANGER = 0xFFF4506A;

    private static final int W = 1080;

    public static String saveToGallery(Context ctx, Checkup s) throws Exception {
        Bitmap bmp = render(s);
        String name = "gamepad-report-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".png";

        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/手柄测评");
            Uri uri = ctx.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new Exception("无法写入相册");
            OutputStream os = ctx.getContentResolver().openOutputStream(uri);
            if (os == null) throw new Exception("无法写入相册");
            bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
            os.flush();
            os.close();
            return Environment.DIRECTORY_PICTURES + "/手柄测评/" + name;
        }

        File dir = new File(ctx.getExternalFilesDir(null), "reports");
        if (!dir.exists()) dir.mkdirs();
        File f = new File(dir, name);
        FileOutputStream fos = new FileOutputStream(f);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        fos.flush();
        fos.close();
        return f.getAbsolutePath();
    }

    public static Bitmap render(Checkup s) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint ps = new Paint(Paint.ANTI_ALIAS_FLAG);
        ps.setStyle(Paint.Style.STROKE);
        Paint pf = new Paint(Paint.ANTI_ALIAS_FLAG);

        float pad = 72;
        float w = W - pad * 2;

        // 先量一遍高度
        List<String> defectLines = new ArrayList<>();
        p.setTextSize(28);
        p.setTypeface(Typeface.DEFAULT);
        for (String d : s.defects) defectLines.addAll(wrap(d, w - 40, p));

        Bitmap big = Bitmap.createBitmap(W, 2400, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(big);
        c.drawColor(BG);

        float y = pad;

        // 标题
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(52);
        p.setColor(TEXT);
        c.drawText("手柄测评报告", pad, y + 52, p);

        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(26);
        p.setColor(MUT);
        String date = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());
        c.drawText(date, pad, y + 96, p);
        y += 132;

        // 设备 / 用时
        p.setTextSize(26);
        p.setColor(MUT);
        String dev = s.deviceName.isEmpty() ? "未知手柄" : s.deviceName;
        c.drawText("手柄：" + dev + "    用时 " + Math.round(s.totalTime) + " 秒", pad, y, p);
        y += 34;

        // 评分卡
        float cardH = 300;
        pf.setColor(CARD);
        c.drawRoundRect(pad, y, pad + w, y + cardH, 28, 28, pf);
        ps.setColor(BORDER);
        ps.setStrokeWidth(2);
        c.drawRoundRect(pad, y, pad + w, y + cardH, 28, 28, ps);

        int color = s.score >= 85 ? GREEN : (s.score >= 72 ? WARN : DANGER);
        float rr = 96;
        float cx = pad + 60 + rr;
        float cy = y + cardH / 2f;
        RectF ring = new RectF(cx - rr, cy - rr, cx + rr, cy + rr);
        ps.setStrokeWidth(16);
        ps.setColor(0xFF1B222B);
        c.drawArc(ring, 0, 360, false, ps);
        ps.setColor(color);
        c.drawArc(ring, -90, 360f * s.score / 100f, false, ps);
        ps.setStrokeWidth(2);

        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(86);
        p.setColor(TEXT);
        String sc = String.valueOf(s.score);
        c.drawText(sc, cx - p.measureText(sc) / 2f, cy + 26, p);
        p.setTextSize(24);
        p.setColor(MUT);
        c.drawText("分", cx - p.measureText("分") / 2f, cy + 66, p);

        float tx = pad + 60 + rr * 2 + 56;
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(64);
        p.setColor(color);
        c.drawText(s.grade, tx, cy - 18, p);
        p.setTextSize(30);
        c.drawText("级", tx + p.measureText(s.grade) + 10, cy - 18, p);

        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(26);
        p.setColor(MUT);
        List<String> note = wrap(s.gradeNote, pad + w - tx - 24, p);
        float ny = cy + 24;
        for (String line : note) {
            c.drawText(line, tx, ny, p);
            ny += 34;
        }

        y += cardH + 48;

        // 分项
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(32);
        p.setColor(TEXT);
        c.drawText("分项得分", pad, y, p);
        y += 40;

        for (int i = 0; i < 4; i++) {
            p.setTypeface(Typeface.DEFAULT);
            p.setTextSize(28);
            p.setColor(TEXT);
            c.drawText(s.partNames[i], pad, y + 26, p);

            String val = String.format(Locale.US, "%.0f / %.0f", s.partScores[i], s.partMax[i]);
            p.setColor(MUT);
            c.drawText(val, pad + w - p.measureText(val), y + 26, p);

            float bt = y + 40;
            pf.setColor(0xFF1B222B);
            c.drawRoundRect(pad, bt, pad + w, bt + 12, 6, 6, pf);
            float pct = Math.min(1f, s.partScores[i] / s.partMax[i]);
            pf.setColor(pct >= 0.85f ? GREEN : (pct >= 0.6f ? WARN : DANGER));
            if (pct > 0.01f) c.drawRoundRect(pad, bt, pad + w * pct, bt + 12, 6, 6, pf);
            y += 88;
        }

        y += 8;

        // 结论
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(32);
        p.setColor(TEXT);
        c.drawText("体检结论", pad, y, p);
        y += 44;

        boolean clean = s.defects.size() == 1 && s.defects.get(0).startsWith("没有发现");
        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(28);
        p.setColor(clean ? GREEN : 0xFFD2DAE5);
        int idx = 0;
        for (String d : s.defects) {
            for (String line : wrap(d, w - 40, p)) {
                String text = (idx == 0 ? "· " : "   ") + line;
                c.drawText(text, pad, y, p);
                y += 44;
                idx++;
            }
            idx = 0;
            y += 6;
        }

        y += 24;
        p.setTextSize(24);
        p.setColor(0xFF566070);
        String foot = "Gamepad Studio · 手柄测评 · 手机版 v1.0";
        c.drawText(foot, pad, y, p);
        p.setColor(0xFF3A4453);
        String foot2 = "zhaijinye.qd.je";
        c.drawText(foot2, pad + w - p.measureText(foot2), y, p);

        int bottom = (int) Math.min(2400, y + 48);
        Bitmap out = Bitmap.createBitmap(big, 0, 0, W, bottom);
        if (out != big) big.recycle();
        return out;
    }

    private static List<String> wrap(String text, float maxW, Paint paint) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            line.append(ch);
            if (paint.measureText(line.toString()) > maxW) {
                line.deleteCharAt(line.length() - 1);
                out.add(line.toString());
                line = new StringBuilder();
                line.append(ch);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }
}
