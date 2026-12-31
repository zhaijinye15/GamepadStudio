package com.zhaijinye.gamepadstudio;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 社区接口客户端：与桌面版 core/community.py 使用同一套 /api/* 端点。
 * 所有请求在后台线程跑，回调统一回到主线程。
 */
public class Net {

    public static final String DEFAULT_BASE = "https://zhaijinye.qd.je";

    public interface Cb {
        void onDone(JSONObject data, String error);
    }

    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private final Handler ui = new Handler(Looper.getMainLooper());

    public String base = DEFAULT_BASE;
    public String token = "";
    public JSONObject user = null;

    public boolean loggedIn() {
        return token != null && !token.isEmpty();
    }

    public void logout() {
        token = "";
        user = null;
    }

    public void get(String path, boolean auth, Cb cb) {
        request("GET", path, null, auth, cb);
    }

    public void post(String path, JSONObject body, boolean auth, Cb cb) {
        request("POST", path, body == null ? new JSONObject() : body, auth, cb);
    }

    public void patch(String path, JSONObject body, boolean auth, Cb cb) {
        request("PATCH", path, body == null ? new JSONObject() : body, auth, cb);
    }

    private void request(final String method, final String path, final JSONObject body,
                         final boolean auth, final Cb cb) {
        POOL.execute(() -> {
            JSONObject out = null;
            String err = null;
            HttpURLConnection conn = null;
            try {
                URL url = new URL(trimBase(base) + path);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod(method);
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(12000);
                conn.setRequestProperty("Accept", "application/json");
                if (auth) conn.setRequestProperty("Authorization", "Bearer " + token);
                if (body != null) {
                    byte[] raw = body.toString().getBytes(StandardCharsets.UTF_8);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/json");
                    conn.setFixedLengthStreamingMode(raw.length);
                    try (OutputStream os = conn.getOutputStream()) {
                        os.write(raw);
                    }
                }
                int code = conn.getResponseCode();
                String text = read(code >= 400 ? conn.getErrorStream() : conn.getInputStream());
                if (code >= 200 && code < 300) {
                    out = text == null || text.isEmpty() ? new JSONObject() : new JSONObject(text);
                } else {
                    err = extractError(text, code);
                }
            } catch (Exception e) {
                err = friendly(e);
            } finally {
                if (conn != null) conn.disconnect();
            }
            final JSONObject fOut = out;
            final String fErr = err;
            ui.post(() -> cb.onDone(fOut, fErr));
        });
    }

    private static String friendly(Exception e) {
        String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        if (msg.contains("Certificate") || msg.contains("SSL")) return "证书校验失败，检查服务器地址";
        if (msg.contains("Unable to resolve host") || msg.contains("UnknownHost")) return "域名解析失败，检查网络或地址";
        if (msg.contains("timed out") || msg.contains("timeout")) return "连接超时，服务器可能没在运行";
        if (msg.contains("refused")) return "连接被拒绝，服务器可能没在运行";
        return "网络错误：" + msg;
    }

    private static String extractError(String text, int code) {
        if (text != null && text.trim().startsWith("{")) {
            try {
                JSONObject o = new JSONObject(text);
                if (o.has("detail")) return String.valueOf(o.get("detail"));
                if (o.has("error")) return String.valueOf(o.get("error"));
            } catch (Exception ignored) {
            }
        }
        return "HTTP " + code;
    }

    private static String read(InputStream in) {
        if (in == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
        } catch (Exception ignored) {
        }
        return sb.toString();
    }

    public static String trimBase(String s) {
        if (s == null) return DEFAULT_BASE;
        String out = s.trim();
        while (out.endsWith("/")) out = out.substring(0, out.length() - 1);
        if (!out.startsWith("http")) out = "https://" + out;
        return out;
    }
}
