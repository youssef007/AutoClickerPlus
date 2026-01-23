package com.example.android.autoclick;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.widget.FrameLayout;

import java.util.List;

public class DragTraceView extends FrameLayout {

    private List<ClickProfile.PathPoint> pathPoints;
    private int number;
    private Paint linePaint;
    private Paint arrowPaint;
    private Path linePath;
    private Path arrowPath;

    // Constructor with full path
    public DragTraceView(Context context, List<ClickProfile.PathPoint> pathPoints, int number) {
        super(context);
        this.pathPoints = pathPoints;
        this.number = number;

        setWillNotDraw(false);

        // Line paint
        linePaint = new Paint();
        linePaint.setColor(0xFFFF0000);
        linePaint.setStrokeWidth(8);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setShadowLayer(6, 0, 0, 0xAA000000);
        linePaint.setAntiAlias(true);

        // Arrow paint
        arrowPaint = new Paint();
        arrowPaint.setColor(0xFFFF0000);
        arrowPaint.setStyle(Paint.Style.FILL);
        arrowPaint.setShadowLayer(6, 0, 0, 0xAA000000);
        arrowPaint.setAntiAlias(true);

        linePath = new Path();
        arrowPath = new Path();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (pathPoints == null || pathPoints.size() < 2) return;

        // Build path from points
        linePath.reset();
        linePath.moveTo(pathPoints.get(0).x, pathPoints.get(0).y);

        for (int i = 1; i < pathPoints.size(); i++) {
            linePath.lineTo(pathPoints.get(i).x, pathPoints.get(i).y);
        }

        // Draw the path
        canvas.drawPath(linePath, linePaint);

        // Draw arrow at end
        ClickProfile.PathPoint lastPoint = pathPoints.get(pathPoints.size() - 1);
        ClickProfile.PathPoint secondLastPoint = pathPoints.get(Math.max(0, pathPoints.size() - 2));

        double angle = Math.atan2(lastPoint.y - secondLastPoint.y, lastPoint.x - secondLastPoint.x);

        // Arrow head size
        float arrowSize = 30;

        // Calculate arrow points
        float arrowX1 = (float) (lastPoint.x - arrowSize * Math.cos(angle - Math.PI / 6));
        float arrowY1 = (float) (lastPoint.y - arrowSize * Math.sin(angle - Math.PI / 6));
        float arrowX2 = (float) (lastPoint.x - arrowSize * Math.cos(angle + Math.PI / 6));
        float arrowY2 = (float) (lastPoint.y - arrowSize * Math.sin(angle + Math.PI / 6));

        // Draw arrow head
        arrowPath.reset();
        arrowPath.moveTo(lastPoint.x, lastPoint.y);
        arrowPath.lineTo(arrowX1, arrowY1);
        arrowPath.lineTo(arrowX2, arrowY2);
        arrowPath.close();
        canvas.drawPath(arrowPath, arrowPaint);

        // Draw start dot with number
        drawStartDot(canvas, pathPoints.get(0).x, pathPoints.get(0).y);

        // Draw end dot
        drawEndDot(canvas, lastPoint.x, lastPoint.y);
    }

    private void drawStartDot(Canvas canvas, float x, float y) {
        Paint dotPaint = new Paint();
        dotPaint.setColor(0xFFFF0000);
        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setShadowLayer(8, 0, 0, 0xAA000000);
        dotPaint.setAntiAlias(true);
        canvas.drawCircle(x, y, 30, dotPaint);

        // Draw number
        Paint textPaint = new Paint();
        textPaint.setColor(0xFFFFFFFF);
        textPaint.setTextSize(36);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
        textPaint.setShadowLayer(3, 1, 1, 0xFF000000);
        textPaint.setAntiAlias(true);

        canvas.drawText(String.valueOf(number), x, y + 12, textPaint);
    }

    private void drawEndDot(Canvas canvas, float x, float y) {
        Paint dotPaint = new Paint();
        dotPaint.setColor(0xFFFF6666);
        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setShadowLayer(8, 0, 0, 0xAA000000);
        dotPaint.setAntiAlias(true);
        canvas.drawCircle(x, y, 20, dotPaint);

        // Draw white center
        dotPaint.setColor(0xFFFFFFFF);
        canvas.drawCircle(x, y, 10, dotPaint);
    }
}
