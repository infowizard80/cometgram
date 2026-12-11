package org.telegram.ui;

import static org.telegram.messenger.LocaleController.getString;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.text.InputFilter;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import org.telegram.messenger.BuildVars;
import org.telegram.messenger.CometgramBackup;
import org.telegram.messenger.CometgramChatLock;
import org.telegram.messenger.CometgramSettings;
import org.telegram.messenger.CometgramTemplates;
import org.telegram.messenger.CometgramWhatsNew;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.CometgramChatLockView;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.SearchField;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/**
 * wizardsoft: "Cometgram ayarları" sayfası. Cometgram'a özel, cihazda saklanan anahtarlar burada toplanır.
 * Yeni bir anahtar eklemek için: CometgramSettings'e anahtar, burada bir ID_* ve fillItems/onClick satırı.
 */
public class CometgramSettingsActivity extends UniversalFragment {

    private static final int ID_HIDE_AI_BUTTON = 1;
    private static final int ID_HIDE_STORIES = 2;
    private static final int ID_CONNECTION_DOCTOR = 3;
    private static final int ID_INAPP_CAMERA = 4;
    private static final int ID_AMOLED = 5;
    private static final int ID_UNKNOWN_DM = 6;
    private static final int ID_CONFIRM_STICKER = 7;
    private static final int ID_CONFIRM_GIF = 8;
    private static final int ID_TRUST = 9;
    private static final int ID_CHAT_LOCK_CLEAR = 10;
    private static final int ID_SYSTEM_EMOJI = 11;
    private static final int ID_SEC_CHECK = 12;
    private static final int ID_DOWNLOADS = 13;
    private static final int ID_STRIP_EXIF = 14;
    private static final int ID_NOTIF_WORDS = 15;
    private static final int ID_MESSAGE_MENU = 16;
    private static final int ID_VIDEO_MSG_BACK = 17;
    private static final int ID_PHOTO_HD = 18;
    private static final int ID_VIDEO_BEST = 19;
    private static final int ID_HIDE_PHONE = 20;
    private static final int ID_TEMPLATES = 21;
    private static final int ID_BACKUP_EXPORT = 22;
    private static final int ID_BACKUP_IMPORT = 23;
    private static final int ID_STATS = 24;
    private static final int ID_CONFIRM_CALL = 25;
    private static final int ID_DRAFTS = 26;
    private static final int ID_WHATS_NEW = 27;
    private static final int ID_GO_STORIES = 28;
    private static final int ID_GO_UNKNOWN = 29;
    private static final int ID_GO_LOCK = 30;
    private static final int ID_GO_TRUST = 31;
    private static final int ID_DEBUG_RESET = 32;
    private static final int ID_DEBUG_CLEAN = 33;
    private static final int ID_DEBUG_THIRD = 34;
    /** Yenilikler sayfasından ya da kısayollardan gelinen bölüm: sayfa açılınca oraya kaydırılır. */
    public static final int SECTION_NONE = 0;
    public static final int SECTION_STORIES = 1;
    public static final int SECTION_UNKNOWN = 2;
    public static final int SECTION_LOCK = 3;
    private static final int REQ_BACKUP_EXPORT = 9201;
    private static final int REQ_BACKUP_IMPORT = 9202;

    private int pendingSection = SECTION_NONE;
    private int posStories;
    private int posUnknown;
    private int posLock;

    public CometgramSettingsActivity() {
    }

    public CometgramSettingsActivity(int section) {
        pendingSection = section;
    }

    private void scrollToSection(int section) {
        final int pos = section == SECTION_STORIES ? posStories : section == SECTION_UNKNOWN ? posUnknown : section == SECTION_LOCK ? posLock : -1;
        if (pos < 0 || listView == null) {
            return;
        }
        org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
            if (listView != null && listView.getLayoutManager() instanceof androidx.recyclerview.widget.LinearLayoutManager) {
                ((androidx.recyclerview.widget.LinearLayoutManager) listView.getLayoutManager()).scrollToPositionWithOffset(pos, 0);
            }
        }, 150);
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public android.view.View createView(android.content.Context context) {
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
        return getString(R.string.CometgramSettings);
    }

    /** Arama için: bir başlığın altındaki bir grup satır + altındaki açıklama metni. */
    private static class Unit {
        CharSequence section;
        boolean first;
        CharSequence info;
        final ArrayList<UItem> rows = new ArrayList<>();
        int marker;
        boolean searchable = true;
    }

    private final ArrayList<Unit> units = new ArrayList<>();
    private CharSequence unitSection;
    private boolean unitSectionFresh;
    private String searchQuery = "";
    private SearchField searchField;

    private void section(CharSequence title) {
        unitSection = title;
        unitSectionFresh = true;
    }

    private Unit unit(CharSequence info, UItem... rows) {
        final Unit u = new Unit();
        u.section = unitSection;
        u.first = unitSectionFresh;
        unitSectionFresh = false;
        u.info = info;
        for (UItem row : rows) {
            u.rows.add(row);
        }
        units.add(u);
        return u;
    }

    private SearchField searchField() {
        if (searchField == null) {
            final android.content.Context context = getParentActivity() != null ? getParentActivity() : org.telegram.messenger.ApplicationLoader.applicationContext;
            searchField = new SearchField(context, true, 14, getResourceProvider()) {
                @Override
                public void onTextChange(String text) {
                    final String q = text == null ? "" : text.trim();
                    if (!q.equals(searchQuery)) {
                        searchQuery = q;
                        if (listView != null && listView.adapter != null) {
                            listView.adapter.update(true);
                        }
                    }
                }
            };
            searchField.setHint(getString(R.string.CometgramSearchHint));
        }
        return searchField;
    }

    private static String norm(CharSequence cs) {
        return cs == null ? "" : cs.toString().toLowerCase(java.util.Locale.getDefault());
    }

    /** Sözcük başında eşleşme: "lock" -> "lock", "locked"; ama "blocked" değil. */
    private static boolean hasWordStart(String hay, String token) {
        int from = 0;
        while (true) {
            final int i = hay.indexOf(token, from);
            if (i < 0) {
                return false;
            }
            if (i == 0 || !Character.isLetterOrDigit(hay.charAt(i - 1))) {
                return true;
            }
            from = i + 1;
        }
    }

    /** Arama sözcüklerinin hepsi bölüm başlığında ve satır adlarında (withInfo ise açıklamada da) geçmeli. */
    private static boolean matches(Unit u, String[] tokens, boolean withInfo) {
        final StringBuilder hay = new StringBuilder();
        hay.append(norm(u.section));
        for (UItem row : u.rows) {
            hay.append('\n').append(norm(row.text));
        }
        if (withInfo) {
            hay.append('\n').append(norm(u.info));
        }
        final String all = hay.toString();
        for (String token : tokens) {
            if (!hasWordStart(all, token)) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        units.clear();
        unitSection = null;
        unitSectionFresh = false;

        section(getString(R.string.CometgramWhatsNewHeader));
        {
            final UItem[] shortcuts = BuildVars.DEBUG_VERSION ? new UItem[]{
                    UItem.asButton(ID_WHATS_NEW, getString(R.string.CometgramWhatsNew)),
                    UItem.asButton(ID_GO_STORIES, getString(R.string.CometgramHideStories)),
                    UItem.asButton(ID_GO_UNKNOWN, getString(R.string.CometgramUnknownDm)),
                    UItem.asButton(ID_GO_LOCK, getString(R.string.CometgramChatLockHeader)),
                    UItem.asButton(ID_GO_TRUST, getString(R.string.CometgramTrust)),
                    UItem.asButton(ID_DEBUG_RESET, "Debug: reset What's new flags"),
                    UItem.asButton(ID_DEBUG_THIRD, "Debug: next card = 3rd launch"),
                    UItem.asButton(ID_DEBUG_CLEAN, "Debug: photo-clean log")
            } : new UItem[]{
                    UItem.asButton(ID_WHATS_NEW, getString(R.string.CometgramWhatsNew)),
                    UItem.asButton(ID_GO_STORIES, getString(R.string.CometgramHideStories)),
                    UItem.asButton(ID_GO_UNKNOWN, getString(R.string.CometgramUnknownDm)),
                    UItem.asButton(ID_GO_LOCK, getString(R.string.CometgramChatLockHeader)),
                    UItem.asButton(ID_GO_TRUST, getString(R.string.CometgramTrust))
            };
            unit(getString(R.string.CometgramWhatsNewShortcutsInfo), shortcuts).searchable = false;
        }

        section(getString(R.string.CometgramSettingsHome));
        unit(getString(R.string.CometgramHideStoriesInfo),
                UItem.asCheck(ID_HIDE_STORIES, getString(R.string.CometgramHideStories)).setChecked(CometgramSettings.hideStories())).marker = SECTION_STORIES;

        section(getString(R.string.CometgramSettingsChat));
        unit(getString(R.string.CometgramHideAiButtonInfo),
                UItem.asCheck(ID_HIDE_AI_BUTTON, getString(R.string.CometgramHideAiButton)).setChecked(CometgramSettings.hideAiButton()));
        final int hiddenMenuItems = CometgramMessageMenu.hiddenCount();
        unit(getString(R.string.CometgramMessageMenuInfo),
                UItem.asButton(ID_MESSAGE_MENU, getString(R.string.CometgramMessageMenu), hiddenMenuItems > 0 ? String.format(java.util.Locale.getDefault(), getString(R.string.CometgramMenuHiddenCount), hiddenMenuItems) : getString(R.string.CometgramDlNone)));
        final int templateCount = CometgramTemplates.list().size();
        unit(getString(R.string.CometgramTemplatesInfo),
                UItem.asButton(ID_TEMPLATES, getString(R.string.CometgramTemplates), templateCount > 0 ? String.format(java.util.Locale.getDefault(), getString(R.string.CometgramTemplatesCount), templateCount) : getString(R.string.CometgramDlNone)));

        section(getString(R.string.CometgramSettingsSend));
        unit(getString(R.string.CometgramConfirmSendInfo),
                UItem.asCheck(ID_CONFIRM_STICKER, getString(R.string.CometgramConfirmStickerSetting)).setChecked(CometgramSettings.confirmSticker()),
                UItem.asCheck(ID_CONFIRM_GIF, getString(R.string.CometgramConfirmGifSetting)).setChecked(CometgramSettings.confirmGif()));

        section(getString(R.string.CometgramSettingsCalls));
        unit(getString(R.string.CometgramConfirmCallInfo),
                UItem.asCheck(ID_CONFIRM_CALL, getString(R.string.CometgramConfirmCallSetting)).setChecked(CometgramSettings.confirmCall()));

        section(getString(R.string.CometgramDraftsHeader));
        final int draftCount = CometgramDraftsActivity.collect(currentAccount).size();
        unit(getString(R.string.CometgramDraftsRowInfo),
                UItem.asButton(ID_DRAFTS, getString(R.string.CometgramDrafts), draftCount > 0 ? String.valueOf(draftCount) : getString(R.string.CometgramDlNone)));

        section(getString(R.string.CometgramSettingsQuality));
        unit(getString(R.string.CometgramQualityInfo),
                UItem.asCheck(ID_PHOTO_HD, getString(R.string.CometgramPhotoHd)).setChecked(SharedConfig.photoHighQualityDefault),
                UItem.asCheck(ID_VIDEO_BEST, getString(R.string.CometgramVideoBest)).setChecked(CometgramSettings.videoBestQuality()));

        section(getString(R.string.CometgramSettingsPrivacy));
        unit(getString(R.string.CometgramHidePhoneInfo),
                UItem.asCheck(ID_HIDE_PHONE, getString(R.string.CometgramHidePhone)).setChecked(CometgramSettings.hidePhone()));
        unit(getString(R.string.CometgramStripExifInfo),
                UItem.asCheck(ID_STRIP_EXIF, getString(R.string.CometgramStripExif)).setChecked(CometgramSettings.stripExif()));

        section(getString(R.string.CometgramSettingsInbox));
        unit(getString(R.string.CometgramUnknownDmInfo),
                UItem.asCheck(ID_UNKNOWN_DM, getString(R.string.CometgramUnknownDm)).setChecked(CometgramSettings.get(CometgramSettings.KEY_UNKNOWN_DM_FILTER))).marker = SECTION_UNKNOWN;

        section(getString(R.string.CometgramSettingsNotifications));
        final int mutedWords = CometgramSettings.notifWords().length;
        unit(getString(R.string.CometgramNotifWordsInfo),
                UItem.asButton(ID_NOTIF_WORDS, getString(R.string.CometgramNotifWords), mutedWords > 0 ? String.format(java.util.Locale.getDefault(), getString(R.string.CometgramNotifWordsCount), mutedWords) : getString(R.string.CometgramDlNone)));

        section(getString(R.string.CometgramChatLockHeader));
        final int lockedCount = CometgramChatLock.countAll();
        unit(getString(R.string.CometgramChatLockInfo),
                UItem.asButton(ID_CHAT_LOCK_CLEAR, getString(R.string.CometgramChatLockRemoveAll), lockedCount > 0 ? String.valueOf(lockedCount) : getString(R.string.CometgramChatLockNone))).marker = SECTION_LOCK;

        section(getString(R.string.CometgramSettingsAttach));
        unit(getString(R.string.CometgramCameraPreviewInfo),
                UItem.asCheck(ID_INAPP_CAMERA, getString(R.string.CometgramCameraPreview)).setChecked(SharedConfig.inappCamera));
        unit(getString(R.string.CometgramVideoMsgBackCameraInfo),
                UItem.asCheck(ID_VIDEO_MSG_BACK, getString(R.string.CometgramVideoMsgBackCamera)).setChecked(CometgramSettings.videoMessageBackCamera()));

        section(getString(R.string.CometgramSettingsAppearance));
        unit(getString(R.string.CometgramAmoledInfo),
                UItem.asCheck(ID_AMOLED, getString(R.string.CometgramAmoled)).setChecked(CometgramSettings.amoled()));
        unit(getString(R.string.CometgramSystemEmojiInfo),
                UItem.asCheck(ID_SYSTEM_EMOJI, getString(R.string.CometgramSystemEmoji)).setChecked(SharedConfig.useSystemEmoji));

        section(getString(R.string.CometgramDlHeader));
        unit(getString(R.string.CometgramDownloadsInfo),
                UItem.asButton(ID_DOWNLOADS, getString(R.string.CometgramDownloads)));

        section(getString(R.string.CometgramStatsSettingsHeader));
        unit(getString(R.string.CometgramStatsRowInfo),
                UItem.asButton(ID_STATS, getString(R.string.CometgramStats)));

        section(getString(R.string.CometgramSecSettingsHeader));
        unit(getString(R.string.CometgramSecCheckInfo),
                UItem.asButton(ID_SEC_CHECK, getString(R.string.CometgramSecCheck)));

        section(getString(R.string.CometgramTrustSettingsHeader));
        unit(getString(R.string.CometgramTrustInfo),
                UItem.asButton(ID_TRUST, getString(R.string.CometgramTrust)));

        section(getString(R.string.CometgramSettingsConnection));
        unit(getString(R.string.CometgramConnectionDoctorInfo),
                UItem.asButton(ID_CONNECTION_DOCTOR, getString(R.string.CometgramConnectionDoctor)));

        section(getString(R.string.CometgramBackupHeader));
        unit(getString(R.string.CometgramBackupInfo),
                UItem.asButton(ID_BACKUP_EXPORT, getString(R.string.CometgramBackupExport)),
                UItem.asButton(ID_BACKUP_IMPORT, getString(R.string.CometgramBackupImport)));

        // Arama kutusu her zaman listenin ilk satırıdır.
        items.add(UItem.asCustomShadow(searchField(), 58));
        final String q = norm(searchQuery);
        final String[] tokens = q.isEmpty() ? new String[0] : q.split("\\s+");
        // Önce bölüm başlığı/satır adı eşleşmeleri; hiç yoksa açıklama metinlerinde de ara.
        boolean withInfo = false;
        if (tokens.length > 0) {
            boolean found = false;
            for (Unit u : units) {
                if (u.searchable && matches(u, tokens, false)) {
                    found = true;
                    break;
                }
            }
            withInfo = !found;
        }
        CharSequence lastSection = null;
        boolean any = false;
        for (Unit u : units) {
            if (tokens.length > 0 && (!u.searchable || !matches(u, tokens, withInfo))) {
                continue;
            }
            any = true;
            final boolean needHeader = tokens.length > 0 ? (u.section != null && !u.section.equals(lastSection)) : u.first;
            if (needHeader) {
                if (tokens.length == 0) {
                    if (u.marker == SECTION_STORIES) {
                        posStories = items.size();
                    } else if (u.marker == SECTION_UNKNOWN) {
                        posUnknown = items.size();
                    } else if (u.marker == SECTION_LOCK) {
                        posLock = items.size();
                    }
                }
                items.add(UItem.asHeader(u.section));
                lastSection = u.section;
            }
            items.addAll(u.rows);
            items.add(UItem.asShadow(u.info));
        }
        if (!any) {
            items.add(UItem.asShadow(getString(R.string.CometgramSearchNoResults)));
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        switch (item.id) {
            case ID_WHATS_NEW:
                presentFragment(new CometgramWhatsNewActivity());
                return;
            case ID_GO_STORIES:
                scrollToSection(SECTION_STORIES);
                return;
            case ID_GO_UNKNOWN:
                scrollToSection(SECTION_UNKNOWN);
                return;
            case ID_GO_LOCK:
                scrollToSection(SECTION_LOCK);
                return;
            case ID_GO_TRUST:
                presentFragment(new CometgramTrustActivity());
                return;
            case ID_DEBUG_CLEAN:
                if (BuildVars.DEBUG_VERSION && getParentActivity() != null) {
                    final org.telegram.ui.ActionBar.AlertDialog.Builder dbg = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity(), getResourceProvider());
                    dbg.setTitle("Photo-clean log (newest first)");
                    dbg.setMessage(org.telegram.messenger.CometgramPrivacy.debugLogText());
                    dbg.setPositiveButton("OK", null);
                    showDialog(dbg.create());
                }
                return;
            case ID_DEBUG_THIRD:
                if (BuildVars.DEBUG_VERSION) {
                    CometgramWhatsNew.debugMakeNextCardThird();
                    android.widget.Toast.makeText(getParentActivity(), "Next card shows 'Don't show again'", android.widget.Toast.LENGTH_SHORT).show();
                }
                return;
            case ID_DEBUG_RESET:
                if (BuildVars.DEBUG_VERSION) {
                    CometgramWhatsNew.debugReset();
                    android.widget.Toast.makeText(getParentActivity(), "What's new flags reset", android.widget.Toast.LENGTH_SHORT).show();
                }
                return;
            case ID_HIDE_AI_BUTTON:
                CometgramSettings.toggle(CometgramSettings.KEY_HIDE_AI_BUTTON);
                break;
            case ID_HIDE_STORIES:
                CometgramSettings.toggle(CometgramSettings.KEY_HIDE_STORIES);
                break;
            case ID_INAPP_CAMERA:
                SharedConfig.toggleInappCamera();
                break;
            case ID_CONFIRM_STICKER:
                CometgramSettings.toggle(CometgramSettings.KEY_CONFIRM_STICKER);
                break;
            case ID_CONFIRM_GIF:
                CometgramSettings.toggle(CometgramSettings.KEY_CONFIRM_GIF);
                break;
            case ID_CONFIRM_CALL:
                CometgramSettings.toggle(CometgramSettings.KEY_CONFIRM_CALL);
                break;
            case ID_DRAFTS:
                presentFragment(new CometgramDraftsActivity());
                return;
            case ID_HIDE_PHONE:
                CometgramSettings.toggle(CometgramSettings.KEY_HIDE_PHONE);
                break;
            case ID_PHOTO_HD:
                SharedConfig.togglePhotoHighQualityDefault();
                break;
            case ID_VIDEO_BEST:
                CometgramSettings.toggle(CometgramSettings.KEY_VIDEO_BEST_QUALITY);
                break;
            case ID_VIDEO_MSG_BACK:
                CometgramSettings.toggle(CometgramSettings.KEY_VIDEO_MSG_BACK_CAMERA);
                break;
            case ID_STRIP_EXIF:
                CometgramSettings.toggle(CometgramSettings.KEY_STRIP_EXIF);
                break;
            case ID_UNKNOWN_DM:
                CometgramSettings.toggle(CometgramSettings.KEY_UNKNOWN_DM_FILTER);
                break;
            case ID_SYSTEM_EMOJI:
                SharedConfig.toggleSystemEmoji();
                break;
            case ID_AMOLED:
                CometgramSettings.toggle(CometgramSettings.KEY_AMOLED);
                break;
            case ID_CHAT_LOCK_CLEAR:
                if (CometgramChatLock.countAll() == 0 || getParentActivity() == null) {
                    return;
                }
                if (!CometgramChatLockView.authenticateOnce(getParentActivity(), () -> {
                    CometgramChatLock.clearAll();
                    if (listView != null && listView.adapter != null) {
                        listView.adapter.update(true);
                    }
                })) {
                    android.widget.Toast.makeText(getParentActivity(), getString(R.string.CometgramChatLockNoCredential), android.widget.Toast.LENGTH_LONG).show();
                }
                return;
            case ID_NOTIF_WORDS:
                showNotifWordsDialog();
                return;
            case ID_MESSAGE_MENU:
                presentFragment(new CometgramMessageMenuActivity());
                return;
            case ID_TEMPLATES:
                presentFragment(new CometgramTemplatesActivity());
                return;
            case ID_BACKUP_EXPORT: {
                final android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT);
                intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                intent.setType("application/json");
                intent.putExtra(android.content.Intent.EXTRA_TITLE, CometgramBackup.FILE_NAME);
                try {
                    startActivityForResult(intent, REQ_BACKUP_EXPORT);
                } catch (Exception e) {
                    showBackupToast(R.string.CometgramBackupExportFailed);
                }
                return;
            }
            case ID_BACKUP_IMPORT: {
                final android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                try {
                    startActivityForResult(intent, REQ_BACKUP_IMPORT);
                } catch (Exception e) {
                    showBackupToast(R.string.CometgramBackupInvalid);
                }
                return;
            }
            case ID_DOWNLOADS:
                presentFragment(new CometgramDownloadsActivity());
                return;
            case ID_STATS:
                presentFragment(new CometgramStatsActivity());
                return;
            case ID_SEC_CHECK:
                presentFragment(new CometgramSecurityCheckActivity());
                return;
            case ID_TRUST:
                presentFragment(new CometgramTrustActivity());
                return;
            case ID_CONNECTION_DOCTOR:
                presentFragment(new CometgramConnectionDoctorActivity());
                return;
            default:
                return;
        }
        listView.adapter.update(true);
    }

    /** B20: sözcük listesini (virgül veya satır başıyla ayrılmış) düzenleten pencere. Boş bırakmak özelliği kapatır. */
    private void showNotifWordsDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.CometgramNotifWords));
        builder.setMessage(getString(R.string.CometgramNotifWordsDialog));
        final EditTextBoldCursor editText = new EditTextBoldCursor(getParentActivity());
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        editText.setText(CometgramSettings.notifWordsRaw());
        editText.setHint(getString(R.string.CometgramNotifWordsHint));
        ThemeBind.textColor(editText, Theme.key_dialogTextBlack, getResourceProvider());
        editText.setGravity(Gravity.TOP | Gravity.START);
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editText.setMinLines(2);
        editText.setMaxLines(6);
        editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(600)});
        editText.setBackground(Theme.createEditTextDrawable(getParentActivity(), true));
        builder.setView(editText);
        builder.setPositiveButton(getString(R.string.Save), (dialog, which) -> {
            CometgramSettings.setNotifWordsRaw(editText.getText().toString());
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
        final ViewGroup.MarginLayoutParams layoutParams = (ViewGroup.MarginLayoutParams) editText.getLayoutParams();
        if (layoutParams != null) {
            if (layoutParams instanceof FrameLayout.LayoutParams) {
                ((FrameLayout.LayoutParams) layoutParams).gravity = Gravity.CENTER_HORIZONTAL;
            }
            layoutParams.rightMargin = layoutParams.leftMargin = dp(24);
            editText.setLayoutParams(layoutParams);
        }
        editText.setSelection(editText.getText().length());
    }

    private void showBackupToast(int resId) {
        if (getParentActivity() != null) {
            android.widget.Toast.makeText(getParentActivity(), getString(resId), android.widget.Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (resultCode != android.app.Activity.RESULT_OK || data == null || data.getData() == null || getParentActivity() == null) {
            return;
        }
        final android.net.Uri uri = data.getData();
        if (requestCode == REQ_BACKUP_EXPORT) {
            final String json = CometgramBackup.export();
            boolean ok = false;
            if (json != null) {
                try (java.io.OutputStream out = getParentActivity().getContentResolver().openOutputStream(uri, "wt")) {
                    if (out != null) {
                        out.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        ok = true;
                    }
                } catch (Exception e) {
                    org.telegram.messenger.FileLog.e(e);
                }
            }
            showBackupToast(ok ? R.string.CometgramBackupExported : R.string.CometgramBackupExportFailed);
        } else if (requestCode == REQ_BACKUP_IMPORT) {
            String text = null;
            try (java.io.InputStream in = getParentActivity().getContentResolver().openInputStream(uri)) {
                if (in != null) {
                    final java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
                    final byte[] chunk = new byte[4096];
                    int read;
                    while ((read = in.read(chunk)) > 0 && buffer.size() <= CometgramBackup.MAX_BYTES) {
                        buffer.write(chunk, 0, read);
                    }
                    if (buffer.size() <= CometgramBackup.MAX_BYTES) {
                        text = buffer.toString("UTF-8");
                    }
                }
            } catch (Exception e) {
                org.telegram.messenger.FileLog.e(e);
            }
            if (text == null || !CometgramBackup.isValid(text)) {
                showBackupToast(R.string.CometgramBackupInvalid);
                return;
            }
            final String backup = text;
            final AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
            builder.setTitle(getString(R.string.CometgramBackupRestoreTitle));
            builder.setMessage(getString(R.string.CometgramBackupRestoreMessage));
            builder.setPositiveButton(getString(R.string.CometgramBackupRestore), (dialog, which) -> {
                if (CometgramBackup.restore(backup) >= 0) {
                    showBackupToast(R.string.CometgramBackupRestored);
                    if (listView != null && listView.adapter != null) {
                        listView.adapter.update(true);
                    }
                } else {
                    showBackupToast(R.string.CometgramBackupInvalid);
                }
            });
            builder.setNegativeButton(getString(R.string.Cancel), null);
            showDialog(builder.create());
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        // Alt ekranlardan (ör. Mesaj menüsü) dönünce satır değerleri yenilenir
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
        if (pendingSection != SECTION_NONE) {
            final int section = pendingSection;
            pendingSection = SECTION_NONE;
            scrollToSection(section);
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
