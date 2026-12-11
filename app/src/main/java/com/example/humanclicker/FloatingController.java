package com.example.humanclicker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** 悬浮轮盘 + 快捷设置面板。轮盘中心即第一个点击点。 */
final class FloatingController {

    interface Callback {
        /** syncWheel=true 时把轮盘位置同步到配置的第一个点。 */
        void onConfigChanged(boolean syncWheel);

        void onToggleRunning();

        boolean isRunning();
    }

    private final Context context;
    private final WindowManager windowManager;
    private final ClickConfig cfg;
    private final Callback callback;
    private final float density;
    private final int wheelSize;

    private final WindowManager.LayoutParams wheelParams;
    private WindowManager.LayoutParams panelParams;
    private final WheelView wheelView;
    private View panelView;
    private Button startStopBtn;

    private boolean wheelAdded;
    private boolean panelAdded;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable enableWheelTouch = new Runnable() {
        @Override
        public void run() {
            setWheelTouchable(true);
        }
    };

    FloatingController(Context context, ClickConfig cfg, Callback callback) {
        this.context = context;
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        this.cfg = cfg;
        this.callback = callback;
        this.density = context.getResources().getDisplayMetrics().density;
        this.wheelSize = dp(132);
        this.wheelView = new WheelView(context);

        this.wheelParams = new WindowManager.LayoutParams(
                wheelSize, wheelSize,
                OverlayHelper.overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        this.wheelParams.gravity = Gravity.TOP | Gravity.START;
    }

    // -----------------------------------------------------------------
    // 窗口生命周期
    // -----------------------------------------------------------------

    void show() {
        if (wheelAdded || !OverlayHelper.canDraw(context)) return;
        try {
            windowManager.addView(wheelView, wheelParams);
            wheelAdded = true;
        } catch (Exception ignored) {
            wheelAdded = false;
        }
    }

    void hide() {
        hidePanel();
        if (!wheelAdded) return;
        try {
            windowManager.removeView(wheelView);
        } catch (Exception ignored) {
        }
        wheelAdded = false;
    }

    void destroy() {
        hide();
        panelView = null;
        startStopBtn = null;
    }

    /** 把轮盘移动到配置里的第一个点。 */
    void syncFromConfig() {
        float[] p = cfg.primaryPointDp();
        wheelParams.x = (int) (p[0] * density - wheelSize / 2f);
        wheelParams.y = (int) (p[1] * density - wheelSize / 2f);
        clampWindow();
        syncConfigFromWindow();
        if (wheelAdded) {
            try {
                windowManager.updateViewLayout(wheelView, wheelParams);
            } catch (Exception ignored) {
            }
        }
        refreshUi();
    }

    void refreshUi() {
        if (wheelView != null) wheelView.invalidate();
        updateStartStopText();
    }

    void setRunning(boolean running) {
        updateStartStopText();
        if (wheelView != null) wheelView.invalidate();
    }

    /**
     * 注入手势期间临时把轮盘设为不可触摸，避免点击落到悬浮窗上并误触设置面板。
     * 手势结束后自动恢复；连续点击时会顺延恢复时间。
     */
    void suspendTouchTemporarily(long durationMs) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                mainHandler.removeCallbacks(enableWheelTouch);
                setWheelTouchable(false);
                mainHandler.postDelayed(enableWheelTouch, Math.max(100L, durationMs));
            }
        });
    }

    private void setWheelTouchable(boolean touchable) {
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        flags |= touchable
                ? WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                : WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        wheelParams.flags = flags;
        if (wheelView != null) wheelView.setAlpha(touchable ? 1f : 0.45f);
        if (wheelAdded) {
            try {
                windowManager.updateViewLayout(wheelView, wheelParams);
            } catch (Exception ignored) {
            }
        }
    }

    private void togglePanel() {
        if (panelAdded) {
            hidePanel();
            return;
        }
        if (!OverlayHelper.canDraw(context)) return;

        panelView = buildPanel();
        updateStartStopText();
        panelParams = new WindowManager.LayoutParams(
                dp(280), WindowManager.LayoutParams.WRAP_CONTENT,
                OverlayHelper.overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        panelParams.gravity = Gravity.TOP | Gravity.START;
        panelParams.x = clamp(wheelParams.x + wheelSize + dp(8), 0, screenWidth() - dp(280));
        panelParams.y = clamp(wheelParams.y, 0, screenHeight() - dp(320));
        try {
            windowManager.addView(panelView, panelParams);
            panelAdded = true;
        } catch (Exception ignored) {
            panelAdded = false;
        }
    }

    private void hidePanel() {
        if (!panelAdded) return;
        try {
            windowManager.removeView(panelView);
        } catch (Exception ignored) {
        }
        panelAdded = false;
    }

    private void updateStartStopText() {
        if (startStopBtn != null) {
            startStopBtn.setText(callback.isRunning() ? "停止" : "开始");
        }
    }

    private void syncConfigFromWindow() {
        float xDp = (wheelParams.x + wheelSize / 2f) / density;
        float yDp = (wheelParams.y + wheelSize / 2f) / density;
        cfg.setPrimaryPoint(xDp, yDp);
    }

    private void clampWindow() {
        wheelParams.x = clamp(wheelParams.x, 0, Math.max(0, screenWidth() - wheelSize));
        wheelParams.y = clamp(wheelParams.y, 0, Math.max(0, screenHeight() - wheelSize));
    }

    // -----------------------------------------------------------------
    // 轮盘绘制与手势
    // -----------------------------------------------------------------

    private final class WheelView extends View {
        static final int MODE_CENTER = 1;
        static final int MODE_RADIUS = 2;

        final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint refPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint centerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint crossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        int mode;
        float downRawX;
        float downRawY;
        int startWindowX;
        int startWindowY;
        boolean moved;

        WheelView(Context context) {
            super(context);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(5f * density);
            ringPaint.setColor(Color.argb(210, 46, 125, 50));

            refPaint.setStyle(Paint.Style.STROKE);
            refPaint.setStrokeWidth(1f * density);
            refPaint.setColor(Color.argb(70, 30, 30, 30));

            centerPaint.setStyle(Paint.Style.FILL);
            centerPaint.setColor(Color.parseColor("#546E7A"));

            crossPaint.setStyle(Paint.Style.STROKE);
            crossPaint.setStrokeWidth(1.4f * density);
            crossPaint.setColor(Color.argb(150, 255, 255, 255));

            textPaint.setColor(Color.WHITE);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(12f * density);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);

            labelPaint.setColor(Color.parseColor("#33373D"));
            labelPaint.setTextAlign(Paint.Align.CENTER);
            labelPaint.setTextSize(10f * density);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(wheelSize, wheelSize);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = wheelSize / 2f;
            float cy = wheelSize / 2f;

            canvas.drawCircle(cx, cy, 52f * density, refPaint);

            float ringRadius = (12f + Math.max(0f, cfg.radiusDp) * 1.6f) * density;
            ringRadius = Math.max(12f * density, Math.min(52f * density, ringRadius));
            canvas.drawCircle(cx, cy, ringRadius, ringPaint);

            centerPaint.setColor(callback.isRunning()
                    ? Color.parseColor("#2E7D32")
                    : Color.parseColor("#546E7A"));
            canvas.drawCircle(cx, cy, 24f * density, centerPaint);

            canvas.drawLine(cx - 15f * density, cy, cx + 15f * density, cy, crossPaint);
            canvas.drawLine(cx, cy - 15f * density, cx, cy + 15f * density, crossPaint);
            canvas.drawText("设", cx, cy + 4.5f * density, textPaint);
            canvas.drawText(Math.round(cfg.wheelXdp) + "," + Math.round(cfg.wheelYdp),
                    cx, wheelSize - 6f * density, labelPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            float cx = wheelSize / 2f;
            float cy = wheelSize / 2f;
            float dist = (float) Math.hypot(event.getX() - cx, event.getY() - cy);
            int action = event.getActionMasked();

            if (action == MotionEvent.ACTION_DOWN) {
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                startWindowX = wheelParams.x;
                startWindowY = wheelParams.y;
                moved = false;
                mode = dist <= 27f * density ? MODE_CENTER : MODE_RADIUS;
                return true;
            }

            if (action == MotionEvent.ACTION_MOVE) {
                float total = (float) Math.hypot(
                        event.getRawX() - downRawX, event.getRawY() - downRawY);
                if (total > 6f * density) moved = true;

                if (mode == MODE_CENTER) {
                    wheelParams.x = (int) (startWindowX + event.getRawX() - downRawX);
                    wheelParams.y = (int) (startWindowY + event.getRawY() - downRawY);
                    clampWindow();
                    try {
                        windowManager.updateViewLayout(wheelView, wheelParams);
                    } catch (Exception ignored) {
                    }
                    syncConfigFromWindow();
                    callback.onConfigChanged(false);
                } else {
                    float radiusDp = (dist / density - 12f) / 1.6f;
                    cfg.radiusDp = Math.max(0f, Math.min(30f, radiusDp));
                    callback.onConfigChanged(false);
                }
                invalidate();
                return true;
            }

            if (action == MotionEvent.ACTION_UP) {
                if (mode == MODE_CENTER && !moved) togglePanel();
                return true;
            }
            return super.onTouchEvent(event);
        }
    }

    // -----------------------------------------------------------------
    // 快捷设置面板
    // -----------------------------------------------------------------

    private View buildPanel() {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.parseColor("#FFFFFF"));
        panel.setPadding(dp(14), dp(12), dp(14), dp(12));

        TextView title = new TextView(context);
        title.setText("快捷设置");
        title.setTextColor(Color.parseColor("#1B1B1F"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setPadding(0, 0, 0, dp(8));
        panel.addView(title);

        addSeek(panel, "基础间隔(ms)", 100, 3000,
                Math.round(cfg.baseIntervalMs), v -> cfg.baseIntervalMs = v,
                v -> v + " (≈" + String.format("%.2f", 1000f / v) + "次/秒)");
        addSeek(panel, "时间抖动", 0, 100,
                Math.round(cfg.timingJitter * 100), v -> cfg.timingJitter = v / 100f);
        addSeek(panel, "落点半径(dp)", 0, 30,
                Math.round(cfg.radiusDp), v -> {
                    cfg.radiusDp = v;
                    wheelView.invalidate();
                });
        addSeek(panel, "按压时长(ms)", 35, 300,
                Math.round(cfg.holdMs), v -> cfg.holdMs = v);
        addSeek(panel, "长停顿概率", 0, 50,
                Math.round(cfg.pauseChance * 100), v -> cfg.pauseChance = v / 100f);

        CheckBox shuffle = new CheckBox(context);
        shuffle.setText("多点乱序");
        shuffle.setChecked(cfg.shufflePoints);
        shuffle.setOnCheckedChangeListener((buttonView, checked) -> {
            cfg.shufflePoints = checked;
            callback.onConfigChanged(false);
        });
        panel.addView(shuffle);

        CheckBox effect = new CheckBox(context);
        effect.setText("显示点击特效");
        effect.setChecked(cfg.showClickEffect);
        effect.setOnCheckedChangeListener((buttonView, checked) -> {
            cfg.showClickEffect = checked;
            callback.onConfigChanged(false);
        });
        panel.addView(effect);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);

        startStopBtn = new Button(context);
        startStopBtn.setOnClickListener(v -> callback.onToggleRunning());
        Button hide = new Button(context);
        hide.setText("隐藏");
        hide.setOnClickListener(v -> hidePanel());

        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        startStopBtn.setLayoutParams(new LinearLayout.LayoutParams(bp));
        hide.setLayoutParams(new LinearLayout.LayoutParams(bp));
        row.addView(startStopBtn);
        row.addView(hide);
        panel.addView(row);
        return panel;
    }

    private interface ValueSetter {
        void apply(int value);
    }

    private interface ValueFormatter {
        String format(int value);
    }

    private void addSeek(LinearLayout parent, String label, int min, int max,
                         int initial, ValueSetter setter) {
        addSeek(parent, label, min, max, initial, setter, v -> String.valueOf(v));
    }

    private void addSeek(LinearLayout parent, String label, int min, int max,
                         int initial, ValueSetter setter, ValueFormatter formatter) {
        TextView tv = new TextView(context);
        tv.setText(label + "：" + formatter.format(initial));
        tv.setTextColor(Color.parseColor("#4A4F57"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        parent.addView(tv);

        SeekBar seek = new SeekBar(context);
        seek.setMax(max - min);
        seek.setProgress(initial - min);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int value = progress + min;
                tv.setText(label + "：" + formatter.format(value));
                if (fromUser) {
                    setter.apply(value);
                    callback.onConfigChanged(false);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        parent.addView(seek, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    // -----------------------------------------------------------------
    // 工具
    // -----------------------------------------------------------------

    private int screenWidth() {
        return context.getResources().getDisplayMetrics().widthPixels;
    }

    private int screenHeight() {
        return context.getResources().getDisplayMetrics().heightPixels;
    }

    private int dp(int value) {
        return Math.round(value * density);
    }

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
