package org.openenroth.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

final class XboxControllerView extends View {
    interface ButtonListener {
        void onButton(int index);
    }

    private static final int WIDTH = 440;
    private static final int HEIGHT = 322;
    private static final int GOLD = 0xffb19a6a;
    private static final int EDGE = 0xff151819;
    // Indices follow OpenEnroth's native gameplay binding order.
    private static final String[] LABELS = {
        "A", "B", "X", "Y", "LB", "RB", "LT", "RT", "View", "Menu", "L3", "R3",
        "↑", "↓", "←", "→"
    };
    private static final int[][] CENTERS = {
        {334, 170}, {371, 133}, {297, 133}, {334, 96},
        {111, 54}, {329, 54}, {111, 21}, {329, 21},
        {184, 130}, {256, 130}, {107, 129}, {277, 212},
        {170, 176}, {170, 244}, {136, 210}, {204, 210}
    };
    private static final int[] FACE_COLORS = {0xffa6d68a, 0xfff4978c, 0xff91c4e7, 0xfff0cd72};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shell = new Path();
    private final Shader finish = new LinearGradient(0, 46, 0, 313,
            0xff555a57, 0xff252a29, Shader.TileMode.CLAMP);
    private final ButtonListener listener;
    private float scale = 1;
    private float left;
    private float top;
    private int pressed = -1;

    XboxControllerView(Context context, ButtonListener listener) {
        super(context);
        this.listener = listener;
        // The adjacent action buttons provide individually focusable accessibility targets.
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        shell.moveTo(70, 48);
        shell.cubicTo(112, 36, 146, 45, 173, 51);
        shell.quadTo(220, 60, 267, 51);
        shell.cubicTo(294, 45, 328, 36, 370, 48);
        shell.cubicTo(407, 62, 423, 144, 433, 247);
        shell.cubicTo(446, 321, 398, 332, 368, 299);
        shell.lineTo(323, 247);
        shell.quadTo(312, 237, 293, 243);
        shell.quadTo(220, 258, 147, 243);
        shell.quadTo(128, 237, 117, 247);
        shell.lineTo(72, 299);
        shell.cubicTo(42, 332, -6, 321, 7, 247);
        shell.cubicTo(17, 144, 33, 62, 70, 48);
        shell.close();
    }

    static String label(int index) {
        return LABELS[index];
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        scale = Math.min(width / (float) WIDTH, height / (float) HEIGHT);
        left = (width - WIDTH * scale) / 2;
        top = (height - HEIGHT * scale) / 2;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.save();
        canvas.translate(left, top);
        canvas.scale(scale, scale);
        paint.setShader(finish);
        canvas.drawPath(shell, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3);
        paint.setColor(EDGE);
        canvas.drawPath(shell, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(EDGE);
        canvas.drawCircle(170, 210, 51, paint);
        canvas.drawCircle(107, 129, 39, paint);
        canvas.drawCircle(277, 212, 39, paint);
        for (int i = 0; i < CENTERS.length; i++) {
            drawButton(canvas, i);
        }
        canvas.restore();
    }

    private void drawButton(Canvas canvas, int index) {
        int x = CENTERS[index][0];
        int y = CENTERS[index][1];
        float width = halfWidth(index);
        float height = halfHeight(index);
        float radius = index <= 3 || index == 10 || index == 11 ? height : 6;
        paint.setColor(index == pressed ? GOLD : 0xff7b817a);
        canvas.drawRoundRect(x - width, y - height, x + width, y + height, radius, radius, paint);
        paint.setColor(index == pressed ? 0xff514126 : EDGE);
        canvas.drawRoundRect(x - width + 1.5f, y - height + 1.5f, x + width - 1.5f,
                y + height - 1.5f, radius, radius, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        paint.setTextSize(index == 8 || index == 9 ? 15 : 20);
        paint.setColor(index < FACE_COLORS.length ? FACE_COLORS[index] : 0xffffebbd);
        canvas.drawText(LABELS[index], x, y - (paint.ascent() + paint.descent()) / 2, paint);
    }

    private int halfWidth(int index) {
        if (index >= 4 && index <= 7) return 42;
        if (index >= 8 && index <= 11) return 27;
        return 16;
    }

    private int halfHeight(int index) {
        if (index >= 4 && index <= 9) return 14;
        if (index == 10 || index == 11) return 27;
        return 16;
    }

    private int buttonAt(MotionEvent event) {
        if (scale <= 0) return -1;
        float x = (event.getX() - left) / scale;
        float y = (event.getY() - top) / scale;
        for (int i = 0; i < CENTERS.length; i++) {
            if (Math.abs(x - CENTERS[i][0]) <= halfWidth(i) + 1
                    && Math.abs(y - CENTERS[i][1]) <= halfHeight(i) + 1) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = buttonAt(event);
                invalidate();
                return pressed >= 0;
            case MotionEvent.ACTION_MOVE:
                if (buttonAt(event) != pressed) {
                    pressed = -1;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (pressed >= 0 && pressed == buttonAt(event)) {
                    performClick();
                }
                // Clear the highlight even when the finger was moved away.
                pressed = -1;
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = -1;
                invalidate();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        if (pressed < 0) return false;
        listener.onButton(pressed);
        return true;
    }
}
