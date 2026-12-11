package com.snacknudge.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.animation.ValueAnimator;

/** A rounded progress bar. Past 100% it turns the "over" colour and marks where the target was. */
public class MeterView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint over = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float progress, shown;
    private ValueAnimator anim;

    public MeterView(Context c, AttributeSet a) {
        super(c, a);
        track.setColor(0x26F4EFE6);
        fill.setColor(c.getColor(R.color.cream));
        over.setColor(c.getColor(R.color.accent));
        mark.setColor(c.getColor(R.color.ink));
    }

    void setColors(int trackColor, int fillColor, int overColor, int markColor) {
        track.setColor(trackColor);
        fill.setColor(fillColor);
        over.setColor(overColor);
        mark.setColor(markColor);
        invalidate();
    }

    void setProgress(float p) {
        progress = Math.max(0, p);
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(shown, progress);
        anim.setDuration(600);
        anim.setInterpolator(new DecelerateInterpolator(2f));
        anim.addUpdateListener(v -> { shown = (float) v.getAnimatedValue(); invalidate(); });
        anim.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), rad = h / 2f;
        r.set(0, 0, w, h);
        c.drawRoundRect(r, rad, rad, track);
        if (shown <= 0) return;
        if (shown <= 1f) {
            r.set(0, 0, Math.max(h, w * shown), h);
            c.drawRoundRect(r, rad, rad, fill);
        } else {
            c.drawRoundRect(r, rad, rad, over);
            float x = w / shown;
            float d = getResources().getDisplayMetrics().density;
            c.drawRect(x - d, 0, x + d, h, mark);
        }
    }
}
