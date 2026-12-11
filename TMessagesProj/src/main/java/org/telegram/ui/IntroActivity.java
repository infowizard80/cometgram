/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.animation.AnimatorSet;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.database.DataSetObserver;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.os.Looper;
import android.os.Parcelable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.EmuDetector;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.GenericProvider;
import org.telegram.messenger.Intro;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.ActionBar.ThemeColors;
import org.telegram.ui.ActionBar.ThemeDescription;
import org.telegram.ui.Components.BottomPagesView;
import org.telegram.ui.Components.CometgramTelegramLink;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RLottieDrawable;
import org.telegram.ui.Components.RLottieImageView;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.SimpleThemeDescription;
import org.telegram.ui.Components.voip.CellFlickerDrawable;

import java.util.ArrayList;

import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLContext;
import javax.microedition.khronos.egl.EGLDisplay;
import javax.microedition.khronos.egl.EGLSurface;
import javax.microedition.khronos.opengles.GL10;

public class IntroActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {
    private final static int ICON_WIDTH_DP = 200, ICON_HEIGHT_DP = 150;

    private final Object pagerHeaderTag = new Object(),
            pagerMessageTag = new Object(),
            pagerCardsTag = new Object();

    private final int currentAccount = UserConfig.selectedAccount;

    private ViewPager viewPager;
    private BottomPagesView bottomPages;
    private TextView switchLanguageTextView;
    private GradientDrawable startMessagingButtonBackground;
    private TextView startMessagingButton;
    private FrameLayout frameLayout2;
    private FrameLayout frameContainerView;

    private RLottieDrawable darkThemeDrawable;

    private int lastPage = 0;
    private boolean justCreated = false;
    private boolean startPressed = false;
    private Drawable logoDrawable;
    private CharSequence[] titles;
    private String[] messages;
    private int currentViewPagerPage;
    private EGLThread eglThread;
    private long currentDate;
    private boolean justEndDragging;
    private boolean dragging;
    private int startDragX;

    private LocaleController.LocaleInfo localeInfo;

    private boolean destroyed;

    private boolean isOnLogout;

    @Override
    public boolean onFragmentCreate() {
        MessagesController.getGlobalMainSettings().edit().putLong("intro_crashed_time", System.currentTimeMillis()).apply();

        // wizardsoft: ilk sayfa marka tanıtımı; sonraki 5 sayfa Cometgram'ın 10 özelliğini gösterir (ve 30'dan fazla özellik olduğunu söyler)
        titles = new CharSequence[]{
                null,
                LocaleController.getString(R.string.CometgramIntroF1Title),
                LocaleController.getString(R.string.CometgramIntroF2Title),
                LocaleController.getString(R.string.CometgramIntroF3Title),
                LocaleController.getString(R.string.CometgramIntroF4Title),
                LocaleController.getString(R.string.CometgramIntroF5Title)
        };
        messages = new String[]{
                LocaleController.getString(R.string.Page1Message),
                null, null, null, null, null // özellik sayfaları kart olarak çizilir (FeatureCard)
        };
        return true;
    }

    @Override
    public View createView(Context context) {
        // wizardsoft: Telegram'ın yazı logosu kullanılmıyor; başlık uygulama adı (Cometgram)
        titles[0] = LocaleController.getString(R.string.Page1Title);


        actionBar.setAddToContainer(false);

        ScrollView scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);

        RLottieImageView themeIconView = new RLottieImageView(context);
        FrameLayout themeFrameLayout = new FrameLayout(context);
        themeFrameLayout.addView(themeIconView, LayoutHelper.createFrame(28, 28, Gravity.CENTER));

        int themeMargin = 4;
        frameContainerView = new FrameLayout(context) {

            @Override
            protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                super.onLayout(changed, left, top, right, bottom);

                int oneFourth = (bottom - top) / 4;

                int y = (oneFourth * 3 - dp(275)) / 2;
                frameLayout2.layout(0, y, frameLayout2.getMeasuredWidth(), y + frameLayout2.getMeasuredHeight());
                y += dp(ICON_HEIGHT_DP);
                y += dp(122 + 17 + 52); // wizardsoft: özellik kartları marka sayfasındaki metinden uzun; sayfa noktaları kartların altında kalsın
                int x = (getMeasuredWidth() - bottomPages.getMeasuredWidth()) / 2;
                bottomPages.layout(x, y, x + bottomPages.getMeasuredWidth(), y + bottomPages.getMeasuredHeight());
                viewPager.layout(0, 0, viewPager.getMeasuredWidth(), viewPager.getMeasuredHeight());

                y = oneFourth * 3 + (oneFourth - startMessagingButton.getMeasuredHeight()) / 2;
                x = (getMeasuredWidth() - startMessagingButton.getMeasuredWidth()) / 2;
                startMessagingButton.layout(x, y, x + startMessagingButton.getMeasuredWidth(), y + startMessagingButton.getMeasuredHeight());
                y -= dp(30);
                x = (getMeasuredWidth() - switchLanguageTextView.getMeasuredWidth()) / 2;
                switchLanguageTextView.layout(x, y - switchLanguageTextView.getMeasuredHeight(), x + switchLanguageTextView.getMeasuredWidth(), y);

                MarginLayoutParams marginLayoutParams = (MarginLayoutParams) themeFrameLayout.getLayoutParams();
                int newTopMargin = dp(themeMargin) + (AndroidUtilities.isTablet() ? 0 : AndroidUtilities.statusBarHeight);
                if (marginLayoutParams.topMargin != newTopMargin) {
                    marginLayoutParams.topMargin = newTopMargin;
                    themeFrameLayout.requestLayout();
                }
            }
        };
        scrollView.addView(frameContainerView, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP));

        darkThemeDrawable = new RLottieDrawable(R.raw.sun, dp(28), dp(28), true, null);
        darkThemeDrawable.setPlayInDirectionOfCustomEndFrame(true);
        darkThemeDrawable.beginApplyLayerColors();
        darkThemeDrawable.commitApplyLayerColors();

        darkThemeDrawable.setCustomEndFrame(Theme.getCurrentTheme().isDark() ? darkThemeDrawable.getFramesCount() - 1 : 0);
        darkThemeDrawable.setCurrentFrame(Theme.getCurrentTheme().isDark() ? darkThemeDrawable.getFramesCount() - 1 : 0, false);
        themeIconView.setContentDescription(LocaleController.getString(Theme.getCurrentTheme().isDark() ? R.string.AccDescrSwitchToDayTheme : R.string.AccDescrSwitchToNightTheme));

        themeIconView.setAnimation(darkThemeDrawable);
        themeFrameLayout.setOnClickListener(v -> {
            if (DialogsActivity.switchingTheme) return;
            DialogsActivity.switchingTheme = true;

            // TODO: Generify this part, currently it's a clone of another theme switch toggle
            String dayThemeName = "Blue";
            String nightThemeName = "Night";

            Theme.ThemeInfo themeInfo;
            boolean toDark;
            if (toDark = !Theme.isCurrentThemeDark()) {
                themeInfo = Theme.getTheme(nightThemeName);
            } else {
                themeInfo = Theme.getTheme(dayThemeName);
            }

            Theme.selectedAutoNightType = Theme.AUTO_NIGHT_TYPE_NONE;
            Theme.saveAutoNightThemeConfig();
            Theme.cancelAutoNightThemeCallbacks();

            darkThemeDrawable.setCustomEndFrame(toDark ? darkThemeDrawable.getFramesCount() - 1 : 0);
            themeIconView.playAnimation();

            int[] pos = new int[2];
            themeIconView.getLocationInWindow(pos);
            pos[0] += themeIconView.getMeasuredWidth() / 2;
            pos[1] += themeIconView.getMeasuredHeight() / 2;
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.needSetDayNightTheme, themeInfo, false, pos, -1, toDark, themeIconView);
            themeIconView.setContentDescription(LocaleController.getString(toDark ? R.string.AccDescrSwitchToDayTheme : R.string.AccDescrSwitchToNightTheme));
        });

        frameLayout2 = new FrameLayout(context);
        frameContainerView.addView(frameLayout2, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 0, 78, 0, 0));

        TextureView textureView = new TextureView(context);
        frameLayout2.addView(textureView, LayoutHelper.createFrame(ICON_WIDTH_DP, ICON_HEIGHT_DP, Gravity.CENTER));
        textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(@NonNull SurfaceTexture surface, int width, int height) {
                if (eglThread == null && surface != null) {
                    eglThread = new EGLThread(surface);
                    eglThread.setSurfaceTextureSize(width, height);
                    eglThread.postRunnable(()->{
                        float time = (System.currentTimeMillis() - currentDate) / 1000.0f;
                        Intro.setPage(currentViewPagerPage);
                        Intro.setDate(time);
                        Intro.onDrawFrame(0);
                        if (eglThread != null && eglThread.isAlive() && eglThread.eglDisplay != null && eglThread.eglSurface != null) {
                            try {
                                eglThread.egl10.eglSwapBuffers(eglThread.eglDisplay, eglThread.eglSurface);
                            } catch (Exception ignored) {} // If display or surface already destroyed
                        }
                    });
                    eglThread.postRunnable(eglThread.drawRunnable);
                }
            }

            @Override
            public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture surface, final int width, final int height) {
                if (eglThread != null) {
                    eglThread.setSurfaceTextureSize(width, height);
                }
            }

            @Override
            public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture surface) {
                if (eglThread != null) {
                    eglThread.shutdown();
                    eglThread = null;
                }
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(@NonNull SurfaceTexture surface) {

            }
        });

        viewPager = new ViewPager(context);
        viewPager.setAdapter(new IntroAdapter());
        viewPager.setPageMargin(0);
        viewPager.setOffscreenPageLimit(1);
        // wizardsoft: kartlar sayfa geçişinde hafif paralaksla kayar (ikinci kart biraz geriden gelir)
        viewPager.setPageTransformer(false, (page, position) -> {
            final View cards = page.findViewWithTag(pagerCardsTag);
            if (cards instanceof ViewGroup) {
                final ViewGroup group = (ViewGroup) cards;
                final float fade = 1f - Math.min(1f, Math.abs(position)) * 0.65f;
                for (int c = 0; c < group.getChildCount(); c++) {
                    final View child = group.getChildAt(c);
                    child.setTranslationX(position * page.getWidth() * 0.22f * c);
                    child.setAlpha(fade);
                }
            }
        });
        frameContainerView.addView(viewPager, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        viewPager.addOnPageChangeListener(new ViewPager.OnPageChangeListener() {
            @Override
            public void onPageScrolled(int position, float positionOffset, int positionOffsetPixels) {
                bottomPages.setPageOffset(position, positionOffset);
                // wizardsoft: Telegram'ın 3B simgeleri yalnız ilk (marka) sayfada görünür; özellik sayfalarında kendi simgemiz var
                frameLayout2.setAlpha(Math.max(0f, 1f - (position + positionOffset)));

                float width = viewPager.getMeasuredWidth();
                if (width == 0) {
                    return;
                }
                float offset = (position * width + positionOffsetPixels - currentViewPagerPage * width) / width;
                Intro.setScrollOffset(offset);
            }

            @Override
            public void onPageSelected(int i) {
                currentViewPagerPage = i;
            }

            @Override
            public void onPageScrollStateChanged(int i) {
                if (i == ViewPager.SCROLL_STATE_DRAGGING) {
                    dragging = true;
                    startDragX = viewPager.getCurrentItem() * viewPager.getMeasuredWidth();
                } else if (i == ViewPager.SCROLL_STATE_IDLE || i == ViewPager.SCROLL_STATE_SETTLING) {
                    if (dragging) {
                        justEndDragging = true;
                        dragging = false;
                    }
                    if (lastPage != viewPager.getCurrentItem()) {
                        lastPage = viewPager.getCurrentItem();
                    }
                }
            }
        });

        startMessagingButtonBackground = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, null);
        startMessagingButton = new TextView(context) {
            private final CellFlickerDrawable cellFlickerDrawable = new CellFlickerDrawable(); {
                cellFlickerDrawable.drawFrame = false;
                cellFlickerDrawable.repeatProgress = 2f;
            }

            @Override
            protected void onSizeChanged(int w, int h, int oldw, int oldh) {
                super.onSizeChanged(w, h, oldw, oldh);
                startMessagingButtonBackground.setBounds(0, 0, w, h);
                startMessagingButtonBackground.setCornerRadius(Math.min(w, h) / 2f);
                cellFlickerDrawable.setParentWidth(w);
            }

            @Override
            public void draw(@NonNull Canvas canvas) {
                startMessagingButtonBackground.draw(canvas);
                super.draw(canvas);
            }

            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                AndroidUtilities.rectTmp.set(0, 0, getMeasuredWidth(), getMeasuredHeight());
                cellFlickerDrawable.draw(canvas, AndroidUtilities.rectTmp, getMeasuredHeight() / 2f, null);
                invalidate();
            }

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int size = MeasureSpec.getSize(widthMeasureSpec);
                if (size > dp(260)) {
                    super.onMeasure(MeasureSpec.makeMeasureSpec(dp(320), MeasureSpec.EXACTLY), heightMeasureSpec);
                } else {
                    super.onMeasure(widthMeasureSpec, heightMeasureSpec);
                }
            }
        };
        ScaleStateListAnimator.apply(startMessagingButton, .02f, 1.2f);
        startMessagingButton.setText(LocaleController.getString(R.string.StartMessaging));
        startMessagingButton.setGravity(Gravity.CENTER);
        startMessagingButton.setTypeface(AndroidUtilities.bold());
        startMessagingButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        startMessagingButton.setPadding(dp(34), 0, dp(34), 0);
        frameContainerView.addView(startMessagingButton, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM, 16, 0, 16, 76));
        startMessagingButton.setOnClickListener(view -> {
            if (startPressed) {
                return;
            }
            // wizardsoft: giriş ekranından önce "Telegram hesabın var mı?" ekranı
            showAccountQuestion();
        });

        bottomPages = new BottomPagesView(context, viewPager, 6);
        frameContainerView.addView(bottomPages, LayoutHelper.createFrame(66, 5, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, ICON_HEIGHT_DP + 200, 0, 0));

        switchLanguageTextView = new TextView(context);
        switchLanguageTextView.setGravity(Gravity.CENTER);
        switchLanguageTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        frameContainerView.addView(switchLanguageTextView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 30, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 20));
        switchLanguageTextView.setOnClickListener(v -> {
            if (startPressed || localeInfo == null) {
                return;
            }
            startPressed = true;

            AlertDialog loaderDialog = new AlertDialog(v.getContext(), AlertDialog.ALERT_TYPE_SPINNER);
            loaderDialog.setCanCancel(false);
            loaderDialog.showDelayed(1000);

            NotificationCenter.getGlobalInstance().addObserver(new NotificationCenter.NotificationCenterDelegate() {
                @Override
                public void didReceivedNotification(int id, int account, Object... args) {
                    if (id == NotificationCenter.reloadInterface) {
                        loaderDialog.dismiss();

                        NotificationCenter.getGlobalInstance().removeObserver(this, id);
                        AndroidUtilities.runOnUIThread(()->{
                            presentFragment(new LoginActivity().setIntroView(frameContainerView, startMessagingButton), true);
                            destroyed = true;
                        }, 100);
                    }
                }
            }, NotificationCenter.reloadInterface);
            LocaleController.getInstance().applyLanguage(localeInfo, true, false, currentAccount);
        });

        frameContainerView.addView(themeFrameLayout, LayoutHelper.createFrame(64, 64, Gravity.TOP | Gravity.RIGHT, 0, themeMargin, themeMargin, 0));

        fragmentView = scrollView;

        NotificationCenter.getGlobalInstance().addWeakObserver(this, NotificationCenter.suggestedLangpack);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.configLoaded);
        ConnectionsManager.getInstance(currentAccount).updateDcSettings();
        LocaleController.getInstance().loadRemoteLanguages(currentAccount);
        checkContinueText();
        justCreated = true;

        updateColors(false);

        return fragmentView;
    }


    // wizardsoft: özellik kartları (5 sayfa x 2). Simgeler uygulamadaki mevcut çizgi setinden; renkler marka ailesi (mavi/turkuaz/indigo)
    private static final int[] FEATURE_CARD_ICONS = {
            R.drawable.msg_secret, R.drawable.msg_photoeditor,
            R.drawable.msg_archive, R.drawable.msg_stories_myhide,
            R.drawable.msg_palette, R.drawable.msg_list,
            R.drawable.msg_filled_datausage, R.drawable.msg2_devices,
            R.drawable.msg_mute, R.drawable.msg_download
    };
    private static final int[][] FEATURE_CARD_COLORS = {
            {0xFF3B82F6, 0xFF1D4ED8}, {0xFF38BDF8, 0xFF0284C7},
            {0xFF22D3EE, 0xFF0891B2}, {0xFF2DD4BF, 0xFF0F766E},
            {0xFF6366F1, 0xFF3730A3}, {0xFF60A5FA, 0xFF2563EB},
            {0xFF14B8A6, 0xFF0E7490}, {0xFF3B82F6, 0xFF4338CA},
            {0xFF0EA5E9, 0xFF1D4ED8}, {0xFF2563EB, 0xFF4338CA}
    };
    private static final int[] FEATURE_CARD_TITLES = {
            R.string.CometgramIntroF1aTitle, R.string.CometgramIntroF1bTitle,
            R.string.CometgramIntroF2aTitle, R.string.CometgramIntroF2bTitle,
            R.string.CometgramIntroF3aTitle, R.string.CometgramIntroF3bTitle,
            R.string.CometgramIntroF4aTitle, R.string.CometgramIntroF4bTitle,
            R.string.CometgramIntroF5aTitle, R.string.CometgramIntroF5bTitle
    };
    private static final int[] FEATURE_CARD_DESCS = {
            R.string.CometgramIntroF1aDesc, R.string.CometgramIntroF1bDesc,
            R.string.CometgramIntroF2aDesc, R.string.CometgramIntroF2bDesc,
            R.string.CometgramIntroF3aDesc, R.string.CometgramIntroF3bDesc,
            R.string.CometgramIntroF4aDesc, R.string.CometgramIntroF4bDesc,
            R.string.CometgramIntroF5aDesc, R.string.CometgramIntroF5bDesc
    };

    // wizardsoft: tek özellik kartı: gradyanlı yuvarlak köşeli simge kutusu (gölgeli) + başlık + kısa açıklama. Yalnızca çizimdir.
    private static class FeatureCard extends LinearLayout {
        FeatureCard(Context context, int iconRes, int c1, int c2, String title, String desc) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setClipChildren(false);
            setPadding(dp(14), dp(14), dp(14), dp(14));

            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{Theme.multAlpha(c1, 0.16f), Theme.multAlpha(c2, 0.05f)});
            bg.setCornerRadius(dp(18));
            bg.setStroke(Math.max(1, dp(1)), Theme.multAlpha(c1, 0.25f));
            setBackground(bg);

            ImageView icon = new ImageView(context);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setPadding(dp(13), dp(13), dp(13), dp(13));
            icon.setImageResource(iconRes);
            icon.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
            GradientDrawable tile = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
            tile.setCornerRadius(dp(16));
            icon.setBackground(tile);
            if (android.os.Build.VERSION.SDK_INT >= 21) {
                icon.setElevation(dp(5));
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    icon.setOutlineSpotShadowColor(Theme.multAlpha(c2, 0.6f));
                    icon.setOutlineAmbientShadowColor(Theme.multAlpha(c2, 0.3f));
                }
            }
            addView(icon, new LinearLayout.LayoutParams(dp(52), dp(52)));

            LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView titleView = new TextView(context);
            ThemeBind.textColor(titleView, Theme.key_windowBackgroundWhiteBlackText);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setText(title);
            texts.addView(titleView, new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            TextView descView = new TextView(context);
            ThemeBind.textColor(descView, Theme.key_windowBackgroundWhiteGrayText);
            descView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
            descView.setLineSpacing(dp(2), 1f);
            descView.setText(desc);
            LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
            descParams.topMargin = dp(2);
            texts.addView(descView, descParams);
            LinearLayout.LayoutParams textsParams = new LinearLayout.LayoutParams(0, LayoutHelper.WRAP_CONTENT, 1f);
            textsParams.leftMargin = dp(14);
            addView(texts, textsParams);
        }
    }

    private LinearLayout createFeatureCards(Context context, int page) {
        final LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        list.setTag(pagerCardsTag);
        for (int j = 0; j < 2; j++) {
            final int index = (page - 1) * 2 + j;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
            lp.topMargin = j == 0 ? 0 : dp(12);
            list.addView(new FeatureCard(context, FEATURE_CARD_ICONS[index], FEATURE_CARD_COLORS[index][0], FEATURE_CARD_COLORS[index][1],
                    LocaleController.getString(FEATURE_CARD_TITLES[index]), LocaleController.getString(FEATURE_CARD_DESCS[index])), lp);
        }
        if (page == 5) {
            TextView more = new TextView(context);
            ThemeBind.textColor(more, Theme.key_featuredStickers_addButton);
            more.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            more.setGravity(Gravity.CENTER);
            more.setText(AndroidUtilities.replaceTags(LocaleController.getString(R.string.CometgramIntroMore)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
            lp.topMargin = dp(16);
            list.addView(more, lp);
        }
        return list;
    }

    // wizardsoft: "Telegram hesabın var mı?" ekranı (Y2)
    private FrameLayout accountQuestionView;
    private boolean accountQuestionNew;

    private void startLoginFlow() {
        if (startPressed) {
            return;
        }
        startPressed = true;
        if (accountQuestionView != null) {
            accountQuestionView.setVisibility(View.GONE);
        }
        presentFragment(new LoginActivity().setIntroView(frameContainerView, startMessagingButton), true);
        destroyed = true;
    }

    private void hideAccountQuestion() {
        if (accountQuestionView != null) {
            accountQuestionView.setVisibility(View.GONE);
        }
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (accountQuestionView != null && accountQuestionView.getVisibility() == View.VISIBLE) {
            if (invoked) {
                hideAccountQuestion();
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }

    private LinearLayout createAccountCard(Context context, String title, String sub) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(10), dp(18), dp(10), dp(18));
        TextView titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setGravity(Gravity.CENTER);
        titleView.setText(title);
        card.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        TextView subView = new TextView(context);
        subView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        subView.setGravity(Gravity.CENTER);
        subView.setText(sub);
        card.addView(subView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));
        return card;
    }

    private void styleAccountCard(LinearLayout card, boolean selected) {
        final int accent = Theme.getColor(Theme.key_featuredStickers_addButton);
        final int gray = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(selected ? Theme.multAlpha(accent, 0.12f) : Color.TRANSPARENT);
        bg.setStroke(dp(selected ? 2 : 1), selected ? accent : Theme.multAlpha(gray, 0.5f));
        card.setBackground(bg);
        ((TextView) card.getChildAt(0)).setTextColor(selected ? accent : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        ((TextView) card.getChildAt(1)).setTextColor(gray);
    }

    private void showAccountQuestion() {
        if (fragmentView == null || frameContainerView == null) {
            return;
        }
        if (accountQuestionView != null && accountQuestionView.getVisibility() == View.VISIBLE) {
            return;
        }
        final Context context = fragmentView.getContext();
        if (accountQuestionView == null) {
            accountQuestionView = new FrameLayout(context);
            accountQuestionView.setClickable(true);
            frameContainerView.addView(accountQuestionView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        }
        accountQuestionView.removeAllViews();
        accountQuestionView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        accountQuestionNew = false;

        final int accent = Theme.getColor(Theme.key_featuredStickers_addButton);
        final int textColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        final int grayColor = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), (AndroidUtilities.isTablet() ? 0 : AndroidUtilities.statusBarHeight) + dp(48), dp(24), dp(16));

        TextView title = new TextView(context);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24);
        title.setTypeface(AndroidUtilities.bold());
        title.setGravity(Gravity.CENTER);
        title.setTextColor(textColor);
        title.setText(LocaleController.getString(R.string.CometgramAccountQTitle));
        content.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextView body = new TextView(context);
        body.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        body.setLineSpacing(dpf2(2.33f), 1f);
        body.setGravity(Gravity.CENTER);
        body.setTextColor(textColor);
        body.setText(AndroidUtilities.replaceTags(LocaleController.getString(R.string.CometgramAccountQBody)));
        content.addView(body, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 16, 0, 0));

        LinearLayout cardsRow = new LinearLayout(context);
        cardsRow.setOrientation(LinearLayout.HORIZONTAL);
        final LinearLayout haveCard = createAccountCard(context, LocaleController.getString(R.string.CometgramAccountQHave), LocaleController.getString(R.string.CometgramAccountQHaveSub));
        final LinearLayout newCard = createAccountCard(context, LocaleController.getString(R.string.CometgramAccountQNew), LocaleController.getString(R.string.CometgramAccountQNewSub));
        cardsRow.addView(haveCard, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 6, 0));
        cardsRow.addView(newCard, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 6, 0, 0, 0));
        content.addView(cardsRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 24, 0, 0));

        final TextView newMessage = new TextView(context);
        newMessage.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        newMessage.setLineSpacing(dpf2(2f), 1f);
        newMessage.setGravity(Gravity.CENTER);
        newMessage.setTextColor(grayColor);
        newMessage.setText(AndroidUtilities.replaceTags(LocaleController.getString(R.string.CometgramAccountQNewMsg)));
        newMessage.setVisibility(View.GONE);
        content.addView(newMessage, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 16, 0, 0));

        ScrollView contentScroll = new ScrollView(context);
        contentScroll.addView(content, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        accountQuestionView.addView(contentScroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP, 0, 0, 0, 150));

        final TextView primary = new TextView(context);
        primary.setGravity(Gravity.CENTER);
        primary.setTypeface(AndroidUtilities.bold());
        primary.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        primary.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText));
        primary.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(24), accent, Theme.getColor(Theme.key_featuredStickers_addButtonPressed)));
        accountQuestionView.addView(primary, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.BOTTOM, 24, 0, 24, 76));

        final TextView secondary = new TextView(context);
        secondary.setGravity(Gravity.CENTER);
        secondary.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        secondary.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
        secondary.setText(LocaleController.getString(R.string.CometgramAccountQSkip));
        accountQuestionView.addView(secondary, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 40, Gravity.BOTTOM, 24, 0, 24, 28));

        final Runnable refresh = () -> {
            styleAccountCard(haveCard, !accountQuestionNew);
            styleAccountCard(newCard, accountQuestionNew);
            newMessage.setVisibility(accountQuestionNew ? View.VISIBLE : View.GONE);
            secondary.setVisibility(accountQuestionNew ? View.VISIBLE : View.INVISIBLE);
            if (accountQuestionNew) {
                primary.setText(LocaleController.getString(CometgramTelegramLink.isInstalled(context) ? R.string.CometgramOpenTelegram : R.string.CometgramGetTelegram));
            } else {
                primary.setText(LocaleController.getString(R.string.CometgramAccountQContinue));
            }
        };
        haveCard.setOnClickListener(v -> {
            accountQuestionNew = false;
            refresh.run();
        });
        newCard.setOnClickListener(v -> {
            accountQuestionNew = true;
            refresh.run();
        });
        secondary.setOnClickListener(v -> {
            accountQuestionNew = false;
            refresh.run();
        });
        primary.setOnClickListener(v -> {
            if (accountQuestionNew) {
                CometgramTelegramLink.openOrGet(context);
            } else {
                startLoginFlow();
            }
        });
        refresh.run();

        accountQuestionView.setVisibility(View.VISIBLE);
        accountQuestionView.setAlpha(0f);
        accountQuestionView.animate().alpha(1f).setDuration(180).start();
    }

    @SuppressLint("SourceLockedOrientationActivity")
    @Override
    public void onResume() {
        super.onResume();
        if (justCreated) {
            if (LocaleController.isRTL) {
                viewPager.setCurrentItem(6);
                lastPage = 6;
            } else {
                viewPager.setCurrentItem(0);
                lastPage = 0;
            }
            justCreated = false;
        }
        AndroidUtilities.lockOrientation(getParentActivity(), ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    @Override
    public void onPause() {
        super.onPause();
        AndroidUtilities.unlockOrientation(getParentActivity());
    }

    @Override
    public boolean hasForceLightStatusBar() {
        return true;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        destroyed = true;
        AndroidUtilities.cancelRunOnUIThread(reloadGlTexturesRunnable);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.suggestedLangpack);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.configLoaded);
        MessagesController.getGlobalMainSettings().edit().putLong("intro_crashed_time", 0).apply();
    }

    private void checkContinueText() {
        LocaleController.LocaleInfo englishInfo = null;
        LocaleController.LocaleInfo systemInfo = null;
        LocaleController.LocaleInfo currentLocaleInfo = LocaleController.getInstance().getCurrentLocaleInfo();
        String systemLang = MessagesController.getInstance(currentAccount).suggestedLangCode;
        if (systemLang == null || systemLang.equals("en") && LocaleController.getInstance().getSystemDefaultLocale().getLanguage() != null && !LocaleController.getInstance().getSystemDefaultLocale().getLanguage().equals("en")) {
            systemLang = LocaleController.getInstance().getSystemDefaultLocale().getLanguage();
            if (systemLang == null) {
                systemLang = "en";
            }
        }

        String arg = systemLang.contains("-") ? systemLang.split("-")[0] : systemLang;
        String alias = LocaleController.getLocaleAlias(arg);
        for (int a = 0; a < LocaleController.getInstance().languages.size(); a++) {
            LocaleController.LocaleInfo info = LocaleController.getInstance().languages.get(a);
            if (info.shortName.equals("en")) {
                englishInfo = info;
            }
            if (info.shortName.replace("_", "-").equals(systemLang) || info.shortName.equals(arg) || info.shortName.equals(alias)) {
                systemInfo = info;
            }
            if (englishInfo != null && systemInfo != null) {
                break;
            }
        }
        if (englishInfo == null || systemInfo == null || englishInfo == systemInfo) {
            return;
        }
        TLRPC.TL_langpack_getStrings req = new TLRPC.TL_langpack_getStrings();
        if (systemInfo != currentLocaleInfo) {
            req.lang_code = systemInfo.getLangCode();
            localeInfo = systemInfo;
        } else {
            req.lang_code = englishInfo.getLangCode();
            localeInfo = englishInfo;
        }
        req.keys.add("ContinueOnThisLanguage");
        String finalSystemLang = systemLang;
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> {
            if (response instanceof Vector) {
                Vector vector = (Vector) response;
                if (vector.objects.isEmpty()) {
                    return;
                }
                final TLRPC.LangPackString string = (TLRPC.LangPackString) vector.objects.get(0);
                if (string instanceof TLRPC.TL_langPackString) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!destroyed) {
                            switchLanguageTextView.setText(string.value);
                            SharedPreferences preferences = MessagesController.getGlobalMainSettings();
                            preferences.edit().putString("language_showed2", finalSystemLang.toLowerCase()).apply();
                        }
                    });
                }
            }
        }, ConnectionsManager.RequestFlagWithoutLogin);
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.suggestedLangpack || id == NotificationCenter.configLoaded) {
            checkContinueText();
        }
    }

    public IntroActivity setOnLogout() {
        isOnLogout = true;
        return this;
    }

    @Override
    public AnimatorSet onCustomTransitionAnimation(boolean isOpen, Runnable callback) {
        if (isOnLogout) {
            AnimatorSet set = new AnimatorSet().setDuration(50);
            set.playTogether(ValueAnimator.ofFloat());
            return set;
        }
        return null;
    }

    private class IntroAdapter extends PagerAdapter {
        @Override
        public int getCount() {
            return titles.length;
        }

        @NonNull
        @Override
        public Object instantiateItem(ViewGroup container, int position) {
            final Context ctx = container.getContext();
            final TextView headerTextView = new TextView(ctx);
            headerTextView.setTag(pagerHeaderTag);
            final boolean featurePage = position >= 1;
            final TextView messageTextView = featurePage ? null : new TextView(ctx);
            if (messageTextView != null) {
                messageTextView.setTag(pagerMessageTag);
            }
            final LinearLayout cardsView = featurePage ? createFeatureCards(ctx, position) : null;

            FrameLayout frameLayout = new FrameLayout(ctx) {
                @Override
                protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                    int oneFourth = (bottom - top) / 4;
                    int y = (oneFourth * 3 - dp(275)) / 2;
                    if (cardsView != null) {
                        y += dp(6);
                        int hx = dp(18);
                        headerTextView.layout(hx, y, hx + headerTextView.getMeasuredWidth(), y + headerTextView.getMeasuredHeight());
                        y += headerTextView.getMeasuredHeight() + dp(16);
                        int cx = dp(20);
                        cardsView.layout(cx, y, cx + cardsView.getMeasuredWidth(), y + cardsView.getMeasuredHeight());
                        return;
                    }
                    y += dp(ICON_HEIGHT_DP);
                    y += dp(16 + 9);
                    int x = dp(18);
                    headerTextView.layout(x, y, x + headerTextView.getMeasuredWidth(), y + headerTextView.getMeasuredHeight());

                    y += (int) headerTextView.getTextSize();
                    y += dp(18);
                    x = dp(16);
                    messageTextView.layout(x, y, x + messageTextView.getMeasuredWidth(), y + messageTextView.getMeasuredHeight());
                }
            };

            ThemeBind.textColor(headerTextView, Theme.key_windowBackgroundWhiteBlackText);
            headerTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 26);
            headerTextView.setTypeface(AndroidUtilities.bold());
            headerTextView.setGravity(Gravity.CENTER);
            frameLayout.addView(headerTextView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT, 18, 244, 18, 0));

            if (messageTextView != null) {
                ThemeBind.textColor(messageTextView, Theme.key_windowBackgroundWhiteBlackText);
                messageTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                messageTextView.setLineSpacing(dpf2(2.33f), 1f);
                messageTextView.setGravity(Gravity.CENTER);
                frameLayout.addView(messageTextView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT, 16, 286, 16, 0));
            }
            if (cardsView != null) {
                frameLayout.addView(cardsView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT, 20, 0, 20, 0));
            }

            container.addView(frameLayout, 0);

            headerTextView.setText(titles[position]);
            if (messageTextView != null) {
                messageTextView.setText(AndroidUtilities.replaceTags(messages[position]));
            }

            return frameLayout;
        }

        @Override
        public void destroyItem(ViewGroup container, int position, @NonNull Object object) {
            container.removeView((View) object);
        }

        @Override
        public void setPrimaryItem(@NonNull ViewGroup container, int position, @NonNull Object object) {
            super.setPrimaryItem(container, position, object);
            bottomPages.setCurrentPage(position);
            currentViewPagerPage = position;
        }

        @Override
        public boolean isViewFromObject(View view, @NonNull Object object) {
            return view.equals(object);
        }

        @Override
        public void restoreState(Parcelable arg0, ClassLoader arg1) {
        }

        @Override
        public Parcelable saveState() {
            return null;
        }

        @Override
        public void unregisterDataSetObserver(@NonNull DataSetObserver observer) {
            if (observer != null) {
                super.unregisterDataSetObserver(observer);
            }
        }
    }

    public class EGLThread extends DispatchQueue {

        private final static int EGL_CONTEXT_CLIENT_VERSION = 0x3098;
        private final static int EGL_OPENGL_ES2_BIT = 4;
        private SurfaceTexture surfaceTexture;
        private EGL10 egl10;
        private EGLDisplay eglDisplay;
        private EGLConfig eglConfig;
        private EGLContext eglContext;
        private EGLSurface eglSurface;
        private boolean initied;
        private final int[] textures = new int[24];

        private float maxRefreshRate;
        private long lastDrawFrame;

        private final GenericProvider<Void, Bitmap> telegramMaskProvider = v -> {
            int size = dp(ICON_HEIGHT_DP);
            Bitmap bm = Bitmap.createBitmap(dp(ICON_WIDTH_DP), size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm);
            c.drawColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            // wizardsoft: Cometgram rounded-square logo shape instead of the Telegram circle
            float l = (bm.getWidth() - size) / 2f;
            c.drawRoundRect(new android.graphics.RectF(l, 0, l + size, size), size * 0.24f, size * 0.24f, paint);
            return bm;
        };

        public EGLThread(SurfaceTexture surface) {
            super("EGLThread");
            surfaceTexture = surface;
        }

        private boolean initGL() {
            egl10 = (EGL10) EGLContext.getEGL();

            eglDisplay = egl10.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY);
            if (eglDisplay == EGL10.EGL_NO_DISPLAY) {
                if (BuildVars.LOGS_ENABLED) {
                    FileLog.e("eglGetDisplay failed " + GLUtils.getEGLErrorString(egl10.eglGetError()));
                }
                finish();
                return false;
            }

            int[] version = new int[2];
            if (!egl10.eglInitialize(eglDisplay, version)) {
                if (BuildVars.LOGS_ENABLED) {
                    FileLog.e("eglInitialize failed " + GLUtils.getEGLErrorString(egl10.eglGetError()));
                }
                finish();
                return false;
            }

            int[] configsCount = new int[1];
            EGLConfig[] configs = new EGLConfig[1];
            int[] configSpec;
            if (EmuDetector.with(getParentActivity()).detect()) {
                configSpec = new int[] {
                        EGL10.EGL_RED_SIZE, 8,
                        EGL10.EGL_GREEN_SIZE, 8,
                        EGL10.EGL_BLUE_SIZE, 8,
                        EGL10.EGL_ALPHA_SIZE, 8,
                        EGL10.EGL_DEPTH_SIZE, 24,
                        EGL10.EGL_NONE
                };
            } else {
                configSpec = new int[] {
                        EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                        EGL10.EGL_RED_SIZE, 8,
                        EGL10.EGL_GREEN_SIZE, 8,
                        EGL10.EGL_BLUE_SIZE, 8,
                        EGL10.EGL_ALPHA_SIZE, 8,
                        EGL10.EGL_DEPTH_SIZE, 24,
                        EGL10.EGL_STENCIL_SIZE, 0,
                        EGL10.EGL_SAMPLE_BUFFERS, 1,
                        EGL10.EGL_SAMPLES, 2,
                        EGL10.EGL_NONE
                };
            }
            if (!egl10.eglChooseConfig(eglDisplay, configSpec, configs, 1, configsCount)) {
                if (BuildVars.LOGS_ENABLED) {
                    FileLog.e("eglChooseConfig failed " + GLUtils.getEGLErrorString(egl10.eglGetError()));
                }
                finish();
                return false;
            } else if (configsCount[0] > 0) {
                eglConfig = configs[0];
            } else {
                if (BuildVars.LOGS_ENABLED) {
                    FileLog.e("eglConfig not initialized");
                }
                finish();
                return false;
            }

            int[] attrib_list = { EGL_CONTEXT_CLIENT_VERSION, 2, EGL10.EGL_NONE };
            eglContext = egl10.eglCreateContext(eglDisplay, eglConfig, EGL10.EGL_NO_CONTEXT, attrib_list);
            if (eglContext == null) {
                if (BuildVars.LOGS_ENABLED) {
                    FileLog.e("eglCreateContext failed " + GLUtils.getEGLErrorString(egl10.eglGetError()));
                }
                finish();
                return false;
            }

            if (surfaceTexture instanceof SurfaceTexture) {
                eglSurface = egl10.eglCreateWindowSurface(eglDisplay, eglConfig, surfaceTexture, null);
            } else {
                finish();
                return false;
            }

            if (eglSurface == null || eglSurface == EGL10.EGL_NO_SURFACE) {
                if (BuildVars.LOGS_ENABLED) {
                    FileLog.e("createWindowSurface failed " + GLUtils.getEGLErrorString(egl10.eglGetError()));
                }
                finish();
                return false;
            }
            if (!egl10.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                if (BuildVars.LOGS_ENABLED) {
                    FileLog.e("eglMakeCurrent failed " + GLUtils.getEGLErrorString(egl10.eglGetError()));
                }
                finish();
                return false;
            }

            GLES20.glGenTextures(23, textures, 0);
            loadTexture(R.drawable.intro_fast_arrow_shadow, 0);
            loadTexture(R.drawable.intro_fast_arrow, 1);
            loadTexture(R.drawable.intro_fast_body, 2);
            loadTexture(R.drawable.intro_fast_spiral, 3);
            loadTexture(R.drawable.intro_ic_bubble_dot, 4);
            loadTexture(R.drawable.intro_ic_bubble, 5);
            loadTexture(R.drawable.intro_ic_cam_lens, 6);
            loadTexture(R.drawable.intro_ic_cam, 7);
            loadTexture(R.drawable.intro_ic_pencil, 8);
            loadTexture(R.drawable.intro_ic_pin, 9);
            loadTexture(R.drawable.intro_ic_smile_eye, 10);
            loadTexture(R.drawable.intro_ic_smile, 11);
            loadTexture(R.drawable.intro_ic_videocam, 12);
            loadTexture(R.drawable.intro_knot_down, 13);
            loadTexture(R.drawable.intro_knot_up, 14);
            loadTexture(R.drawable.intro_powerful_infinity_white, 15);
            loadTexture(R.drawable.intro_powerful_infinity, 16);
            loadTexture(R.drawable.intro_powerful_mask, 17, Theme.getColor(Theme.key_windowBackgroundWhite), false);
            loadTexture(R.drawable.intro_powerful_star, 18);
            loadTexture(R.drawable.intro_private_door, 19);
            loadTexture(R.drawable.intro_private_screw, 20);
            loadTexture(R.drawable.intro_tg_plane, 21);
            loadTexture(v -> {
                Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
                // wizardsoft: Cometgram logo colors/shape (not the Telegram blue circle); not themed
                int size = dp(ICON_HEIGHT_DP);
                paint.setShader(new android.graphics.LinearGradient(0, 0, size, size, 0xFF2563EB, 0xFF4338CA, android.graphics.Shader.TileMode.CLAMP));
                Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bm);
                c.drawRoundRect(new android.graphics.RectF(0, 0, size, size), size * 0.24f, size * 0.24f, paint);
                return bm;
            }, 22);
            loadTexture(telegramMaskProvider, 23);

            updateTelegramTextures();
            updatePowerfulTextures();
            Intro.setPrivateTextures(textures[19], textures[20]);
            Intro.setFreeTextures(textures[14], textures[13]);
            Intro.setFastTextures(textures[2], textures[3], textures[1], textures[0]);
            Intro.setIcTextures(textures[4], textures[5], textures[6], textures[7], textures[8], textures[9], textures[10], textures[11], textures[12]);
            Intro.onSurfaceCreated();
            currentDate = System.currentTimeMillis() - 1000;

            return true;
        }

        public void updateTelegramTextures() {
            Intro.setTelegramTextures(textures[22], textures[21], textures[23]);
        }

        public void updatePowerfulTextures() {
            Intro.setPowerfulTextures(textures[17], textures[18], textures[16], textures[15]);
        }

        public void finish() {
            if (eglSurface != null) {
                egl10.eglMakeCurrent(eglDisplay, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT);
                egl10.eglDestroySurface(eglDisplay, eglSurface);
                eglSurface = null;
            }
            if (eglContext != null) {
                egl10.eglDestroyContext(eglDisplay, eglContext);
                eglContext = null;
            }
            if (eglDisplay != null) {
                egl10.eglTerminate(eglDisplay);
                eglDisplay = null;
            }
        }

        private Runnable drawRunnable = new Runnable() {
            @Override
            public void run() {
                if (!initied) {
                    return;
                }

                long current = System.currentTimeMillis();
                if (!eglContext.equals(egl10.eglGetCurrentContext()) || !eglSurface.equals(egl10.eglGetCurrentSurface(EGL10.EGL_DRAW))) {
                    if (!egl10.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                        if (BuildVars.LOGS_ENABLED) {
                            FileLog.e("eglMakeCurrent failed " + GLUtils.getEGLErrorString(egl10.eglGetError()));
                        }
                        return;
                    }
                }
                int deltaDrawMs = (int) Math.min(current - lastDrawFrame, 16);
                float time = (current - currentDate) / 1000.0f;
                Intro.setPage(currentViewPagerPage);
                Intro.setDate(time);
                Intro.onDrawFrame(deltaDrawMs);
                egl10.eglSwapBuffers(eglDisplay, eglSurface);
                lastDrawFrame = current;

                if (maxRefreshRate == 0) {
                    WindowManager wm = (WindowManager) ApplicationLoader.applicationContext.getSystemService(Context.WINDOW_SERVICE);
                    Display display = wm.getDefaultDisplay();
                    float[] rates = display.getSupportedRefreshRates();
                    float maxRate = 0;
                    for (float rate : rates) {
                        if (rate > maxRate) {
                            maxRate = rate;
                        }
                    }
                    maxRefreshRate = maxRate;
                }

                long drawMs = System.currentTimeMillis() - current;
                postRunnable(drawRunnable, Math.max((long) (1000 / maxRefreshRate) - drawMs, 0));
            }
        };

        private void loadTexture(GenericProvider<Void, Bitmap> bitmapProvider, int index) {
            loadTexture(bitmapProvider, index, false);
        }

        private void loadTexture(GenericProvider<Void, Bitmap> bitmapProvider, int index, boolean rebind) {
            if (rebind) {
                GLES20.glDeleteTextures(1, textures, index);
                GLES20.glGenTextures(1, textures, index);
            }
            Bitmap bm = bitmapProvider.provide(null);
            GLES20.glBindTexture(GL10.GL_TEXTURE_2D, textures[index]);
            GLES20.glTexParameteri(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_MIN_FILTER, GL10.GL_LINEAR);
            GLES20.glTexParameteri(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_MAG_FILTER, GL10.GL_LINEAR);
            GLES20.glTexParameteri(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_WRAP_S, GL10.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_WRAP_T, GL10.GL_CLAMP_TO_EDGE);
            GLUtils.texImage2D(GL10.GL_TEXTURE_2D, 0, bm, 0);
            bm.recycle();
        }

        private void loadTexture(int resId, int index) {
            loadTexture(resId, index, 0, false);
        }

        private void loadTexture(int resId, int index, int tintColor, boolean rebind) {
            Drawable drawable = getParentActivity().getResources().getDrawable(resId);
            if (drawable instanceof BitmapDrawable) {
                if (rebind) {
                    GLES20.glDeleteTextures(1, textures, index);
                    GLES20.glGenTextures(1, textures, index);
                }

                Bitmap bitmap = ((BitmapDrawable) drawable).getBitmap();
                GLES20.glBindTexture(GL10.GL_TEXTURE_2D, textures[index]);
                GLES20.glTexParameteri(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_MIN_FILTER, GL10.GL_LINEAR);
                GLES20.glTexParameteri(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_MAG_FILTER, GL10.GL_LINEAR);
                GLES20.glTexParameteri(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_WRAP_S, GL10.GL_CLAMP_TO_EDGE);
                GLES20.glTexParameteri(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_WRAP_T, GL10.GL_CLAMP_TO_EDGE);

                if (tintColor != 0) {
                    Bitmap tempBitmap = Bitmap.createBitmap(bitmap.getWidth(), bitmap.getHeight(), Bitmap.Config.ARGB_8888);
                    Canvas canvas = new Canvas(tempBitmap);
                    Paint tempPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
                    tempPaint.setColorFilter(new PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN));
                    canvas.drawBitmap(bitmap, 0, 0, tempPaint);
                    GLUtils.texImage2D(GL10.GL_TEXTURE_2D, 0, tempBitmap, 0);
                    tempBitmap.recycle();
                } else {
                    GLUtils.texImage2D(GL10.GL_TEXTURE_2D, 0, bitmap, 0);
                }
            }
        }

        public void shutdown() {
            postRunnable(() -> {
                finish();
                Looper looper = Looper.myLooper();
                if (looper != null) {
                    looper.quit();
                }
            });
        }

        public void setSurfaceTextureSize(int width, int height) {
            Intro.onSurfaceChanged(width, height, Math.min(width / 150.0f, height / 150.0f), 0);
        }

        @Override
        public void run() {
            initied = initGL();
            super.run();
        }
    }

    @Override
    public ArrayList<ThemeDescription> getThemeDescriptions() {
        return SimpleThemeDescription.createThemeDescriptions(() -> updateColors(true), Theme.key_windowBackgroundWhite,
                Theme.key_windowBackgroundWhiteBlueText4, Theme.key_chats_actionBackground, Theme.key_chats_actionPressedBackground,
                Theme.key_featuredStickers_buttonText, Theme.key_windowBackgroundWhiteBlackText);
    }

    private void updateColors(boolean fromTheme) {
        startMessagingButtonBackground.setColors(new int[]{getThemedColor(Theme.key_featuredStickers_addButton), getThemedColor(Theme.key_featuredStickers_addButton2)});
        if (logoDrawable != null) {
            logoDrawable.setColorFilter(Theme.multAlpha(getThemedColor(Theme.key_actionBarDefaultTitle), 0.9f), PorterDuff.Mode.MULTIPLY);
        }
        fragmentView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        switchLanguageTextView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
        startMessagingButton.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText));
        startMessagingButton.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(24), Color.TRANSPARENT, Theme.getColor(Theme.key_featuredStickers_addButtonPressed)));
        darkThemeDrawable.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_featuredStickers_addButton), PorterDuff.Mode.SRC_IN));
        bottomPages.invalidate();
        glTexturesColor = Theme.getColor(Theme.key_windowBackgroundWhite);
        if (fromTheme) {
            if (eglThread != null) {
                eglThread.postRunnable(()->{
                    eglThread.loadTexture(R.drawable.intro_powerful_mask, 17, Theme.getColor(Theme.key_windowBackgroundWhite), true);
                    eglThread.updatePowerfulTextures();

                    eglThread.loadTexture(eglThread.telegramMaskProvider, 23, true);
                    eglThread.updateTelegramTextures();

                    Intro.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                });
            }
            for (int i = 0; i < viewPager.getChildCount(); i++) {
                View ch = viewPager.getChildAt(i);
                TextView headerTextView = ch.findViewWithTag(pagerHeaderTag);
                headerTextView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                TextView messageTextView = ch.findViewWithTag(pagerMessageTag);
                if (messageTextView != null) {
                    messageTextView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                }
            }
        } else Intro.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
    }

    private int glTexturesColor;
    private final Runnable reloadGlTexturesRunnable = new Runnable() {
        @Override
        public void run() {
            reloadGlTextures();
        }
    };

    // last colors applied by onThemeColorsChanged(): avoids per-frame allocations
    private int lastButtonColor1, lastButtonColor2, lastLogoColor, lastDarkThemeColor;

    @Override
    public void onThemeColorsChanged() {
        try {
            if (fragmentView == null) {
                return;
            }
            final int buttonColor1 = getThemedColor(Theme.key_featuredStickers_addButton);
            final int buttonColor2 = getThemedColor(Theme.key_featuredStickers_addButton2);
            if (startMessagingButtonBackground != null && (buttonColor1 != lastButtonColor1 || buttonColor2 != lastButtonColor2)) {
                lastButtonColor1 = buttonColor1;
                lastButtonColor2 = buttonColor2;
                startMessagingButtonBackground.setColors(new int[]{buttonColor1, buttonColor2});
            }
            final int logoColor = Theme.multAlpha(getThemedColor(Theme.key_actionBarDefaultTitle), 0.9f);
            if (logoDrawable != null && logoColor != lastLogoColor) {
                lastLogoColor = logoColor;
                logoDrawable.setColorFilter(logoColor, PorterDuff.Mode.MULTIPLY);
            }
            fragmentView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            if (switchLanguageTextView != null) {
                switchLanguageTextView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
            }
            if (startMessagingButton != null) {
                startMessagingButton.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText));
                Theme.setSelectorDrawableColor(startMessagingButton.getBackground(), Theme.getColor(Theme.key_featuredStickers_addButtonPressed), true);
            }
            final int darkThemeColor = Theme.getColor(Theme.key_featuredStickers_addButton);
            if (darkThemeDrawable != null && darkThemeColor != lastDarkThemeColor) {
                lastDarkThemeColor = darkThemeColor;
                darkThemeDrawable.setColorFilter(new PorterDuffColorFilter(darkThemeColor, PorterDuff.Mode.SRC_IN));
            }
            if (bottomPages != null) {
                bottomPages.invalidate();
            }
            if (viewPager != null) {
                for (int i = 0; i < viewPager.getChildCount(); i++) {
                    View ch = viewPager.getChildAt(i);
                    TextView headerTextView = ch.findViewWithTag(pagerHeaderTag);
                    if (headerTextView != null) {
                        headerTextView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                    }
                    TextView messageTextView = ch.findViewWithTag(pagerMessageTag);
                    if (messageTextView != null) {
                        messageTextView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                    }
                }
            }
            if (eglThread != null && glTexturesColor != Theme.getColor(Theme.key_windowBackgroundWhite)) {
                // textures are heavy: reload once the theme animation settled
                AndroidUtilities.cancelRunOnUIThread(reloadGlTexturesRunnable);
                AndroidUtilities.runOnUIThread(reloadGlTexturesRunnable, 100);
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private void reloadGlTextures() {
        try {
            final int color = Theme.getColor(Theme.key_windowBackgroundWhite);
            final EGLThread eglThread = this.eglThread;
            if (eglThread == null || fragmentView == null || glTexturesColor == color) {
                return;
            }
            glTexturesColor = color;
            eglThread.postRunnable(() -> {
                eglThread.loadTexture(R.drawable.intro_powerful_mask, 17, color, true);
                eglThread.updatePowerfulTextures();

                eglThread.loadTexture(eglThread.telegramMaskProvider, 23, true);
                eglThread.updateTelegramTextures();

                Intro.setBackgroundColor(color);
            });
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    @Override
    public boolean isLightStatusBar() {
        int color = Theme.getColor(Theme.key_windowBackgroundWhite, null, true);
        return ColorUtils.calculateLuminance(color) > 0.7f;
    }
}
