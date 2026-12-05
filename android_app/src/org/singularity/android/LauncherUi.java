package org.singularity.android;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.InputStream;

/**
 * Singularity Liquid Glass UI system:
 * Deep Katorga-12 obsidian backdrop, warm TMD amber-orange core energy, subtle E99 cyan rift halo,
 * frosted translucent glass cards with directional specular rims, and zero-lag cached backdrop.
 */
final class LauncherUi {
    static final int BG          = 0xFF070609;
    static final int INK         = 0xFFF5F1EC;
    static final int MUTED       = 0xFF9F9A96;
    static final int DIM         = 0xFF6E6A68;
    static final int AMBER       = 0xFFFF8620;
    static final int AMBER_HOT   = 0xFFFFBE5C;
    static final int EMBER       = 0xFFD93A14;
    static final int CYAN        = 0xFF3ADAE8;
    static final int OK          = 0xFF4ADE80;
    static final int RED         = 0xFFFF5C64;
    static final int HAIRLINE    = 0x1AFFFFFF;

    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface BOLD   = Typeface.create("sans-serif", Typeface.BOLD);

    private LauncherUi() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context c, CharSequence s, float sp, int color, boolean medium) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (medium) t.setTypeface(MEDIUM);
        return t;
    }

    static TextView kicker(Context c, String s) {
        TextView t = text(c, s, 11, AMBER_HOT, true);
        t.setLetterSpacing(0.14f);
        return t;
    }

    static TextView wordmark(Context c, float sp) {
        TextView t = text(c, "SINGULARITY", sp, INK, false);
        t.setTypeface(BOLD);
        t.setLetterSpacing(0.12f);
        return t;
    }

    /** Loads the embedded 2.ico PNG emblem from assets into a crisp rounded glass-framed ImageView. */
    static View emblem(Context c, int sizeDp, int radiusDp) {
        int px = dp(c, sizeDp);
        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        try (InputStream in = c.getAssets().open("singularity_icon.png")) {
            Bitmap raw = BitmapFactory.decodeStream(in);
            if (raw != null) {
                iv.setImageBitmap(roundBitmap(raw, dp(c, radiusDp)));
            }
        } catch (Throwable ignored) {}
        LinearLayout frame = new LinearLayout(c);
        frame.setGravity(Gravity.CENTER);
        int pad = dp(c, 1.5f);
        frame.setPadding(pad, pad, pad, pad);
        GradientDrawable rim = new GradientDrawable();
        rim.setCornerRadius(dp(c, radiusDp + 1.5f));
        rim.setColor(0x551A1210);
        rim.setStroke(dp(c, 1.2f), 0x88FF9E3D);
        frame.setBackground(rim);
        frame.addView(iv, new LinearLayout.LayoutParams(px, px));
        return frame;
    }

    private static Bitmap roundBitmap(Bitmap src, int radiusPx) {
        int w = src.getWidth(), h = src.getHeight();
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        RectF r = new RectF(0, 0, w, h);
        float scale = Math.max(w, h) / 100f;
        float rad = Math.min(w / 2f, radiusPx * Math.max(1f, scale * 0.8f));
        cv.drawRoundRect(r, rad, rad, p);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        cv.drawBitmap(src, 0, 0, p);
        return out;
    }

    /** Liquid Glass card container. */
    static LinearLayout glassCard(Context c, boolean warmAccent) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(new GlassDrawable(c, 22, warmAccent));
        int p = dp(c, 16);
        box.setPadding(p, dp(c, 14), p, dp(c, 14));
        return box;
    }

    /** Nested translucent sub-panel (e.g. expandable UE3 tweaks). */
    static LinearLayout subGlass(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(c, 16));
        d.setColor(0x880B0A0F);
        d.setStroke(dp(c, 1), 0x26FFFFFF);
        box.setBackground(d);
        box.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 10));
        return box;
    }

    /** Compact status pill with glowing indicator dot. */
    static TextView chip(Context c, String label, int dotColor) {
        TextView t = text(c, "●  " + label, 11.5f, INK, true);
        android.text.SpannableString sp = new android.text.SpannableString("●  " + label);
        sp.setSpan(new android.text.style.ForegroundColorSpan(dotColor), 0, 1, 0);
        t.setText(sp);
        t.setSingleLine(true);
        t.setPadding(dp(c, 10), dp(c, 5), dp(c, 11), dp(c, 5));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(c, 99));
        bg.setColor(0x20FFFFFF);
        bg.setStroke(dp(c, 1), 0x33FFFFFF);
        t.setBackground(bg);
        return t;
    }

    /** Tactile press-responsive button base. */
    static class Btn extends TextView {
        Btn(Context c) {
            super(c);
            setGravity(Gravity.CENTER);
            setClickable(true);
            setFocusable(true);
        }
        @Override public void setEnabled(boolean on) {
            super.setEnabled(on);
            setAlpha(on ? 1f : 0.38f);
        }
        @Override public boolean onTouchEvent(MotionEvent ev) {
            if (isEnabled()) {
                int a = ev.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    setScaleX(0.975f);
                    setScaleY(0.975f);
                    setAlpha(0.88f);
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    setScaleX(1f);
                    setScaleY(1f);
                    setAlpha(1f);
                }
            }
            return super.onTouchEvent(ev);
        }
    }

    /** Primary Singularity TMD luminous call-to-action button. */
    static Btn cta(Context c, String s, View.OnClickListener l) {
        Btn b = new Btn(c);
        b.setText(s);
        b.setTextSize(16);
        b.setTypeface(BOLD);
        b.setLetterSpacing(0.08f);
        b.setTextColor(0xFFFFFFFF);
        b.setPadding(dp(c, 22), dp(c, 14), dp(c, 22), dp(c, 14));
        b.setBackground(new PlayPillDrawable(c));
        b.setOnClickListener(l);
        return b;
    }

    /** Secondary frosted Liquid Glass button. */
    static Btn glassBtn(Context c, String s, View.OnClickListener l) {
        return glassBtnTinted(c, s, 0x22FFFFFF, 0x42FFFFFF, INK, l);
    }

    /** Tinted frosted glass button (e.g. cyan update button or amber highlight button). */
    static Btn glassBtnTinted(Context c, String s, int fill, int stroke, int textColor, View.OnClickListener l) {
        Btn b = new Btn(c);
        b.setText(s);
        b.setTextSize(13.5f);
        b.setTypeface(MEDIUM);
        b.setTextColor(textColor);
        b.setSingleLine(true);
        b.setPadding(dp(c, 15), dp(c, 10), dp(c, 15), dp(c, 10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(c, 14));
        bg.setColor(fill);
        bg.setStroke(dp(c, 1), stroke);
        b.setBackground(bg);
        b.setOnClickListener(l);
        return b;
    }

    /** Inline settings row: label on left, toggle/button on right, subtle divider below. */
    static LinearLayout row(Context c, View label, View control, boolean divider) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(c, 10), 0, dp(c, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.rightMargin = dp(c, 12);
        r.addView(label, lp);
        r.addView(control);
        if (divider) r.setBackground(new HairlineDrawable(HAIRLINE, dp(c, 1)));
        return r;
    }

    /** Portrait-friendly stacked row: label on top, full-width segmented control below. */
    static LinearLayout rowStacked(Context c, View label, View control, boolean divider) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(0, dp(c, 10), 0, dp(c, 11));
        r.addView(label, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.topMargin = dp(c, 8);
        r.addView(control, cp);
        if (divider) r.setBackground(new HairlineDrawable(HAIRLINE, dp(c, 1)));
        return r;
    }

    /**
     * Liquid Glass segmented pill bar.
     * When scroll=false, pills share full width evenly (great for 2-4 options in portrait).
     * When scroll=true, wraps inside a HorizontalScrollView (for 5-6 options like GPU drivers).
     */
    static View segments(Context c, String[] labels, int selected, boolean scroll,
                         java.util.function.IntConsumer onPick, LinearLayout[] outInner) {
        LinearLayout g = new LinearLayout(c);
        g.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable track = new GradientDrawable();
        track.setCornerRadius(dp(c, 14));
        track.setColor(0x18FFFFFF);
        track.setStroke(dp(c, 1), 0x2BFFFFFF);
        g.setBackground(track);
        int pad = dp(c, 3);
        g.setPadding(pad, pad, pad, pad);

        TextView[] items = new TextView[labels.length];
        for (int i = 0; i < labels.length; ++i) {
            final int index = i;
            TextView t = text(c, labels[i], 12.5f, MUTED, true);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setPadding(dp(c, scroll ? 13 : 8), dp(c, 8), dp(c, scroll ? 13 : 8), dp(c, 8));
            t.setClickable(true);
            t.setFocusable(true);
            items[i] = t;
            t.setOnClickListener(v -> {
                for (int k = 0; k < items.length; ++k) paintSegment(c, items[k], k == index);
                onPick.accept(index);
            });
            paintSegment(c, t, i == selected);
            LinearLayout.LayoutParams lp = scroll
                ? new LinearLayout.LayoutParams(-2, -2)
                : new LinearLayout.LayoutParams(0, -2, 1);
            g.addView(t, lp);
        }
        g.setTag(items);
        if (outInner != null && outInner.length > 0) outInner[0] = g;
        if (scroll) {
            HorizontalScrollView hsv = new HorizontalScrollView(c);
            hsv.setHorizontalScrollBarEnabled(false);
            hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            hsv.addView(g, new HorizontalScrollView.LayoutParams(-2, -2));
            return hsv;
        }
        return g;
    }

    static void selectSegment(Context c, LinearLayout g, int index) {
        if (g == null) return;
        Object tag = g.getTag();
        if (tag instanceof TextView[]) {
            TextView[] items = (TextView[]) tag;
            for (int k = 0; k < items.length; ++k) paintSegment(c, items[k], k == index);
        }
    }

    private static void paintSegment(Context c, TextView t, boolean on) {
        if (on) {
            GradientDrawable pill = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[] {0xF0FF8D24, 0xF0D94214});
            pill.setCornerRadius(dp(c, 11));
            pill.setStroke(dp(c, 1), 0x88FFD28A);
            t.setBackground(pill);
            t.setTextColor(0xFFFFFFFF);
        } else {
            t.setBackground(null);
            t.setTextColor(MUTED);
        }
    }

    /** Sleek Liquid Glass pill switch with warm TMD amber glow when enabled. */
    static final class Toggle extends View {
        private boolean on;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final java.util.function.Consumer<Boolean> listener;

        Toggle(Context c, boolean on, java.util.function.Consumer<Boolean> listener) {
            super(c);
            this.on = on;
            this.listener = listener;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(c, 1));
            setClickable(true);
            setFocusable(true);
            setOnClickListener(v -> {
                this.on = !this.on;
                invalidate();
                if (this.listener != null) this.listener.accept(this.on);
            });
        }

        void setChecked(boolean value) {
            if (this.on != value) {
                this.on = value;
                invalidate();
            }
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(dp(getContext(), 48), dp(getContext(), 28));
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), r = h * 0.5f;
            float inset = dp(getContext(), 1);
            RectF track = new RectF(inset, inset, w - inset, h - inset);
            if (on) {
                paint.setShader(new LinearGradient(0, 0, w, h, 0xFFFF962B, 0xFFD93E12, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(track, r, r, paint);
                paint.setShader(null);
                stroke.setColor(0x88FFD594);
                canvas.drawRoundRect(track, r, r, stroke);
            } else {
                paint.setShader(null);
                paint.setColor(0x28FFFFFF);
                canvas.drawRoundRect(track, r, r, paint);
                stroke.setColor(0x3DFFFFFF);
                canvas.drawRoundRect(track, r, r, stroke);
            }
            float pad = dp(getContext(), 3.5f);
            float kr = (h - 2 * pad) * 0.5f;
            float cx = on ? (w - pad - kr) : (pad + kr);
            float cy = h * 0.5f;
            /* Soft shadow under knob */
            paint.setColor(0x44000000);
            canvas.drawCircle(cx, cy + dp(getContext(), 1), kr, paint);
            /* Glossy white knob */
            paint.setColor(on ? 0xFFFFFAF2 : 0xFFE6E2DD);
            canvas.drawCircle(cx, cy, kr, paint);
        }
    }

    /** Floating bottom Liquid Glass dock container drawable. */
    static Drawable dockBackground(Context c) {
        return new GlassDrawable(c, 26, false, 0xD4100E15);
    }

    /** Liquid Glass card background with translucent smoked fill, glossy sheen & directional specular rim. */
    static final class GlassDrawable extends Drawable {
        private final float radius;
        private final boolean warm;
        private final int baseFill;
        private final float strokePx;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint topSpecPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int lastW = -1, lastH = -1;

        GlassDrawable(Context c, float radiusDp, boolean warm) {
            this(c, radiusDp, warm, warm ? 0xB8171112 : 0xA8121017);
        }

        GlassDrawable(Context c, float radiusDp, boolean warm, int baseFill) {
            this.radius = dp(c, radiusDp);
            this.warm = warm;
            this.baseFill = baseFill;
            this.strokePx = Math.max(1f, dp(c, 1));
            fillPaint.setColor(baseFill);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(strokePx);
            topSpecPaint.setStyle(Paint.Style.STROKE);
            topSpecPaint.setStrokeWidth(strokePx);
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            if (w != lastW || h != lastH) {
                lastW = w; lastH = h;
                sheenPaint.setShader(new LinearGradient(
                    0, 0, 0, h,
                    new int[] {warm ? 0x2AFFB066 : 0x24FFFFFF, 0x05FFFFFF, 0x10FFFFFF},
                    new float[] {0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
                rimPaint.setShader(new LinearGradient(
                    0, 0, w * 0.4f, h,
                    warm ? 0x88FF9E44 : 0x52FFFFFF,
                    warm ? 0x28FF7420 : 0x1CFFFFFF,
                    Shader.TileMode.CLAMP));
                topSpecPaint.setShader(new LinearGradient(
                    w * 0.12f, 0, w * 0.88f, 0,
                    new int[] {0x00FFFFFF, warm ? 0x66FFD394 : 0x48FFFFFF, 0x00FFFFFF},
                    new float[] {0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            }
            float half = strokePx * 0.5f;
            RectF rf = new RectF(b.left + half, b.top + half, b.right - half, b.bottom - half);
            canvas.drawRoundRect(rf, radius, radius, fillPaint);
            canvas.drawRoundRect(rf, radius, radius, sheenPaint);
            canvas.drawRoundRect(rf, radius, radius, rimPaint);
            /* Subtle liquid highlight across top edge */
            canvas.drawLine(b.left + radius * 0.8f, b.top + strokePx * 1.4f,
                b.right - radius * 0.8f, b.top + strokePx * 1.4f, topSpecPaint);
        }

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Luminous Singularity TMD play button drawable with glossy liquid highlight. */
    static final class PlayPillDrawable extends Drawable {
        private final float radius, strokePx;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int lastW = -1, lastH = -1;

        PlayPillDrawable(Context c) {
            radius = dp(c, 18);
            strokePx = Math.max(1f, dp(c, 1.2f));
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(strokePx);
            rim.setColor(0x99FFD594);
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            if (w != lastW || h != lastH) {
                lastW = w; lastH = h;
                fill.setShader(new LinearGradient(
                    0, 0, w, h,
                    new int[] {0xFFFFA52E, 0xFFFF6D14, 0xFFC93010},
                    new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                gloss.setShader(new LinearGradient(
                    0, 0, 0, h * 0.55f, 0x44FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            }
            float half = strokePx * 0.5f;
            RectF rf = new RectF(b.left + half, b.top + half, b.right - half, b.bottom - half);
            canvas.drawRoundRect(rf, radius, radius, fill);
            RectF topHalf = new RectF(rf.left + 2, rf.top + 2, rf.right - 2, rf.top + rf.height() * 0.52f);
            canvas.drawRoundRect(topHalf, radius, radius, gloss);
            canvas.drawRoundRect(rf, radius, radius, rim);
        }

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    static final class HairlineDrawable extends Drawable {
        private final Paint p = new Paint();
        private final int h;
        HairlineDrawable(int color, int h) { p.setColor(color); this.h = h; }
        @Override public void draw(Canvas c) { Rect b = getBounds(); c.drawRect(b.left, b.bottom - h, b.right, b.bottom, p); }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Singularity atmospheric Liquid Glass backdrop: cached offscreen bitmap so scrolling stays
     * silky smooth (60/120 FPS) with zero per-frame shader allocations.
     */
    static final class LiquidBackdrop extends View {
        private Bitmap cache;
        private int cw, ch;

        LiquidBackdrop(Context c) { super(c); }

        private void rebuild(int w, int h) {
            if (cache != null) { cache.recycle(); cache = null; }
            if (w <= 0 || h <= 0) return;
            /* Half-res offscreen cache: crisp soft glow at 4x less RAM and instant generation. */
            int bw = Math.max(1, w / 2), bh = Math.max(1, h / 2);
            cache = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(cache);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            /* 1. Deep Katorga-12 obsidian base gradient */
            p.setShader(new LinearGradient(0, 0, bw * 0.3f, bh,
                new int[] {0xFF0C0910, 0xFF060508, 0xFF12090A},
                new float[] {0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            cv.drawRect(0, 0, bw, bh, p);

            /* 2. Top-right Singularity TMD glowing amber-orange energy sphere */
            float r1 = Math.max(bw, bh) * 0.56f;
            p.setShader(new RadialGradient(bw * 0.92f, bh * 0.08f, r1,
                new int[] {0xAAFF7D1A, 0x48D43B10, 0x00000000},
                new float[] {0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
            cv.drawCircle(bw * 0.92f, bh * 0.08f, r1, p);

            /* 3. Mid-left subtle E99 temporal rift cyan aura */
            float r2 = Math.max(bw, bh) * 0.44f;
            p.setShader(new RadialGradient(bw * 0.04f, bh * 0.46f, r2,
                new int[] {0x4422C8DC, 0x1A11607A, 0x00000000},
                new float[] {0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
            cv.drawCircle(bw * 0.04f, bh * 0.46f, r2, p);

            /* 4. Bottom-right warm ember glow behind floating dock */
            float r3 = Math.max(bw, bh) * 0.48f;
            p.setShader(new RadialGradient(bw * 0.78f, bh * 0.94f, r3,
                new int[] {0x66C93612, 0x2675180A, 0x00000000},
                new float[] {0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            cv.drawCircle(bw * 0.78f, bh * 0.94f, r3, p);

            /* 5. Delicate liquid-glass refraction arcs */
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, bw * 0.004f));
            p.setColor(0x16FFBE70);
            cv.drawCircle(bw * 0.92f, bh * 0.08f, bw * 0.54f, p);
            p.setColor(0x10FFFFFF);
            cv.drawCircle(bw * 0.92f, bh * 0.08f, bw * 0.80f, p);
            p.setColor(0x1238D9E8);
            cv.drawCircle(bw * 0.04f, bh * 0.46f, bw * 0.58f, p);
            cw = w; ch = h;
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (cache == null || w != cw || h != ch) rebuild(w, h);
            if (cache != null) {
                canvas.drawBitmap(cache, null, new Rect(0, 0, w, h), null);
            }
        }
    }
}
