package com.example.nds;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.widget.Checkable;
import android.widget.Switch;

import androidx.annotation.Nullable;

/** Smooth iOS-style on/off pill toggle slider. */
public class IosSwitchView extends View implements Checkable {

    public interface OnCheckedChangeListener {
        void onCheckedChanged(IosSwitchView view, boolean isChecked);
    }

    private static final int COLOR_ON = 0xFFFF7A1A;       // N.D.S orange
    private static final int COLOR_OFF = 0x38FFFFFF;      // muted dark-glass track
    private static final int COLOR_BORDER = 0x26FFFFFF;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();

    private boolean checked = false;
    private float pos = 0f;                               // 0 = off, 1 = on
    private ValueAnimator anim;
    private OnCheckedChangeListener listener;

    public IosSwitchView(Context context) {
        this(context, null);
    }

    public IosSwitchView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public IosSwitchView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setClickable(true);
        setFocusable(true);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setColor(COLOR_BORDER);
        thumbPaint.setColor(Color.WHITE);
        float d = getResources().getDisplayMetrics().density;
        borderPaint.setStrokeWidth(1f * d);
        thumbPaint.setShadowLayer(3f * d, 0f, 1.5f * d, 0x55000000);
        setLayerType(LAYER_TYPE_SOFTWARE, null);   // needed for thumb shadow layer
    }

    public void setOnCheckedChangeListener(@Nullable OnCheckedChangeListener listener) {
        this.listener = listener;
    }

    @Override
    public boolean isChecked() {
        return checked;
    }

    @Override
    public void setChecked(boolean checked) {
        setChecked(checked, true);
    }

    public void setChecked(boolean checked, boolean animate) {
        if (this.checked == checked) return;
        this.checked = checked;
        animateTo(checked ? 1f : 0f, animate);
        if (listener != null) listener.onCheckedChanged(this, checked);
    }

    /** Sets the state silently without firing the listener. */
    public void setCheckedSilent(boolean checked, boolean animate) {
        float target = checked ? 1f : 0f;
        if (this.checked == checked && pos == target) return;
        this.checked = checked;
        animateTo(target, animate);
    }

    @Override
    public void toggle() {
        setChecked(!checked, true);
    }

    @Override
    public boolean performClick() {
        toggle();
        return super.performClick();
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return Switch.class.getName();
    }

    private void animateTo(float target, boolean animate) {
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
        if (!animate || !Motion.on(getContext()) || !isAttachedToWindow()) {
            pos = target;
            invalidate();
            return;
        }
        anim = ValueAnimator.ofFloat(pos, target);
        anim.setDuration(Motion.ms(getContext(), 220));
        anim.setInterpolator(Motion.STANDARD);
        anim.addUpdateListener(a -> {
            pos = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float d = getResources().getDisplayMetrics().density;
        int desiredW = Math.round(52 * d);
        int desiredH = Math.round(32 * d);
        setMeasuredDimension(
                resolveSize(desiredW, widthMeasureSpec),
                resolveSize(desiredH, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth();
        float h = getHeight();
        float inset = 2.5f * d;
        float trackTop = inset;
        float trackBottom = h - inset;
        float trackH = trackBottom - trackTop;
        float r = trackH / 2f;

        trackRect.set(inset, trackTop, w - inset, trackBottom);
        trackPaint.setColor(blend(COLOR_OFF, COLOR_ON, pos));
        canvas.drawRoundRect(trackRect, r, r, trackPaint);
        if (pos < 0.99f) {
            borderPaint.setAlpha(Math.round((1f - pos) * Color.alpha(COLOR_BORDER)));
            canvas.drawRoundRect(trackRect, r, r, borderPaint);
        }

        float thumbPad = 2.5f * d;
        float thumbR = (trackH - thumbPad * 2f) / 2f;
        float minCx = trackRect.left + thumbPad + thumbR;
        float maxCx = trackRect.right - thumbPad - thumbR;
        float cx = minCx + (maxCx - minCx) * pos;
        float cy = trackRect.centerY();
        canvas.drawCircle(cx, cy, thumbR, thumbPaint);
    }

    private static int blend(int c1, int c2, float t) {
        int a = Math.round(Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * t);
        int r = Math.round(Color.red(c1) + (Color.red(c2) - Color.red(c1)) * t);
        int g = Math.round(Color.green(c1) + (Color.green(c2) - Color.green(c1)) * t);
        int b = Math.round(Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * t);
        return Color.argb(a, r, g, b);
    }
}
