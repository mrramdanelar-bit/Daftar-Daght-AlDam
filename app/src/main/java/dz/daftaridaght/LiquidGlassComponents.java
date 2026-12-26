package dz.daftaridaght;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * Native Android UI component suite ported from bilalgursen/liquid-glass:
 * - LiquidBackdropView (reactive atmospheric canvas + blur cache)
 * - LiquidGlassCard (Hold: squircle frosted/hybrid card)
 * - LiquidGlassButton (Press: clear/tinted squircle button with spring swell & touch glow)
 * - LiquidGlassTabBar (Navigate: floating dock with sliding refracting liquid lens)
 * - LiquidGlassTabs (Travel: segmented pill control with sliding glass lens)
 * - LiquidGlassInput (Type: frosted field with clear droplet & error shake)
 * - LiquidGlassSwitch (Flip: swelling clear lens knob toggle)
 * - LiquidGlassBadge (Flow: compact glass status pill)
 * - LiquidBpGaugeView & LiquidBpChartView (modern interactive BP visuals)
 */
final class LiquidGlassComponents {

    private LiquidGlassComponents() {}

    interface BackdropProvider {
        LiquidGlassEngine.BackdropBuffer getBackdropBuffer();
        void getBackdropWindowOrigin(int[] outXY);
    }

    static BackdropProvider findBackdropProvider(View v) {
        ViewParent p = v.getParent();
        while (p instanceof View) {
            if (p instanceof BackdropProvider) return (BackdropProvider) p;
            p = p.getParent();
        }
        return null;
    }

    static void computeRelativeToBackdrop(View view, BackdropProvider bp, int[] outWinXY) {
        if (bp == null) {
            outWinXY[0] = 0;
            outWinXY[1] = 0;
            return;
        }
        int[] vLoc = new int[2];
        int[] bLoc = new int[2];
        view.getLocationInWindow(vLoc);
        bp.getBackdropWindowOrigin(bLoc);
        outWinXY[0] = vLoc[0] - bLoc[0];
        outWinXY[1] = vLoc[1] - bLoc[1];
    }

    // ==================== CRISP GEOMETRIC VECTOR ICONS ====================

    enum IconKind {
        HOME, HISTORY, STATS, SETTINGS, PLUS, CAMERA, PDF,
        HEART, USER, EDIT, TRASH, SUN, MOON, BACK, CHECK
    }

    static final class GlassIconView extends View {
        private IconKind kind;
        private int color;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rf = new RectF();

        GlassIconView(Context ctx, IconKind kind, int color) {
            super(ctx);
            this.kind = kind;
            this.color = color;
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        void setIconColor(int color) {
            if (this.color != color) {
                this.color = color;
                invalidate();
            }
        }

        void setKind(IconKind kind) {
            this.kind = kind;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float s = Math.min(w, h);
            if (s <= 4f) return;
            float cx = w * 0.5f, cy = h * 0.5f;
            float u = s / 24f;
            p.setColor(color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.8f, 1.9f * u));
            path.reset();

            switch (kind) {
                case HOME:
                    path.moveTo(cx - 8 * u, cy - 1 * u);
                    path.lineTo(cx, cy - 8 * u);
                    path.lineTo(cx + 8 * u, cy - 1 * u);
                    path.moveTo(cx - 6 * u, cy + 0.5f * u);
                    path.lineTo(cx - 6 * u, cy + 7.5f * u);
                    path.lineTo(cx - 2 * u, cy + 7.5f * u);
                    path.lineTo(cx - 2 * u, cy + 3 * u);
                    path.lineTo(cx + 2 * u, cy + 3 * u);
                    path.lineTo(cx + 2 * u, cy + 7.5f * u);
                    path.lineTo(cx + 6 * u, cy + 7.5f * u);
                    path.lineTo(cx + 6 * u, cy + 0.5f * u);
                    canvas.drawPath(path, p);
                    break;
                case HISTORY:
                    rf.set(cx - 7.5f * u, cy - 7.5f * u, cx + 7.5f * u, cy + 7.5f * u);
                    canvas.drawOval(rf, p);
                    canvas.drawLine(cx, cy - 4 * u, cx, cy + 0.5f * u, p);
                    canvas.drawLine(cx, cy + 0.5f * u, cx + 3.5f * u, cy + 2.5f * u, p);
                    break;
                case STATS:
                    canvas.drawLine(cx - 8 * u, cy + 7 * u, cx + 8 * u, cy + 7 * u, p);
                    path.moveTo(cx - 6.5f * u, cy + 3 * u);
                    path.lineTo(cx - 2 * u, cy - 1.5f * u);
                    path.lineTo(cx + 1.5f * u, cy + 1.5f * u);
                    path.lineTo(cx + 6.5f * u, cy - 5.5f * u);
                    canvas.drawPath(path, p);
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx + 6.5f * u, cy - 5.5f * u, 1.8f * u, p);
                    break;
                case SETTINGS:
                    canvas.drawCircle(cx, cy, 3 * u, p);
                    for (int i = 0; i < 6; i++) {
                        double a = i * Math.PI / 3.0;
                        float r1 = 5.4f * u, r2 = 8.2f * u;
                        canvas.drawLine(
                            cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1,
                            cx + (float) Math.cos(a) * r2, cy + (float) Math.sin(a) * r2, p);
                    }
                    break;
                case PLUS:
                    canvas.drawLine(cx, cy - 6.5f * u, cx, cy + 6.5f * u, p);
                    canvas.drawLine(cx - 6.5f * u, cy, cx + 6.5f * u, cy, p);
                    break;
                case CAMERA:
                    rf.set(cx - 8 * u, cy - 4.5f * u, cx + 8 * u, cy + 6.5f * u);
                    canvas.drawRoundRect(rf, 2.5f * u, 2.5f * u, p);
                    path.moveTo(cx - 3.5f * u, cy - 4.5f * u);
                    path.lineTo(cx - 2 * u, cy - 7 * u);
                    path.lineTo(cx + 2 * u, cy - 7 * u);
                    path.lineTo(cx + 3.5f * u, cy - 4.5f * u);
                    canvas.drawPath(path, p);
                    canvas.drawCircle(cx, cy + 1 * u, 2.8f * u, p);
                    break;
                case PDF:
                    path.moveTo(cx - 5.5f * u, cy - 8 * u);
                    path.lineTo(cx + 2 * u, cy - 8 * u);
                    path.lineTo(cx + 6.5f * u, cy - 3.5f * u);
                    path.lineTo(cx + 6.5f * u, cy + 8 * u);
                    path.lineTo(cx - 5.5f * u, cy + 8 * u);
                    path.close();
                    canvas.drawPath(path, p);
                    canvas.drawLine(cx - 2.5f * u, cy + 0.5f * u, cx + 3.5f * u, cy + 0.5f * u, p);
                    canvas.drawLine(cx - 2.5f * u, cy + 4 * u, cx + 3.5f * u, cy + 4 * u, p);
                    break;
                case HEART:
                    path.moveTo(cx, cy + 7 * u);
                    path.cubicTo(cx - 9.5f * u, cy + 1 * u, cx - 8.5f * u, cy - 7.5f * u, cx, cy - 2.8f * u);
                    path.cubicTo(cx + 8.5f * u, cy - 7.5f * u, cx + 9.5f * u, cy + 1 * u, cx, cy + 7 * u);
                    canvas.drawPath(path, p);
                    break;
                case USER:
                    canvas.drawCircle(cx, cy - 3.5f * u, 3.5f * u, p);
                    rf.set(cx - 6.5f * u, cy + 2 * u, cx + 6.5f * u, cy + 10 * u);
                    canvas.drawArc(rf, 180f, 180f, false, p);
                    break;
                case EDIT:
                    path.moveTo(cx - 6 * u, cy + 6 * u);
                    path.lineTo(cx - 4.5f * u, cy + 1.5f * u);
                    path.lineTo(cx + 4 * u, cy - 7 * u);
                    path.lineTo(cx + 7 * u, cy - 4 * u);
                    path.lineTo(cx - 1.5f * u, cy + 4.5f * u);
                    path.close();
                    canvas.drawPath(path, p);
                    break;
                case TRASH:
                    canvas.drawLine(cx - 6.5f * u, cy - 4.5f * u, cx + 6.5f * u, cy - 4.5f * u, p);
                    canvas.drawLine(cx - 2.5f * u, cy - 7 * u, cx + 2.5f * u, cy - 7 * u, p);
                    path.moveTo(cx - 5 * u, cy - 4.5f * u);
                    path.lineTo(cx - 4 * u, cy + 7.5f * u);
                    path.lineTo(cx + 4 * u, cy + 7.5f * u);
                    path.lineTo(cx + 5 * u, cy - 4.5f * u);
                    canvas.drawPath(path, p);
                    break;
                case SUN:
                    canvas.drawCircle(cx, cy, 3.8f * u, p);
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4.0;
                        canvas.drawLine(
                            cx + (float) Math.cos(a) * 6.2f * u, cy + (float) Math.sin(a) * 6.2f * u,
                            cx + (float) Math.cos(a) * 8.4f * u, cy + (float) Math.sin(a) * 8.4f * u, p);
                    }
                    break;
                case MOON:
                    path.moveTo(cx + 1.5f * u, cy - 7.5f * u);
                    path.cubicTo(cx - 6.5f * u, cy - 7.5f * u, cx - 7 * u, cy + 6.5f * u, cx + 2 * u, cy + 7.2f * u);
                    path.cubicTo(cx + 6f * u, cy + 7.4f * u, cx + 7.8f * u, cy + 4.5f * u, cx + 7.8f * u, cy + 4.5f * u);
                    path.cubicTo(cx + 1 * u, cy + 5.5f * u, cx - 2 * u, cy - 1 * u, cx + 1.5f * u, cy - 7.5f * u);
                    canvas.drawPath(path, p);
                    break;
                case BACK:
                    // RTL friendly forward-right arrow to return
                    canvas.drawLine(cx - 6.5f * u, cy, cx + 6.5f * u, cy, p);
                    path.moveTo(cx + 1.5f * u, cy - 5 * u);
                    path.lineTo(cx + 6.5f * u, cy);
                    path.lineTo(cx + 1.5f * u, cy + 5 * u);
                    canvas.drawPath(path, p);
                    break;
                case CHECK:
                    path.moveTo(cx - 6.5f * u, cy + 0.5f * u);
                    path.lineTo(cx - 1.5f * u, cy + 5.5f * u);
                    path.lineTo(cx + 7 * u, cy - 4.5f * u);
                    canvas.drawPath(path, p);
                    break;
            }
        }
    }

    // ==================== 1. LIQUID BACKDROP HOST ====================

    static final class LiquidBackdropView extends FrameLayout implements BackdropProvider {
        private LiquidGlassEngine engine;
        private final LiquidGlassEngine.BackdropBuffer buffer = new LiquidGlassEngine.BackdropBuffer();
        private final LiquidGlassEngine.Spring phaseSpring = new LiquidGlassEngine.Spring(0f);
        private float targetPhase = 0f;
        private long lastFrameMs = 0L;
        private final int[] myWin = new int[2];

        private final Runnable tick = new Runnable() {
            @Override
            public void run() {
                long now = LiquidGlassEngine.nowMs();
                float dt = lastFrameMs == 0L ? 0.016f : (now - lastFrameMs) / 1000f;
                lastFrameMs = now;
                boolean moving = LiquidGlassEngine.stepSpring(
                    phaseSpring, targetPhase,
                    LiquidGlassEngine.TAB_SETTLE_OMEGA * 0.6f, 0.95f, dt);
                invalidate();
                invalidateChildGlass(LiquidBackdropView.this);
                if (moving) {
                    postOnAnimation(this);
                } else {
                    lastFrameMs = 0L;
                }
            }
        };

        LiquidBackdropView(Context ctx, LiquidGlassEngine engine) {
            super(ctx);
            this.engine = engine;
            setWillNotDraw(false);
        }

        void updateEngine(LiquidGlassEngine engine) {
            this.engine = engine;
            invalidate();
            invalidateChildGlass(this);
        }

        void animatePhaseTo(float phase) {
            if (engine.reducedEffects) {
                targetPhase = phase;
                phaseSpring.x = phase;
                phaseSpring.v = 0f;
                invalidate();
                invalidateChildGlass(this);
                return;
            }
            targetPhase = phase;
            removeCallbacks(tick);
            lastFrameMs = LiquidGlassEngine.nowMs();
            postOnAnimation(tick);
        }

        private static void invalidateChildGlass(View root) {
            if (root instanceof LiquidGlassCard || root instanceof LiquidGlassButton
                || root instanceof LiquidGlassTabBar || root instanceof LiquidGlassTabs
                || root instanceof LiquidGlassInput || root instanceof LiquidGlassSwitch
                || root instanceof LiquidGlassBadge) {
                root.invalidate();
            }
            if (root instanceof android.view.ViewGroup) {
                android.view.ViewGroup vg = (android.view.ViewGroup) root;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    invalidateChildGlass(vg.getChildAt(i));
                }
            }
        }

        @Override
        public LiquidGlassEngine.BackdropBuffer getBackdropBuffer() {
            buffer.ensure(getWidth(), getHeight(), engine.dark, phaseSpring.x, engine.reducedEffects);
            return buffer;
        }

        @Override
        public void getBackdropWindowOrigin(int[] outXY) {
            getLocationInWindow(myWin);
            outXY[0] = myWin[0];
            outXY[1] = myWin[1];
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            buffer.ensure(w, h, engine.dark, phaseSpring.x, engine.reducedEffects);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            buffer.ensure(getWidth(), getHeight(), engine.dark, phaseSpring.x, engine.reducedEffects);
            if (buffer.raw != null) {
                canvas.drawBitmap(buffer.raw, null, new RectF(0, 0, getWidth(), getHeight()), null);
            } else {
                LiquidGlassEngine.drawAtmosphericBackdrop(canvas, getWidth(), getHeight(), engine.dark, phaseSpring.x);
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            removeCallbacks(tick);
            buffer.recycle();
        }
    }

    // ==================== 2. LIQUID GLASS CARD (GlassCard / Hold) ====================

    static final class LiquidGlassCard extends FrameLayout {
        private final LiquidGlassEngine engine;
        private final LiquidGlassEngine.SurfacePainter painter = new LiquidGlassEngine.SurfacePainter();
        private final RectF bounds = new RectF();
        private final int[] relXY = new int[2];

        private LiquidGlassEngine.SurfaceKind surfaceKind = LiquidGlassEngine.SurfaceKind.HYBRID;
        private float cornerRadiusDp = 22f;
        private boolean floating = false;
        private int tintColor = 0;
        private float tintAlpha = 0f;

        private final LiquidGlassEngine.Spring pressSpring = new LiquidGlassEngine.Spring(0f);
        private float touchX = 0.5f, touchY = 0.35f;
        private long lastMs = 0L;

        private final Runnable springLoop = new Runnable() {
            @Override
            public void run() {
                long now = LiquidGlassEngine.nowMs();
                float dt = lastMs == 0L ? 0.016f : (now - lastMs) / 1000f;
                lastMs = now;
                float target = isPressed() ? 1f : 0f;
                boolean moving = LiquidGlassEngine.stepSpring(
                    pressSpring, target, LiquidGlassEngine.PRESS_OMEGA, LiquidGlassEngine.PRESS_ZETA, dt);
                float sc = 1f - pressSpring.x * 0.015f;
                setScaleX(sc);
                setScaleY(sc);
                invalidate();
                if (moving) postOnAnimation(this);
                else lastMs = 0L;
            }
        };

        LiquidGlassCard(Context ctx, LiquidGlassEngine engine) {
            super(ctx);
            this.engine = engine;
            setWillNotDraw(false);
            setClipToPadding(false);
        }

        LiquidGlassCard surface(LiquidGlassEngine.SurfaceKind kind) {
            this.surfaceKind = kind;
            invalidate();
            return this;
        }

        LiquidGlassCard radius(float radiusDp) {
            this.cornerRadiusDp = radiusDp;
            invalidate();
            return this;
        }

        LiquidGlassCard floating(boolean floating) {
            this.floating = floating;
            invalidate();
            return this;
        }

        LiquidGlassCard tint(int color, float alpha) {
            this.tintColor = color;
            this.tintAlpha = alpha;
            invalidate();
            return this;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (isClickable() && !engine.reducedEffects) {
                int act = event.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN) {
                    touchX = getWidth() > 0 ? event.getX() / getWidth() : 0.5f;
                    touchY = getHeight() > 0 ? event.getY() / getHeight() : 0.35f;
                    setPressed(true);
                    startSpring();
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                    setPressed(false);
                    startSpring();
                }
            }
            return super.onTouchEvent(event);
        }

        private void startSpring() {
            removeCallbacks(springLoop);
            lastMs = LiquidGlassEngine.nowMs();
            postOnAnimation(springLoop);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int pad = engine.dp(2f);
            bounds.set(pad, pad * 0.5f, getWidth() - pad, getHeight() - engine.dp(floating ? 5f : 3f));
            BackdropProvider bp = findBackdropProvider(this);
            LiquidGlassEngine.BackdropBuffer buf = bp != null ? bp.getBackdropBuffer() : null;
            computeRelativeToBackdrop(this, bp, relXY);
            painter.draw(canvas, bounds, engine.dpf(cornerRadiusDp), engine, buf,
                relXY[0] + bounds.left, relXY[1] + bounds.top,
                surfaceKind, floating, tintColor, tintAlpha,
                touchX, touchY, pressSpring.x, true);
            super.onDraw(canvas);
        }
    }

    // ==================== 3. LIQUID GLASS BUTTON (GlassButton / Press) ====================

    static final class LiquidGlassButton extends FrameLayout {
        private final LiquidGlassEngine engine;
        private final LiquidGlassEngine.SurfacePainter painter = new LiquidGlassEngine.SurfacePainter();
        private final RectF bounds = new RectF();
        private final int[] relXY = new int[2];

        private final LinearLayout contentRow;
        private final TextView labelView;
        private GlassIconView iconView;

        private final boolean tinted;
        private int tintColor;
        private float tintAlpha;
        private float cornerRadiusDp = 16f;

        private final LiquidGlassEngine.Spring pressSpring = new LiquidGlassEngine.Spring(0f);
        private final LiquidGlassEngine.Spring swellX = new LiquidGlassEngine.Spring(1f);
        private final LiquidGlassEngine.Spring swellY = new LiquidGlassEngine.Spring(1f);
        private boolean held = false;
        private float touchX = 0.5f, touchY = 0.5f;
        private long lastMs = 0L;

        private final Runnable springLoop = new Runnable() {
            @Override
            public void run() {
                long now = LiquidGlassEngine.nowMs();
                float dt = lastMs == 0L ? 0.016f : (now - lastMs) / 1000f;
                lastMs = now;
                float tp = held ? 1f : 0f;
                float tx = held ? 1.032f : 1f;
                float ty = held ? 0.968f : 1f;
                boolean m1 = LiquidGlassEngine.stepSpring(pressSpring, tp, LiquidGlassEngine.PRESS_OMEGA, LiquidGlassEngine.PRESS_ZETA, dt);
                boolean m2 = LiquidGlassEngine.stepSpring(swellX, tx, LiquidGlassEngine.HOVER_X_OMEGA, LiquidGlassEngine.HOVER_X_ZETA, dt);
                boolean m3 = LiquidGlassEngine.stepSpring(swellY, ty, LiquidGlassEngine.HOVER_Y_OMEGA, LiquidGlassEngine.HOVER_Y_ZETA, dt);
                setScaleX(swellX.x);
                setScaleY(swellY.x);
                invalidate();
                if (m1 || m2 || m3) postOnAnimation(this);
                else lastMs = 0L;
            }
        };

        LiquidGlassButton(Context ctx, LiquidGlassEngine engine, String label,
                          IconKind icon, boolean tinted, int customTintColor) {
            super(ctx);
            this.engine = engine;
            this.tinted = tinted;
            this.tintColor = customTintColor != 0 ? customTintColor : engine.accent;
            this.tintAlpha = tinted ? (engine.dark ? 0.62f : 0.78f) : 0f;

            setWillNotDraw(false);
            setClickable(true);
            setFocusable(true);
            setMinimumHeight(engine.dp(44f));

            contentRow = new LinearLayout(ctx);
            contentRow.setOrientation(LinearLayout.HORIZONTAL);
            contentRow.setGravity(Gravity.CENTER);
            contentRow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            contentRow.setPadding(engine.dp(10f), engine.dp(8f), engine.dp(10f), engine.dp(10f));

            int fg = tinted ? engine.textOnAccent : (customTintColor != 0 ? customTintColor : engine.textPrimary);

            if (icon != null) {
                iconView = new GlassIconView(ctx, icon, fg);
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(engine.dp(16f), engine.dp(16f));
                contentRow.addView(iconView, ip);
                if (label != null && !label.isEmpty()) {
                    View sp = new View(ctx);
                    contentRow.addView(sp, new LinearLayout.LayoutParams(engine.dp(6f), 1));
                }
            }

            labelView = new TextView(ctx);
            labelView.setText(label == null ? "" : label);
            labelView.setTextSize(13.2f);
            labelView.setTypeface(null, Typeface.BOLD);
            labelView.setTextColor(fg);
            labelView.setSingleLine(true);
            labelView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labelView.setGravity(Gravity.CENTER);
            if (label != null && !label.isEmpty()) {
                contentRow.addView(labelView);
            }

            addView(contentRow, new LayoutParams(-1, -1));
        }

        void setCornerRadiusDp(float dp) {
            this.cornerRadiusDp = dp;
            invalidate();
        }

        void setMaxLabelWidthDp(float maxDp) {
            labelView.setMaxWidth(engine.dp(maxDp));
        }

        void setIconOnlyPadding() {
            contentRow.setPadding(engine.dp(10f), engine.dp(10f), engine.dp(10f), engine.dp(10f));
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int act = event.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                held = true;
                touchX = getWidth() > 0 ? event.getX() / getWidth() : 0.5f;
                touchY = getHeight() > 0 ? event.getY() / getHeight() : 0.5f;
                if (!engine.reducedEffects) startSpring();
            } else if (act == MotionEvent.ACTION_MOVE) {
                touchX = getWidth() > 0 ? event.getX() / getWidth() : 0.5f;
                touchY = getHeight() > 0 ? event.getY() / getHeight() : 0.5f;
                if (!engine.reducedEffects) invalidate();
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                held = false;
                if (!engine.reducedEffects) startSpring();
            }
            return super.onTouchEvent(event);
        }

        private void startSpring() {
            removeCallbacks(springLoop);
            lastMs = LiquidGlassEngine.nowMs();
            postOnAnimation(springLoop);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float insetX = engine.dpf(1f);
            float insetB = engine.dpf(3f);
            bounds.set(insetX, engine.dpf(1f), getWidth() - insetX, getHeight() - insetB);

            BackdropProvider bp = findBackdropProvider(this);
            LiquidGlassEngine.BackdropBuffer buf = bp != null ? bp.getBackdropBuffer() : null;
            computeRelativeToBackdrop(this, bp, relXY);

            LiquidGlassEngine.SurfaceKind kind = tinted
                ? LiquidGlassEngine.SurfaceKind.TINTED
                : LiquidGlassEngine.SurfaceKind.HYBRID;

            painter.draw(canvas, bounds, engine.dpf(cornerRadiusDp), engine, buf,
                relXY[0] + bounds.left, relXY[1] + bounds.top,
                kind, false, tintColor, tintAlpha,
                touchX, touchY, pressSpring.x, true);
            super.onDraw(canvas);
        }
    }

    // ==================== 4. LIQUID GLASS TAB BAR (GlassTabBar / Navigate) ====================

    static final class TabItem {
        final int id;
        final String label;
        final IconKind icon;

        TabItem(int id, String label, IconKind icon) {
            this.id = id;
            this.label = label;
            this.icon = icon;
        }
    }

    interface OnTabSelectedListener {
        void onTabSelected(int tabId);
    }

    static final class LiquidGlassTabBar extends FrameLayout {
        private final LiquidGlassEngine engine;
        private final LiquidGlassEngine.SurfacePainter barPainter = new LiquidGlassEngine.SurfacePainter();
        private final LiquidGlassEngine.SurfacePainter lensPainter = new LiquidGlassEngine.SurfacePainter();
        private final RectF barBounds = new RectF();
        private final RectF lensBounds = new RectF();
        private final int[] relXY = new int[2];

        private final TabItem[] items;
        private final GlassIconView[] iconViews;
        private final TextView[] labelViews;
        private final LinearLayout row;
        private int selectedIndex = 0;
        private OnTabSelectedListener listener;

        // Spring physics from glass-tab-bar-motion.ts: settle + rise + velocity stretch
        private final LiquidGlassEngine.Spring lensCenterX = new LiquidGlassEngine.Spring(-1f);
        private final LiquidGlassEngine.Spring liftSpring = new LiquidGlassEngine.Spring(0f);
        private boolean barHeld = false;
        private long lastMs = 0L;

        private final Runnable animLoop = new Runnable() {
            @Override
            public void run() {
                long now = LiquidGlassEngine.nowMs();
                float dt = lastMs == 0L ? 0.016f : (now - lastMs) / 1000f;
                lastMs = now;

                float targetX = tabCenterX(selectedIndex);
                if (lensCenterX.x < 0f) lensCenterX.x = targetX;

                boolean m1 = LiquidGlassEngine.stepSpring(
                    lensCenterX, targetX, LiquidGlassEngine.TAB_SETTLE_OMEGA, LiquidGlassEngine.TAB_SETTLE_ZETA, dt);
                float nearDist = Math.abs(lensCenterX.x - targetX);
                float liftTarget = (barHeld || nearDist > engine.dpf(6f)) ? 1f : 0f;
                boolean m2 = LiquidGlassEngine.stepSpring(
                    liftSpring, liftTarget, LiquidGlassEngine.TAB_RISE_OMEGA, LiquidGlassEngine.TAB_RISE_ZETA, dt);

                invalidate();
                if (m1 || m2) postOnAnimation(this);
                else lastMs = 0L;
            }
        };

        LiquidGlassTabBar(Context ctx, LiquidGlassEngine engine, TabItem[] items, int initialIndex) {
            super(ctx);
            this.engine = engine;
            this.items = items;
            this.selectedIndex = Math.max(0, Math.min(items.length - 1, initialIndex));
            this.iconViews = new GlassIconView[items.length];
            this.labelViews = new TextView[items.length];

            setWillNotDraw(false);
            setClipChildren(false);
            setClipToPadding(false);

            row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            row.setPadding(engine.dp(8f), engine.dp(7f), engine.dp(8f), engine.dp(10f));

            for (int i = 0; i < items.length; i++) {
                final int idx = i;
                LinearLayout cell = new LinearLayout(ctx);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(engine.dp(4f), engine.dp(6f), engine.dp(4f), engine.dp(6f));
                cell.setClickable(true);

                GlassIconView ic = new GlassIconView(ctx, items[i].icon, engine.textMuted);
                iconViews[i] = ic;
                cell.addView(ic, new LinearLayout.LayoutParams(engine.dp(22f), engine.dp(22f)));

                TextView tv = new TextView(ctx);
                tv.setText(items[i].label);
                tv.setTextSize(10.8f);
                tv.setTypeface(null, Typeface.BOLD);
                tv.setGravity(Gravity.CENTER);
                tv.setSingleLine(true);
                tv.setPadding(0, engine.dp(2f), 0, 0);
                labelViews[i] = tv;
                cell.addView(tv);

                cell.setOnClickListener(v -> selectIndex(idx, true));
                cell.setOnTouchListener((v, ev) -> {
                    int act = ev.getActionMasked();
                    if (act == MotionEvent.ACTION_DOWN) {
                        barHeld = true;
                        startAnim();
                    } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                        barHeld = false;
                        startAnim();
                    }
                    return false;
                });

                row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
            }
            addView(row, new LayoutParams(-1, -2));
            updateTabColors();
        }

        void setOnTabSelectedListener(OnTabSelectedListener listener) {
            this.listener = listener;
        }

        void setSelectedTabId(int id) {
            for (int i = 0; i < items.length; i++) {
                if (items[i].id == id) {
                    selectIndex(i, false);
                    break;
                }
            }
        }

        private void selectIndex(int idx, boolean notify) {
            if (idx < 0 || idx >= items.length) return;
            boolean changed = idx != selectedIndex;
            selectedIndex = idx;
            updateTabColors();
            if (getWidth() <= 0) {
                lensCenterX.x = -1f;
                lensCenterX.v = 0f;
                liftSpring.x = 0f;
                invalidate();
            } else if (engine.reducedEffects) {
                lensCenterX.x = tabCenterX(idx);
                lensCenterX.v = 0f;
                liftSpring.x = 0f;
                invalidate();
            } else {
                startAnim();
            }
            if (notify && changed && listener != null) {
                listener.onTabSelected(items[idx].id);
            }
        }

        private void updateTabColors() {
            for (int i = 0; i < items.length; i++) {
                boolean sel = i == selectedIndex;
                int c = sel ? engine.accent : engine.textMuted;
                iconViews[i].setIconColor(c);
                labelViews[i].setTextColor(c);
            }
        }

        private float tabCenterX(int idx) {
            if (row.getChildCount() <= idx) return getWidth() * 0.5f;
            View child = row.getChildAt(idx);
            if (child.getWidth() <= 0) {
                // Estimate RTL position before layout
                float slotW = (getWidth() - engine.dpf(16f)) / Math.max(1, items.length);
                int rtlIdx = items.length - 1 - idx;
                return engine.dpf(8f) + (rtlIdx + 0.5f) * slotW;
            }
            return row.getLeft() + child.getLeft() + child.getWidth() * 0.5f;
        }

        private float tabSlotWidth() {
            if (row.getChildCount() > 0 && row.getChildAt(0).getWidth() > 0) {
                return row.getChildAt(0).getWidth();
            }
            return Math.max(engine.dpf(64f), (getWidth() - engine.dpf(16f)) / Math.max(1, items.length));
        }

        private void startAnim() {
            removeCallbacks(animLoop);
            lastMs = LiquidGlassEngine.nowMs();
            postOnAnimation(animLoop);
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            if (lensCenterX.x < 0f && getWidth() > 0) {
                lensCenterX.x = tabCenterX(selectedIndex);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0f || h <= 0f) return;

            barBounds.set(engine.dpf(2f), engine.dpf(2f), w - engine.dpf(2f), h - engine.dpf(5f));
            BackdropProvider bp = findBackdropProvider(this);
            LiquidGlassEngine.BackdropBuffer buf = bp != null ? bp.getBackdropBuffer() : null;
            computeRelativeToBackdrop(this, bp, relXY);

            // Outer floating Liquid Glass bar
            barPainter.draw(canvas, barBounds, engine.dpf(28f), engine, buf,
                relXY[0] + barBounds.left, relXY[1] + barBounds.top,
                LiquidGlassEngine.SurfaceKind.HYBRID, true,
                0, 0f, 0.5f, 0.2f, 0f, true);

            // Sliding refracting liquid lens over active tab (stretches with velocity!)
            float cx = lensCenterX.x < 0f ? tabCenterX(selectedIndex) : lensCenterX.x;
            float speed = Math.abs(lensCenterX.v);
            float flexW = 1f + Math.min(0.22f, speed / Math.max(1f, engine.dpf(1600f))) + liftSpring.x * 0.08f;
            float flexH = 1f - Math.min(0.08f, speed / Math.max(1f, engine.dpf(2800f))) + liftSpring.x * 0.06f;

            float baseW = Math.max(engine.dpf(56f), tabSlotWidth() - engine.dpf(2f));
            float baseH = Math.max(engine.dpf(42f), barBounds.height() - engine.dpf(8f));
            float lw = baseW * flexW;
            float lh = baseH * flexH;
            float cy = barBounds.centerY();

            lensBounds.set(
                Math.max(barBounds.left + engine.dpf(4f), cx - lw * 0.5f),
                cy - lh * 0.5f,
                Math.min(barBounds.right - engine.dpf(4f), cx + lw * 0.5f),
                cy + lh * 0.5f);

            int lensTint = engine.dark ? Color.rgb(45, 212, 191) : Color.rgb(14, 148, 144);
            float lensAlpha = engine.dark ? 0.22f : 0.14f;
            LiquidGlassEngine.SurfaceKind lensKind = liftSpring.x > 0.15f
                ? LiquidGlassEngine.SurfaceKind.CLEAR
                : LiquidGlassEngine.SurfaceKind.FROSTED;

            lensPainter.draw(canvas, lensBounds, lh * 0.5f, engine, buf,
                relXY[0] + lensBounds.left, relXY[1] + lensBounds.top,
                lensKind, liftSpring.x > 0.15f,
                lensTint, lensAlpha, 0.5f, 0.2f, liftSpring.x * 0.5f, false);

            super.onDraw(canvas);
        }
    }

    // ==================== 5. LIQUID GLASS SEGMENTED TABS (GlassTabs / Travel) ====================

    interface OnOptionSelectedListener {
        void onOptionSelected(int index);
    }

    static final class LiquidGlassTabs extends FrameLayout {
        private final LiquidGlassEngine engine;
        private final LiquidGlassEngine.SurfacePainter trackPainter = new LiquidGlassEngine.SurfacePainter();
        private final LiquidGlassEngine.SurfacePainter lensPainter = new LiquidGlassEngine.SurfacePainter();
        private final RectF trackBounds = new RectF();
        private final RectF lensBounds = new RectF();
        private final int[] relXY = new int[2];

        private final String[] options;
        private final TextView[] labels;
        private final LinearLayout row;
        private int selectedIndex;
        private OnOptionSelectedListener listener;

        private final LiquidGlassEngine.Spring lensCenterX = new LiquidGlassEngine.Spring(-1f);
        private long lastMs = 0L;

        private final Runnable animLoop = new Runnable() {
            @Override
            public void run() {
                long now = LiquidGlassEngine.nowMs();
                float dt = lastMs == 0L ? 0.016f : (now - lastMs) / 1000f;
                lastMs = now;
                float targetX = optionCenterX(selectedIndex);
                if (lensCenterX.x < 0f) lensCenterX.x = targetX;
                boolean moving = LiquidGlassEngine.stepSpring(
                    lensCenterX, targetX, LiquidGlassEngine.TAB_SETTLE_OMEGA, LiquidGlassEngine.TAB_SETTLE_ZETA, dt);
                invalidate();
                if (moving) postOnAnimation(this);
                else lastMs = 0L;
            }
        };

        LiquidGlassTabs(Context ctx, LiquidGlassEngine engine, String[] options, int initialIndex) {
            super(ctx);
            this.engine = engine;
            this.options = options;
            this.selectedIndex = Math.max(0, Math.min(options.length - 1, initialIndex));
            this.labels = new TextView[options.length];

            setWillNotDraw(false);
            row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            row.setPadding(engine.dp(4f), engine.dp(4f), engine.dp(4f), engine.dp(4f));

            for (int i = 0; i < options.length; i++) {
                final int idx = i;
                TextView tv = new TextView(ctx);
                tv.setText(options[i]);
                tv.setTextSize(12.8f);
                tv.setTypeface(null, Typeface.BOLD);
                tv.setGravity(Gravity.CENTER);
                tv.setSingleLine(true);
                tv.setMinHeight(engine.dp(34f));
                tv.setPadding(engine.dp(6f), engine.dp(6f), engine.dp(6f), engine.dp(6f));
                tv.setClickable(true);
                tv.setOnClickListener(v -> setSelectedIndex(idx, true));
                labels[i] = tv;
                row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));
            }
            addView(row, new LayoutParams(-1, -2));
            updateLabels();
        }

        void setOnOptionSelectedListener(OnOptionSelectedListener listener) {
            this.listener = listener;
        }

        int getSelectedIndex() {
            return selectedIndex;
        }

        void setSelectedIndex(int idx, boolean notify) {
            if (idx < 0 || idx >= options.length) return;
            boolean changed = idx != selectedIndex;
            selectedIndex = idx;
            updateLabels();
            if (getWidth() <= 0) {
                lensCenterX.x = -1f;
                lensCenterX.v = 0f;
                invalidate();
            } else if (engine.reducedEffects) {
                lensCenterX.x = optionCenterX(idx);
                lensCenterX.v = 0f;
                invalidate();
            } else {
                removeCallbacks(animLoop);
                lastMs = LiquidGlassEngine.nowMs();
                postOnAnimation(animLoop);
            }
            if (notify && changed && listener != null) {
                listener.onOptionSelected(idx);
            }
        }

        private void updateLabels() {
            for (int i = 0; i < labels.length; i++) {
                boolean sel = i == selectedIndex;
                labels[i].setTextColor(sel ? engine.textOnAccent : engine.textMuted);
            }
        }

        private float optionCenterX(int idx) {
            if (row.getChildCount() <= idx) return getWidth() * 0.5f;
            View c = row.getChildAt(idx);
            if (c.getWidth() <= 0) {
                float slotW = (getWidth() - engine.dpf(8f)) / Math.max(1, options.length);
                int rtlIdx = options.length - 1 - idx;
                return engine.dpf(4f) + (rtlIdx + 0.5f) * slotW;
            }
            return row.getLeft() + c.getLeft() + c.getWidth() * 0.5f;
        }

        private float slotWidth() {
            if (row.getChildCount() > 0 && row.getChildAt(0).getWidth() > 0) {
                return row.getChildAt(0).getWidth();
            }
            return Math.max(engine.dpf(48f), (getWidth() - engine.dpf(8f)) / Math.max(1, options.length));
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            if (lensCenterX.x < 0f && getWidth() > 0) {
                lensCenterX.x = optionCenterX(selectedIndex);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0f || h <= 0f) return;

            trackBounds.set(0f, 0f, w, h);
            BackdropProvider bp = findBackdropProvider(this);
            LiquidGlassEngine.BackdropBuffer buf = bp != null ? bp.getBackdropBuffer() : null;
            computeRelativeToBackdrop(this, bp, relXY);

            trackPainter.draw(canvas, trackBounds, engine.dpf(18f), engine, buf,
                relXY[0], relXY[1],
                LiquidGlassEngine.SurfaceKind.FROSTED, false,
                engine.dark ? Color.BLACK : Color.WHITE, engine.dark ? 0.14f : 0.16f,
                0.5f, 0.2f, 0f, false);

            float cx = lensCenterX.x < 0f ? optionCenterX(selectedIndex) : lensCenterX.x;
            float lw = Math.max(engine.dpf(36f), slotWidth() - engine.dpf(2f));
            float lh = Math.max(engine.dpf(28f), h - engine.dpf(8f));
            lensBounds.set(
                Math.max(engine.dpf(4f), cx - lw * 0.5f),
                (h - lh) * 0.5f,
                Math.min(w - engine.dpf(4f), cx + lw * 0.5f),
                (h + lh) * 0.5f);

            lensPainter.draw(canvas, lensBounds, engine.dpf(14f), engine, buf,
                relXY[0] + lensBounds.left, relXY[1] + lensBounds.top,
                LiquidGlassEngine.SurfaceKind.TINTED, false,
                engine.accent, engine.dark ? 0.72f : 0.84f,
                0.5f, 0.2f, 0.2f, false);

            super.onDraw(canvas);
        }
    }

    // ==================== 6. LIQUID GLASS INPUT (GlassInput / Type) ====================

    static final class LiquidGlassInput extends LinearLayout {
        private final LiquidGlassEngine engine;
        private final LiquidGlassEngine.SurfacePainter painter = new LiquidGlassEngine.SurfacePainter();
        private final FrameLayout fieldBox;
        final EditText editText;
        private final TextView clearBtn;
        private final RectF boxRect = new RectF();
        private final int[] relXY = new int[2];
        private boolean focused = false;

        private final LiquidGlassEngine.Spring shakeSpring = new LiquidGlassEngine.Spring(0f);
        private long lastMs = 0L;
        private final Runnable shakeLoop = new Runnable() {
            @Override
            public void run() {
                long now = LiquidGlassEngine.nowMs();
                float dt = lastMs == 0L ? 0.016f : (now - lastMs) / 1000f;
                lastMs = now;
                boolean moving = LiquidGlassEngine.stepSpring(shakeSpring, 0f, 34f, 0.25f, dt);
                fieldBox.setTranslationX(shakeSpring.x);
                if (moving) postOnAnimation(this);
                else lastMs = 0L;
            }
        };

        LiquidGlassInput(Context ctx, LiquidGlassEngine engine, String label, String hint, int inputType) {
            super(ctx);
            this.engine = engine;
            setOrientation(VERTICAL);
            setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

            if (label != null && !label.isEmpty()) {
                TextView lbl = new TextView(ctx);
                lbl.setText(label);
                lbl.setTextSize(11.5f);
                lbl.setTypeface(null, Typeface.BOLD);
                lbl.setTextColor(engine.textMuted);
                lbl.setPadding(engine.dp(4f), 0, engine.dp(4f), engine.dp(4f));
                addView(lbl);
            }

            fieldBox = new FrameLayout(ctx) {
                @Override
                protected void onDraw(Canvas canvas) {
                    boxRect.set(0f, 0f, getWidth(), getHeight());
                    BackdropProvider bp = findBackdropProvider(this);
                    LiquidGlassEngine.BackdropBuffer buf = bp != null ? bp.getBackdropBuffer() : null;
                    computeRelativeToBackdrop(this, bp, relXY);
                    painter.draw(canvas, boxRect, engine.dpf(14f), engine, buf,
                        relXY[0], relXY[1],
                        LiquidGlassEngine.SurfaceKind.FROSTED, false,
                        focused ? engine.accent : (engine.dark ? Color.BLACK : Color.WHITE),
                        focused ? (engine.dark ? 0.16f : 0.10f) : (engine.dark ? 0.12f : 0.24f),
                        0.5f, 0.15f, focused ? 0.25f : 0f, false);
                    super.onDraw(canvas);
                }
            };
            fieldBox.setWillNotDraw(false);

            LinearLayout inner = new LinearLayout(ctx);
            inner.setOrientation(HORIZONTAL);
            inner.setGravity(Gravity.CENTER_VERTICAL);
            inner.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            inner.setPadding(engine.dp(10f), engine.dp(2f), engine.dp(12f), engine.dp(2f));

            editText = new EditText(ctx);
            editText.setHint(hint);
            editText.setTextSize(14.5f);
            editText.setSingleLine(true);
            editText.setTextColor(engine.textPrimary);
            editText.setHintTextColor(engine.textMuted);
            editText.setInputType(inputType);
            editText.setBackground(null);
            editText.setMinHeight(engine.dp(42f));
            editText.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            editText.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            editText.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            editText.setOnFocusChangeListener((v, hasFocus) -> {
                focused = hasFocus;
                fieldBox.invalidate();
            });
            inner.addView(editText, new LayoutParams(0, -2, 1f));

            // Clear droplet button (pinches in/out like GlassInput in bilalgursen/liquid-glass)
            clearBtn = new TextView(ctx);
            clearBtn.setText("×");
            clearBtn.setTextSize(16f);
            clearBtn.setTypeface(null, Typeface.BOLD);
            clearBtn.setTextColor(engine.textMuted);
            clearBtn.setGravity(Gravity.CENTER);
            clearBtn.setVisibility(View.GONE);
            clearBtn.setOnClickListener(v -> editText.setText(""));
            inner.addView(clearBtn, new LayoutParams(engine.dp(28f), engine.dp(28f)));

            editText.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    clearBtn.setVisibility(s != null && s.length() > 0 ? View.VISIBLE : View.GONE);
                }
                public void afterTextChanged(Editable e) {}
            });

            fieldBox.addView(inner, new FrameLayout.LayoutParams(-1, -2));
            addView(fieldBox, new LayoutParams(-1, -2));
        }

        String text() {
            return editText.getText().toString().trim();
        }

        void setText(String val) {
            editText.setText(val);
        }

        void shake() {
            if (engine.reducedEffects) return;
            shakeSpring.x = engine.dpf(10f);
            shakeSpring.v = engine.dpf(120f);
            removeCallbacks(shakeLoop);
            lastMs = LiquidGlassEngine.nowMs();
            postOnAnimation(shakeLoop);
        }
    }

    // ==================== 7. LIQUID GLASS SWITCH (Switch.tsx / Flip) ====================

    interface OnCheckedChangeListener {
        void onCheckedChanged(boolean checked);
    }

    static final class LiquidGlassSwitch extends View {
        private final LiquidGlassEngine engine;
        private final LiquidGlassEngine.SurfacePainter knobPainter = new LiquidGlassEngine.SurfacePainter();
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();
        private final RectF knobRect = new RectF();
        private final int[] relXY = new int[2];

        private boolean checked;
        private OnCheckedChangeListener listener;
        private final LiquidGlassEngine.Spring posSpring;
        private final LiquidGlassEngine.Spring pressSpring = new LiquidGlassEngine.Spring(0f);
        private boolean held = false;
        private long lastMs = 0L;

        private final Runnable animLoop = new Runnable() {
            @Override
            public void run() {
                long now = LiquidGlassEngine.nowMs();
                float dt = lastMs == 0L ? 0.016f : (now - lastMs) / 1000f;
                lastMs = now;
                float target = checked ? 1f : 0f;
                boolean travelling = Math.abs(posSpring.x - target) > 0.08f;
                boolean a = LiquidGlassEngine.stepSpring(posSpring, target, 15f, 0.70f, dt);
                boolean b = LiquidGlassEngine.stepSpring(
                    pressSpring, (held || travelling) ? 1f : 0f,
                    LiquidGlassEngine.PRESS_OMEGA, LiquidGlassEngine.PRESS_ZETA, dt);
                invalidate();
                if (a || b) postOnAnimation(this);
                else lastMs = 0L;
            }
        };

        LiquidGlassSwitch(Context ctx, LiquidGlassEngine engine, boolean initialChecked) {
            super(ctx);
            this.engine = engine;
            this.checked = initialChecked;
            this.posSpring = new LiquidGlassEngine.Spring(initialChecked ? 1f : 0f);
            setClickable(true);
            setFocusable(true);
        }

        void setChecked(boolean checked, boolean notify) {
            if (this.checked == checked) return;
            this.checked = checked;
            if (engine.reducedEffects) {
                posSpring.x = checked ? 1f : 0f;
                posSpring.v = 0f;
                pressSpring.x = 0f;
                invalidate();
            } else {
                startAnim();
            }
            if (notify && listener != null) listener.onCheckedChanged(checked);
        }

        void setOnCheckedChangeListener(OnCheckedChangeListener l) {
            this.listener = l;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            // Exact iOS / Switch.tsx proportion 137:60 scaled to 30dp height
            setMeasuredDimension(engine.dp(60f), engine.dp(30f));
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int act = event.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                held = true;
                if (!engine.reducedEffects) startAnim();
            } else if (act == MotionEvent.ACTION_UP) {
                held = false;
                setChecked(!checked, true);
            } else if (act == MotionEvent.ACTION_CANCEL) {
                held = false;
                if (!engine.reducedEffects) startAnim();
            }
            return true;
        }

        private void startAnim() {
            removeCallbacks(animLoop);
            lastMs = LiquidGlassEngine.nowMs();
            postOnAnimation(animLoop);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float padY = engine.dpf(3f);
            float padX = engine.dpf(4f);
            trackRect.set(padX, padY, w - padX, h - padY);
            float tr = trackRect.height() * 0.5f;

            int offCol = engine.dark ? Color.argb(55, 255, 255, 255) : Color.argb(45, 14, 58, 68);
            int onCol = engine.accent;
            float t = LiquidGlassEngine.clamp(posSpring.x, 0f, 1f);
            trackPaint.setColor(blendArgb(offCol, onCol, t));
            canvas.drawRoundRect(trackRect, tr, tr, trackPaint);

            // Knob swells into a clear glass lens while crossing the track (Switch.tsx)
            float baseKnobW = trackRect.height() * 1.28f;
            float baseKnobH = trackRect.height() - engine.dpf(4f);
            float swell = 1f + pressSpring.x * 0.24f;
            float kw = baseKnobW * swell;
            float kh = baseKnobH * swell;

            float minCx = trackRect.left + baseKnobW * 0.5f + engine.dpf(2f);
            float maxCx = trackRect.right - baseKnobW * 0.5f - engine.dpf(2f);
            float cx = LiquidGlassEngine.lerp(minCx, maxCx, t);
            float cy = trackRect.centerY();

            knobRect.set(cx - kw * 0.5f, cy - kh * 0.5f, cx + kw * 0.5f, cy + kh * 0.5f);

            BackdropProvider bp = findBackdropProvider(this);
            LiquidGlassEngine.BackdropBuffer buf = bp != null ? bp.getBackdropBuffer() : null;
            computeRelativeToBackdrop(this, bp, relXY);

            knobPainter.draw(canvas, knobRect, kh * 0.5f, engine, buf,
                relXY[0] + knobRect.left, relXY[1] + knobRect.top,
                pressSpring.x > 0.2f ? LiquidGlassEngine.SurfaceKind.CLEAR : LiquidGlassEngine.SurfaceKind.FROSTED,
                false, Color.WHITE, pressSpring.x > 0.2f ? 0.12f : 0.72f,
                0.5f, 0.25f, pressSpring.x * 0.6f, true);
        }

        private static int blendArgb(int c1, int c2, float t) {
            int a = Math.round(Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * t);
            int r = Math.round(Color.red(c1) + (Color.red(c2) - Color.red(c1)) * t);
            int g = Math.round(Color.green(c1) + (Color.green(c2) - Color.green(c1)) * t);
            int b = Math.round(Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * t);
            return Color.argb(a, r, g, b);
        }
    }

    // ==================== 8. LIQUID GLASS BADGE (GlassBadge / Flow) ====================

    static final class LiquidGlassBadge extends LinearLayout {
        private final LiquidGlassEngine engine;
        private final LiquidGlassEngine.SurfacePainter painter = new LiquidGlassEngine.SurfacePainter();
        private final RectF rect = new RectF();
        private final int[] relXY = new int[2];
        private final int badgeColor;

        LiquidGlassBadge(Context ctx, LiquidGlassEngine engine, String text, int color, int textColor, boolean withDot) {
            super(ctx);
            this.engine = engine;
            this.badgeColor = color;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            setPadding(engine.dp(10f), engine.dp(4f), engine.dp(10f), engine.dp(4f));
            setWillNotDraw(false);

            if (withDot) {
                View dot = new View(ctx) {
                    private final Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    @Override
                    protected void onDraw(Canvas canvas) {
                        dp.setColor(color);
                        float r = Math.min(getWidth(), getHeight()) * 0.5f;
                        canvas.drawCircle(getWidth() * 0.5f, getHeight() * 0.5f, r, dp);
                    }
                };
                addView(dot, new LayoutParams(engine.dp(7f), engine.dp(7f)));
                View sp = new View(ctx);
                addView(sp, new LayoutParams(engine.dp(6f), 1));
            }

            TextView tv = new TextView(ctx);
            tv.setText(text);
            tv.setTextSize(11.5f);
            tv.setTypeface(null, Typeface.BOLD);
            tv.setTextColor(textColor);
            tv.setSingleLine(true);
            addView(tv);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            rect.set(0f, 0f, getWidth(), getHeight());
            BackdropProvider bp = findBackdropProvider(this);
            LiquidGlassEngine.BackdropBuffer buf = bp != null ? bp.getBackdropBuffer() : null;
            computeRelativeToBackdrop(this, bp, relXY);
            painter.draw(canvas, rect, getHeight() * 0.5f, engine, buf,
                relXY[0], relXY[1],
                LiquidGlassEngine.SurfaceKind.FROSTED, false,
                badgeColor, engine.dark ? 0.22f : 0.14f,
                0.5f, 0.2f, 0f, false);
            super.onDraw(canvas);
        }
    }

    // ==================== 9. VISUAL BP GAUGE BAR ====================

    static final class LiquidBpGaugeView extends View {
        private final LiquidGlassEngine engine;
        private final float fraction;
        private final int markerColor;
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF barRect = new RectF();

        LiquidBpGaugeView(Context ctx, LiquidGlassEngine engine, float fraction, int markerColor) {
            super(ctx);
            this.engine = engine;
            this.fraction = LiquidGlassEngine.clamp(fraction, 0.06f, 0.94f);
            this.markerColor = markerColor;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            setMeasuredDimension(w, engine.dp(22f));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            if (w <= 0f) return;
            float padX = engine.dpf(8f);
            float barH = engine.dpf(7f);
            float cy = h * 0.5f;
            barRect.set(padX, cy - barH * 0.5f, w - padX, cy + barH * 0.5f);

            int[] cols = {
                Color.rgb(56, 189, 248),   // Low
                Color.rgb(16, 185, 129),   // Normal
                Color.rgb(245, 158, 11),   // Elevated
                Color.rgb(234, 88, 12),    // Stage 1
                Color.rgb(225, 29, 72)     // Stage 2 / Crisis
            };
            barPaint.setShader(new LinearGradient(
                barRect.left, 0f, barRect.right, 0f,
                cols, new float[]{0f, 0.30f, 0.50f, 0.72f, 1f}, Shader.TileMode.CLAMP));
            barPaint.setAlpha(engine.dark ? 190 : 210);
            canvas.drawRoundRect(barRect, barH * 0.5f, barH * 0.5f, barPaint);
            barPaint.setShader(null);

            float mx = LiquidGlassEngine.lerp(barRect.left, barRect.right, fraction);
            dotPaint.setColor(Color.argb(90, Color.red(markerColor), Color.green(markerColor), Color.blue(markerColor)));
            canvas.drawCircle(mx, cy, engine.dpf(9f), dotPaint);
            dotPaint.setColor(Color.WHITE);
            canvas.drawCircle(mx, cy, engine.dpf(6.2f), dotPaint);
            dotPaint.setColor(markerColor);
            canvas.drawCircle(mx, cy, engine.dpf(4.2f), dotPaint);
        }
    }

    // ==================== 10. INTERACTIVE LIQUID BP TREND CHART ====================

    static final class ChartPoint {
        final int sys;
        final int dia;
        final Integer pulse;
        final String label;

        ChartPoint(int sys, int dia, Integer pulse, String label) {
            this.sys = sys;
            this.dia = dia;
            this.pulse = pulse;
            this.label = label;
        }
    }

    static final class LiquidBpChartView extends View {
        private final LiquidGlassEngine engine;
        private List<ChartPoint> points;
        private int selectedIndex = -1;

        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tipBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tipBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tipTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path linePath = new Path();
        private final Path areaPath = new Path();
        private final RectF tipRect = new RectF();

        LiquidBpChartView(Context ctx, LiquidGlassEngine engine, List<ChartPoint> points) {
            super(ctx);
            this.engine = engine;
            this.points = points;
            if (points != null && !points.isEmpty()) {
                this.selectedIndex = points.size() - 1;
            }

            gridPaint.setColor(engine.dividerColor);
            gridPaint.setStrokeWidth(engine.dpf(1f));
            gridPaint.setPathEffect(new DashPathEffect(new float[]{engine.dpf(4f), engine.dpf(4f)}, 0f));

            bandPaint.setColor(Color.argb(engine.dark ? 26 : 20, 16, 185, 129));

            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(engine.dpf(2.6f));
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            linePaint.setStrokeJoin(Paint.Join.ROUND);

            axisPaint.setColor(engine.textMuted);
            axisPaint.setTextSize(engine.dpf(10.5f));
            axisPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

            tipBorderPaint.setStyle(Paint.Style.STROKE);
            tipBorderPaint.setStrokeWidth(engine.dpf(1f));

            tipTextPaint.setColor(engine.textPrimary);
            tipTextPaint.setTextSize(engine.dpf(11f));
            tipTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        }

        void setPoints(List<ChartPoint> points) {
            this.points = points;
            this.selectedIndex = (points != null && !points.isEmpty()) ? points.size() - 1 : -1;
            invalidate();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (points == null || points.size() < 2) return super.onTouchEvent(event);
            float leftPad = engine.dpf(36f);
            float rightPad = engine.dpf(14f);
            float chartW = getWidth() - leftPad - rightPad;
            if (chartW <= 0f) return super.onTouchEvent(event);

            int act = event.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
                float frac = LiquidGlassEngine.clamp((event.getX() - leftPad) / chartW, 0f, 1f);
                int idx = Math.round(frac * (points.size() - 1));
                if (idx != selectedIndex) {
                    selectedIndex = idx;
                    invalidate();
                }
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            return super.onTouchEvent(event);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (points == null || points.size() < 2) return;

            int w = getWidth(), h = getHeight();
            float leftPad = engine.dpf(36f);
            float rightPad = engine.dpf(14f);
            float topPad = engine.dpf(34f);
            float bottomPad = engine.dpf(22f);
            float chartW = w - leftPad - rightPad;
            float chartH = h - topPad - bottomPad;
            if (chartW <= 0f || chartH <= 0f) return;

            int minV = Integer.MAX_VALUE, maxV = Integer.MIN_VALUE;
            for (ChartPoint p : points) {
                minV = Math.min(minV, Math.min(p.sys, p.dia));
                maxV = Math.max(maxV, Math.max(p.sys, p.dia));
            }
            minV = Math.max(40, ((minV - 10) / 10) * 10);
            maxV = Math.min(260, ((maxV + 16) / 10) * 10);
            if (maxV - minV < 40) maxV = minV + 40;

            // Subtle normal BP corridor (80 - 120)
            if (120 > minV && 80 < maxV) {
                float yTop = topPad + chartH * (1f - LiquidGlassEngine.clamp((120f - minV) / (maxV - minV), 0f, 1f));
                float yBot = topPad + chartH * (1f - LiquidGlassEngine.clamp((80f - minV) / (maxV - minV), 0f, 1f));
                canvas.drawRect(leftPad, yTop, w - rightPad, yBot, bandPaint);
            }

            // Grid lines + Y axis labels
            int steps = 3;
            for (int i = 0; i <= steps; i++) {
                float frac = i / (float) steps;
                float y = topPad + chartH * frac;
                canvas.drawLine(leftPad, y, w - rightPad, y, gridPaint);
                int val = Math.round(maxV - frac * (maxV - minV));
                canvas.drawText(String.valueOf(val), engine.dpf(2f), y + engine.dpf(3.5f), axisPaint);
            }

            drawSeries(canvas, false, engine.diaColor, leftPad, topPad, chartW, chartH, minV, maxV);
            drawSeries(canvas, true, engine.sysColor, leftPad, topPad, chartW, chartH, minV, maxV);

            // X-axis date labels (first, middle, last)
            int n = points.size();
            drawXLabel(canvas, points.get(0).label, leftPad, h - engine.dpf(4f), Paint.Align.LEFT);
            if (n > 3) {
                int mid = n / 2;
                float mx = leftPad + (mid / (float) (n - 1)) * chartW;
                drawXLabel(canvas, points.get(mid).label, mx, h - engine.dpf(4f), Paint.Align.CENTER);
            }
            drawXLabel(canvas, points.get(n - 1).label, w - rightPad, h - engine.dpf(4f), Paint.Align.RIGHT);

            // Selected point glass cursor & tooltip
            if (selectedIndex >= 0 && selectedIndex < n) {
                ChartPoint sel = points.get(selectedIndex);
                float sx = leftPad + (selectedIndex / (float) (n - 1)) * chartW;
                canvas.drawLine(sx, topPad - engine.dpf(4f), sx, topPad + chartH, gridPaint);

                String msg = sel.sys + "/" + sel.dia + (sel.pulse != null ? " • ♥ " + sel.pulse : "") + "  (" + sel.label + ")";
                float tw = tipTextPaint.measureText(msg) + engine.dpf(18f);
                float th = engine.dpf(22f);
                float tx = LiquidGlassEngine.clamp(sx - tw * 0.5f, leftPad, w - rightPad - tw);
                tipRect.set(tx, engine.dpf(4f), tx + tw, engine.dpf(4f) + th);

                tipBgPaint.setColor(engine.dark ? Color.argb(215, 16, 48, 58) : Color.argb(228, 255, 255, 255));
                canvas.drawRoundRect(tipRect, th * 0.5f, th * 0.5f, tipBgPaint);
                tipBorderPaint.setColor(engine.dark ? Color.argb(120, 94, 234, 212) : Color.argb(140, 11, 118, 120));
                canvas.drawRoundRect(tipRect, th * 0.5f, th * 0.5f, tipBorderPaint);

                Paint.FontMetrics fm = tipTextPaint.getFontMetrics();
                float textY = tipRect.centerY() - (fm.ascent + fm.descent) * 0.5f;
                tipTextPaint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(msg, tipRect.centerX(), textY, tipTextPaint);
            }
        }

        private void drawXLabel(Canvas canvas, String text, float x, float y, Paint.Align align) {
            if (text == null || text.isEmpty()) return;
            axisPaint.setTextAlign(align);
            canvas.drawText(text, x, y, axisPaint);
            axisPaint.setTextAlign(Paint.Align.LEFT);
        }

        private void drawSeries(Canvas canvas, boolean isSys, int color,
                                float leftPad, float topPad, float chartW, float chartH,
                                int minV, int maxV) {
            int n = points.size();
            linePath.reset();
            areaPath.reset();
            float prevX = 0f, prevY = 0f, lastX = 0f;

            for (int i = 0; i < n; i++) {
                float x = leftPad + (i / (float) (n - 1)) * chartW;
                int val = isSys ? points.get(i).sys : points.get(i).dia;
                float norm = (val - minV) / (float) (maxV - minV);
                float y = topPad + chartH * (1f - norm);
                if (i == 0) {
                    linePath.moveTo(x, y);
                    areaPath.moveTo(x, topPad + chartH);
                    areaPath.lineTo(x, y);
                } else {
                    float midX = (prevX + x) * 0.5f;
                    linePath.cubicTo(midX, prevY, midX, y, x, y);
                    areaPath.cubicTo(midX, prevY, midX, y, x, y);
                }
                prevX = x;
                prevY = y;
                lastX = x;
            }
            areaPath.lineTo(lastX, topPad + chartH);
            areaPath.close();

            int r = Color.red(color), g = Color.green(color), b = Color.blue(color);
            fillPaint.setShader(new LinearGradient(
                0f, topPad, 0f, topPad + chartH,
                Color.argb(engine.dark ? 78 : 50, r, g, b),
                Color.argb(0, r, g, b), Shader.TileMode.CLAMP));
            canvas.drawPath(areaPath, fillPaint);

            linePaint.setColor(color);
            canvas.drawPath(linePath, linePaint);

            for (int i = 0; i < n; i++) {
                float x = leftPad + (i / (float) (n - 1)) * chartW;
                int val = isSys ? points.get(i).sys : points.get(i).dia;
                float norm = (val - minV) / (float) (maxV - minV);
                float y = topPad + chartH * (1f - norm);
                boolean isSel = i == selectedIndex;
                dotPaint.setColor(engine.dark ? Color.rgb(12, 36, 44) : Color.WHITE);
                canvas.drawCircle(x, y, engine.dpf(isSel ? 6.2f : 4.4f), dotPaint);
                dotPaint.setColor(color);
                canvas.drawCircle(x, y, engine.dpf(isSel ? 4.1f : 2.8f), dotPaint);
            }
        }
    }
}
