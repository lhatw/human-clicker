package com.example.humanclicker;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * 连点参数。所有“拟人化”开关都集中在这里，便于 UI 与服务共享。
 */
public final class ClickConfig {

    private static final String PREF = "human_clicker_config";

    public String points = "540,1200; 720,1600";
    public long baseIntervalMs = 800;
    public float timingJitter = 0.35f;   // 时间间隔 log-normal sigma
    public float radiusDp = 8f;          // 位置高斯抖动标准差（dp）
    public long holdMs = 90;             // 按压基准时长（ms）
    public float holdJitter = 0.22f;     // 按压时长 log-normal sigma
    public float tremorDp = 2.5f;        // 按下后的微颤幅度（dp）
    public float pauseChance = 0.08f;    // 长停顿概率
    public float pauseMultiplier = 3.0f; // 长尾停顿倍率
    public boolean curvedStroke = true;  // 按压轨迹微抖动
    public boolean slowDrift = true;     // 慢漂移
    public boolean shufflePoints = true; // 多点乱序
    public boolean fatigue = true;       // 节奏疲劳漂移

    public static ClickConfig load(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        ClickConfig c = new ClickConfig();
        c.points = p.getString("points", c.points);
        c.baseIntervalMs = p.getLong("baseIntervalMs", c.baseIntervalMs);
        c.timingJitter = p.getFloat("timingJitter", c.timingJitter);
        c.radiusDp = p.getFloat("radiusDp", c.radiusDp);
        c.holdMs = p.getLong("holdMs", c.holdMs);
        c.curvedStroke = p.getBoolean("curvedStroke", c.curvedStroke);
        c.slowDrift = p.getBoolean("slowDrift", c.slowDrift);
        c.shufflePoints = p.getBoolean("shufflePoints", c.shufflePoints);
        c.pauseChance = p.getFloat("pauseChance", c.pauseChance);
        return c;
    }

    public void save(Context context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit()
                .putString("points", points)
                .putLong("baseIntervalMs", baseIntervalMs)
                .putFloat("timingJitter", timingJitter)
                .putFloat("radiusDp", radiusDp)
                .putLong("holdMs", holdMs)
                .putBoolean("curvedStroke", curvedStroke)
                .putBoolean("slowDrift", slowDrift)
                .putBoolean("shufflePoints", shufflePoints)
                .putFloat("pauseChance", pauseChance)
                .apply();
    }

    /** 解析 "x,y; x,y" 为像素坐标列表；无效项会被忽略。 */
    public List<float[]> parsePoints(float density) {
        List<float[]> result = new ArrayList<>();
        if (points == null) return result;
        String[] chunks = points.split("[;\\n]+");
        for (String chunk : chunks) {
            String s = chunk.trim();
            if (s.isEmpty()) continue;
            String[] xy = s.split("[,，\\s]+");
            if (xy.length < 2) continue;
            try {
                float x = Float.parseFloat(xy[0]) * density;
                float y = Float.parseFloat(xy[1]) * density;
                result.add(new float[]{x, y});
            } catch (NumberFormatException ignored) {
                // 忽略格式错误的坐标
            }
        }
        if (result.isEmpty()) result.add(new float[]{540f * density, 1200f * density});
        return result;
    }
}
