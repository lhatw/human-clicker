package com.example.humanclicker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** 全屏透明层：在每次点击位置绘制类似鼠标点击的波纹。 */
final class ClickEffectOverlay {

    private static final long DURATION = 420L;

    private final Context context;
    private final WindowManager windowManager;
    private final WindowManager.LayoutParams params;
    private final EffectView view;
    private boolean added;

    ClickEffectOverlay(Context context) {
        this.context = context;
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        this.params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                OverlayHelper.overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        this.params.gravity = Gravity.TOP | Gravity.START;
        this.view = new EffectView(context);
    }

    void show() {
        if (added || !OverlayHelper.canDraw(context)) return;
        try {
            windowManager.addView(view, params);
            added = true;
        } catch (Exception ignored) {
            added = false;
        }
    }

    void hide() {
        if (!added) return;
        try {
            windowManager.removeView(view);
        } catch (Exception ignored) {
        }
        added = false;
    }

    void addRipple(final float x, final float y) {
        view.post(new Runnable() {
            @Override
            public void run() {
                view.effects.add(new Effect(x, y, System.currentTimeMillis()));
                if (view.effects.size() > 24) {
                    view.effects.remove(0);
                }
                view.invalidate();
            }
        });
    }

    private static final class Effect {
        final float x;
        final float y;
        final long start;

        Effect(float x, float y, long start) {
            this.x = x;
            this.y = y;
            this.start = start;
        }
    }

    private static final class EffectView extends View {
        final List<Effect> effects = new ArrayList<>();
        final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint crossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float density;

        EffectView(Context context) {
            super(context);
            density = context.getResources().getDisplayMetrics().density;
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(2f * density);
            dotPaint.setStyle(Paint.Style.FILL);
            crossPaint.setStyle(Paint.Style.STROKE);
            crossPaint.setStrokeWidth(1f * density);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            long now = System.currentTimeMillis();
            Iterator<Effect> it = effects.iterator();
            while (it.hasNext()) {
                Effect e = it.next();
                float p = (now - e.start) / (float) DURATION;
                if (p >= 1f) {
                    it.remove();
                    continue;
                }
                if (p < 0f) p = 0f;

                float ease = 1f - (1f - p) * (1f - p) * (1f - p);
                float radius = (5f + 26f * ease) * density;
                int alpha = (int) (190 * (1f - p));

                ringPaint.setColor(Color.argb(alpha, 46, 125, 50));
                canvas.drawCircle(e.x, e.y, radius, ringPaint);

                dotPaint.setColor(Color.argb((int) (alpha * 0.75f), 46, 125, 50));
                canvas.drawCircle(e.x, e.y, 4f * density, dotPaint);

                crossPaint.setColor(Color.argb((int) (alpha * 0.6f), 46, 125, 50));
                float arm = 9f * density;
                canvas.drawLine(e.x - arm, e.y, e.x - 4f * density, e.y, crossPaint);
                canvas.drawLine(e.x + 4f * density, e.y, e.x + arm, e.y, crossPaint);
                canvas.drawLine(e.x, e.y - arm, e.x, e.y - 4f * density, crossPaint);
                canvas.drawLine(e.x, e.y + 4f * density, e.x, e.y + arm, crossPaint);
            }
            if (!effects.isEmpty()) {
                postInvalidateOnAnimation();
            }
        }
    }
}
