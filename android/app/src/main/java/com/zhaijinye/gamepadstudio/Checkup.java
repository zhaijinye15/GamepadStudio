package com.zhaijinye.gamepadstudio;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 手柄测评的状态机与打分，与桌面版 Gamepad Studio 1.4.0 的 core/checkup.py 口径一致。
 *
 * 按键 30 / 摇杆 40 / 扳机 20 / 轮询 10 = 100 分；S≥93 A≥85 B≥72 C≥58 D。
 */
public class Checkup {

    public static final String[] TEST_BUTTONS = {
            "a", "b", "x", "y",
            "lb", "rb",
            "up", "down", "left", "right",
            "back", "start", "guide", "l3", "r3"
    };

    /** 自动进阶要求按到的键：Guide 常被系统截走，不强制 */
    public static final String[] REQUIRED_BUTTONS = {
            "a", "b", "x", "y",
            "lb", "rb",
            "up", "down", "left", "right",
            "back", "start", "l3", "r3"
    };

    public static final int SECTORS = 8;

    public static final String STAGE_IDLE = "idle";
    public static final String STAGE_BUTTONS = "buttons";
    public static final String STAGE_STICKS = "sticks";
    public static final String STAGE_TRIGGERS = "triggers";
    public static final String STAGE_DONE = "done";

    public static final double SETTLE_SECONDS = 1.0;

    public String stage = STAGE_IDLE;

    public final Set<String> pressed = new LinkedHashSet<>();
    public final StickStats left = new StickStats();
    public final StickStats right = new StickStats();

    /** 扳机区间：0=lt 低, 1=lt 高, 2=rt 低, 3=rt 高 */
    public final float[] triggers = new float[]{0f, 0f, 0f, 0f};

    public double stageTime = 0;
    public double settleUntil = SETTLE_SECONDS;
    public double totalTime = 0;
    public double pollHz = 0;

    public boolean finished = false;
    public int score = 0;
    public String grade = "";
    public String gradeNote = "";

    public final String[] partNames = {"按键完整度", "摇杆覆盖与精度", "扳机行程", "轮询稳定性"};
    public final float[] partScores = new float[4];
    public final float[] partMax = {30f, 40f, 20f, 10f};

    public final List<String> defects = new ArrayList<>();

    // 实时读数（给界面用）
    public float lx, ly, rx, ry, lt, rt;
    public String deviceName = "";
    public boolean deviceConnected = false;

    public void reset() {
        stage = STAGE_IDLE;
        pressed.clear();
        left.reset();
        right.reset();
        for (int i = 0; i < 4; i++) triggers[i] = 0f;
        stageTime = 0;
        settleUntil = SETTLE_SECONDS;
        totalTime = 0;
        pollHz = 0;
        finished = false;
        score = 0;
        grade = "";
        gradeNote = "";
        for (int i = 0; i < 4; i++) partScores[i] = 0f;
        defects.clear();
    }

    public void start() {
        reset();
        stage = STAGE_BUTTONS;
    }

    public void advance() {
        switch (stage) {
            case STAGE_IDLE:
                start();
                break;
            case STAGE_BUTTONS:
                stage = STAGE_STICKS;
                stageTime = 0;
                settleUntil = SETTLE_SECONDS;
                break;
            case STAGE_STICKS:
                stage = STAGE_TRIGGERS;
                stageTime = 0;
                break;
            case STAGE_TRIGGERS:
                evaluate();
                break;
            case STAGE_DONE:
                start();
                break;
        }
    }

    public void back() {
        if (STAGE_STICKS.equals(stage)) {
            stage = STAGE_BUTTONS;
            stageTime = 0;
        } else if (STAGE_TRIGGERS.equals(stage)) {
            stage = STAGE_STICKS;
            stageTime = 0;
        }
    }

    /**
     * 每帧喂一次输入。
     *
     * @param pressedNow 当前按下的语义键集合
     */
    public void feed(Set<String> pressedNow, double dt, double hz) {
        if (STAGE_IDLE.equals(stage) || STAGE_DONE.equals(stage)) return;
        if (hz > 0) pollHz = hz;
        stageTime += dt;
        totalTime += dt;

        if (STAGE_BUTTONS.equals(stage)) {
            pressed.addAll(pressedNow);
            boolean all = true;
            for (String name : REQUIRED_BUTTONS) {
                if (!pressed.contains(name)) { all = false; break; }
            }
            if (all) advance();

        } else if (STAGE_STICKS.equals(stage)) {
            if (stageTime < settleUntil) {
                if (Math.abs(lx) > 0.3 || Math.abs(ly) > 0.3 || Math.abs(rx) > 0.3 || Math.abs(ry) > 0.3) {
                    settleUntil = Math.min(3.0, stageTime + 0.6);
                }
            }
            boolean settle = stageTime < settleUntil;
            left.feed(lx, -ly, settle);
            right.feed(rx, -ry, settle);
            if (!settle && left.coverage() >= 1.0 && right.coverage() >= 1.0
                    && left.maxMag >= 0.85 && right.maxMag >= 0.85) {
                advance();
            }

        } else if (STAGE_TRIGGERS.equals(stage)) {
            float a = clamp01(lt), b = clamp01(rt);
            triggers[0] = Math.min(triggers[0], a);
            triggers[1] = Math.max(triggers[1], a);
            triggers[2] = Math.min(triggers[2], b);
            triggers[3] = Math.max(triggers[3], b);
            if (triggers[1] >= 0.9f && triggers[3] >= 0.9f) evaluate();
        }
    }

    private static float clamp01(float v) {
        if (v < 0f) return 0f;
        if (v > 1f) return 1f;
        return v;
    }

    public void evaluate() {
        stage = STAGE_DONE;
        finished = true;

        int hit = 0;
        for (String name : TEST_BUTTONS) if (pressed.contains(name)) hit++;
        int missing = TEST_BUTTONS.length - hit;
        // 基础分按按到的比例给，哑键再额外扣 2 分：哑键比"手感差"严重得多
        float buttonScore = Math.max(0f, 30f * hit / (float) TEST_BUTTONS.length - 2f * missing);

        float stickScore = 0f;
        for (StickStats s : new StickStats[]{left, right}) {
            stickScore += s.coverage() * 15f;
            stickScore += Math.min(1f, s.maxMag / 0.95f) * 3f;
            Float drift = s.drift();
            stickScore += (drift == null) ? 2f : 2f * Math.max(0f, 1f - drift / 0.15f);
        }

        float triggerScore = 0f;
        triggerScore += 10f * Math.min(1f, (triggers[1] - triggers[0]) / 0.9f);
        triggerScore += 10f * Math.min(1f, (triggers[3] - triggers[2]) / 0.9f);

        float stability = 10f * (float) Math.min(1f, pollHz / 125.0);

        partScores[0] = round1(buttonScore);
        partScores[1] = round1(stickScore);
        partScores[2] = round1(triggerScore);
        partScores[3] = round1(stability);

        float sum = 0;
        for (float v : partScores) sum += v;
        score = Math.round(sum);
        grade = gradeFor(score);
        gradeNote = noteFor(score);
        collectDefects();
    }

    private static float round1(float v) {
        return Math.round(v * 10f) / 10f;
    }

    private void collectDefects() {
        defects.clear();
        StringBuilder sb = new StringBuilder();
        boolean any = false;
        for (String name : TEST_BUTTONS) {
            if (!pressed.contains(name)) {
                if (any) sb.append("、");
                sb.append(displayName(name));
                any = true;
            }
        }
        if (any) defects.add("这些按键没有响应：" + sb);

        addStickDefects(left, "左摇杆");
        addStickDefects(right, "右摇杆");

        if (triggers[1] - triggers[0] < 0.85f) {
            defects.add(String.format(Locale.US, "LT 行程不足：最低 %.2f / 最高 %.2f", triggers[0], triggers[1]));
        }
        if (triggers[3] - triggers[2] < 0.85f) {
            defects.add(String.format(Locale.US, "RT 行程不足：最低 %.2f / 最高 %.2f", triggers[2], triggers[3]));
        }
        if (pollHz > 0 && pollHz < 60) {
            defects.add(String.format(Locale.US, "轮询只有 %.0f Hz，操作会有明显延迟感", pollHz));
        }
        if (defects.isEmpty()) defects.add("没有发现问题，这把手柄状态很干净");
    }

    private void addStickDefects(StickStats s, String label) {
        if (s.sectors.size() < SECTORS) {
            defects.add(label + "有 " + (SECTORS - s.sectors.size()) + "/8 个方向推不到底");
        }
        if (s.maxMag < 0.85f) {
            defects.add(label + "最大行程只有 " + Math.round(s.maxMag * 100) + "%");
        }
        Float drift = s.drift();
        if (drift != null && drift > 0.08f) {
            defects.add(String.format(Locale.US, "%s回中偏差 %.2f（松手后还在飘）", label, drift));
        }
    }

    public int stepIndex() {
        switch (stage) {
            case STAGE_STICKS: return 1;
            case STAGE_TRIGGERS: return 2;
            case STAGE_DONE: return 3;
            default: return 0;
        }
    }

    public float triggerTravel(int idx) {
        return idx == 0 ? Math.max(0f, triggers[1] - triggers[0]) : Math.max(0f, triggers[3] - triggers[2]);
    }

    public static String displayName(String name) {
        switch (name) {
            case "a": return "A";
            case "b": return "B";
            case "x": return "X";
            case "y": return "Y";
            case "lb": return "LB";
            case "rb": return "RB";
            case "up": return "↑";
            case "down": return "↓";
            case "left": return "←";
            case "right": return "→";
            case "back": return "Back";
            case "start": return "Start";
            case "guide": return "Guide";
            case "l3": return "L3";
            case "r3": return "R3";
            default: return name.toUpperCase(Locale.US);
        }
    }

    public static String gradeFor(int score) {
        if (score >= 93) return "S";
        if (score >= 85) return "A";
        if (score >= 72) return "B";
        if (score >= 58) return "C";
        return "D";
    }

    public static String noteFor(int score) {
        if (score >= 93) return "顶级成色，按键摇杆都很正";
        if (score >= 85) return "成色良好，日常用没问题";
        if (score >= 72) return "有点小毛病，建议清一下摇杆或补校准";
        if (score >= 58) return "明显老化，按键或摇杆开始失灵";
        return "建议拆检，多半是导电胶或摇杆电位器磨损";
    }

    /** 单个摇杆的采样结果 */
    public static class StickStats {
        public final Set<Integer> sectors = new LinkedHashSet<>();
        public float maxMag = 0f;
        public float maxX = 0f, minX = 0f, maxY = 0f, minY = 0f;
        public final List<Float> rest = new ArrayList<>();
        public final List<Float> history = new ArrayList<>();
        public int samples = 0;

        void reset() {
            sectors.clear();
            maxMag = maxX = minX = maxY = minY = 0f;
            rest.clear();
            history.clear();
            samples = 0;
        }

        void feed(float x, float y, boolean settle) {
            samples++;
            float mag = (float) Math.hypot(x, y);
            if (history.size() < 3000) history.add(mag);
            // 回中样本只收"确实没碰摇杆"的，但移动轨迹全程记录：
            // 用户一上来就绕圈也能立刻记到扇区，不用等松手窗口结束
            if (settle && mag <= 0.28f && rest.size() < 400) rest.add(mag);
            maxMag = Math.max(maxMag, mag);
            maxX = Math.max(maxX, x);
            minX = Math.min(minX, x);
            maxY = Math.max(maxY, y);
            minY = Math.min(minY, y);
            if (mag >= 0.72f) {
                double angle = Math.toDegrees(Math.atan2(y, x)) % 360.0;
                if (angle < 0) angle += 360.0;
                sectors.add((int) (angle / (360.0 / SECTORS)));
            }
        }

        /** 回中偏差：优先用松手窗口样本；一直不松手时退化成"最安静的 10%" */
        public Float drift() {
            if (rest.size() >= 8) return median(rest);
            if (history.size() >= 30) {
                List<Float> ordered = new ArrayList<>(history);
                java.util.Collections.sort(ordered);
                int take = Math.max(8, ordered.size() / 10);
                float value = median(ordered.subList(0, take));
                return value < 0.5f ? value : null;
            }
            return null;
        }

        public float coverage() {
            return sectors.size() / (float) SECTORS;
        }

        public float travel() {
            return Math.min(1f, Math.max(Math.max(maxX, -minX), Math.max(maxY, -minY)));
        }

        private static float median(List<Float> values) {
            List<Float> ordered = new ArrayList<>(values);
            java.util.Collections.sort(ordered);
            int n = ordered.size();
            if (n == 0) return 0f;
            int mid = n / 2;
            if (n % 2 == 1) return ordered.get(mid);
            return (ordered.get(mid - 1) + ordered.get(mid)) / 2f;
        }
    }
}
