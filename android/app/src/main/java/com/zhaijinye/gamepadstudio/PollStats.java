package com.zhaijinye.gamepadstudio;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 轮询稳定性统计：间隔、抖动、最差帧与卡顿次数。
 * 桌面版 core/poll_stats.py 的手机移植（纯 Java，无 Android 依赖，便于单测）。
 */
public class PollStats {

    public final int window;
    public final float gapFactor;
    private final ArrayDeque<Float> samples;
    private final List<Float> all = new ArrayList<>();
    public int totalSamples;
    public int stalls;
    public float totalMs;
    public float lastMs;
    public long startedAt = System.currentTimeMillis();

    public PollStats() {
        this(600, 2.0f);
    }

    public PollStats(int window, float gapFactor) {
        this.window = Math.max(60, window);
        this.gapFactor = Math.max(1.2f, gapFactor);
        this.samples = new ArrayDeque<>(this.window);
    }

    public void record(float intervalMs) {
        if (intervalMs <= 0f || intervalMs > 5000f) return;
        totalSamples++;
        lastMs = intervalMs;
        totalMs += intervalMs;
        if (samples.size() >= window) samples.pollFirst();
        samples.addLast(intervalMs);
        if (all.size() < 5000) all.add(intervalMs);
        if (intervalMs > 250f) stalls++;
    }

    public void reset() {
        samples.clear();
        all.clear();
        totalSamples = 0;
        stalls = 0;
        totalMs = 0f;
        lastMs = 0f;
        startedAt = System.currentTimeMillis();
    }

    public int size() {
        return samples.size();
    }

    public float meanMs() {
        if (samples.isEmpty()) return 0f;
        float sum = 0f;
        for (float v : samples) sum += v;
        return sum / samples.size();
    }

    public float hz() {
        float mean = meanMs();
        return mean > 0f ? 1000f / mean : 0f;
    }

    public float jitterMs() {
        if (samples.size() < 2) return 0f;
        float mean = meanMs();
        double acc = 0;
        for (float v : samples) acc += (v - mean) * (v - mean);
        return (float) Math.sqrt(acc / samples.size());
    }

    public float percentile(float ratio) {
        if (samples.isEmpty()) return 0f;
        List<Float> ordered = new ArrayList<>(samples);
        Collections.sort(ordered);
        int index = (int) Math.round(ratio * (ordered.size() - 1));
        index = Math.max(0, Math.min(ordered.size() - 1, index));
        return ordered.get(index);
    }

    public float worstMs() {
        float worst = 0f;
        for (float v : samples) worst = Math.max(worst, v);
        return worst;
    }

    public int gapCount() {
        float mean = meanMs();
        if (mean <= 0f || samples.size() < 8) return 0;
        int gaps = 0;
        for (float v : samples) if (v > mean * gapFactor) gaps++;
        return gaps;
    }

    public float uptimeSeconds() {
        return (System.currentTimeMillis() - startedAt) / 1000f;
    }

    public List<Float> series() {
        return new ArrayList<>(samples);
    }

    public String verdict() {
        float mean = meanMs();
        if (mean <= 0f) return "暂无数据：连接手柄后在本页停留几秒";
        float p99 = percentile(0.99f);
        float jitter = jitterMs();
        if (p99 > mean * gapFactor && gapCount() >= 3) {
            return "存在明显卡顿：P99 远高于平均值，检查蓝牙干扰或后台占用";
        }
        if (jitter > mean * 0.35f) {
            return "抖动偏大：间隔波动超过 35%，建议改用有线或有源 USB 集线器";
        }
        return "轮询稳定：间隔波动在正常范围";
    }

    public String csv() {
        StringBuilder sb = new StringBuilder();
        sb.append("index,interval_ms\n");
        int i = 1;
        for (float v : all) {
            sb.append(i++).append(',').append(String.format(Locale.US, "%.2f", v)).append('\n');
        }
        sb.append('\n').append("metric,value\n");
        sb.append("samples,").append(totalSamples).append('\n');
        sb.append("hz,").append(String.format(Locale.US, "%.3f", hz())).append('\n');
        sb.append("mean_ms,").append(String.format(Locale.US, "%.3f", meanMs())).append('\n');
        sb.append("jitter_ms,").append(String.format(Locale.US, "%.3f", jitterMs())).append('\n');
        sb.append("p50_ms,").append(String.format(Locale.US, "%.3f", percentile(0.5f))).append('\n');
        sb.append("p99_ms,").append(String.format(Locale.US, "%.3f", percentile(0.99f))).append('\n');
        sb.append("worst_ms,").append(String.format(Locale.US, "%.3f", worstMs())).append('\n');
        sb.append("stalls,").append(stalls).append('\n');
        sb.append("gaps,").append(gapCount()).append('\n');
        return sb.toString();
    }
}
