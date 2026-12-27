package com.example.musickle;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.animation.ValueAnimator;
import android.view.animation.DecelerateInterpolator;

public final class ListeningChartView extends View {
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float[] values = new float[0];
    private ValueAnimator chartAnimator;

    public ListeningChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        linePaint.setColor(context.getColor(R.color.accent));
        linePaint.setStrokeWidth(2.5f * getResources().getDisplayMetrics().density);
        linePaint.setStyle(Paint.Style.STROKE);
        gridPaint.setColor(context.getColor(R.color.outline));
        gridPaint.setStrokeWidth(getResources().getDisplayMetrics().density);
    }

    public void setValues(float[] values) {
        if (chartAnimator != null) chartAnimator.cancel();
        float[] previous = this.values.clone();
        float[] target = values.clone();
        if (previous.length == 0) {
            this.values = target;
            invalidate();
            return;
        }
        chartAnimator = ValueAnimator.ofFloat(0f, 1f);
        chartAnimator.setDuration(360);
        chartAnimator.setInterpolator(new DecelerateInterpolator(1.5f));
        chartAnimator.addUpdateListener(animation -> {
            float progress = (float) animation.getAnimatedValue();
            float[] animated = new float[target.length];
            for (int i = 0; i < target.length; i++) {
                float position = target.length == 1 ? 0f : i / (float) (target.length - 1);
                animated[i] = sample(previous, position) * (1f - progress)
                        + target[i] * progress;
            }
            this.values = animated;
            invalidate();
        });
        chartAnimator.start();
    }

    private float sample(float[] values, float position) {
        if (values.length == 0) return 0f;
        if (values.length == 1) return values[0];
        float index = position * (values.length - 1);
        int lower = (int) index;
        int upper = Math.min(values.length - 1, lower + 1);
        float fraction = index - lower;
        return values[lower] * (1f - fraction) + values[upper] * fraction;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float left = 4 * density;
        float right = getWidth() - left;
        float top = 8 * density;
        float bottom = getHeight() - 6 * density;
        float width = right - left;
        float height = bottom - top;
        for (int i = 1; i <= 3; i++) {
            float y = top + height * i / 4f;
            canvas.drawLine(left, y, right, y, gridPaint);
        }

        float max = 0;
        for (float value : values) max = Math.max(max, value);
        if (max <= 0 || values.length == 0) return;

        Path line = new Path();
        float[] xs = new float[values.length];
        float[] ys = new float[values.length];
        for (int i = 0; i < values.length; i++) {
            xs[i] = left + width * i / Math.max(1, values.length - 1);
            ys[i] = bottom - (values[i] / max) * height * 0.82f;
            if (i == 0) line.moveTo(xs[i], ys[i]);
            else {
                float midX = (xs[i - 1] + xs[i]) / 2f;
                float midY = (ys[i - 1] + ys[i]) / 2f;
                line.quadTo(xs[i - 1], ys[i - 1], midX, midY);
            }
        }
        line.lineTo(xs[xs.length - 1], ys[ys.length - 1]);

        Path fill = new Path(line);
        fill.lineTo(right, bottom);
        fill.lineTo(left, bottom);
        fill.close();
        fillPaint.setShader(new LinearGradient(0, top, 0, bottom,
                0x806C2B9E, 0x001A1028, Shader.TileMode.CLAMP));
        canvas.drawPath(fill, fillPaint);
        fillPaint.setShader(null);
        canvas.drawPath(line, linePaint);
    }
}
