package com.example.nds;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ScrollView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

import java.lang.ref.WeakReference;

/**
 * Reusable iOS-style FLIP card/dialog transition:
 * - Grows out of the exact clicked source view (position, uniform scale, corner radius morph).
 * - Uses cubic-bezier(0.32, 0.72, 0, 1) (~450ms open, ~350ms close) for silky spring-like settle.
 * - Background dims, blurs (API 31+), and scales to 0.96 for depth.
 * - Interruptible mid-animation, re-targets scrolled/moved source on close,
 *   supports backdrop click + close button + Esc, and falls back to simple fade on reduced motion.
 */
public class CardDialog extends Dialog {

    private static final float MAX_BLUR_PX = 22f;
    private static final float BG_DEPTH_SCALE = 0.96f;
    private static final long OPEN_MS = 450;
    private static final long CLOSE_MS = 350;
    private static final long REDUCED_FADE_MS = 160;

    private static final PathInterpolator IOS_SPRING = new PathInterpolator(0.32f, 0.72f, 0f, 1f);

    private WeakReference<View> sourceRef;
    private WeakReference<View> bgRef;
    private FrameLayout rootContainer;
    private View scrimView;
    private View cardHolder;
    private boolean cancelOnTouchOutside = true;
    private boolean cancelable = true;
    private boolean closing = false;
    private boolean animatedOpen = false;
    private boolean animatesBlur = false;
    private float targetDim = 0.24f;
    private float currentBlur = 0f;
    private float currentRadiusPx = 0f;
    private ValueAnimator activeAnim;
    private Runnable blurCleanup;

    public CardDialog(@NonNull Context context) {
        super(context, R.style.NdsDialog);
    }

    public CardDialog(@NonNull Context context, int themeResId) {
        super(context, themeResId);
    }

    /** Attaches the tapped card (source) and background root for iOS-style zoom + depth blur. */
    public CardDialog attachTransition(@Nullable View bgRoot, @Nullable View sourceView) {
        this.bgRef = bgRoot == null ? null : new WeakReference<>(bgRoot);
        this.sourceRef = sourceView == null ? null : new WeakReference<>(sourceView);
        return this;
    }

    void setBlurCleanup(@Nullable Runnable cleanup) {
        this.blurCleanup = cleanup;
    }

    void setAnimatesBlur(boolean animates) {
        this.animatesBlur = animates;
    }

    @Override
    public void setCancelable(boolean flag) {
        super.setCancelable(flag);
        this.cancelable = flag;
    }

    @Override
    public void setCanceledOnTouchOutside(boolean cancel) {
        super.setCanceledOnTouchOutside(cancel);
        this.cancelOnTouchOutside = cancel;
    }

    @Override
    public boolean onKeyDown(int keyCode, @NonNull KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_ESCAPE && cancelable && !closing) {
            cancel();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void setContentView(int layoutResID) {
        ViewGroup content = findViewById(android.R.id.content);
        View inflated = LayoutInflater.from(getContext()).inflate(layoutResID, content, false);
        setContentView(inflated, inflated.getLayoutParams());
    }

    @Override
    public void setContentView(@NonNull View view) {
        setContentView(view, view.getLayoutParams());
    }

    @Override
    public void setContentView(@NonNull View view, @Nullable ViewGroup.LayoutParams params) {
        if (view instanceof ScrollView || view instanceof NestedScrollView) {
            cardHolder = view;
        } else {
            NestedScrollView scroll = new NestedScrollView(getContext());
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setClipToPadding(false);
            if (params != null) {
                scroll.addView(view, params);
            } else {
                scroll.addView(view, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            cardHolder = scroll;
        }

        rootContainer = new FrameLayout(getContext());
        rootContainer.setClipChildren(false);
        rootContainer.setClipToPadding(false);
        rootContainer.setOnClickListener(v -> {
            if (cancelable && cancelOnTouchOutside && !closing) cancel();
        });

        scrimView = new View(getContext());
        scrimView.setBackgroundColor(Color.BLACK);
        scrimView.setAlpha(0f);
        rootContainer.addView(scrimView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        FrameLayout.LayoutParams cardLp;
        if (view instanceof ScrollView || view instanceof NestedScrollView) {
            if (params instanceof ViewGroup.MarginLayoutParams) {
                cardLp = new FrameLayout.LayoutParams((ViewGroup.MarginLayoutParams) params);
            } else {
                cardLp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
            }
        } else {
            cardLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        cardLp.gravity = Gravity.CENTER;
        cardHolder.setClickable(true);
        cardHolder.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                if (currentRadiusPx > 0f) {
                    outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), currentRadiusPx);
                } else {
                    outline.setRect(0, 0, v.getWidth(), v.getHeight());
                }
            }
        });
        rootContainer.addView(cardHolder, cardLp);

        super.setContentView(rootContainer, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    public void show() {
        Context ctx = getContext();
        boolean animate = Motion.on(ctx);
        Window w = getWindow();
        int requestedGravity = Gravity.CENTER;
        if (w != null) {
            WindowManager.LayoutParams attrs = w.getAttributes();
            if ((attrs.gravity & Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM) {
                requestedGravity = Gravity.BOTTOM;
            }
            targetDim = animatesBlur ? 0.18f : Math.min(attrs.dimAmount, 0.28f);
            if (targetDim <= 0f) targetDim = 0.18f;
            w.setWindowAnimations(0);
            w.setDimAmount(0f);
            w.setBackgroundDrawableResource(android.R.color.transparent);
        }

        if (cardHolder != null && cardHolder.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            ((FrameLayout.LayoutParams) cardHolder.getLayoutParams()).gravity = requestedGravity;
        }

        super.show();

        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }

        View card = cardView();
        View bg = bgRef == null ? null : bgRef.get();
        if (card == null) return;

        if (!animate) {
            runReducedFadeOpen(card, bg);
            return;
        }

        if (animatedOpen) return;
        animatedOpen = true;
        card.setAlpha(0f);
        card.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (card.getViewTreeObserver().isAlive()) {
                    card.getViewTreeObserver().removeOnPreDrawListener(this);
                }
                if (closing || !isShowing()) return true;
                runOpen(card, bg);
                return false;
            }
        });
    }

    private void runReducedFadeOpen(View card, @Nullable View bg) {
        if (activeAnim != null) activeAnim.cancel();
        card.setAlpha(0f);
        if (scrimView != null) scrimView.setAlpha(0f);
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(REDUCED_FADE_MS);
        anim.addUpdateListener(a -> {
            float p = (float) a.getAnimatedValue();
            card.setAlpha(p);
            if (scrimView != null) scrimView.setAlpha(targetDim * p);
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (activeAnim == anim) activeAnim = null;
                card.setAlpha(1f);
                if (scrimView != null) scrimView.setAlpha(targetDim);
                applyBlur(bg, MAX_BLUR_PX, true);
            }
        });
        activeAnim = anim;
        anim.start();
    }

    private void runOpen(View card, @Nullable View bg) {
        if (activeAnim != null) activeAnim.cancel();

        Context ctx = getContext();
        long dur = Motion.ms(ctx, OPEN_MS);
        View src = sourceRef == null ? null : sourceRef.get();
        float[] t = computeTransform(card, src);

        float targetRadius = 28f * ctx.getResources().getDisplayMetrics().density;
        float srcRadius = estimateCornerRadius(src, targetRadius);

        card.setPivotX(card.getWidth() * 0.5f);
        card.setPivotY(card.getHeight() * 0.5f);
        card.setTranslationX(t[0]);
        card.setTranslationY(t[1]);
        card.setScaleX(t[2]);
        card.setScaleY(t[2]);
        card.setAlpha(0f);
        card.setClipToOutline(true);
        card.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        if (bg != null && bg.isAttachedToWindow()) {
            bg.setPivotX(bg.getWidth() * 0.5f);
            bg.setPivotY(bg.getHeight() * 0.5f);
        }

        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(dur);
        anim.setInterpolator(IOS_SPRING);
        anim.addUpdateListener(a -> {
            float p = (float) a.getAnimatedValue();
            float scale = t[2] + (1f - t[2]) * p;
            card.setTranslationX(t[0] * (1f - p));
            card.setTranslationY(t[1] * (1f - p));
            card.setScaleX(scale);
            card.setScaleY(scale);

            // Fade content in shortly after expansion starts so it never looks stretched
            float alpha = clamp((p - 0.08f) / 0.34f, 0f, 1f);
            card.setAlpha(alpha);

            // Morph corner radius smoothly from source shape to dialog shape
            float visualRadius = srcRadius + (targetRadius - srcRadius) * p;
            currentRadiusPx = visualRadius / Math.max(0.2f, scale);
            card.invalidateOutline();

            if (scrimView != null) scrimView.setAlpha(targetDim * p);
            if (bg != null && bg.isAttachedToWindow()) {
                float bgScale = 1f - (1f - BG_DEPTH_SCALE) * p;
                bg.setScaleX(bgScale);
                bg.setScaleY(bgScale);
            }
            applyBlur(bg, MAX_BLUR_PX * p, false);
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (activeAnim == anim) activeAnim = null;
                card.setTranslationX(0f);
                card.setTranslationY(0f);
                card.setScaleX(1f);
                card.setScaleY(1f);
                card.setAlpha(1f);
                card.setClipToOutline(false);
                currentRadiusPx = 0f;
                card.setLayerType(View.LAYER_TYPE_NONE, null);
                if (scrimView != null) scrimView.setAlpha(targetDim);
                if (bg != null && bg.isAttachedToWindow()) {
                    bg.setScaleX(BG_DEPTH_SCALE);
                    bg.setScaleY(BG_DEPTH_SCALE);
                }
                applyBlur(bg, MAX_BLUR_PX, true);
            }
        });
        activeAnim = anim;
        anim.start();
    }

    @Override
    public void dismiss() {
        if (closing) return;
        View card = cardView();
        View bg = bgRef == null ? null : bgRef.get();
        Context ctx = getContext();

        if (!isShowing() || card == null || !card.isAttachedToWindow() || isHostGone(ctx)) {
            closing = true;
            if (activeAnim != null) {
                activeAnim.cancel();
                activeAnim = null;
            }
            resetBackground(bg);
            runBlurCleanup();
            safeSuperDismiss();
            return;
        }

        closing = true;
        if (activeAnim != null) {
            activeAnim.cancel();
            activeAnim = null;
        }

        if (!Motion.on(ctx)) {
            runReducedFadeClose(card, bg);
            return;
        }

        long dur = Motion.ms(ctx, CLOSE_MS);
        float startTx = card.getTranslationX();
        float startTy = card.getTranslationY();
        float startScale = card.getScaleX();
        float startAlpha = card.getAlpha();
        float startScrim = scrimView != null ? scrimView.getAlpha() : targetDim;
        float startBgScale = (bg != null && bg.isAttachedToWindow()) ? bg.getScaleX() : 1f;
        float startBlur = currentBlur;

        // Re-target source view's current position in case it moved or scrolled
        View src = sourceRef == null ? null : sourceRef.get();
        float[] t = computeTransform(card, src);
        float targetRadius = 28f * ctx.getResources().getDisplayMetrics().density;
        float endRadius = estimateCornerRadius(src, targetRadius);
        float startRadius = currentRadiusPx > 0f ? currentRadiusPx * startScale : targetRadius;

        card.setPivotX(card.getWidth() * 0.5f);
        card.setPivotY(card.getHeight() * 0.5f);
        card.setClipToOutline(true);
        card.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(dur);
        anim.setInterpolator(IOS_SPRING);
        anim.addUpdateListener(a -> {
            float p = (float) a.getAnimatedValue();
            float scale = startScale + (t[2] - startScale) * p;
            card.setTranslationX(startTx + (t[0] - startTx) * p);
            card.setTranslationY(startTy + (t[1] - startTy) * p);
            card.setScaleX(scale);
            card.setScaleY(scale);

            float fade = p < 0.45f ? 1f : clamp(1f - (p - 0.45f) / 0.55f, 0f, 1f);
            card.setAlpha(startAlpha * fade);

            float visualRadius = startRadius + (endRadius - startRadius) * p;
            currentRadiusPx = visualRadius / Math.max(0.2f, scale);
            card.invalidateOutline();

            if (scrimView != null) scrimView.setAlpha(startScrim * (1f - p));
            if (bg != null && bg.isAttachedToWindow()) {
                float bgScale = startBgScale + (1f - startBgScale) * p;
                bg.setScaleX(bgScale);
                bg.setScaleY(bgScale);
            }
            applyBlur(bg, startBlur * (1f - p), false);
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (activeAnim == anim) activeAnim = null;
                card.setClipToOutline(false);
                card.setLayerType(View.LAYER_TYPE_NONE, null);
                resetBackground(bg);
                runBlurCleanup();
                safeSuperDismiss();
            }
        });
        activeAnim = anim;
        anim.start();
    }

    private void runReducedFadeClose(View card, @Nullable View bg) {
        float startAlpha = card.getAlpha();
        float startScrim = scrimView != null ? scrimView.getAlpha() : targetDim;
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(REDUCED_FADE_MS);
        anim.addUpdateListener(a -> {
            float p = (float) a.getAnimatedValue();
            card.setAlpha(startAlpha * (1f - p));
            if (scrimView != null) scrimView.setAlpha(startScrim * (1f - p));
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (activeAnim == anim) activeAnim = null;
                resetBackground(bg);
                runBlurCleanup();
                safeSuperDismiss();
            }
        });
        activeAnim = anim;
        anim.start();
    }

    private static void resetBackground(@Nullable View bg) {
        if (bg != null) {
            bg.setScaleX(1f);
            bg.setScaleY(1f);
        }
    }

    private void applyBlur(@Nullable View bg, float radius, boolean force) {
        if (!animatesBlur || bg == null || !bg.isAttachedToWindow() || Build.VERSION.SDK_INT < 31) {
            return;
        }
        float clamped = clamp(radius, 0f, MAX_BLUR_PX);
        float quantized = clamped <= 0.5f ? 0f : Math.round(clamped * 0.5f) * 2f;
        if (!force && Math.abs(quantized - currentBlur) < 2f) return;
        currentBlur = quantized;
        bg.setRenderEffect(quantized > 0.5f
                ? RenderEffect.createBlurEffect(quantized, quantized, Shader.TileMode.CLAMP)
                : null);
    }

    private void runBlurCleanup() {
        if (activeAnim != null) {
            activeAnim.cancel();
            activeAnim = null;
        }
        if (blurCleanup != null) {
            Runnable r = blurCleanup;
            blurCleanup = null;
            r.run();
        }
    }

    private void safeSuperDismiss() {
        try {
            super.dismiss();
        } catch (IllegalArgumentException ignored) {
        }
    }

    private boolean isHostGone(Context ctx) {
        if (ctx instanceof Activity) {
            Activity a = (Activity) ctx;
            return a.isFinishing() || a.isDestroyed();
        }
        return false;
    }

    @Nullable
    private View cardView() {
        if (cardHolder != null) return cardHolder;
        ViewGroup content = findViewById(android.R.id.content);
        if (content != null && content.getChildCount() > 0) return content.getChildAt(0);
        return null;
    }

    /** Returns [dx, dy, uniformScale] from card center to sourceView center. */
    private static float[] computeTransform(View card, @Nullable View source) {
        int cw = card.getWidth();
        int ch = card.getHeight();
        if (source == null || !source.isAttachedToWindow()
                || source.getWidth() <= 0 || source.getHeight() <= 0
                || cw <= 0 || ch <= 0) {
            float rise = 20f * card.getResources().getDisplayMetrics().density;
            return new float[]{0f, rise, 0.86f};
        }

        int[] sl = new int[2];
        int[] cl = new int[2];
        source.getLocationOnScreen(sl);
        card.getLocationOnScreen(cl);
        float srcCx = sl[0] + source.getWidth() * 0.5f;
        float srcCy = sl[1] + source.getHeight() * 0.5f;
        float cardCx = cl[0] + cw * 0.5f;
        float cardCy = cl[1] + ch * 0.5f;

        float dx = srcCx - cardCx;
        float dy = srcCy - cardCy;
        float sx = source.getWidth() / (float) cw;
        float sy = source.getHeight() / (float) ch;
        float uni = clamp((float) Math.sqrt(sx * sy), 0.22f, 0.88f);
        return new float[]{dx, dy, uni};
    }

    private static float estimateCornerRadius(@Nullable View source, float fallback) {
        if (source == null) return fallback;
        Drawable bg = source.getBackground();
        if (bg instanceof GradientDrawable && Build.VERSION.SDK_INT >= 24) {
            float r = ((GradientDrawable) bg).getCornerRadius();
            if (r > 0f) return r;
        }
        int minSide = Math.min(source.getWidth(), source.getHeight());
        if (minSide > 0 && source.getWidth() == source.getHeight()) {
            return minSide * 0.5f;   // circular icon/button (e.g. Focus button)
        }
        return 18f * source.getResources().getDisplayMetrics().density;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    @Override
    protected void onStop() {
        resetBackground(bgRef == null ? null : bgRef.get());
        runBlurCleanup();
        super.onStop();
    }
}
