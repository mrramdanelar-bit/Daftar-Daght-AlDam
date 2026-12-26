package dz.daftaridaght;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RoundRectShape;
import android.view.View;

import java.util.List;

/**
 * Glassmorphism design system for Daftar Daght AlDam.
 * Supports both Light Crystal Glass and Dark Aurora Glass themes across API 23-35.
 */
final class GlassTheme {
    final boolean dark;
    private final float density;

    final int accent;
    final int accentStrong;
    final int accentSoft;
    final int textPrimary;
    final int textMuted;
    final int textOnAccent;
    final int dangerText;
    final int dangerBg;
    final int dangerBorder;
    final int warningText;
    final int cardTop;
    final int cardBottom;
    final int cardRimStart;
    final int cardRimEnd;
    final int cardSheen;
    final int cardShadow;
    final int dialogBg;
    final int inputTop;
    final int inputBottom;
    final int inputRim;
    final int inputFocusedRim;
    final int dividerColor;
    final int chipBg;
    final int chipBorder;
    final int sysColor;
    final int diaColor;
    final int pulseColor;
    final int rippleColor;

    GlassTheme(Context ctx, boolean dark) {
        this.dark = dark;
        this.density = ctx.getResources().getDisplayMetrics().density;

        if (dark) {
            accent = Color.rgb(94, 234, 212);          // #5EEAD4
            accentStrong = Color.rgb(13, 148, 136);    // #0D9488
            accentSoft = Color.argb(46, 45, 212, 191);
            textPrimary = Color.rgb(240, 253, 250);    // #F0FDFA
            textMuted = Color.rgb(163, 198, 202);
            textOnAccent = Color.WHITE;
            dangerText = Color.rgb(253, 164, 175);     // #FDA4AF
            dangerBg = Color.argb(46, 244, 63, 94);
            dangerBorder = Color.argb(105, 251, 113, 133);
            warningText = Color.rgb(252, 211, 77);
            cardTop = Color.argb(38, 255, 255, 255);
            cardBottom = Color.argb(16, 255, 255, 255);
            cardRimStart = Color.argb(95, 255, 255, 255);
            cardRimEnd = Color.argb(42, 94, 234, 212);
            cardSheen = Color.argb(40, 255, 255, 255);
            cardShadow = Color.argb(64, 0, 12, 18);
            dialogBg = Color.argb(232, 12, 38, 46);
            inputTop = Color.argb(28, 255, 255, 255);
            inputBottom = Color.argb(14, 255, 255, 255);
            inputRim = Color.argb(62, 255, 255, 255);
            inputFocusedRim = Color.argb(180, 94, 234, 212);
            dividerColor = Color.argb(38, 255, 255, 255);
            chipBg = Color.argb(32, 255, 255, 255);
            chipBorder = Color.argb(60, 255, 255, 255);
            sysColor = Color.rgb(251, 113, 133);       // #FB7185
            diaColor = Color.rgb(56, 189, 248);        // #38BDF8
            pulseColor = Color.rgb(52, 211, 153);      // #34D399
            rippleColor = Color.argb(64, 255, 255, 255);
        } else {
            accent = Color.rgb(11, 114, 116);          // #0B7274
            accentStrong = Color.rgb(13, 138, 136);    // #0D8A88
            accentSoft = Color.argb(30, 13, 148, 136);
            textPrimary = Color.rgb(14, 42, 48);       // #0E2A30
            textMuted = Color.rgb(74, 107, 112);       // #4A6B70
            textOnAccent = Color.WHITE;
            dangerText = Color.rgb(190, 18, 60);       // #BE123C
            dangerBg = Color.argb(28, 225, 29, 72);
            dangerBorder = Color.argb(72, 225, 29, 72);
            warningText = Color.rgb(180, 83, 9);
            cardTop = Color.argb(192, 255, 255, 255);
            cardBottom = Color.argb(122, 255, 255, 255);
            cardRimStart = Color.argb(235, 255, 255, 255);
            cardRimEnd = Color.argb(95, 13, 148, 136);
            cardSheen = Color.argb(120, 255, 255, 255);
            cardShadow = Color.argb(26, 12, 54, 64);
            dialogBg = Color.argb(242, 238, 248, 249);
            inputTop = Color.argb(176, 255, 255, 255);
            inputBottom = Color.argb(125, 255, 255, 255);
            inputRim = Color.argb(190, 255, 255, 255);
            inputFocusedRim = Color.argb(165, 13, 138, 136);
            dividerColor = Color.argb(38, 14, 72, 80);
            chipBg = Color.argb(140, 255, 255, 255);
            chipBorder = Color.argb(210, 255, 255, 255);
            sysColor = Color.rgb(225, 29, 72);         // #E11D48
            diaColor = Color.rgb(2, 132, 199);         // #0284C7
            pulseColor = Color.rgb(5, 150, 105);       // #059669
            rippleColor = Color.argb(38, 13, 114, 116);
        }
    }

    int dp(float v) {
        return (int) (v * density + 0.5f);
    }

    float dpf(float v) {
        return v * density;
    }

    Drawable backdrop() {
        return new BackdropDrawable(dark);
    }

    Drawable glassCard(float radiusDp) {
        return new GlassSurfaceDrawable(
            cardTop, cardBottom, cardRimStart, cardRimEnd,
            cardSheen, cardShadow, dpf(radiusDp), dpf(1.2f), dpf(4));
    }

    Drawable glassSubCard(float radiusDp) {
        int top = dark ? Color.argb(26, 255, 255, 255) : Color.argb(150, 255, 255, 255);
        int bot = dark ? Color.argb(12, 255, 255, 255) : Color.argb(95, 255, 255, 255);
        int rimS = dark ? Color.argb(72, 255, 255, 255) : Color.argb(220, 255, 255, 255);
        int rimE = dark ? Color.argb(28, 94, 234, 212) : Color.argb(60, 13, 148, 136);
        return new GlassSurfaceDrawable(
            top, bot, rimS, rimE,
            dark ? Color.argb(26, 255, 255, 255) : Color.argb(95, 255, 255, 255),
            0, dpf(radiusDp), dpf(1f), 0);
    }

    Drawable glassHeader(float radiusDp) {
        int top = dark ? Color.argb(138, 15, 118, 110) : Color.argb(228, 13, 126, 124);
        int bot = dark ? Color.argb(96, 14, 100, 128) : Color.argb(208, 10, 96, 118);
        int rimS = Color.argb(dark ? 120 : 185, 255, 255, 255);
        int rimE = Color.argb(dark ? 55 : 90, 94, 234, 212);
        int sheen = Color.argb(dark ? 52 : 76, 255, 255, 255);
        int shadow = Color.argb(dark ? 90 : 48, 6, 48, 56);
        return new GlassSurfaceDrawable(
            top, bot, rimS, rimE, sheen, shadow, dpf(radiusDp), dpf(1.3f), dpf(6));
    }

    Drawable glassDialog(float radiusDp) {
        int rimS = dark ? Color.argb(110, 255, 255, 255) : Color.argb(245, 255, 255, 255);
        int rimE = dark ? Color.argb(48, 94, 234, 212) : Color.argb(90, 13, 148, 136);
        return new GlassSurfaceDrawable(
            dialogBg,
            dark ? Color.argb(220, 8, 28, 36) : Color.argb(226, 224, 241, 244),
            rimS, rimE,
            dark ? Color.argb(38, 255, 255, 255) : Color.argb(130, 255, 255, 255),
            0, dpf(radiusDp), dpf(1.3f), 0);
    }

    Drawable glassInput(float radiusDp) {
        return new GlassSurfaceDrawable(
            inputTop, inputBottom, inputRim, inputFocusedRim,
            dark ? Color.argb(22, 255, 255, 255) : Color.argb(90, 255, 255, 255),
            0, dpf(radiusDp), dpf(1.1f), 0);
    }

    Drawable glassPrimaryButton(float radiusDp) {
        int top = dark ? Color.argb(220, 20, 168, 156) : Color.argb(235, 14, 142, 138);
        int bot = dark ? Color.argb(200, 10, 118, 145) : Color.argb(228, 9, 102, 122);
        int rimS = Color.argb(170, 255, 255, 255);
        int rimE = Color.argb(65, 94, 234, 212);
        Drawable base = new GlassSurfaceDrawable(
            top, bot, rimS, rimE,
            Color.argb(68, 255, 255, 255),
            Color.argb(dark ? 70 : 40, 6, 60, 70),
            dpf(radiusDp), dpf(1.1f), dpf(3));
        return wrapRipple(base, Color.argb(72, 255, 255, 255), radiusDp);
    }

    Drawable glassSecondaryButton(float radiusDp) {
        int top = dark ? Color.argb(44, 255, 255, 255) : Color.argb(182, 255, 255, 255);
        int bot = dark ? Color.argb(22, 255, 255, 255) : Color.argb(122, 255, 255, 255);
        int rimS = dark ? Color.argb(100, 255, 255, 255) : Color.argb(240, 255, 255, 255);
        int rimE = dark ? Color.argb(40, 94, 234, 212) : Color.argb(86, 13, 148, 136);
        Drawable base = new GlassSurfaceDrawable(
            top, bot, rimS, rimE,
            dark ? Color.argb(30, 255, 255, 255) : Color.argb(105, 255, 255, 255),
            0, dpf(radiusDp), dpf(1.1f), 0);
        return wrapRipple(base, rippleColor, radiusDp);
    }

    Drawable glassDangerButton(float radiusDp) {
        int top = dark ? Color.argb(60, 244, 63, 94) : Color.argb(42, 225, 29, 72);
        int bot = dark ? Color.argb(34, 244, 63, 94) : Color.argb(22, 225, 29, 72);
        Drawable base = new GlassSurfaceDrawable(
            top, bot, dangerBorder, dangerBorder,
            Color.argb(dark ? 28 : 70, 255, 255, 255),
            0, dpf(radiusDp), dpf(1f), 0);
        return wrapRipple(base, Color.argb(56, 225, 29, 72), radiusDp);
    }

    Drawable glassAccentChip(boolean selected, float radiusDp) {
        if (selected) return glassPrimaryButton(radiusDp);
        return glassSecondaryButton(radiusDp);
    }

    Drawable glassHeaderIconButton(float radiusDp) {
        Drawable base = new GlassSurfaceDrawable(
            Color.argb(52, 255, 255, 255),
            Color.argb(24, 255, 255, 255),
            Color.argb(140, 255, 255, 255),
            Color.argb(58, 255, 255, 255),
            Color.argb(50, 255, 255, 255),
            0, dpf(radiusDp), dpf(1f), 0);
        return wrapRipple(base, Color.argb(72, 255, 255, 255), radiusDp);
    }

    Drawable glassAvatar(int seedColor) {
        int r = Color.red(seedColor), g = Color.green(seedColor), b = Color.blue(seedColor);
        int top = Color.argb(dark ? 115 : 195, r, g, b);
        int bot = Color.argb(dark ? 65 : 140, r, g, b);
        return new GlassSurfaceDrawable(
            top, bot,
            Color.argb(175, 255, 255, 255),
            Color.argb(70, r, g, b),
            Color.argb(70, 255, 255, 255),
            0, dpf(24), dpf(1.2f), 0);
    }

    Drawable glassPill(int color) {
        int r = Color.red(color), g = Color.green(color), b = Color.blue(color);
        int top = Color.argb(dark ? 54 : 34, r, g, b);
        int bot = Color.argb(dark ? 34 : 20, r, g, b);
        int rim = Color.argb(dark ? 120 : 88, r, g, b);
        return new GlassSurfaceDrawable(
            top, bot, rim, rim,
            Color.argb(dark ? 22 : 55, 255, 255, 255),
            0, dpf(18), dpf(1f), 0);
    }

    Drawable glassCircleDot(int color) {
        return new GlassSurfaceDrawable(
            color, color,
            Color.argb(130, 255, 255, 255),
            Color.argb(60, 255, 255, 255),
            0, 0, dpf(10), dpf(0.8f), 0);
    }

    private Drawable wrapRipple(Drawable content, int color, float radiusDp) {
        float r = dpf(radiusDp);
        float[] radii = {r, r, r, r, r, r, r, r};
        ShapeDrawable mask = new ShapeDrawable(new RoundRectShape(radii, null, null));
        mask.getPaint().setColor(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(color), content, mask);
    }

    /** Informational BP category badge (not a medical diagnosis). */
    static final class BpStatus {
        final String label;
        final int color;
        final int textColor;

        BpStatus(String label, int color, int textColor) {
            this.label = label;
            this.color = color;
            this.textColor = textColor;
        }
    }

    BpStatus classify(int sys, int dia) {
        if (sys >= 180 || dia >= 120) {
            return new BpStatus("مرتفع جدًا", Color.rgb(225, 29, 72),
                dark ? Color.rgb(253, 164, 175) : Color.rgb(190, 18, 60));
        } else if (sys >= 140 || dia >= 90) {
            return new BpStatus("مرتفع (2)", Color.rgb(239, 68, 68),
                dark ? Color.rgb(252, 165, 165) : Color.rgb(185, 28, 28));
        } else if (sys >= 130 || dia >= 80) {
            return new BpStatus("مرتفع (1)", Color.rgb(234, 88, 12),
                dark ? Color.rgb(253, 186, 116) : Color.rgb(194, 65, 12));
        } else if (sys >= 120 && dia < 80) {
            return new BpStatus("مرتفع قليلاً", Color.rgb(217, 119, 6),
                dark ? Color.rgb(252, 211, 77) : Color.rgb(161, 98, 7));
        } else if (sys < 90 || dia < 60) {
            return new BpStatus("منخفض", Color.rgb(2, 132, 199),
                dark ? Color.rgb(125, 211, 252) : Color.rgb(3, 105, 161));
        } else {
            return new BpStatus("ضمن الطبيعي", Color.rgb(16, 185, 129),
                dark ? Color.rgb(110, 231, 183) : Color.rgb(4, 120, 87));
        }
    }

    int avatarColorFor(String name) {
        int[] palette = {
            Color.rgb(13, 148, 136),
            Color.rgb(2, 132, 199),
            Color.rgb(5, 150, 105),
            Color.rgb(14, 116, 144),
            Color.rgb(217, 119, 6),
            Color.rgb(225, 29, 72)
        };
        int hash = name == null ? 0 : (name.hashCode() & 0x7fffffff);
        return palette[hash % palette.length];
    }

    /** Multi-layered atmospheric backdrop with luminous soft orbs for glass refraction. */
    private static final class BackdropDrawable extends Drawable {
        private final boolean dark;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        BackdropDrawable(boolean dark) {
            this.dark = dark;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float w = b.width();
            float h = b.height();
            if (w <= 0 || h <= 0) return;

            int[] baseColors = dark
                ? new int[]{Color.rgb(6, 26, 34), Color.rgb(10, 44, 52), Color.rgb(7, 29, 38)}
                : new int[]{Color.rgb(209, 235, 240), Color.rgb(232, 246, 244), Color.rgb(202, 229, 238)};

            paint.setShader(new LinearGradient(
                0, 0, w, h, baseColors, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(b, paint);

            // Orb 1: Luminous teal top-right
            drawOrb(canvas, w * 0.88f, h * 0.10f, Math.max(w, h) * 0.42f,
                dark ? Color.argb(102, 20, 184, 166) : Color.argb(92, 45, 212, 191));

            // Orb 2: Glacial sky-blue top-left
            drawOrb(canvas, w * 0.08f, h * 0.22f, Math.max(w, h) * 0.36f,
                dark ? Color.argb(90, 14, 165, 233) : Color.argb(82, 56, 189, 248));

            // Orb 3: Gentle coral-rose middle glow (heart accent)
            drawOrb(canvas, w * 0.16f, h * 0.56f, Math.max(w, h) * 0.32f,
                dark ? Color.argb(46, 251, 113, 133) : Color.argb(38, 251, 113, 133));

            // Orb 4: Soft emerald bottom-right
            drawOrb(canvas, w * 0.86f, h * 0.78f, Math.max(w, h) * 0.40f,
                dark ? Color.argb(74, 16, 185, 129) : Color.argb(66, 52, 211, 153));

            // Orb 5: Bright frosted highlight behind bottom area
            drawOrb(canvas, w * 0.32f, h * 0.92f, Math.max(w, h) * 0.35f,
                dark ? Color.argb(56, 56, 189, 248) : Color.argb(115, 255, 255, 255));

            paint.setShader(null);
        }

        private void drawOrb(Canvas c, float cx, float cy, float r, int color) {
            int transparent = Color.argb(0, Color.red(color), Color.green(color), Color.blue(color));
            paint.setShader(new RadialGradient(cx, cy, r, color, transparent, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, paint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /** Frosted glass rounded surface with gradient fill, top specular sheen, and rim border. */
    private static final class GlassSurfaceDrawable extends Drawable {
        private final int fillTop, fillBottom, rimStart, rimEnd, sheen, shadow;
        private final float radius, strokeWidth, shadowInset;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final RectF shadowRect = new RectF();
        private final Path clipPath = new Path();

        GlassSurfaceDrawable(int fillTop, int fillBottom, int rimStart, int rimEnd,
                             int sheen, int shadow, float radius, float strokeWidth, float shadowInset) {
            this.fillTop = fillTop;
            this.fillBottom = fillBottom;
            this.rimStart = rimStart;
            this.rimEnd = rimEnd;
            this.sheen = sheen;
            this.shadow = shadow;
            this.radius = radius;
            this.strokeWidth = strokeWidth;
            this.shadowInset = shadowInset;
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(strokeWidth);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;

            float pad = shadow > 0 ? shadowInset * 0.4f : 0f;
            float half = strokeWidth / 2f;

            rect.set(b.left + pad + half, b.top + half, b.right - pad - half, b.bottom - (shadow > 0 ? shadowInset : half));
            if (rect.width() <= 0f || rect.height() <= 0f) return;
            float r = Math.max(0f, Math.min(radius, Math.min(rect.width(), rect.height()) / 2f));

            // Soft layered drop shadow for floating glass depth
            if (shadow != 0 && shadowInset > 0) {
                int sr = Color.red(shadow), sg = Color.green(shadow), sb = Color.blue(shadow), sa = Color.alpha(shadow);
                shadowPaint.setColor(Color.argb(sa / 2, sr, sg, sb));
                shadowRect.set(rect.left + 1f, rect.top + shadowInset * 0.5f, rect.right - 1f, rect.bottom + shadowInset * 0.85f);
                canvas.drawRoundRect(shadowRect, r, r, shadowPaint);

                shadowPaint.setColor(Color.argb(sa, sr, sg, sb));
                shadowRect.set(rect.left + 2f, rect.top + shadowInset * 0.3f, rect.right - 2f, rect.bottom + shadowInset * 0.45f);
                canvas.drawRoundRect(shadowRect, r, r, shadowPaint);
            }

            // Frosted translucent gradient body
            fillPaint.setShader(new LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                fillTop, fillBottom, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, r, r, fillPaint);

            // Top specular sheen strip simulating light refracting across curved glass
            if (sheen != 0) {
                float sheenHeight = Math.min(rect.height() * 0.42f, r * 1.4f + 24f);
                if (sheenHeight > 0.5f) {
                    sheenPaint.setShader(new LinearGradient(
                        rect.left, rect.top, rect.left, rect.top + sheenHeight,
                        sheen, Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP));
                    if (r > 0f) {
                        clipPath.reset();
                        clipPath.addRoundRect(rect, r, r, Path.Direction.CW);
                        canvas.save();
                        canvas.clipPath(clipPath);
                        canvas.drawRect(rect.left, rect.top, rect.right, rect.top + sheenHeight, sheenPaint);
                        canvas.restore();
                    } else {
                        canvas.drawRect(rect.left, rect.top, rect.right, rect.top + sheenHeight, sheenPaint);
                    }
                }
            }

            // Crisp specular rim border
            if (strokeWidth > 0 && (Color.alpha(rimStart) > 0 || Color.alpha(rimEnd) > 0)) {
                rimPaint.setShader(new LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    rimStart, rimEnd, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(rect, r, r, rimPaint);
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Lightweight frosted-glass trend chart for recent blood pressure readings. */
    static final class BpTrendChartView extends View {
        private final GlassTheme theme;
        private final List<int[]> points; // [sys, dia] ordered oldest -> newest
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path linePath = new Path();
        private final Path areaPath = new Path();

        BpTrendChartView(Context ctx, GlassTheme theme, List<int[]> points) {
            super(ctx);
            this.theme = theme;
            this.points = points;

            gridPaint.setColor(theme.dividerColor);
            gridPaint.setStrokeWidth(theme.dpf(1));
            gridPaint.setPathEffect(new DashPathEffect(new float[]{theme.dpf(4), theme.dpf(4)}, 0));

            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(theme.dpf(2.6f));
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            linePaint.setStrokeJoin(Paint.Join.ROUND);

            labelPaint.setColor(theme.textMuted);
            labelPaint.setTextSize(theme.dpf(10.5f));
            labelPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (points == null || points.size() < 2) return;

            int w = getWidth();
            int h = getHeight();
            float leftPad = theme.dpf(34);
            float rightPad = theme.dpf(12);
            float topPad = theme.dpf(14);
            float bottomPad = theme.dpf(18);
            float chartW = w - leftPad - rightPad;
            float chartH = h - topPad - bottomPad;
            if (chartW <= 0 || chartH <= 0) return;

            int minV = Integer.MAX_VALUE, maxV = Integer.MIN_VALUE;
            for (int[] p : points) {
                minV = Math.min(minV, Math.min(p[0], p[1]));
                maxV = Math.max(maxV, Math.max(p[0], p[1]));
            }
            minV = Math.max(40, (minV - 10) / 10 * 10);
            maxV = Math.min(260, ((maxV + 14) / 10) * 10);
            if (maxV - minV < 40) maxV = minV + 40;

            // Grid lines (3 horizontal guides)
            int steps = 3;
            for (int i = 0; i <= steps; i++) {
                float frac = i / (float) steps;
                float y = topPad + chartH * frac;
                canvas.drawLine(leftPad, y, w - rightPad, y, gridPaint);
                int val = Math.round(maxV - frac * (maxV - minV));
                canvas.drawText(String.valueOf(val), theme.dpf(2), y + theme.dpf(3.5f), labelPaint);
            }

            drawSeries(canvas, 1, theme.diaColor, leftPad, topPad, chartW, chartH, minV, maxV);
            drawSeries(canvas, 0, theme.sysColor, leftPad, topPad, chartW, chartH, minV, maxV);
        }

        private void drawSeries(Canvas canvas, int idx, int color,
                                float leftPad, float topPad, float chartW, float chartH,
                                int minV, int maxV) {
            int n = points.size();
            linePath.reset();
            areaPath.reset();

            float prevX = 0, prevY = 0;
            float lastX = 0;

            for (int i = 0; i < n; i++) {
                float x = leftPad + (n == 1 ? chartW / 2f : (i / (float) (n - 1)) * chartW);
                float norm = (points.get(i)[idx] - minV) / (float) (maxV - minV);
                float y = topPad + chartH * (1f - norm);

                if (i == 0) {
                    linePath.moveTo(x, y);
                    areaPath.moveTo(x, topPad + chartH);
                    areaPath.lineTo(x, y);
                } else {
                    float midX = (prevX + x) / 2f;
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
                0, topPad, 0, topPad + chartH,
                Color.argb(theme.dark ? 78 : 52, r, g, b),
                Color.argb(0, r, g, b), Shader.TileMode.CLAMP));
            canvas.drawPath(areaPath, fillPaint);

            linePaint.setColor(color);
            canvas.drawPath(linePath, linePaint);

            for (int i = 0; i < n; i++) {
                float x = leftPad + (n == 1 ? chartW / 2f : (i / (float) (n - 1)) * chartW);
                float norm = (points.get(i)[idx] - minV) / (float) (maxV - minV);
                float y = topPad + chartH * (1f - norm);
                dotPaint.setColor(theme.dark ? Color.rgb(12, 38, 46) : Color.WHITE);
                canvas.drawCircle(x, y, theme.dpf(4.6f), dotPaint);
                dotPaint.setColor(color);
                canvas.drawCircle(x, y, theme.dpf(2.9f), dotPaint);
            }
        }
    }
}
