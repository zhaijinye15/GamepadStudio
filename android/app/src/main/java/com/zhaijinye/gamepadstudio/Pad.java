package com.zhaijinye.gamepadstudio;

import android.os.Build;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Android 手柄输入模型：把 KeyEvent / MotionEvent 归一化成和桌面版一致的语义按键与轴。
 * 语义键名与桌面 core/model.py 的 SEMANTIC_* 保持一致，评分与映射逻辑可直接复用。
 */
public class Pad {

    public static final String[] BUTTONS = {
            "a", "b", "x", "y", "lb", "rb", "lt", "rt",
            "up", "down", "left", "right", "back", "start", "guide", "l3", "r3"
    };

    public static final String[] BUTTON_LABELS = {
            "A", "B", "X", "Y", "LB / L1", "RB / R1", "LT / L2", "RT / R2",
            "↑", "↓", "←", "→", "Back / View", "Start / Menu", "Guide", "L3", "R3"
    };

    public static String label(String name) {
        for (int i = 0; i < BUTTONS.length; i++) {
            if (BUTTONS[i].equals(name)) return BUTTON_LABELS[i];
        }
        return name == null ? "" : name.toUpperCase(Locale.US);
    }

    /** 语义按键 -> Android KeyCode */
    public static int keyCode(String name) {
        switch (name) {
            case "a": return KeyEvent.KEYCODE_BUTTON_A;
            case "b": return KeyEvent.KEYCODE_BUTTON_B;
            case "x": return KeyEvent.KEYCODE_BUTTON_X;
            case "y": return KeyEvent.KEYCODE_BUTTON_Y;
            case "lb": return KeyEvent.KEYCODE_BUTTON_L1;
            case "rb": return KeyEvent.KEYCODE_BUTTON_R1;
            case "lt": return KeyEvent.KEYCODE_BUTTON_L2;
            case "rt": return KeyEvent.KEYCODE_BUTTON_R2;
            case "l3": return KeyEvent.KEYCODE_BUTTON_THUMBL;
            case "r3": return KeyEvent.KEYCODE_BUTTON_THUMBR;
            case "start": return KeyEvent.KEYCODE_BUTTON_START;
            case "back": return KeyEvent.KEYCODE_BUTTON_SELECT;
            case "guide": return KeyEvent.KEYCODE_BUTTON_MODE;
            case "up": return KeyEvent.KEYCODE_DPAD_UP;
            case "down": return KeyEvent.KEYCODE_DPAD_DOWN;
            case "left": return KeyEvent.KEYCODE_DPAD_LEFT;
            case "right": return KeyEvent.KEYCODE_DPAD_RIGHT;
            default: return -1;
        }
    }

    // ------------------------------------------------------------------ 状态
    public final Set<String> pressed = new LinkedHashSet<>();
    public final Map<String, Float> axes = new LinkedHashMap<>();
    /** 原始轴值（用于原始通道面板） */
    public final float[] rawAxes = new float[8];
    /** 最近一次输入事件的 nanoTime */
    public long lastEventAt = 0L;
    public long eventCount = 0;

    public String deviceName = "";
    public String deviceDesc = "";
    public boolean connected = false;

    public Pad() {
        axes.put("lx", 0f);
        axes.put("ly", 0f);
        axes.put("rx", 0f);
        axes.put("ry", 0f);
        axes.put("lt", 0f);
        axes.put("rt", 0f);
    }

    public boolean isDown(String name) {
        return pressed.contains(name);
    }

    public float axis(String name) {
        Float v = axes.get(name);
        return v == null ? 0f : v;
    }

    public boolean anyActivity() {
        if (!pressed.isEmpty()) return true;
        for (float v : axes.values()) if (Math.abs(v) > 0.02f) return true;
        return false;
    }

    public void reset() {
        pressed.clear();
        for (String k : axes.keySet()) axes.put(k, 0f);
        for (int i = 0; i < rawAxes.length; i++) rawAxes[i] = 0f;
    }

    // ------------------------------------------------------------------ 事件
    /** 返回 true 表示这个事件被手柄界面消费（不往下传给系统） */
    public boolean handleKey(KeyEvent e) {
        InputDevice dev = e.getDevice();
        if (dev == null || !isJoystick(dev)) return false;
        refreshDevice(dev);
        String semantic = null;
        for (String name : BUTTONS) {
            if (keyCode(name) == e.getKeyCode()) {
                semantic = name;
                break;
            }
        }
        if (semantic == null) return false;
        int action = e.getAction();
        if (action == KeyEvent.ACTION_DOWN) {
            pressed.add(semantic);
            if ("lt".equals(semantic)) axes.put("lt", 1f);
            if ("rt".equals(semantic)) axes.put("rt", 1f);
        } else if (action == KeyEvent.ACTION_UP) {
            pressed.remove(semantic);
            if ("lt".equals(semantic)) axes.put("lt", 0f);
            if ("rt".equals(semantic)) axes.put("rt", 0f);
        }
        touch();
        return true;
    }

    public boolean handleMotion(MotionEvent e) {
        InputDevice dev = e.getDevice();
        if (dev == null || !isJoystick(dev)) return false;
        refreshDevice(dev);
        float lx = value(e, MotionEvent.AXIS_X);
        float ly = value(e, MotionEvent.AXIS_Y);
        float rx = value(e, MotionEvent.AXIS_Z);
        float ry = value(e, MotionEvent.AXIS_RZ);
        if (Math.abs(rx) < 0.001f && Math.abs(ry) < 0.001f && dev.getMotionRange(MotionEvent.AXIS_RX) != null) {
            rx = value(e, MotionEvent.AXIS_RX);
            ry = value(e, MotionEvent.AXIS_RY);
        }
        float lt = value(e, MotionEvent.AXIS_LTRIGGER);
        float rt = value(e, MotionEvent.AXIS_RTRIGGER);
        if (lt <= 0.001f && rt <= 0.001f) {
            float gas = value(e, MotionEvent.AXIS_GAS);
            float brake = value(e, MotionEvent.AXIS_BRAKE);
            if (gas > 0.001f || brake > 0.001f) {
                rt = clamp01(gas);
                lt = clamp01(brake);
            }
        }
        // 十字键走 hat 轴
        float hatX = value(e, MotionEvent.AXIS_HAT_X);
        float hatY = value(e, MotionEvent.AXIS_HAT_Y);
        applyHat(hatX, hatY);

        axes.put("lx", clamp(lx, -1f, 1f));
        axes.put("ly", clamp(ly, -1f, 1f));
        axes.put("rx", clamp(rx, -1f, 1f));
        axes.put("ry", clamp(ry, -1f, 1f));
        axes.put("lt", clamp01(lt));
        axes.put("rt", clamp01(rt));

        rawAxes[0] = e.getAxisValue(MotionEvent.AXIS_X);
        rawAxes[1] = e.getAxisValue(MotionEvent.AXIS_Y);
        rawAxes[2] = e.getAxisValue(MotionEvent.AXIS_Z);
        rawAxes[3] = e.getAxisValue(MotionEvent.AXIS_RZ);
        rawAxes[4] = e.getAxisValue(MotionEvent.AXIS_LTRIGGER);
        rawAxes[5] = e.getAxisValue(MotionEvent.AXIS_RTRIGGER);
        rawAxes[6] = hatX;
        rawAxes[7] = hatY;
        touch();
        return true;
    }

    private void applyHat(float hatX, float hatY) {
        String[] names = {"up", "down", "left", "right"};
        for (String n : names) pressed.remove(n);
        if (hatY < -0.5f) pressed.add("up");
        if (hatY > 0.5f) pressed.add("down");
        if (hatX < -0.5f) pressed.add("left");
        if (hatX > 0.5f) pressed.add("right");
    }

    private void touch() {
        lastEventAt = System.nanoTime();
        eventCount++;
    }

    private static float value(MotionEvent e, int axis) {
        return e.getAxisValue(axis);
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static float clamp01(float v) {
        return clamp(v, 0f, 1f);
    }

    public static boolean isJoystick(InputDevice dev) {
        int sources = dev.getSources();
        return (sources & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                || (sources & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (sources & InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD;
    }

    public void refreshDevice(InputDevice dev) {
        connected = true;
        deviceName = dev.getName() == null ? "未命名手柄" : dev.getName();
        String transport = "Android";
        if (Build.VERSION.SDK_INT >= 23) {
            int vid = dev.getVendorId();
            int pid = dev.getProductId();
            if (vid > 0 || pid > 0) {
                transport = String.format(Locale.US, "VID %04X / PID %04X", vid, pid);
            }
        }
        deviceDesc = transport + " · " + describeSources(dev);
    }

    private static String describeSources(InputDevice dev) {
        int s = dev.getSources();
        StringBuilder sb = new StringBuilder();
        if ((s & InputDevice.SOURCE_GAMEPAD) != 0) sb.append("GAMEPAD");
        else if ((s & InputDevice.SOURCE_JOYSTICK) != 0) sb.append("JOYSTICK");
        else if ((s & InputDevice.SOURCE_DPAD) != 0) sb.append("DPAD");
        else sb.append("未知设备");
        return sb.toString();
    }

    /** 扫描当前已连接的手柄，返回第一个；没有则返回 null */
    public static InputDevice firstGamepad() {
        int[] ids = InputDevice.getDeviceIds();
        for (int id : ids) {
            InputDevice dev = InputDevice.getDevice(id);
            if (dev != null && isJoystick(dev)) return dev;
        }
        return null;
    }

    // ------------------------------------------------------------------ 校准后的轴
    public float[] processed(Calib.Device cal) {
        float[] left = cal.left.process(axis("lx"), axis("ly"));
        float[] right = cal.right.process(axis("rx"), axis("ry"));
        return new float[]{left[0], left[1], right[0], right[1],
                cal.lt.process(axis("lt")), cal.rt.process(axis("rt"))};
    }
}
