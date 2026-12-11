package com.snacknudge.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Last 30 days: daily weigh-ins as faint dots, the 7-day average as a line, goal as a dashed line. */
public class TrendChart extends View {

    private final List<float[]> dots = new ArrayList<>();   // {dayIndex, kg}
    private final List<float[]> trend = new ArrayList<>();  // {dayIndex, avg}
    private float goal;
    private int span = 30;

    private final Paint dotP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lineP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint endP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint goalP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public TrendChart(Context c, AttributeSet a) {
        super(c, a);
        float d = getResources().getDisplayMetrics().density;
        dotP.setColor(0x401B1B18);
        lineP.setStyle(Paint.Style.STROKE);
        lineP.setStrokeWidth(3f * d);
        lineP.setStrokeCap(Paint.Cap.ROUND);
        lineP.setStrokeJoin(Paint.Join.ROUND);
        lineP.setColor(c.getColor(R.color.accent));
        endP.setColor(c.getColor(R.color.ink));
        goalP.setStyle(Paint.Style.STROKE);
        goalP.setStrokeWidth(1.2f * d);
        goalP.setColor(c.getColor(R.color.ink_soft));
        goalP.setPathEffect(new DashPathEffect(new float[]{5 * d, 5 * d}, 0));
        textP.setColor(c.getColor(R.color.ink_soft));
        textP.setTextSize(11 * getResources().getDisplayMetrics().scaledDensity);
    }

    void setData(Db db, String endDay, float goalKg) {
        dots.clear();
        trend.clear();
        goal = goalKg;
        String start = Days.plus(endDay, -(span - 1));
        for (Db.Weight w : db.weights(start, endDay)) {
            dots.add(new float[]{Days.between(start, w.day), (float) w.kg});
        }
        for (int i = 0; i < span; i++) {
            String d = Days.plus(start, i);
            if (db.weight(d) == null) continue;
            Double avg = Stats.avg7(db, d);
            if (avg != null) trend.add(new float[]{i, avg.floatValue()});
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth(), h = getHeight(), padX = 6 * d, padY = 10 * d;
        if (dots.size() < 2) {
            c.drawText("Weigh in a few days to see your trend", 0, h / 2, textP);
            return;
        }
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (float[] p : dots) { min = Math.min(min, p[1]); max = Math.max(max, p[1]); }
        boolean showGoal = goal > 0 && goal >= min - 1.5f && goal <= max + 1.5f;
        if (showGoal) { min = Math.min(min, goal); max = Math.max(max, goal); }
        float range = Math.max(max - min, 1f);

        if (showGoal) {
            float gy = y(goal, min, range, h, padY);
            path.reset();
            path.moveTo(0, gy);
            path.lineTo(w, gy);
            c.drawPath(path, goalP);
            c.drawText("goal", w - textP.measureText("goal"), gy - 4 * d, textP);
        }
        for (float[] p : dots) c.drawCircle(x(p[0], w, padX), y(p[1], min, range, h, padY), 3 * d, dotP);
        if (trend.size() >= 2) {
            path.reset();
            for (int i = 0; i < trend.size(); i++) {
                float px = x(trend.get(i)[0], w, padX), py = y(trend.get(i)[1], min, range, h, padY);
                if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
            }
            c.drawPath(path, lineP);
            float[] last = trend.get(trend.size() - 1);
            c.drawCircle(x(last[0], w, padX), y(last[1], min, range, h, padY), 5 * d, endP);
        }
    }

    private float x(float i, float w, float pad) { return pad + (w - 2 * pad) * i / (span - 1); }

    private float y(float v, float min, float range, float h, float pad) {
        return pad + (h - 2 * pad) * (1 - (v - min) / range);
    }
}
