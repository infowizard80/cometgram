package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

/**
 * wizardsoft: "Yenilikler" sayfasındaki küçük ÖNCE / SONRA çizimi. Görüntü dosyası yoktur; her şey kodla çizilir,
 * tema renklerini kullanır ve kişi adı, telefon numarası ya da gerçek sohbet içermez.
 */
public class CometgramBeforeAfterView extends View {

    public static final int KIND_STORIES = 0;
    public static final int KIND_UNKNOWN = 1;
    public static final int KIND_LOCK = 2;
    public static final int KIND_TRUST = 3;

    private static final int GREEN = 0xFF4CAF50;
    private static final int RED = 0xFFE57373;

    private final int kind;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public CometgramBeforeAfterView(Context context, int kind) {
        super(context);
        this.kind = kind;
        textPaint.setTypeface(AndroidUtilities.bold());
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    private int gray(int alpha) {
        return (Theme.getColor(Theme.key_windowBackgroundWhiteGrayText) & 0x00FFFFFF) | (alpha << 24);
    }

    private int accent() {
        return Theme.getColor(Theme.key_windowBackgroundWhiteBlueText);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float w = getWidth();
        final float h = getHeight();
        final float gap = dp(14);
        final float panelW = Math.min(dp(150), (w - dp(32) - gap) / 2f);
        final float left = (w - (panelW * 2 + gap)) / 2f;
        final float top = dp(26);
        final float panelH = h - top - dp(10);

        textPaint.setTextSize(dp(12));
        textPaint.setColor(gray(255));
        canvas.drawText(LocaleController.getString(R.string.CometgramBefore), left + panelW / 2f, dp(16), textPaint);
        textPaint.setColor(accent());
        canvas.drawText(LocaleController.getString(R.string.CometgramAfter), left + panelW + gap + panelW / 2f, dp(16), textPaint);

        drawPanel(canvas, left, top, panelW, panelH, false);
        drawPanel(canvas, left + panelW + gap, top, panelW, panelH, true);
    }

    private void drawPanel(Canvas canvas, float x, float y, float w, float h, boolean after) {
        rect.set(x, y, x + w, y + h);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Theme.getColor(Theme.key_windowBackgroundGray));
        canvas.drawRoundRect(rect, dp(10), dp(10), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        paint.setColor(after ? accent() : gray(90));
        canvas.drawRoundRect(rect, dp(10), dp(10), paint);
        paint.setStyle(Paint.Style.FILL);

        canvas.save();
        canvas.clipRect(rect);
        final float ix = x + dp(9);
        final float iw = w - dp(18);
        final float rowH = dp(22);
        switch (kind) {
            case KIND_STORIES: {
                float cy = y + dp(8);
                if (!after) {
                    drawStoriesRow(canvas, ix, cy, iw);
                    cy += dp(30);
                    for (int i = 0; i < 3; i++) {
                        drawChatRow(canvas, ix, cy + i * rowH, iw, rowH, 0.55f, 0.8f);
                    }
                } else {
                    for (int i = 0; i < 4; i++) {
                        drawChatRow(canvas, ix, cy + i * rowH, iw, rowH, 0.55f, 0.8f);
                    }
                }
                break;
            }
            case KIND_UNKNOWN: {
                float cy = y + dp(8);
                if (!after) {
                    for (int i = 0; i < 4; i++) {
                        drawChatRow(canvas, ix, cy + i * rowH, iw, rowH, 0.5f, 0.8f);
                        if (i == 1) {
                            // tanımadık kişinin yeni sohbeti: okunmamış rozeti
                            paint.setColor(accent());
                            canvas.drawCircle(ix + iw - dp(5), cy + i * rowH + rowH / 2f, dp(4), paint);
                        }
                    }
                } else {
                    // Arşiv satırı + diğer sohbetler
                    paint.setColor(gray(60));
                    rect.set(ix, cy, ix + iw, cy + rowH - dp(3));
                    canvas.drawRoundRect(rect, dp(6), dp(6), paint);
                    paint.setColor(accent());
                    rect.set(ix + dp(5), cy + dp(5), ix + dp(15), cy + dp(14));
                    canvas.drawRoundRect(rect, dp(2), dp(2), paint);
                    drawBar(canvas, ix + dp(21), cy + (rowH - dp(3)) / 2f - dp(2), iw * 0.38f, dp(4), gray(150));
                    paint.setColor(accent());
                    canvas.drawCircle(ix + iw - dp(8), cy + (rowH - dp(3)) / 2f, dp(5), paint);
                    for (int i = 1; i < 4; i++) {
                        drawChatRow(canvas, ix, cy + i * rowH, iw, rowH, 0.5f, 0.8f);
                    }
                }
                break;
            }
            case KIND_LOCK: {
                float cy = y + dp(8);
                for (int i = 0; i < 4; i++) {
                    final float ry = cy + i * rowH;
                    if (i == 1) {
                        drawAvatar(canvas, ix, ry, rowH);
                        drawBar(canvas, ix + rowH, ry + dp(4), iw * 0.4f, dp(4), gray(200));
                        if (!after) {
                            drawBar(canvas, ix + rowH, ry + dp(12), (iw - rowH) * 0.85f, dp(4), gray(110));
                        } else {
                            drawLock(canvas, ix + rowH + dp(5), ry + dp(11));
                            drawBar(canvas, ix + rowH + dp(14), ry + dp(12), (iw - rowH) * 0.4f, dp(4), gray(110));
                        }
                    } else {
                        drawChatRow(canvas, ix, ry, iw, rowH, 0.5f, 0.8f);
                    }
                }
                break;
            }
            default: {
                float cy = y + dp(10);
                if (!after) {
                    textPaint.setTextSize(dp(34));
                    textPaint.setColor(gray(140));
                    canvas.drawText("?", x + w / 2f, y + h / 2f + dp(12), textPaint);
                } else {
                    drawBar(canvas, ix, cy, iw * 0.5f, dp(5), gray(220));
                    cy += dp(16);
                    for (int i = 0; i < 4; i++) {
                        final boolean ok = i != 3;
                        paint.setColor(ok ? GREEN : RED);
                        canvas.drawCircle(ix + dp(7), cy + i * dp(19) + dp(6), dp(6), paint);
                        paint.setColor(0xFFFFFFFF);
                        if (ok) {
                            canvas.drawCircle(ix + dp(7), cy + i * dp(19) + dp(6), dp(2), paint);
                        } else {
                            rect.set(ix + dp(4), cy + i * dp(19) + dp(5), ix + dp(10), cy + i * dp(19) + dp(7));
                            canvas.drawRect(rect, paint);
                        }
                        drawBar(canvas, ix + dp(19), cy + i * dp(19) + dp(3), iw * (0.45f + 0.1f * (i % 3)), dp(5), gray(130));
                    }
                }
                break;
            }
        }
        canvas.restore();
    }

    private void drawBar(Canvas canvas, float x, float y, float w, float h, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        rect.set(x, y, x + w, y + h);
        canvas.drawRoundRect(rect, h / 2f, h / 2f, paint);
    }

    private void drawAvatar(Canvas canvas, float x, float y, float rowH) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(gray(70));
        canvas.drawCircle(x + rowH / 2f - dp(2), y + rowH / 2f - dp(1), dp(7), paint);
    }

    private void drawChatRow(Canvas canvas, float x, float y, float w, float rowH, float nameFrac, float textFrac) {
        drawAvatar(canvas, x, y, rowH);
        drawBar(canvas, x + rowH, y + dp(4), (w - rowH) * nameFrac * 0.8f, dp(4), gray(200));
        drawBar(canvas, x + rowH, y + dp(12), (w - rowH) * textFrac, dp(4), gray(110));
    }

    private void drawStoriesRow(Canvas canvas, float x, float y, float w) {
        final float r = dp(9);
        for (int i = 0; i < 4; i++) {
            final float cx = x + r + i * (r * 2 + dp(7));
            final float cy = y + r + dp(1);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(gray(70));
            canvas.drawCircle(cx, cy, r - dp(2), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            paint.setColor(accent());
            canvas.drawCircle(cx, cy, r, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawLock(Canvas canvas, float cx, float cy) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.5f));
        paint.setColor(accent());
        rect.set(cx - dp(3), cy - dp(6), cx + dp(3), cy);
        canvas.drawArc(rect, 180, 180, false, paint);
        paint.setStyle(Paint.Style.FILL);
        rect.set(cx - dp(4.5f), cy - dp(2), cx + dp(4.5f), cy + dp(4));
        canvas.drawRoundRect(rect, dp(1.5f), dp(1.5f), paint);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(150), MeasureSpec.EXACTLY));
    }
}
