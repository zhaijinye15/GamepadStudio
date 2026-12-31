package com.zhaijinye.gamepadstudio;

import java.util.ArrayList;
import java.util.List;

/**
 * 按键映射方案：来源（手柄按键 / 轴）→ 动作（键盘键 / 组合键 / 不输出）。
 *
 * 手机端限制：Android 普通应用无法注入全局按键，所以输出目标只有
 * 「仅记录」和「键盘（导出用）」，界面会明确提示，不做假承诺。
 * 持久化用行文本（和校准一样，方便导出后自己改）。
 */
public class MapProfile {

    public static class Binding {
        public String source;
        public String action;

        public Binding(String source, String action) {
            this.source = source;
            this.action = action;
        }
    }

    public String name = "空白方案";
    public String target = "monitor";
    public float deadzone = 0.12f;
    public boolean invertLy = true;
    public boolean invertRy = true;
    public final List<Binding> bindings = new ArrayList<>();

    public static String targetLabel(String target) {
        switch (target == null ? "" : target) {
            case "keyboard": return "键盘（导出用）";
            case "none": return "不输出";
            default: return "仅记录";
        }
    }

    public static String describeSource(String source) {
        if (source == null) return "";
        if (source.startsWith("button:")) return "按键 " + Pad.label(source.substring(7));
        if (source.startsWith("axis:")) {
            String rest = source.substring(5);
            String key = rest.replace(":+", "").replace(":-", "");
            String dir = rest.endsWith(":+") ? " 正向" : rest.endsWith(":-") ? " 反向" : "";
            return "轴 " + key.toUpperCase() + dir;
        }
        return source;
    }

    public static String describeAction(String action) {
        if (action == null || action.isEmpty() || action.equals("none")) return "不输出";
        if (action.startsWith("keyboard:")) {
            return "键盘 " + action.substring(9);
        }
        return action;
    }

    public void add(String source, String action) {
        for (Binding b : bindings) {
            if (b.source.equals(source)) {
                b.action = action;
                return;
            }
        }
        bindings.add(new Binding(source, action));
    }

    public void removeSource(String source) {
        bindings.removeIf(b -> b.source.equals(source));
    }

    public String toText() {
        StringBuilder sb = new StringBuilder();
        sb.append("name=").append(name).append('\n');
        sb.append("target=").append(target).append('\n');
        sb.append("deadzone=").append(deadzone).append('\n');
        sb.append("invert=").append((invertLy ? "ly" : "")).append(invertRy ? ",ry" : "").append('\n');
        for (Binding b : bindings) {
            sb.append(b.source).append('=').append(b.action).append('\n');
        }
        return sb.toString();
    }

    public static MapProfile fromText(String text) {
        MapProfile p = new MapProfile();
        if (text == null || text.trim().isEmpty()) return p;
        for (String line : text.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String key = line.substring(0, eq).trim();
            String val = line.substring(eq + 1).trim();
            switch (key) {
                case "name":
                    p.name = val;
                    break;
                case "target":
                    p.target = val;
                    break;
                case "deadzone":
                    try {
                        p.deadzone = Float.parseFloat(val);
                    } catch (Exception ignored) {
                    }
                    break;
                case "invert":
                    p.invertLy = val.contains("ly");
                    p.invertRy = val.contains("ry");
                    break;
                default:
                    if (key.startsWith("button:") || key.startsWith("axis:")) {
                        p.bindings.add(new Binding(key, val));
                    }
            }
        }
        return p;
    }

    /** 桌面版内置的三个示例方案，手机端原样搬过来 */
    public static List<MapProfile> builtins() {
        List<MapProfile> list = new ArrayList<>();

        MapProfile fps = new MapProfile();
        fps.name = "FPS · 键盘映射";
        fps.target = "keyboard";
        fps.deadzone = 0.12f;
        fps.add("button:rb", "keyboard:mouse_left");
        fps.add("button:lt", "keyboard:mouse_right");
        fps.add("axis:rt:+", "keyboard:SPACE");
        fps.add("button:l3", "keyboard:SHIFT");
        fps.add("button:up", "keyboard:W");
        fps.add("button:down", "keyboard:S");
        fps.add("button:left", "keyboard:A");
        fps.add("button:right", "keyboard:D");
        fps.add("button:back", "keyboard:TAB");
        fps.add("button:start", "keyboard:ESC");
        list.add(fps);

        MapProfile racing = new MapProfile();
        racing.name = "赛车 · 扳机线性油门";
        racing.target = "keyboard";
        racing.deadzone = 0.08f;
        racing.invertLy = true;
        racing.invertRy = false;
        racing.add("button:rb", "keyboard:W");
        racing.add("button:lb", "keyboard:S");
        racing.add("button:a", "keyboard:SPACE");
        racing.add("button:y", "keyboard:R");
        racing.add("button:b", "keyboard:ESC");
        racing.add("button:x", "keyboard:C");
        racing.add("button:start", "keyboard:ENTER");
        list.add(racing);

        MapProfile monitor = new MapProfile();
        monitor.name = "Switch 手柄 · 仅监视";
        monitor.target = "monitor";
        monitor.deadzone = 0.15f;
        monitor.add("button:guide", "none");
        monitor.add("button:l3", "none");
        monitor.add("button:r3", "none");
        list.add(monitor);

        return list;
    }
}
