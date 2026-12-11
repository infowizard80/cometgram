package org.telegram.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.util.TypedValue;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.CometgramSettings;
import org.telegram.messenger.CometgramWhatsNew;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.CometgramBeforeAfterView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RLottieImageView;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/**
 * wizardsoft: "Yenilikler" sayfası. En çok 4 vitrin maddesi; her birinin ÖNCE/SONRA çizimi ve ilgili ayara götüren "Aç" düğmesi var.
 * Ağ, izin ya da analiz yoktur; hiçbir ayarı kendiliğinden değiştirmez.
 * Ayrıca sohbet listesinde bir kez gösterilen bildirim şeridi (Yenilikler ve Hikâyeler önerisi) buradaki statik yöntemlerdedir.
 */
public class CometgramWhatsNewActivity extends UniversalFragment {

    private static final int ID_STORIES = 1;
    private static final int ID_UNKNOWN = 2;
    private static final int ID_LOCK = 3;
    private static final int ID_TRUST = 4;
    private static final int ID_ALL = 5;

    private CometgramBeforeAfterView[] pictures;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        return fragmentView;
    }

    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    protected CharSequence getTitle() {
        return getString(R.string.CometgramWhatsNew);
    }

    private CometgramBeforeAfterView picture(int kind) {
        if (pictures == null) {
            pictures = new CometgramBeforeAfterView[4];
        }
        if (pictures[kind] == null) {
            final Context context = getParentActivity() != null ? getParentActivity() : ApplicationLoader.applicationContext;
            pictures[kind] = new CometgramBeforeAfterView(context, kind);
        }
        return pictures[kind];
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader(getString(R.string.CometgramWhatsNewHeader)));
        items.add(UItem.asShadow(org.telegram.messenger.LocaleController.formatString(R.string.CometgramWhatsNewIntro, CometgramWhatsNew.FEATURE_COUNT)));

        items.add(UItem.asHeader(getString(R.string.CometgramHideStories)));
        items.add(UItem.asCustom(picture(CometgramBeforeAfterView.KIND_STORIES), 150));
        items.add(UItem.asButton(ID_STORIES, getString(R.string.CometgramWhatsNewOpen)));
        items.add(UItem.asShadow(getString(R.string.CometgramWhatsNewStoriesInfo)));

        items.add(UItem.asHeader(getString(R.string.CometgramUnknownDm)));
        items.add(UItem.asCustom(picture(CometgramBeforeAfterView.KIND_UNKNOWN), 150));
        items.add(UItem.asButton(ID_UNKNOWN, getString(R.string.CometgramWhatsNewOpen)));
        items.add(UItem.asShadow(getString(R.string.CometgramWhatsNewUnknownInfo)));

        items.add(UItem.asHeader(getString(R.string.CometgramChatLockHeader)));
        items.add(UItem.asCustom(picture(CometgramBeforeAfterView.KIND_LOCK), 150));
        items.add(UItem.asButton(ID_LOCK, getString(R.string.CometgramWhatsNewOpen)));
        items.add(UItem.asShadow(getString(R.string.CometgramWhatsNewLockInfo)));

        items.add(UItem.asHeader(getString(R.string.CometgramTrust)));
        items.add(UItem.asCustom(picture(CometgramBeforeAfterView.KIND_TRUST), 150));
        items.add(UItem.asButton(ID_TRUST, getString(R.string.CometgramWhatsNewOpen)));
        items.add(UItem.asShadow(getString(R.string.CometgramWhatsNewTrustInfo)));

        items.add(UItem.asButton(ID_ALL, getString(R.string.CometgramWhatsNewAllSettings)));
        items.add(UItem.asShadow(getString(R.string.CometgramWhatsNewFooter)));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        switch (item.id) {
            case ID_STORIES:
                presentFragment(new CometgramSettingsActivity(CometgramSettingsActivity.SECTION_STORIES));
                break;
            case ID_UNKNOWN:
                presentFragment(new CometgramSettingsActivity(CometgramSettingsActivity.SECTION_UNKNOWN));
                break;
            case ID_LOCK:
                presentFragment(new CometgramSettingsActivity(CometgramSettingsActivity.SECTION_LOCK));
                break;
            case ID_TRUST:
                presentFragment(new CometgramTrustActivity());
                break;
            case ID_ALL:
                presentFragment(new CometgramSettingsActivity());
                break;
            default:
                break;
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    // ---- Sohbet listesinde bir kez gösterilen, engellemeyen bildirim şeritleri ----

    /** Şerit denemeleri arasındaki bekleme ve en çok kaç kez yeniden denenir (~6 sn toplam). Sonunda vazgeçilir, sonraki açılışta yeniden denenir. */
    private static final long RETRY_MS = 700;
    private static final int MAX_RETRIES = 8;
    /** Hikâyeler önerisi, Yenilikler kartı ekrandayken bekleyebilsin diye daha uzun dener (~11 sn). */
    private static final int NUDGE_RETRIES = 16;

    /**
     * Sohbet listesi kullanıcıya gerçekten görünüyor mu? Bu sürümde liste "ana sekmeler" ekranının içinde durur; bu yüzden
     * fragment.isLastFragment() burada hep false döner. Doğru ölçüt: en üstteki ekran (ana sekmeler dahil) bu liste mi.
     */
    private static boolean canShowOn(DialogsActivity fragment) {
        return fragment != null
                && fragment.getParentActivity() != null
                && fragment.getFragmentView() != null
                && LaunchActivity.getLastFragmentIncludeMainTabs() == fragment
                && !fragment.isPaused()
                && !SharedConfig.appLocked
                && fragment.getUserConfig().isClientActivated();
    }

    /** Ekranda Telegram'ın kendi şeridi ya da ipucu (ör. "Hold down to switch account") varken bizimki üstüne binmesin. */
    private static boolean otherNoticeVisible() {
        if (Bulletin.getVisibleBulletin() != null) {
            return true;
        }
        final BaseFragment last = LaunchActivity.getLastFragment();
        return last instanceof MainTabsActivity && ((MainTabsActivity) last).cgHasHintOnScreen();
    }

    /** Yalnızca hata ayıklama derlemesi: şerit gösterilemediğinde nedenini ekranda bir pencerede gösterir. */
    private static void debugExplain(DialogsActivity fragment, String title) {
        if (!BuildVars.DEBUG_VERSION || fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        final BaseFragment last = LaunchActivity.getLastFragment();
        final BaseFragment lastTabs = LaunchActivity.getLastFragmentIncludeMainTabs();
        final Bulletin visible = Bulletin.getVisibleBulletin();
        final String msg = "parentActivity=" + (fragment.getParentActivity() != null)
                + "\nfragmentView=" + (fragment.getFragmentView() != null)
                + "\nlast=" + (last == null ? "null" : last.getClass().getSimpleName())
                + "\nlastIncludeTabs=" + (lastTabs == null ? "null" : lastTabs.getClass().getSimpleName())
                + "\nsameAsDialogs=" + (lastTabs == fragment)
                + "\nisPaused=" + fragment.isPaused()
                + "\nappLocked=" + SharedConfig.appLocked
                + "\nactivated=" + fragment.getUserConfig().isClientActivated()
                + "\nvisibleBulletin=" + (visible == null ? "null" : visible.getClass().getSimpleName())
                + "\nhintOnScreen=" + (last instanceof MainTabsActivity && ((MainTabsActivity) last).cgHasHintOnScreen());
        FileLog.d("CometgramWhatsNew debug: " + title + "\n" + msg);
        try {
            final AlertDialog.Builder builder = new AlertDialog.Builder(fragment.getParentActivity());
            builder.setTitle("WhatsNew debug: " + title);
            builder.setMessage(msg);
            builder.setPositiveButton("OK", null);
            fragment.showDialog(builder.create());
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** Koşullar uygun olunca onReady çalışır; uygun olmazsa kısa aralıklarla yeniden bakılır, süre dolarsa onGiveUp çalışır. */
    private static void runWhenFree(DialogsActivity fragment, long delay, int retriesLeft, Runnable onReady, Runnable onGiveUp) {
        AndroidUtilities.runOnUIThread(() -> {
            final boolean canShow = canShowOn(fragment);
            final boolean other = canShow && otherNoticeVisible();
            FileLog.d("CometgramWhatsNew: canShow=" + canShow + " otherNotice=" + other + " retriesLeft=" + retriesLeft);
            if (canShow && !other) {
                onReady.run();
            } else if (retriesLeft > 0) {
                runWhenFree(fragment, RETRY_MS, retriesLeft - 1, onReady, onGiveUp);
            } else {
                onGiveUp.run();
            }
        }, delay);
    }

    /** Ana sohbet listesi açıldığında çağrılır. Kart yalnız bir kez ve oturum açıldıktan sonra, kısa bir gecikmeyle çıkar. */
    public static void maybeShowCard(DialogsActivity fragment) {
        if (fragment == null || !CometgramWhatsNew.shouldShowCard()) {
            return;
        }
        FileLog.d("CometgramWhatsNew: card scheduled");
        CometgramWhatsNew.markCardScheduled(true);
        runWhenFree(fragment, 1000, MAX_RETRIES, () -> {
            FileLog.d("CometgramWhatsNew: card shown");
            // "Bir daha gösterme" düğmesi yalnız 3. gösterimde ve sonrasında; sayı, bu gösterim kaydedilmeden ÖNCE okunur.
            final boolean offerOptOut = CometgramWhatsNew.shouldOfferOptOut();
            CometgramWhatsNew.markCardShown();
            final CharSequence title = org.telegram.messenger.LocaleController.formatString(R.string.CometgramWhatsNewBulletin, CometgramWhatsNew.FEATURE_COUNT);
            final CharSequence sub = getString(R.string.CometgramWhatsNewBulletinSub);
            if (!offerOptOut) {
                BulletinFactory.of(fragment).createSimpleBulletin(
                        R.raw.chats_infotip,
                        title,
                        sub,
                        getString(R.string.CometgramWhatsNewShow),
                        () -> fragment.presentFragment(new CometgramWhatsNewActivity())
                ).show();
            } else {
                final Bulletin[] holder = new Bulletin[1];
                final CardLayout layout = new CardLayout(fragment.getParentActivity(), fragment.getResourceProvider(), title, sub,
                        getString(R.string.CometgramWhatsNewShow), getString(R.string.CometgramWhatsNewDontShow),
                        () -> {
                            if (holder[0] != null) {
                                holder[0].hide();
                            }
                            fragment.presentFragment(new CometgramWhatsNewActivity());
                        },
                        () -> {
                            CometgramWhatsNew.optOut();
                            if (holder[0] != null) {
                                holder[0].hide();
                            }
                        });
                holder[0] = BulletinFactory.of(fragment).create(layout, 8000);
                holder[0].show();
            }
            if (BuildVars.DEBUG_VERSION) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (Bulletin.getVisibleBulletin() == null) {
                        debugExplain(fragment, "bulletin shown but not visible");
                    }
                }, 600);
            }
        }, () -> {
            CometgramWhatsNew.markCardScheduled(false);
            debugExplain(fragment, "card not shown");
        });
    }

    /** Hikâyeler şeridi görünürken çağrılır. Daha önceki bir oturumda Yenilikler gösterildiyse tek seferlik öneri çıkar. */
    public static void maybeNudgeStories(DialogsActivity fragment) {
        if (fragment == null || !CometgramWhatsNew.shouldNudgeStories()) {
            return;
        }
        CometgramWhatsNew.markNudgeScheduled(true);
        runWhenFree(fragment, 1500, NUDGE_RETRIES, () -> {
            if (CometgramSettings.hideStories()) {
                CometgramWhatsNew.markNudgeScheduled(false);
                return;
            }
            CometgramWhatsNew.markStoriesNudgeDone();
            BulletinFactory.of(fragment).createSimpleBulletin(
                    R.raw.chats_infotip,
                    getString(R.string.CometgramStoriesNudge),
                    getString(R.string.CometgramStoriesNudgeSub),
                    getString(R.string.CometgramStoriesNudgeHide),
                    () -> {
                        CometgramSettings.set(CometgramSettings.KEY_HIDE_STORIES, true);
                        fragment.updateStoriesVisibility(true);
                    }
            ).show();
        }, () -> CometgramWhatsNew.markNudgeScheduled(false));
    }

    /** Üç düğmeli olmayan, iki düğmeli bildirim: "Göster" ve "Bir daha gösterme". Yalnızca arayüzdür. */
    private static class CardLayout extends Bulletin.ButtonLayout {
        private final RLottieImageView icon;

        CardLayout(Context context, org.telegram.ui.ActionBar.Theme.ResourcesProvider resourcesProvider, CharSequence title, CharSequence subtitle,
                   CharSequence showText, CharSequence dontShowText, Runnable onShow, Runnable onDontShow) {
            super(context, resourcesProvider);
            setBackground(getThemedColor(Theme.key_undo_background));

            icon = new RLottieImageView(context);
            icon.setScaleType(ImageView.ScaleType.CENTER);
            icon.setAnimation(R.raw.chats_infotip, 36, 36);
            addView(icon, LayoutHelper.createFrameRelatively(56, 48, Gravity.START | Gravity.TOP, 0, 6, 0, 0));

            final LinearLayout column = new LinearLayout(context);
            column.setOrientation(LinearLayout.VERTICAL);
            addView(column, LayoutHelper.createFrameRelatively(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL, 52, 8, 8, 4));

            final TextView titleView = new TextView(context);
            titleView.setPadding(AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4), 0);
            ThemeBind.textColor(titleView, Theme.key_undo_infoColor, resourcesProvider);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setText(title);
            column.addView(titleView);

            final TextView subtitleView = new TextView(context);
            subtitleView.setPadding(AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4), 0);
            ThemeBind.textColor(subtitleView, Theme.key_undo_infoColor, resourcesProvider);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            subtitleView.setText(subtitle);
            column.addView(subtitleView);

            final LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.END);
            column.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
            row.addView(actionButton(context, resourcesProvider, dontShowText, onDontShow), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 4, 0));
            row.addView(actionButton(context, resourcesProvider, showText, onShow), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        }

        private TextView actionButton(Context context, org.telegram.ui.ActionBar.Theme.ResourcesProvider resourcesProvider, CharSequence text, Runnable action) {
            final TextView button = new TextView(context);
            button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            button.setTypeface(AndroidUtilities.bold());
            button.setText(text);
            button.setGravity(Gravity.CENTER);
            button.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(8));
            ThemeBind.textColor(button, Theme.key_undo_cancelColor, resourcesProvider);
            button.setBackground(Theme.createSelectorDrawable((getThemedColor(Theme.key_undo_cancelColor) & 0x00ffffff) | 0x19000000, Theme.RIPPLE_MASK_ALL));
            button.setOnClickListener(v -> action.run());
            return button;
        }

        @Override
        protected void onShow() {
            super.onShow();
            icon.playAnimation();
        }
    }
}
