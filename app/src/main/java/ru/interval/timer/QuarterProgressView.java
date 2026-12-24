package ru.interval.timer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

/** A continuous elapsed-time indicator drawn as four equally sized segments. */
public final class QuarterProgressView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int progress;

    public QuarterProgressView(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription("Прогресс текущего интервала");
    }

    public void setProgress(int value) {
        int next = Math.max(0, Math.min(1000, value));
        if (progress == next) return;
        progress = next;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float gap = 4 * density;
        float width = Math.max(0, (getWidth() - getPaddingLeft() - getPaddingRight() - gap * 3) / 4f);
        float top = getPaddingTop(), bottom = getHeight() - getPaddingBottom();
        float radius = Math.min(4 * density, (bottom - top) / 2);
        for (int i = 0; i < 4; i++) {
            float left = getPaddingLeft() + i * (width + gap);
            paint.setColor(0xFFE7E3F2);
            canvas.drawRoundRect(left, top, left + width, bottom, radius, radius, paint);
            float filled = Math.max(0, Math.min(1, progress / 250f - i));
            if (filled > 0) {
                int save = canvas.save();
                canvas.clipRect(left, top, left + width * filled, bottom);
                paint.setColor(0xFF6551D8);
                canvas.drawRoundRect(left, top, left + width, bottom, radius, radius, paint);
                canvas.restoreToCount(save);
            }
        }
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.ProgressBar");
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0, 1000, progress));
    }
}
