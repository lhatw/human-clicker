package com.example.humanclicker;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Path;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 拟人化连点服务。
 *
 * 随机化不是单一抖动，而是叠加在五个维度上：
 * 1. 时间：log-normal 间隔 + 慢漂移 + 小概率长尾停顿
 * 2. 空间：高斯落点 + Ornstein-Uhlenbeck 慢漂移
 * 3. 时长：按压时长自身随机，偶发长时间按压
 * 4. 轨迹：按下后的微颤路径，而不是绝对静止的点
 * 5. 顺序：多点位乱序 bag 抽取，偶尔重复/跳位
 */
public class HumanClickerService extends AccessibilityService {

    private static final String TAG = "HumanClicker";
    public static final String ACTION_TEST_CLICK = "com.example.humanclicker.TEST_CLICK";
    public static final String ACTION_START = "com.example.humanclicker.START";
    public static final String ACTION_STOP = "com.example.humanclicker.STOP";

    private static volatile HumanClickerService instance;
    private static volatile boolean running = false;
    private static volatile long clickCount = 0;
    private static volatile long gestureCompleted = 0;
    private static volatile long gestureCancelled = 0;
    private static volatile long gestureRejected = 0;
    private static volatile String lastGestureResult = "未测试";
    private static volatile float lastClickX = 0f;
    private static volatile float lastClickY = 0f;

    private final SecureRandom rng = new SecureRandom();
    private HandlerThread workerThread;
    private Handler handler;

    private ClickConfig cfg;
    private List<float[]> targets = new ArrayList<>();
    private List<float[]> bag = new ArrayList<>();
    private int cursor = 0;

    private float density = 1f;
    private float driftX = 0f;
    private float driftY = 0f;
    private double rhythm = 0.0;
    private double phase;
    private long pendingDelay = 500;

    private FloatingController floating;
    private ClickEffectOverlay effectOverlay;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private long lastVolumeKeyTime = 0L;

    private final BroadcastReceiver commandReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent == null ? null : intent.getAction();
            if (ACTION_TEST_CLICK.equals(action)) {
                testClickInternal();
            } else if (ACTION_START.equals(action)) {
                startInternal(ClickConfig.load(context));
            } else if (ACTION_STOP.equals(action)) {
                stopInternal();
            }
        }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running || handler == null) return;
            try {
                performOneClick();
            } catch (Throwable ignored) {
                // 单次手势失败不应终结整个循环
            }
            handler.postDelayed(this, Math.max(30L, pendingDelay));
        }
    };

    // ---------------------------------------------------------------------
    // 生命周期
    // ---------------------------------------------------------------------

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_TEST_CLICK);
        filter.addAction(ACTION_START);
        filter.addAction(ACTION_STOP);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(commandReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(commandReceiver, filter);
        }
        DisplayMetrics dm = getResources().getDisplayMetrics();
        density = dm.density;
        phase = rng.nextDouble() * Math.PI * 2;
        cfg = ClickConfig.load(this);
        setupOverlays();
        if (cfg.useWheel) {
            floating.show();
            floating.syncFromConfig();
        }
        Toast.makeText(this, "Human Clicker：无障碍服务已连接", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // 不需要监听事件，仅使用手势能力
    }

    /** 紧急停止：700ms 内连续按两次音量键（音量加减均可）。 */
    @Override
    public boolean onKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        boolean isVolumeKey = code == KeyEvent.KEYCODE_VOLUME_DOWN
                || code == KeyEvent.KEYCODE_VOLUME_UP;
        if (isVolumeKey && event.getAction() == KeyEvent.ACTION_DOWN
                && event.getRepeatCount() == 0) {
            long now = SystemClock.elapsedRealtime();
            if (lastVolumeKeyTime != 0L && now - lastVolumeKeyTime <= 700L) {
                lastVolumeKeyTime = 0L;
                stopInternal();
                Toast.makeText(this, "紧急停止：已暂停连点", Toast.LENGTH_SHORT).show();
                return true;
            }
            lastVolumeKeyTime = now;
        }
        return false;
    }

    @Override
    public void onInterrupt() {
        stopInternal();
    }

    @Override
    public void onDestroy() {
        stopInternal();
        try {
            unregisterReceiver(commandReceiver);
        } catch (Exception ignored) {
        }
        if (floating != null) {
            floating.destroy();
            floating = null;
        }
        if (effectOverlay != null) {
            effectOverlay.hide();
            effectOverlay = null;
        }
        instance = null;
        super.onDestroy();
    }

    // ---------------------------------------------------------------------
    // 对外状态与操作
    // ---------------------------------------------------------------------

    public static boolean isConnected() {
        return instance != null;
    }

    public static boolean isRunning() {
        return running;
    }

    public static long getClickCount() {
        return clickCount;
    }

    public static long getGestureCompleted() {
        return gestureCompleted;
    }

    public static long getGestureCancelled() {
        return gestureCancelled;
    }

    public static long getGestureRejected() {
        return gestureRejected;
    }

    public static String getLastGestureResult() {
        return lastGestureResult;
    }

    public static float getLastClickX() {
        return lastClickX;
    }

    public static float getLastClickY() {
        return lastClickY;
    }

    /** 供主界面同步轮盘改过的坐标。 */
    public static String currentPoints() {
        HumanClickerService s = instance;
        return s != null && s.cfg != null ? s.cfg.points : null;
    }

    public static boolean start(ClickConfig config) {
        HumanClickerService s = instance;
        if (s == null || config == null) return false;
        s.startInternal(config);
        return true;
    }

    public static void stop() {
        HumanClickerService s = instance;
        if (s != null) s.stopInternal();
    }

    /** 单次试点击，用于确认当前坐标和手势是否能被系统接受。 */
    public static void testClick() {
        HumanClickerService s = instance;
        if (s != null) s.testClickInternal();
    }

    private void testClickInternal() {
        if (cfg == null || targets.isEmpty()) return;
        float[] p = targets.get(0);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        final float x = clamp(p[0], 2f, dm.widthPixels - 2f);
        final float y = clamp(p[1], 2f, dm.heightPixels - 2f);
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                lastGestureResult = "测试中...";
                issueTap(x, y, 90L, new GestureResultCallback() {
                    @Override
                    public void onCompleted(GestureDescription gestureDescription) {
                        gestureCompleted++;
                        lastGestureResult = "成功";
                        Log.d(TAG, "test tap completed at " + x + "," + y);
                        Toast.makeText(HumanClickerService.this, "试点击手势：成功", Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onCancelled(GestureDescription gestureDescription) {
                        gestureCancelled++;
                        lastGestureResult = "被取消";
                        Log.w(TAG, "test tap cancelled at " + x + "," + y);
                        Toast.makeText(HumanClickerService.this, "试点击手势：被取消", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    /** 主界面保存配置后同步给悬浮窗，无需重启点击循环。 */
    public static void applyConfig(ClickConfig config) {
        HumanClickerService s = instance;
        if (s != null && config != null) s.applyExternalConfig(config);
    }

    private void applyExternalConfig(ClickConfig config) {
        if (cfg == null) cfg = new ClickConfig();
        cfg.copyFrom(config);
        refreshTargets();
        setupOverlays();
        if (cfg.useWheel) {
            floating.show();
            floating.syncFromConfig();
        } else if (floating != null) {
            floating.hide();
        }
        applyEffectVisibility();
        if (floating != null) floating.refreshUi();
    }

    private void startInternal(ClickConfig config) {
        stopInternal();
        if (cfg == null) cfg = new ClickConfig();
        cfg.copyFrom(config);
        refreshTargets();
        driftX = 0f;
        driftY = 0f;
        rhythm = 0.0;
        clickCount = 0;
        gestureCompleted = 0;
        gestureCancelled = 0;
        gestureRejected = 0;
        lastGestureResult = "未测试";
        phase = rng.nextDouble() * Math.PI * 2;

        setupOverlays();
        if (cfg.useWheel) {
            floating.show();
            floating.syncFromConfig();
        } else if (floating != null) {
            floating.hide();
        }
        applyEffectVisibility();

        if (workerThread == null) {
            workerThread = new HandlerThread("human-clicker", Process.THREAD_PRIORITY_DEFAULT);
            workerThread.start();
        }
        handler = new Handler(workerThread.getLooper());
        running = true;
        if (floating != null) floating.setRunning(true);
        // 启动时不立即点击，先给使用者一点切换应用的时间
        handler.postDelayed(tick, 600 + rng.nextInt(500));
    }

    private void stopInternal() {
        running = false;
        if (handler != null) {
            handler.removeCallbacks(tick);
        }
        if (floating != null) floating.setRunning(false);
    }

    private void refreshTargets() {
        if (cfg == null) return;
        targets = cfg.parsePoints(density);
        bag = new ArrayList<>();
        cursor = 0;
    }

    private void setupOverlays() {
        if (!OverlayHelper.canDraw(this)) return;
        if (floating == null) {
            floating = new FloatingController(this, cfg, new FloatingController.Callback() {
                @Override
                public void onConfigChanged(boolean syncWheel) {
                    cfg.save(HumanClickerService.this);
                    if (syncWheel) floating.syncFromConfig();
                    refreshTargets();
                    applyEffectVisibility();
                    if (cfg.useWheel) floating.show();
                    else floating.hide();
                }

                @Override
                public void onToggleRunning() {
                    if (running) stopInternal();
                    else startInternal(cfg);
                }

                @Override
                public boolean isRunning() {
                    return running;
                }
            });
        }
        if (effectOverlay == null) effectOverlay = new ClickEffectOverlay(this);
        applyEffectVisibility();
    }

    private void applyEffectVisibility() {
        if (effectOverlay == null || cfg == null) return;
        if (cfg.showClickEffect) effectOverlay.show();
        else effectOverlay.hide();
    }

    // ---------------------------------------------------------------------
    // 核心循环
    // ---------------------------------------------------------------------

    private void performOneClick() {
        if (cfg == null || targets.isEmpty()) return;

        float[] base = nextTarget();
        float[] point = jitterPoint(base);
        long hold = nextHoldDuration();
        long interval = nextInterval();

        final float clickX = point[0];
        final float clickY = point[1];
        lastClickX = clickX;
        lastClickY = clickY;
        // 必须在主线程保证“先让路、再注入手势”的顺序
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                dispatchClick(clickX, clickY, hold);
            }
        });
        if (cfg.showClickEffect && effectOverlay != null) {
            effectOverlay.addRipple(clickX, clickY);
        }
        clickCount++;
        pendingDelay = Math.max(30L, interval - hold);
    }

    private float[] nextTarget() {
        if (targets.size() == 1) return targets.get(0);

        if (cfg.shufflePoints) {
            if (bag.isEmpty()) {
                bag = new ArrayList<>(targets);
                Collections.shuffle(bag, rng);
            }
            float[] picked = bag.remove(bag.size() - 1);
            // 偶尔“回看”一个旧目标，避免固定轮转周期
            if (rng.nextFloat() < 0.035f) {
                picked = targets.get(rng.nextInt(targets.size()));
            }
            return picked;
        }

        float[] picked = targets.get(cursor % targets.size());
        cursor++;
        if (rng.nextFloat() < 0.02f) cursor++; // 偶尔跳过一个位置
        return picked;
    }

    private float[] jitterPoint(float[] base) {
        float sigma = Math.max(0f, cfg.radiusDp) * density;
        float x = base[0] + (float) (rng.nextGaussian() * sigma);
        float y = base[1] + (float) (rng.nextGaussian() * sigma);

        if (cfg.slowDrift) {
            // OU 过程：慢漂移，但不会无限远离目标
            driftX = driftX * 0.88f + (float) (rng.nextGaussian() * sigma * 0.12);
            driftY = driftY * 0.88f + (float) (rng.nextGaussian() * sigma * 0.12);
            driftX = clamp(driftX, -sigma * 1.6f, sigma * 1.6f);
            driftY = clamp(driftY, -sigma * 1.6f, sigma * 1.6f);
            x += driftX;
            y += driftY;
        }

        DisplayMetrics dm = getResources().getDisplayMetrics();
        return new float[]{
                clamp(x, 2f, dm.widthPixels - 2f),
                clamp(y, 2f, dm.heightPixels - 2f)
        };
    }

    private long nextInterval() {
        long base = Math.max(80L, cfg.baseIntervalMs);
        double sigma = clamp(cfg.timingJitter, 0.0, 1.2);

        // log-normal：大多数接近基准，偶尔明显偏长/偏短
        double v = base * Math.exp(clampedGaussian(sigma, 2.5));
        v = clamp(v, base * 0.35, base * 3.0);

        if (cfg.fatigue) {
            rhythm = rhythm * 0.94 + rng.nextGaussian() * 0.10;
            v *= Math.exp(clamp(rhythm, -1.5, 1.5) * 0.22);
            v *= 1.0 + 0.035 * Math.sin(clickCount / 29.0 + phase);
        }

        // 长尾停顿：模拟走神、确认、读屏
        if (cfg.pauseChance > 0f && rng.nextFloat() < cfg.pauseChance) {
            v *= cfg.pauseMultiplier * (0.6 + rng.nextFloat() * 1.1);
        }

        return (long) clamp(v, 40.0, 30000.0);
    }

    private long nextHoldDuration() {
        double v = cfg.holdMs * Math.exp(clampedGaussian(cfg.holdJitter, 2.0));
        v = clamp(v, 45.0, 180.0);
        // 极少数稍长的按压，但不进入长按判定区间
        if (rng.nextFloat() < 0.002) {
            v = 180.0 + rng.nextInt(80);
        }
        return (long) v;
    }

    private void dispatchClick(float x, float y, long holdMs) {
        final float fx = x;
        final float fy = y;
        issueTap(x, y, holdMs, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                gestureCompleted++;
                if (clickCount % 10 == 0) {
                    Log.d(TAG, "tap #" + clickCount + " completed at "
                            + Math.round(fx) + "," + Math.round(fy));
                }
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                gestureCancelled++;
                Log.w(TAG, "tap cancelled at " + Math.round(fx) + "," + Math.round(fy));
            }
        });
    }

    /**
     * 构建并注入一次点击。
     * 关键点：即使要做“纯点击”，也必须有 lineTo —— 只有一个 moveTo 的 Path
     * 在部分系统上会被 GestureDescription 判为空路径，导致手势完全不生效。
     */
    private boolean issueTap(float x, float y, long holdMs, GestureResultCallback callback) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false;

        Path path = new Path();
        path.moveTo(x, y);
        path.lineTo(x, y); // 零长度线段，保证 stroke 有效

        if (cfg != null && cfg.curvedStroke) {
            float tremor = Math.max(0f, cfg.tremorDp) * density;
            path.lineTo(x + (float) clampedGaussian(1.0, 2.0) * tremor,
                    y + (float) clampedGaussian(1.0, 2.0) * tremor);
            path.lineTo(x + (float) clampedGaussian(0.7, 2.0) * tremor,
                    y + (float) clampedGaussian(0.7, 2.0) * tremor);
        }

        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, holdMs);
        GestureDescription gesture =
                new GestureDescription.Builder().addStroke(stroke).build();

        boolean dispatched = dispatchGesture(gesture, callback, handler);
        if (!dispatched) {
            gestureRejected++;
            Log.e(TAG, "dispatchGesture returned false at " + x + "," + y);
        }
        return dispatched;
    }

    // ---------------------------------------------------------------------
    // 小工具
    // ---------------------------------------------------------------------

    private double clampedGaussian(double sigma, double limit) {
        double v = rng.nextGaussian() * sigma;
        return clamp(v, -limit, limit);
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
