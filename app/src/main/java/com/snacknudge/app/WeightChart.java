package com.snacknudge.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** A minimal sparkline of recent weights. */
public class WeightChart extends View {

    private final List<Double> data = new ArrayList<>();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public WeightChart(Context c, AttributeSet a) {
        super(c, a);
        float d = getResources().getDisplayMetrics().density;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2.5f * d);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setColor(c.getColor(R.color.accent));
        dot.setColor(c.getColor(R.color.ink));
        base.setColor(0x221B1B18);
        base.setStrokeWidth(1 * d);
        hint.setColor(c.getColor(R.color.ink_soft));
        hint.setTextSize(12 * getResources().getDisplayMetrics().scaledDensity);
    }

    void setData(List<Double> values) {
        data.clear();
        data.addAll(values);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth(), h = getHeight(), pad = 6 * d;
        c.drawLine(0, h - 1, w, h - 1, base);
        if (data.size() < 2) {
            c.drawText("Log a few days to see your trend", 0, h / 2, hint);
            return;
        }
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (double v : data) { min = Math.min(min, v); max = Math.max(max, v); }
        double range = Math.max(max - min, 1.0);
        path.reset();
        float lastX = 0, lastY = 0;
        for (int i = 0; i < data.size(); i++) {
            float x = pad + (w - 2 * pad) * i / (data.size() - 1);
            float y = (float) (pad + (h - 2 * pad) * (1 - (data.get(i) - min) / range));
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            lastX = x; lastY = y;
        }
        c.drawPath(path, line);
        c.drawCircle(lastX, lastY, 4.5f * d, dot);
    }
}
