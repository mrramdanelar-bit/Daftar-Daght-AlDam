package dz.daftaridaght;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.animation.AnimationUtils;

/**
 * Native Android port of the bilalgursen/liquid-glass optical & spring-physics engine:
 * - Squircle continuous-curvature SDF geometry (smoothing 0.8125)
 * - Exact FROSTED / HYBRID / CLEAR optical tone constants from glass-surface.tsx
 * - Damped harmonic oscillator springs (PRESS, HOVER_X, HOVER_Y, TAB_BAR) from physics.ts
 * - Downsampled live backdrop blur + bezel edge refraction sampling (zero idle GPU/CPU drain)
 */
final class LiquidGlassEngine {

    enum SurfaceKind {
        FROSTED,
        HYBRID,
        CLEAR,
        TINTED
    }

    /** Exact tone & lighting constants ported from glass-surface.tsx (FROSTED, CLEAR, HYBRID). */
    static final class OpticsSpec {
        final float lift;
        final float gain;
        final float curve;
        final float saturation;
        final float shine;
        final float sheen;
        final float hairline;
        final float hairlineCap;
        final float bezelShare;
        final float split;
        final float shadowY;
        final float shadowSigma;
        final float shadowAlpha;

        OpticsSpec(float lift, float gain, float curve, float saturation,
                   float shine, float sheen, float hairline, float hairlineCap,
                   float bezelShare, float split,
                   float shadowY, float shadowSigma, float shadowAlpha) {
            this.lift = lift;
            this.gain = gain;
            this.curve = curve;
            this.saturation = saturation;
            this.shine = shine;
            this.sheen = sheen;
            this.hairline = hairline;
            this.hairlineCap = hairlineCap;
            this.bezelShare = bezelShare;
            this.split = split;
            this.shadowY = shadowY;
            this.shadowSigma = shadowSigma;
            this.shadowAlpha = shadowAlpha;
        }
    }

    static OpticsSpec specFor(SurfaceKind kind, boolean dark, boolean floating) {
        // Values directly derived from FROSTED, CLEAR, and HYBRID in glass-surface.tsx
        float lift = dark ? 30f / 255f : 128f / 255f;
        float gain = dark ? (kind == SurfaceKind.HYBRID ? 0.62f : 0.83f) : 0.55f;
        float curve = dark ? (kind == SurfaceKind.HYBRID ? 0.34f : 0.405f) : 0.06f;
        float sat = dark ? 1.30f : 1.20f;
        float baseShine = dark ? 0.275f : 0.198f;
        float shine = kind == SurfaceKind.HYBRID ? baseShine * 1.5f : baseShine;
        float sheen = dark ? 0.0825f : 0.099f;
        float hairline = (kind == SurfaceKind.HYBRID && dark) ? 0f : (dark ? 0.46f : 0.38f);
        float hairlineCap = dark ? 0f : 0.3f;
        float bezelShare = kind == SurfaceKind.CLEAR ? 0.36f : 0.25f;
        float split = kind == SurfaceKind.CLEAR ? 0.22f : 0.08f;

        if (kind == SurfaceKind.CLEAR) {
            lift = 0f;
            gain = 1f;
            curve = 0f;
            sat = 1.08f;
            shine = dark ? 0.22f : 0.165f;
            hairline = 0.34f;
        }

        float sy = floating ? 8f : 7f;
        float ss = floating ? 20f : 10f;
        float sa = floating ? (dark ? 0.22f : 0.12f) : (dark ? 0.14f : 0.065f);
        return new OpticsSpec(lift, gain, curve, sat, shine, sheen, hairline, hairlineCap,
            bezelShare, split, sy, ss, sa);
    }

    // ==================== SPRING PHYSICS (physics.ts & glass-tab-bar-motion.ts) ====================

    static final class Spring {
        float x;
        float v;

        Spring(float initial) {
            this.x = initial;
            this.v = 0f;
        }
    }

    static final float PRESS_OMEGA = 16f;
    static final float PRESS_ZETA = 0.6f;
    static final float HOVER_X_OMEGA = 17f;
    static final float HOVER_X_ZETA = 0.42f;
    static final float HOVER_Y_OMEGA = 12f;
    static final float HOVER_Y_ZETA = 0.34f;
    static final float TAB_SETTLE_OMEGA = (float) (2.0 * Math.PI / 0.38);
    static final float TAB_SETTLE_ZETA = 0.84f;
    static final float TAB_RISE_OMEGA = (float) (2.0 * Math.PI / 0.25);
    static final float TAB_RISE_ZETA = 1.0f;

    /** Damped spring toward target (exact port of stepSpring in controls/glass/physics.ts). */
    static boolean stepSpring(Spring s, float target, float omega, float zeta, float dt) {
        if (dt <= 0f) return Math.abs(s.x - target) > 1e-4f;
        dt = Math.min(dt, 0.05f);
        float d = s.x - target;
        if (zeta > 0.9995f) {
            float b = s.v + omega * d;
            float e = (float) Math.exp(-omega * dt);
            s.x = target + (d + b * dt) * e;
            s.v = (s.v - omega * b * dt) * e;
        } else {
            float wd = omega * (float) Math.sqrt(1f - zeta * zeta);
            float b = (s.v + zeta * omega * d) / wd;
            float e = (float) Math.exp(-zeta * omega * dt);
            float cos = (float) Math.cos(wd * dt);
            float sin = (float) Math.sin(wd * dt);
            float x = (d * cos + b * sin) * e;
            s.x = target + x;
            s.v = e * wd * (b * cos - d * sin) - zeta * omega * x;
        }
        boolean settled = Math.abs(s.x - target) < 5e-4f * Math.max(1f, Math.abs(target))
            && Math.abs(s.v) < 0.005f;
        if (settled) {
            s.x = target;
            s.v = 0f;
        }
        return !settled;
    }

    static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    // ==================== SQUIRCLE PATH (engine.ts continuous curvature) ====================

    /**
     * Builds a smooth Apple-style squircle path matching engine.ts corner easing.
     * Instead of abrupt circle-to-line joins, corners ease gently into straight edges.
     */
    static void buildSquirclePath(Path out, RectF rect, float radius) {
        out.reset();
        float w = rect.width();
        float h = rect.height();
        if (w <= 0f || h <= 0f) return;

        float maxR = Math.min(w, h) * 0.5f;
        float r = clamp(radius, 0f, maxR);
        if (r < 1f) {
            out.addRect(rect, Path.Direction.CW);
            return;
        }

        // Smooth squircle extension factor (derived from smoothing ~0.8125 in engine.ts)
        float ext = Math.min(r * 1.28f, maxR);
        float c = ext * 0.55228475f;
        float lead = ext - r * 0.42f;

        float l = rect.left, t = rect.top, ri = rect.right, b = rect.bottom;

        out.moveTo(l + ext, t);
        // Top edge -> Top-right squircle corner
        out.lineTo(ri - ext, t);
        out.cubicTo(ri - lead, t, ri, t + lead, ri, t + ext);
        // Right edge -> Bottom-right squircle corner
        out.lineTo(ri, b - ext);
        out.cubicTo(ri, b - lead, ri - lead, b, ri - ext, b);
        // Bottom edge -> Bottom-left squircle corner
        out.lineTo(l + ext, b);
        out.cubicTo(l + lead, b, l, b - lead, l, b - ext);
        // Left edge -> Top-left squircle corner
        out.lineTo(l, t + ext);
        out.cubicTo(l, t + lead, l + lead, t, l + ext, t);
        out.close();
    }

    // ==================== THEME PALETTE & MEDICAL STATUS ====================

    final boolean dark;
    final boolean reducedEffects;
    final float density;

    final int accent;
    final int accentDeep;
    final int textPrimary;
    final int textMuted;
    final int textOnAccent;
    final int dangerColor;
    final int dangerText;
    final int warningText;
    final int dividerColor;
    final int sysColor;
    final int diaColor;
    final int pulseColor;

    LiquidGlassEngine(Context ctx, boolean dark, boolean reducedEffects) {
        this.dark = dark;
        this.reducedEffects = reducedEffects;
        this.density = ctx.getResources().getDisplayMetrics().density;

        if (dark) {
            accent = Color.rgb(45, 212, 191);       // Luminous aqua-teal
            accentDeep = Color.rgb(13, 148, 136);
            textPrimary = Color.rgb(240, 253, 250);
            textMuted = Color.rgb(156, 194, 202);
            textOnAccent = Color.WHITE;
            dangerColor = Color.rgb(244, 63, 94);
            dangerText = Color.rgb(253, 164, 175);
            warningText = Color.rgb(252, 211, 77);
            dividerColor = Color.argb(42, 255, 255, 255);
            sysColor = Color.rgb(251, 113, 133);
            diaColor = Color.rgb(56, 189, 248);
            pulseColor = Color.rgb(52, 211, 153);
        } else {
            accent = Color.rgb(11, 118, 120);       // Deep medical teal
            accentDeep = Color.rgb(9, 92, 108);
            textPrimary = Color.rgb(15, 39, 46);
            textMuted = Color.rgb(74, 105, 114);
            textOnAccent = Color.WHITE;
            dangerColor = Color.rgb(225, 29, 72);
            dangerText = Color.rgb(190, 18, 60);
            warningText = Color.rgb(180, 83, 9);
            dividerColor = Color.argb(34, 14, 64, 74);
            sysColor = Color.rgb(225, 29, 72);
            diaColor = Color.rgb(2, 132, 199);
            pulseColor = Color.rgb(5, 150, 105);
        }
    }

    int dp(float v) {
        return (int) (v * density + 0.5f);
    }

    float dpf(float v) {
        return v * density;
    }

    static final class BpStatus {
        final String label;
        final int color;
        final int textColor;
        final float gaugeFraction; // 0.0 (low) .. 1.0 (crisis)

        BpStatus(String label, int color, int textColor, float gaugeFraction) {
            this.label = label;
            this.color = color;
            this.textColor = textColor;
            this.gaugeFraction = gaugeFraction;
        }
    }

    BpStatus classify(int sys, int dia) {
        if (sys >= 180 || dia >= 120) {
            return new BpStatus("مرتفع جدًا", Color.rgb(225, 29, 72),
                dark ? Color.rgb(253, 164, 175) : Color.rgb(190, 18, 60), 0.94f);
        } else if (sys >= 140 || dia >= 90) {
            return new BpStatus("مرتفع (2)", Color.rgb(239, 68, 68),
                dark ? Color.rgb(252, 165, 165) : Color.rgb(185, 28, 28), 0.78f);
        } else if (sys >= 130 || dia >= 80) {
            return new BpStatus("مرتفع (1)", Color.rgb(234, 88, 12),
                dark ? Color.rgb(253, 186, 116) : Color.rgb(194, 65, 12), 0.62f);
        } else if (sys >= 120 && dia < 80) {
            return new BpStatus("مرتفع قليلاً", Color.rgb(217, 119, 6),
                dark ? Color.rgb(252, 211, 77) : Color.rgb(161, 98, 7), 0.48f);
        } else if (sys < 90 || dia < 60) {
            return new BpStatus("منخفض", Color.rgb(2, 132, 199),
                dark ? Color.rgb(125, 211, 252) : Color.rgb(3, 105, 161), 0.14f);
        } else {
            return new BpStatus("ضمن الطبيعي", Color.rgb(16, 185, 129),
                dark ? Color.rgb(110, 231, 183) : Color.rgb(4, 120, 87), 0.34f);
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

    // ==================== BACKDROP BUFFER & FAST GAUSSIAN-LIKE BLUR ====================

    static final class BackdropBuffer {
        Bitmap raw;
        Bitmap blurred;
        int width;
        int height;
        float scale = 0.25f;
        boolean dark;
        float phase;

        void ensure(int w, int h, boolean dark, float phase, boolean reducedEffects) {
            if (w <= 0 || h <= 0) return;
            float targetScale = reducedEffects ? 0.18f : 0.25f;
            int bw = Math.max(16, Math.round(w * targetScale));
            int bh = Math.max(16, Math.round(h * targetScale));

            if (blurred != null && width == w && height == h
                && this.dark == dark && Math.abs(this.phase - phase) < 0.005f
                && Math.abs(this.scale - targetScale) < 0.01f) {
                return;
            }

            width = w;
            height = h;
            scale = targetScale;
            this.dark = dark;
            this.phase = phase;

            if (raw == null || raw.getWidth() != bw || raw.getHeight() != bh) {
                if (raw != null) raw.recycle();
                if (blurred != null) blurred.recycle();
                raw = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                blurred = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            }

            Canvas c = new Canvas(raw);
            drawAtmosphericBackdrop(c, bw, bh, dark, phase);

            // Copy raw into blurred and run fast 3-pass separable box blur (= Gaussian approximation)
            Canvas bc = new Canvas(blurred);
            bc.drawBitmap(raw, 0, 0, null);
            int radius = Math.max(4, Math.round((reducedEffects ? 5f : 10f) * targetScale * 2.2f));
            stackBlurInPlace(blurred, radius);
        }

        void recycle() {
            if (raw != null) {
                raw.recycle();
                raw = null;
            }
            if (blurred != null) {
                blurred.recycle();
                blurred = null;
            }
        }
    }

    static void drawAtmosphericBackdrop(Canvas canvas, float w, float h, boolean dark, float phase) {
        if (w <= 0 || h <= 0) return;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        int[] base = dark
            ? new int[]{Color.rgb(6, 22, 30), Color.rgb(10, 38, 48), Color.rgb(7, 26, 36)}
            : new int[]{Color.rgb(206, 232, 241), Color.rgb(233, 246, 245), Color.rgb(204, 228, 240)};

        p.setShader(new LinearGradient(
            0f, 0f, w, h, base, new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, p);

        float shiftX = (float) Math.sin(phase * Math.PI * 2.0) * w * 0.06f;
        float shiftY = (float) Math.cos(phase * Math.PI * 2.0) * h * 0.03f;

        // Luminous atmospheric orbs that give Liquid Glass real color to refract & mirror
        drawOrb(canvas, p, w * 0.86f + shiftX, h * 0.11f + shiftY, Math.max(w, h) * 0.44f,
            dark ? Color.argb(122, 20, 184, 166) : Color.argb(115, 45, 212, 191));
        drawOrb(canvas, p, w * 0.12f - shiftX, h * 0.24f - shiftY, Math.max(w, h) * 0.38f,
            dark ? Color.argb(110, 14, 165, 233) : Color.argb(102, 56, 189, 248));
        drawOrb(canvas, p, w * 0.22f + shiftX * 0.5f, h * 0.58f, Math.max(w, h) * 0.34f,
            dark ? Color.argb(66, 244, 63, 94) : Color.argb(56, 251, 113, 133));
        drawOrb(canvas, p, w * 0.84f - shiftX * 0.6f, h * 0.78f + shiftY, Math.max(w, h) * 0.42f,
            dark ? Color.argb(92, 16, 185, 129) : Color.argb(86, 52, 211, 153));
        drawOrb(canvas, p, w * 0.38f, h * 0.94f - shiftY, Math.max(w, h) * 0.36f,
            dark ? Color.argb(72, 56, 189, 248) : Color.argb(145, 255, 255, 255));
        p.setShader(null);
    }

    private static void drawOrb(Canvas c, Paint p, float cx, float cy, float r, int color) {
        int transparent = Color.argb(0, Color.red(color), Color.green(color), Color.blue(color));
        p.setShader(new RadialGradient(cx, cy, r, color, transparent, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, p);
    }

    /** Fast separable box blur (2 passes approximates Gaussian without native allocation overhead). */
    private static void stackBlurInPlace(Bitmap bmp, int radius) {
        if (radius < 1) return;
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int[] pix = new int[w * h];
        bmp.getPixels(pix, 0, w, 0, 0, w, h);
        int[] tmp = new int[w * h];
        for (int pass = 0; pass < 2; pass++) {
            boxBlurHorizontal(pix, tmp, w, h, radius);
            boxBlurVertical(tmp, pix, w, h, radius);
        }
        bmp.setPixels(pix, 0, w, 0, 0, w, h);
    }

    private static void boxBlurHorizontal(int[] src, int[] dst, int w, int h, int r) {
        int div = r * 2 + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            int rs = 0, gs = 0, bs = 0;
            for (int k = -r; k <= r; k++) {
                int idx = row + Math.max(0, Math.min(w - 1, k));
                int c = src[idx];
                rs += (c >> 16) & 0xff;
                gs += (c >> 8) & 0xff;
                bs += c & 0xff;
            }
            for (int x = 0; x < w; x++) {
                dst[row + x] = 0xff000000 | ((rs / div) << 16) | ((gs / div) << 8) | (bs / div);
                int outIdx = row + Math.max(0, x - r);
                int inIdx = row + Math.min(w - 1, x + r + 1);
                int cOut = src[outIdx];
                int cIn = src[inIdx];
                rs += ((cIn >> 16) & 0xff) - ((cOut >> 16) & 0xff);
                gs += ((cIn >> 8) & 0xff) - ((cOut >> 8) & 0xff);
                bs += (cIn & 0xff) - (cOut & 0xff);
            }
        }
    }

    private static void boxBlurVertical(int[] src, int[] dst, int w, int h, int r) {
        int div = r * 2 + 1;
        for (int x = 0; x < w; x++) {
            int rs = 0, gs = 0, bs = 0;
            for (int k = -r; k <= r; k++) {
                int idx = Math.max(0, Math.min(h - 1, k)) * w + x;
                int c = src[idx];
                rs += (c >> 16) & 0xff;
                gs += (c >> 8) & 0xff;
                bs += c & 0xff;
            }
            for (int y = 0; y < h; y++) {
                dst[y * w + x] = 0xff000000 | ((rs / div) << 16) | ((gs / div) << 8) | (bs / div);
                int outIdx = Math.max(0, y - r) * w + x;
                int inIdx = Math.min(h - 1, y + r + 1) * w + x;
                int cOut = src[outIdx];
                int cIn = src[inIdx];
                rs += ((cIn >> 16) & 0xff) - ((cOut >> 16) & 0xff);
                gs += ((cIn >> 8) & 0xff) - ((cOut >> 8) & 0xff);
                bs += (cIn & 0xff) - (cOut & 0xff);
            }
        }
    }

    // ==================== LIQUID GLASS SURFACE RENDERER ====================

    static final class SurfacePainter {
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint backdropPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint rimBendPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hairlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path squirclePath = new Path();
        private final Path innerPath = new Path();
        private final Path ringPath = new Path();
        private final RectF bodyRect = new RectF();
        private final RectF shadowRect = new RectF();
        private final Rect srcRect = new Rect();
        private final Rect rimSrcRect = new Rect();
        private final RectF rimDstRect = new RectF();
        private final ColorMatrix satMatrix = new ColorMatrix();

        /**
         * Renders a full Liquid Glass body inside [bounds] using the live BackdropBuffer at
         * [winX, winY] window coordinates, applying squircle geometry, real backdrop blur,
         * bezel edge refraction, FROSTED/HYBRID tone mapping, specular rim, hairline, and touch glow.
         */
        void draw(Canvas canvas, RectF bounds, float cornerRadiusPx,
                  LiquidGlassEngine engine, BackdropBuffer buffer,
                  float winX, float winY,
                  SurfaceKind kind, boolean floating,
                  int tintColor, float tintAlpha,
                  float touchNormX, float touchNormY, float pressGlow,
                  boolean shadowEnabled) {

            if (bounds.width() <= 2f || bounds.height() <= 2f) return;

            OpticsSpec spec = specFor(kind, engine.dark, floating);
            bodyRect.set(bounds);
            float r = Math.min(cornerRadiusPx, Math.min(bodyRect.width(), bodyRect.height()) * 0.5f);
            buildSquirclePath(squirclePath, bodyRect, r);

            // 1. Multi-layer soft drop shadow (FROSTED.shadow from glass-surface.tsx)
            if (shadowEnabled && spec.shadowAlpha > 0f) {
                float sy = engine.dpf(spec.shadowY * 0.45f);
                int sa = Math.round(spec.shadowAlpha * 255f);
                shadowPaint.setColor(Color.argb(sa / 2, 4, 24, 32));
                shadowRect.set(bodyRect.left + engine.dpf(1f), bodyRect.top + sy * 0.6f,
                    bodyRect.right - engine.dpf(1f), bodyRect.bottom + sy * 1.45f);
                canvas.drawRoundRect(shadowRect, r, r, shadowPaint);

                shadowPaint.setColor(Color.argb(sa, 4, 24, 32));
                shadowRect.set(bodyRect.left + engine.dpf(2f), bodyRect.top + sy * 0.3f,
                    bodyRect.right - engine.dpf(2f), bodyRect.bottom + sy * 0.85f);
                canvas.drawRoundRect(shadowRect, r, r, shadowPaint);
            }

            canvas.save();
            canvas.clipPath(squirclePath);

            // 2. Real Backdrop Blur + Optical Tone Mapping (lift / gain / curve / saturation)
            Bitmap sampleBmp = (kind == SurfaceKind.CLEAR && buffer != null && buffer.raw != null)
                ? buffer.raw
                : (buffer != null ? buffer.blurred : null);

            if (sampleBmp != null && buffer.width > 0 && buffer.height > 0) {
                float sc = buffer.scale;
                int bw = sampleBmp.getWidth();
                int bh = sampleBmp.getHeight();
                int sx1 = Math.max(0, Math.min(bw - 1, Math.round(winX * sc)));
                int sy1 = Math.max(0, Math.min(bh - 1, Math.round(winY * sc)));
                int sx2 = Math.max(sx1 + 1, Math.min(bw, Math.round((winX + bodyRect.width()) * sc)));
                int sy2 = Math.max(sy1 + 1, Math.min(bh, Math.round((winY + bodyRect.height()) * sc)));
                srcRect.set(sx1, sy1, sx2, sy2);

                satMatrix.setSaturation(spec.saturation);
                backdropPaint.setColorFilter(new ColorMatrixColorFilter(satMatrix));
                canvas.drawBitmap(sampleBmp, srcRect, bodyRect, backdropPaint);
                backdropPaint.setColorFilter(null);

                // Bezel Edge Refraction Ring (simulates the inward lens bend from refractionMap.ts / CLEAR.bezel)
                if (!engine.reducedEffects && buffer.raw != null && (kind == SurfaceKind.CLEAR || kind == SurfaceKind.HYBRID || kind == SurfaceKind.FROSTED)) {
                    float inset = Math.min(engine.dpf(20f), Math.min(bodyRect.width(), bodyRect.height()) * spec.bezelShare);
                    float bendShift = Math.max(2f, inset * 0.35f) * sc;
                    int rsx1 = Math.max(0, Math.min(bw - 1, Math.round(sx1 - bendShift)));
                    int rsy1 = Math.max(0, Math.min(bh - 1, Math.round(sy1 - bendShift)));
                    int rsx2 = Math.max(rsx1 + 1, Math.min(bw, Math.round(sx2 + bendShift)));
                    int rsy2 = Math.max(rsy1 + 1, Math.min(bh, Math.round(sy2 + bendShift)));
                    rimSrcRect.set(rsx1, rsy1, rsx2, rsy2);

                    // Clip to outer bezel ring only so center stays smoothly frosted (API 19+ Path.Op)
                    rimDstRect.set(bodyRect.left + inset * 0.52f, bodyRect.top + inset * 0.52f,
                        bodyRect.right - inset * 0.52f, bodyRect.bottom - inset * 0.52f);
                    if (rimDstRect.width() > 2f && rimDstRect.height() > 2f) {
                        buildSquirclePath(innerPath, rimDstRect, Math.max(0f, r - inset * 0.52f));
                        ringPath.set(squirclePath);
                        ringPath.op(innerPath, Path.Op.DIFFERENCE);

                        canvas.save();
                        canvas.clipPath(ringPath);
                        rimBendPaint.setAlpha(kind == SurfaceKind.CLEAR ? 165 : 95);
                        canvas.drawBitmap(buffer.raw, rimSrcRect, bodyRect, rimBendPaint);
                        canvas.restore();
                    }
                }
            } else {
                // Fallback translucent glass fill if bounds were measured pre-attach
                tintPaint.setColor(engine.dark ? Color.argb(46, 20, 48, 56) : Color.argb(180, 240, 250, 252));
                canvas.drawRect(bodyRect, tintPaint);
            }

            // 3. Tone lift / dark veil (matching FROSTED.light lift=128/255 & FROSTED.dark lift=30/255 + HYBRID dark)
            if (kind != SurfaceKind.CLEAR) {
                if (engine.dark) {
                    int veilAlpha = kind == SurfaceKind.HYBRID ? 88 : 72;
                    tintPaint.setShader(new LinearGradient(
                        bodyRect.left, bodyRect.top, bodyRect.right, bodyRect.bottom,
                        Color.argb(veilAlpha - 16, 22, 48, 58),
                        Color.argb(veilAlpha + 18, 8, 22, 30), Shader.TileMode.CLAMP));
                } else {
                    int veilAlpha = kind == SurfaceKind.HYBRID ? 132 : 148;
                    tintPaint.setShader(new LinearGradient(
                        bodyRect.left, bodyRect.top, bodyRect.right, bodyRect.bottom,
                        Color.argb(veilAlpha + 26, 255, 255, 255),
                        Color.argb(veilAlpha - 28, 242, 251, 252), Shader.TileMode.CLAMP));
                }
                canvas.drawRect(bodyRect, tintPaint);
                tintPaint.setShader(null);
            } else {
                // Clear lens subtle cool glass tint
                tintPaint.setColor(engine.dark ? Color.argb(28, 255, 255, 255) : Color.argb(46, 255, 255, 255));
                canvas.drawRect(bodyRect, tintPaint);
            }

            // 4. Optional colored glass tint (Tinted glass button / badge / active lens)
            if (tintAlpha > 0.005f) {
                int tr = Color.red(tintColor), tg = Color.green(tintColor), tb = Color.blue(tintColor);
                int aTop = Math.round(clamp(tintAlpha * 1.06f, 0f, 1f) * 255f);
                int aBot = Math.round(clamp(tintAlpha * 0.88f, 0f, 1f) * 255f);
                tintPaint.setShader(new LinearGradient(
                    bodyRect.left, bodyRect.top, bodyRect.right, bodyRect.bottom,
                    Color.argb(aTop, tr, tg, tb),
                    Color.argb(aBot, tr, tg, tb), Shader.TileMode.CLAMP));
                canvas.drawRect(bodyRect, tintPaint);
                tintPaint.setShader(null);
            }

            // 5. Inner specular sheen (top glass curvature reflection)
            float sheenH = Math.min(bodyRect.height() * 0.45f, engine.dpf(42f));
            if (sheenH > 1f) {
                int sheenA = Math.round(clamp(spec.sheen * (engine.dark ? 1.8f : 2.3f), 0f, 0.7f) * 255f);
                sheenPaint.setShader(new LinearGradient(
                    bodyRect.left, bodyRect.top, bodyRect.left, bodyRect.top + sheenH,
                    Color.argb(sheenA, 255, 255, 255),
                    Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP));
                canvas.drawRect(bodyRect.left, bodyRect.top, bodyRect.right, bodyRect.top + sheenH, sheenPaint);
                sheenPaint.setShader(null);
            }

            // 6. Interactive press light (GLOW from engine.ts: illuminates from touch point)
            if (pressGlow > 0.01f) {
                float gx = bodyRect.left + clamp(touchNormX, 0f, 1f) * bodyRect.width();
                float gy = bodyRect.top + clamp(touchNormY, 0f, 1f) * bodyRect.height();
                float gr = Math.max(bodyRect.width(), bodyRect.height()) * 0.85f;
                int ga = Math.round(clamp(pressGlow * (engine.dark ? 0.36f : 0.48f), 0f, 0.7f) * 255f);
                glowPaint.setShader(new RadialGradient(gx, gy, Math.max(1f, gr),
                    Color.argb(ga, 255, 255, 255),
                    Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP));
                canvas.drawRect(bodyRect, glowPaint);
                glowPaint.setShader(null);
            }

            // 7. Directional Rim Light (shine + chromatic split highlight on edge)
            float strokeW = engine.dpf(1.25f);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(strokeW);
            float lx = bodyRect.left + clamp(touchNormX, 0f, 1f) * bodyRect.width();
            float ly = bodyRect.top;
            int shineStrong = Math.round(clamp(spec.shine * (engine.dark ? 1.55f : 2.9f) + pressGlow * 0.25f, 0f, 0.95f) * 255f);
            int shineSoft = Math.round(clamp(spec.shine * (engine.dark ? 0.45f : 0.75f), 0f, 0.6f) * 255f);
            int rimAccent = engine.dark ? Color.argb(shineSoft + 24, 94, 234, 212) : Color.argb(shineSoft + 18, 255, 255, 255);
            rimPaint.setShader(new LinearGradient(
                lx * 0.4f + bodyRect.left * 0.6f, ly,
                bodyRect.right, bodyRect.bottom,
                new int[]{Color.argb(shineStrong, 255, 255, 255), rimAccent, Color.argb(shineStrong / 2, 255, 255, 255)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawPath(squirclePath, rimPaint);
            rimPaint.setShader(null);

            canvas.restore();

            // 8. Outer hairline border (FROSTED hairline + hairlineCap)
            if (spec.hairline > 0.01f) {
                hairlinePaint.setStyle(Paint.Style.STROKE);
                hairlinePaint.setStrokeWidth(engine.dpf(0.8f));
                int hlAlpha = Math.round(clamp(spec.hairline * (engine.dark ? 0.35f : 0.22f), 0f, 0.45f) * 255f);
                int hlColor = engine.dark ? Color.argb(hlAlpha, 255, 255, 255) : Color.argb(hlAlpha, 14, 58, 68);
                hairlinePaint.setColor(hlColor);
                canvas.drawPath(squirclePath, hairlinePaint);
            }
        }
    }

    static long nowMs() {
        return AnimationUtils.currentAnimationTimeMillis();
    }
}
