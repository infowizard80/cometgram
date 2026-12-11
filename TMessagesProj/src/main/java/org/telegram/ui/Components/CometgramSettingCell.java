package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.view.View;
import android.view.animation.LinearInterpolator;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.SettingsActivity;

/**
 * wizardsoft: Ayarlar sayfasındaki "Cometgram ayarları" satırı. Diğer satırlardan ayrışsın diye
 * yavaşça dönen, hafif ışıltılı gradyan çerçevesi vardır. Yalnızca çizimdir: ağ, izin ya da veri yoktur.
 */
public class CometgramSettingCell extends SettingsActivity.SettingCell {

    private static final int[] COLORS = new int[]{0xFF8E5BFF, 0xFF4FA3FF, 0xFFB45CFF, 0xFF4FD0FF, 0xFF8E5BFF};

    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Matrix matrix = new Matrix();
    private SweepGradient gradient;
    private float lastCx = -1, lastCy = -1;
    private float rotation;
    private ValueAnimator animator;

    public CometgramSettingCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context, resourcesProvider);
        setWillNotDraw(false);
        strokePaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStyle(Paint.Style.STROKE);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        final int w = getWidth();
        final int h = getHeight();
        if (w > 0 && h > 0) {
            // Bölüm kartı: liste bu satırı zaten kenarlardan 12dp içeri yerleştirir (ListSectionsDecoration), yani
            // satırın kendi genişliği = kartın genişliği. Köşe yarıçapı 16dp. Çerçeve kartın kenarına oturur, beyaz zemin içeride kalır.
            final float cardLeft = 0, cardRight = w;
            final float cx = (cardLeft + cardRight) / 2f, cy = h / 2f;
            if (gradient == null || cx != lastCx || cy != lastCy) {
                gradient = new SweepGradient(cx, cy, COLORS, null);
                strokePaint.setShader(gradient);
                glowPaint.setShader(gradient);
                lastCx = cx;
                lastCy = cy;
            }
            matrix.setRotate(rotation, cx, cy);
            gradient.setLocalMatrix(matrix);
            final float radius = dp(16);
            // iç ışıltı: iki katman (kartın kenarından içeriye doğru), sonra ince çerçeve
            glowPaint.setStrokeWidth(dp(6));
            glowPaint.setAlpha(26);
            rect.set(cardLeft + dp(3), dp(3), cardRight - dp(3), h - dp(3));
            canvas.drawRoundRect(rect, radius - dp(3), radius - dp(3), glowPaint);
            glowPaint.setStrokeWidth(dp(3.5f));
            glowPaint.setAlpha(55);
            rect.set(cardLeft + dp(1.75f), dp(1.75f), cardRight - dp(1.75f), h - dp(1.75f));
            canvas.drawRoundRect(rect, radius - dp(1.75f), radius - dp(1.75f), glowPaint);
            strokePaint.setStrokeWidth(dp(1.5f));
            strokePaint.setAlpha(235);
            rect.set(cardLeft + dp(0.75f), dp(0.75f), cardRight - dp(0.75f), h - dp(0.75f));
            canvas.drawRoundRect(rect, radius - dp(0.75f), radius - dp(0.75f), strokePaint);
        }
        super.dispatchDraw(canvas);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (animator == null) {
            animator = ValueAnimator.ofFloat(0f, 360f);
            animator.setDuration(7000);
            animator.setInterpolator(new LinearInterpolator());
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.addUpdateListener(a -> {
                rotation = (float) a.getAnimatedValue();
                invalidate();
            });
        }
        if (!animator.isStarted()) {
            animator.start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    public static class Factory extends UItem.UItemFactory<CometgramSettingCell> {
        static {
            setup(new Factory());
        }

        @Override
        public CometgramSettingCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new CometgramSettingCell(context, resourcesProvider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            final int top = (int) item.longValue;
            final int bottom = (int) (item.longValue >>> 32);
            ((CometgramSettingCell) view).set(top, bottom, item.iconResId, item.text, item.subtext, item.textValue);
        }

        public static UItem of(int id, int iconColorTop, int iconColorBottom, int icon, CharSequence title, CharSequence subtitle) {
            final UItem item = UItem.ofFactory(Factory.class);
            item.id = id;
            item.iconResId = icon;
            item.text = title;
            item.subtext = subtitle;
            item.longValue = ((long) iconColorBottom << 32) | (iconColorTop & 0xFFFFFFFFL);
            return item;
        }
    }
}
