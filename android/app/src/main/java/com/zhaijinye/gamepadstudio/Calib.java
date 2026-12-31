package com.zhaijinye.gamepadstudio;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 摇杆 / 扳机校准：中心、行程、死区、漂移过滤、响应曲线。
 * 对应桌面版 core/calibration.py，纯 Java 无 Android 依赖，持久化用 key=value 文本
 * （比 JSON 更好解析，也方便导出后手改）。
 */
public class Calib {

    public static final String[] CURVE_KEYS = {"linear", "ease_in", "ease_out", "expo", "s_curve"};
    public static final String[] CURVE_LABELS = {"线性", "缓入（起手更细腻）", "缓出（起手更灵敏）", "指数", "S 曲线"};

    private Calib() {
    }

    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static float applyCurve(float value, String kind, float power) {
        float v = clamp(value, -1f, 1f);
        if (v == 0f || kind == null || kind.equals("linear")) return v;
        float sign = v > 0 ? 1f : -1f;
        float mag = Math.min(1f, Math.abs(v));
        float p = clamp(power, 1f, 4f);
        float out;
        switch (kind) {
            case "ease_in":
                out = (float) Math.pow(mag, p);
                break;
            case "ease_out":
                out = (float) (1.0 - Math.pow(1.0 - mag, p));
                break;
            case "expo":
                out = (float) Math.pow(mag, p * 1.8);
                break;
            case "s_curve":
                out = mag * mag * (3f - 2f * mag);
                break;
            default:
                out = mag;
        }
        return clamp(sign * out, -1f, 1f);
    }

    private static float[] radialDeadzone(float x, float y, float deadzone) {
        float mag = (float) Math.hypot(x, y);
        if (mag <= 0f) return new float[]{0f, 0f};
        if (deadzone <= 0f) return new float[]{x, y};
        if (mag <= deadzone) return new float[]{0f, 0f};
        float scale = Math.min(1f, (mag - deadzone) / (1f - deadzone)) / mag;
        return new float[]{x * scale, y * scale};
    }

    // ------------------------------------------------------------------ 摇杆
    public static class Stick {
        public float deadzone = 0.15f;
        public float drift = 0.02f;
        public String curve = "linear";
        public float power = 1.6f;
        public boolean invertX = false;
        public boolean invertY = true;
        public float centerX = 0f;
        public float centerY = 0f;
        public float spanX = 1f;
        public float spanY = 1f;
        public boolean calibrated = false;

        public void resetCalibration() {
            centerX = 0f;
            centerY = 0f;
            spanX = 1f;
            spanY = 1f;
            calibrated = false;
        }

        public void resetAll() {
            deadzone = 0.15f;
            drift = 0.02f;
            curve = "linear";
            power = 1.6f;
            invertX = false;
            invertY = true;
            resetCalibration();
        }

        public float[] process(float x, float y) {
            float nx = clamp((x - centerX) / Math.max(0.15f, spanX), -1f, 1f);
            float ny = clamp((y - centerY) / Math.max(0.15f, spanY), -1f, 1f);
            if (invertX) nx = -nx;
            if (invertY) ny = -ny;
            if (drift > 0f) {
                if (Math.abs(nx) < drift) nx = 0f;
                if (Math.abs(ny) < drift) ny = 0f;
            }
            float[] d = radialDeadzone(nx, ny, deadzone);
            return new float[]{applyCurve(d[0], curve, power), applyCurve(d[1], curve, power)};
        }

        public String curveLabel() {
            for (int i = 0; i < CURVE_KEYS.length; i++) {
                if (CURVE_KEYS[i].equals(curve)) return CURVE_LABELS[i];
            }
            return "线性";
        }

        public String toText(String prefix) {
            return String.format(Locale.US,
                    "%s.deadzone=%.4f\n%s.drift=%.4f\n%s.curve=%s\n%s.power=%.3f\n"
                            + "%s.ix=%d\n%s.iy=%d\n%s.cx=%.4f\n%s.cy=%.4f\n%s.sx=%.4f\n%s.sy=%.4f\n%s.cal=%d\n",
                    prefix, deadzone, prefix, drift, prefix, curve, prefix, power,
                    prefix, invertX ? 1 : 0, prefix, invertY ? 1 : 0,
                    prefix, centerX, prefix, centerY, prefix, spanX, prefix, spanY,
                    prefix, calibrated ? 1 : 0);
        }

        public void fromMap(Map<String, String> m, String p) {
            deadzone = num(m, p + ".deadzone", deadzone);
            drift = num(m, p + ".drift", drift);
            String c = m.get(p + ".curve");
            if (c != null) {
                for (String k : CURVE_KEYS) if (k.equals(c)) curve = c;
            }
            power = num(m, p + ".power", power);
            invertX = num(m, p + ".ix", invertX ? 1 : 0) > 0.5f;
            invertY = num(m, p + ".iy", invertY ? 1 : 0) > 0.5f;
            centerX = clamp(num(m, p + ".cx", centerX), -1f, 1f);
            centerY = clamp(num(m, p + ".cy", centerY), -1f, 1f);
            spanX = clamp(num(m, p + ".sx", spanX), 0.15f, 1f);
            spanY = clamp(num(m, p + ".sy", spanY), 0.15f, 1f);
            calibrated = num(m, p + ".cal", calibrated ? 1 : 0) > 0.5f;
        }
    }

    // ------------------------------------------------------------------ 扳机
    public static class Trigger {
        public float deadzone = 0.05f;
        public boolean invert = false;
        public float minRaw = 0f;
        public float maxRaw = 1f;
        public boolean calibrated = false;

        public void resetCalibration() {
            minRaw = 0f;
            maxRaw = 1f;
            calibrated = false;
        }

        public float process(float value) {
            float raw = clamp(value, 0f, 1f);
            float span = Math.max(0.2f, maxRaw - minRaw);
            float out = clamp((raw - minRaw) / span, 0f, 1f);
            if (invert) out = 1f - out;
            if (out < deadzone) return 0f;
            return clamp((out - deadzone) / (1f - deadzone), 0f, 1f);
        }

        public String toText(String prefix) {
            return String.format(Locale.US,
                    "%s.deadzone=%.4f\n%s.invert=%d\n%s.min=%.4f\n%s.max=%.4f\n%s.cal=%d\n",
                    prefix, deadzone, prefix, invert ? 1 : 0, prefix, minRaw, prefix, maxRaw,
                    prefix, calibrated ? 1 : 0);
        }

        public void fromMap(Map<String, String> m, String p) {
            deadzone = clamp(num(m, p + ".deadzone", deadzone), 0f, 0.9f);
            invert = num(m, p + ".invert", invert ? 1 : 0) > 0.5f;
            minRaw = clamp(num(m, p + ".min", minRaw), 0f, 1f);
            maxRaw = clamp(num(m, p + ".max", maxRaw), 0f, 1f);
            if (maxRaw - minRaw < 0.2f) {
                minRaw = 0f;
                maxRaw = 1f;
            }
            calibrated = num(m, p + ".cal", calibrated ? 1 : 0) > 0.5f;
        }
    }

    // ------------------------------------------------------------------ 整机
    public static class Device {
        public Stick left = new Stick();
        public Stick right = new Stick();
        public Trigger lt = new Trigger();
        public Trigger rt = new Trigger();

        public void reset() {
            left = new Stick();
            right = new Stick();
            lt = new Trigger();
            rt = new Trigger();
        }

        public Stick stick(boolean isRight) {
            return isRight ? right : left;
        }

        public Trigger trigger(boolean isRight) {
            return isRight ? rt : lt;
        }

        public String toText() {
            return left.toText("l") + right.toText("r") + lt.toText("lt") + rt.toText("rt");
        }

        public static Device fromText(String text) {
            Device d = new Device();
            if (text == null || text.isEmpty()) return d;
            Map<String, String> m = new HashMap<>();
            for (String line : text.split("\n")) {
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                m.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
            }
            d.left.fromMap(m, "l");
            d.right.fromMap(m, "r");
            d.lt.fromMap(m, "lt");
            d.rt.fromMap(m, "rt");
            return d;
        }
    }

    static float num(Map<String, String> m, String key, float def) {
        String v = m.get(key);
        if (v == null) return def;
        try {
            return Float.parseFloat(v);
        } catch (Exception e) {
            return def;
        }
    }
}
