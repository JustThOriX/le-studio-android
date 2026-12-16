package fr.lestudio.boss;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/**
 * Disque lumineux du bandeau Jarvis : anneaux bleu cyan en rotation lente,
 * cœur lumineux qui respire. Dessiné à la main pour rester léger et net à toutes les tailles.
 */
public class ReactorView extends View {

    private static final int BLUE = Color.parseColor("#38BDF8");
    private static final int CYAN = Color.parseColor("#22D3EE");
    private static final int IVORY = Color.parseColor("#E8F4FF");
    private static final int OFFLINE = Color.parseColor("#FF5C7A");
    private static final int OFFLINE_BRIGHT = Color.parseColor("#FFC2CC");

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float rotation;
    private float reverseRotation;
    private float pulse = 0.5f;
    private boolean dimmed;

    private boolean attached;
    private boolean aggregatedVisible = true;
    private boolean animating;

    private ValueAnimator rotationAnimator;
    private ValueAnimator reverseAnimator;
    private ValueAnimator pulseAnimator;

    private float unit;
    private float centerX;
    private float centerY;
    private float minStroke;
    private DashPathEffect cyanDash;
    private DashPathEffect blueDots;
    private DashPathEffect blueArc;
    private DashPathEffect cyanDots;
    private RadialGradient glowNormal;
    private RadialGradient glowDim;

    public ReactorView(Context context) {
        super(context);
        init();
    }

    public ReactorView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ReactorView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        fillPaint.setStyle(Paint.Style.FILL);
        setWillNotDraw(false);
    }

    /** Mode hors ligne : cœur et halo passent du bleu cyan au rouge froid, légèrement atténués. */
    public void setDimmed(boolean dimmed) {
        if (this.dimmed != dimmed) {
            this.dimmed = dimmed;
            invalidate();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        updateAnimationState();
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        updateAnimationState();
        super.onDetachedFromWindow();
    }

    @Override
    public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        aggregatedVisible = isVisible;
        updateAnimationState();
    }

    private void updateAnimationState() {
        boolean shouldRun = attached && aggregatedVisible;
        if (shouldRun == animating) return;
        animating = shouldRun;

        if (shouldRun) {
            if (rotationAnimator == null) {
                rotationAnimator = ValueAnimator.ofFloat(0f, 360f);
                rotationAnimator.setDuration(48000L);
                rotationAnimator.setRepeatCount(ValueAnimator.INFINITE);
                rotationAnimator.setInterpolator(new LinearInterpolator());
                rotationAnimator.addUpdateListener(animation -> {
                    rotation = (float) animation.getAnimatedValue();
                    invalidate();
                });
            }
            if (reverseAnimator == null) {
                reverseAnimator = ValueAnimator.ofFloat(0f, -360f);
                reverseAnimator.setDuration(76000L);
                reverseAnimator.setRepeatCount(ValueAnimator.INFINITE);
                reverseAnimator.setInterpolator(new LinearInterpolator());
                reverseAnimator.addUpdateListener(animation -> {
                    reverseRotation = (float) animation.getAnimatedValue();
                    invalidate();
                });
            }
            if (pulseAnimator == null) {
                pulseAnimator = ValueAnimator.ofFloat(0f, 1f);
                pulseAnimator.setDuration(3200L);
                pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
                pulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
                pulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
                pulseAnimator.addUpdateListener(animation -> {
                    pulse = (float) animation.getAnimatedValue();
                    invalidate();
                });
            }
            rotationAnimator.start();
            reverseAnimator.start();
            pulseAnimator.start();
        } else {
            if (rotationAnimator != null) rotationAnimator.cancel();
            if (reverseAnimator != null) reverseAnimator.cancel();
            if (pulseAnimator != null) pulseAnimator.cancel();
            rotation = 0f;
            reverseRotation = 0f;
            pulse = 0.5f;
            invalidate();
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        int size = Math.min(w, h);
        if (size <= 0) return;

        float density = getResources().getDisplayMetrics().density;
        unit = size / 96f;
        centerX = w / 2f;
        centerY = h / 2f;
        minStroke = 0.75f * density;

        cyanDash = new DashPathEffect(new float[] {70f * unit, 24f * unit}, 0f);
        blueDots = new DashPathEffect(new float[] {2f * unit, 7f * unit}, 0f);
        blueArc = new DashPathEffect(new float[] {34f * unit, 20f * unit, 6f * unit, 20f * unit}, 0f);
        cyanDots = new DashPathEffect(new float[] {3f * unit, 6f * unit}, 0f);

        float glowRadius = 28f * unit;
        glowNormal = new RadialGradient(
                centerX, centerY, glowRadius,
                new int[] {0xCFE0F7FF, 0x7A38BDF8, 0x0038BDF8},
                new float[] {0f, 0.4f, 1f},
                Shader.TileMode.CLAMP);
        glowDim = new RadialGradient(
                centerX, centerY, glowRadius,
                new int[] {0xCFFFC2CC, 0x66FF5C7A, 0x00FF5C7A},
                new float[] {0f, 0.4f, 1f},
                Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (unit <= 0f) return;

        float k = unit;
        float brightness = dimmed ? 0.72f : 1f;
        float pulseFactor = 0.82f + 0.18f * pulse;

        linePaint.setShader(null);
        linePaint.setPathEffect(null);

        // Anneau extérieur bleu profond.
        linePaint.setColor(BLUE);
        linePaint.setAlpha((int) (140 * brightness));
        linePaint.setStrokeWidth(Math.max(1f * k, minStroke * 0.85f));
        canvas.drawCircle(centerX, centerY, 45f * k, linePaint);

        // Couronne cyan et points bleu profond en rotation lente.
        canvas.save();
        canvas.rotate(rotation, centerX, centerY);
        linePaint.setColor(CYAN);
        linePaint.setAlpha((int) (230 * brightness));
        linePaint.setStrokeWidth(Math.max(1.4f * k, minStroke));
        linePaint.setPathEffect(cyanDash);
        canvas.drawCircle(centerX, centerY, 40f * k, linePaint);
        linePaint.setColor(BLUE);
        linePaint.setAlpha((int) (205 * brightness));
        linePaint.setStrokeWidth(Math.max(1f * k, minStroke * 0.85f));
        linePaint.setPathEffect(blueDots);
        canvas.drawCircle(centerX, centerY, 36f * k, linePaint);
        canvas.restore();

        // Couronne bleu cyan et points cyan en rotation inverse.
        canvas.save();
        canvas.rotate(reverseRotation, centerX, centerY);
        linePaint.setColor(BLUE);
        linePaint.setAlpha((int) (235 * brightness));
        linePaint.setStrokeWidth(Math.max(1.5f * k, minStroke));
        linePaint.setPathEffect(blueArc);
        canvas.drawCircle(centerX, centerY, 30f * k, linePaint);
        linePaint.setColor(CYAN);
        linePaint.setAlpha((int) (185 * brightness));
        linePaint.setStrokeWidth(Math.max(1f * k, minStroke * 0.85f));
        linePaint.setPathEffect(cyanDots);
        canvas.drawCircle(centerX, centerY, 25f * k, linePaint);
        canvas.restore();

        // Chambre intérieure.
        linePaint.setPathEffect(null);
        linePaint.setShader(null);
        linePaint.setColor(IVORY);
        linePaint.setAlpha((int) (48 * brightness));
        linePaint.setStrokeWidth(Math.max(0.8f * k, minStroke * 0.75f));
        canvas.drawCircle(centerX, centerY, 18f * k, linePaint);

        // Halo et cœur lumineux qui respire.
        RadialGradient glow = dimmed ? glowDim : glowNormal;
        if (glow != null) {
            fillPaint.setShader(glow);
            fillPaint.setAlpha((int) (255 * pulseFactor));
            canvas.drawCircle(centerX, centerY, 28f * k, fillPaint);
            fillPaint.setShader(null);
        }
        fillPaint.setColor(dimmed ? OFFLINE : CYAN);
        fillPaint.setAlpha(dimmed ? (int) (160 * pulseFactor) : (int) (235 * pulseFactor));
        canvas.drawCircle(centerX, centerY, 6.5f * k, fillPaint);
        fillPaint.setColor(dimmed ? OFFLINE_BRIGHT : 0xFFF0F9FF);
        fillPaint.setAlpha(255);
        canvas.drawCircle(centerX, centerY, 3.1f * k, fillPaint);
    }
}
