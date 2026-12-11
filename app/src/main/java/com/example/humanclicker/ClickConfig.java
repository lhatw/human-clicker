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
    private static final int CONFIG_VERSION = 2;

    public String points = "540,1200; 720,1600";
    public long baseIntervalMs = 800;
    public float timingJitter = 0.35f;   // 时间间隔 log-normal sigma
    public float radiusDp = 3f;          // 位置高斯抖动标准差（dp）
    public long holdMs = 90;             // 按压基准时长（ms）
    public float holdJitter = 0.15f;     // 按压时长 log-normal sigma
    public float tremorDp = 0.5f;         // 按下后的微颤幅度（dp）
    public float pauseChance = 0.08f;    // 长停顿概率
    public float pauseMultiplier = 3.0f; // 长尾停顿倍率
    public boolean curvedStroke = false; // 默认纯点击；开启后按下会有位移，可能被判定为拖动
    public boolean slowDrift = true;     // 慢漂移
    public boolean shufflePoints = true; // 多点乱序
    public boolean fatigue = true;       // 节奏疲劳漂移
    public boolean useWheel = true;      // 显示悬浮轮盘
    public boolean showClickEffect = true; // 显示点击波纹特效
    public float wheelXdp = 90f;         // 轮盘中心位置（dp）
    public float wheelYdp = 180f;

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
        c.useWheel = p.getBoolean("useWheel", c.useWheel);
        c.showClickEffect = p.getBoolean("showClickEffect", c.showClickEffect);
        c.wheelXdp = p.getFloat("wheelXdp", c.wheelXdp);
        c.wheelYdp = p.getFloat("wheelYdp", c.wheelYdp);

        int version = p.getInt("configVersion", 1);
        if (version < 2) {
            // 旧版本默认带按压位移，容易导致直播点赞等控件判定失败，迁移到纯点击
            c.curvedStroke = false;
            c.radiusDp = Math.min(c.radiusDp, 3f);
            c.tremorDp = Math.min(c.tremorDp, 0.5f);
            c.save(context);
        }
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
                .putBoolean("useWheel", useWheel)
                .putBoolean("showClickEffect", showClickEffect)
                .putFloat("wheelXdp", wheelXdp)
                .putFloat("wheelYdp", wheelYdp)
                .putInt("configVersion", CONFIG_VERSION)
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

    /** 原地更新配置，避免悬浮窗持有旧对象引用。 */
    public void copyFrom(ClickConfig o) {
        points = o.points;
        baseIntervalMs = o.baseIntervalMs;
        timingJitter = o.timingJitter;
        radiusDp = o.radiusDp;
        holdMs = o.holdMs;
        holdJitter = o.holdJitter;
        tremorDp = o.tremorDp;
        pauseChance = o.pauseChance;
        pauseMultiplier = o.pauseMultiplier;
        curvedStroke = o.curvedStroke;
        slowDrift = o.slowDrift;
        shufflePoints = o.shufflePoints;
        fatigue = o.fatigue;
        useWheel = o.useWheel;
        showClickEffect = o.showClickEffect;
        wheelXdp = o.wheelXdp;
        wheelYdp = o.wheelYdp;
    }

    /** 轮盘是第一个点的唯一数据源；其余点保持不变。 */
    public void setPrimaryPoint(float xDp, float yDp) {
        List<float[]> pts = parsePoints(1f);
        if (pts.isEmpty()) {
            pts.add(new float[]{xDp, yDp});
        } else {
            pts.set(0, new float[]{xDp, yDp});
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pts.size(); i++) {
            if (i > 0) sb.append("; ");
            sb.append(Math.round(pts.get(i)[0])).append(',').append(Math.round(pts.get(i)[1]));
        }
        points = sb.toString();
        wheelXdp = xDp;
        wheelYdp = yDp;
    }

    /** 读取第一个点（dp），用于把轮盘移动到与配置一致的位置。 */
    public float[] primaryPointDp() {
        List<float[]> pts = parsePoints(1f);
        return pts.isEmpty() ? new float[]{wheelXdp, wheelYdp} : pts.get(0);
    }
}
