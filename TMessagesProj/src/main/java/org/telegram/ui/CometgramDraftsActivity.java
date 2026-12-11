package org.telegram.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;

import androidx.collection.LongSparseArray;

import org.telegram.messenger.CometgramChatLock;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.Collections;

/**
 * wizardsoft: Taslaklar - tüm sohbetlerde yazmaya başlayıp göndermediğiniz mesajlar tek listede.
 * Veri Telegram'ın kendi taslak deposundan (MediaDataController.getDrafts) okunur; yeni ağ isteği yoktur.
 * Silme, Telegram'ın normal "boş taslak kaydet" yolunu kullanır (sohbette metni silmekle aynı sonuç).
 * Kilitli sohbetlerin (B13) taslak metni gösterilmez. Yalnız ana akıştaki (konu olmayan) taslaklar listelenir.
 */
public class CometgramDraftsActivity extends UniversalFragment implements NotificationCenter.NotificationCenterDelegate {

    private static final int ID_EMPTY = 1;
    private static final int ID_BASE = 100;

    public static final class Entry {
        public long dialogId;
        public String name;
        public String text;
        public int date;
        public boolean locked;
    }

    private final ArrayList<Entry> entries = new ArrayList<>();

    /** Taslağı olan (gizli sohbet dışı) sohbetler, en yeni taslak başta. Adı çözülemeyenler atlanır. */
    public static ArrayList<Entry> collect(int account) {
        final ArrayList<Entry> list = new ArrayList<>();
        final MediaDataController data = MediaDataController.getInstance(account);
        final org.telegram.messenger.MessagesController controller = org.telegram.messenger.MessagesController.getInstance(account);
        final LongSparseArray<LongSparseArray<TLRPC.DraftMessage>> drafts = data.getDrafts();
        for (int i = 0; i < drafts.size(); i++) {
            final long dialogId = drafts.keyAt(i);
            if (DialogObject.isEncryptedDialog(dialogId)) {
                continue;
            }
            final LongSparseArray<TLRPC.DraftMessage> threads = drafts.valueAt(i);
            final TLRPC.DraftMessage draft = threads == null ? null : threads.get(0);
            if (!(draft instanceof TLRPC.TL_draftMessage) || TextUtils.isEmpty(draft.message)) {
                continue;
            }
            String name = null;
            if (DialogObject.isUserDialog(dialogId)) {
                if (dialogId == org.telegram.messenger.UserConfig.getInstance(account).getClientUserId()) {
                    name = getString(R.string.SavedMessages);
                } else {
                    final TLRPC.User user = controller.getUser(dialogId);
                    name = user == null ? null : UserObject.getUserName(user);
                }
            } else {
                final TLRPC.Chat chat = controller.getChat(-dialogId);
                name = chat == null ? null : chat.title;
            }
            if (name == null || name.trim().isEmpty()) {
                continue;
            }
            final Entry entry = new Entry();
            entry.dialogId = dialogId;
            entry.name = name;
            entry.text = draft.message;
            entry.date = draft.date;
            entry.locked = CometgramChatLock.isLocked(account, dialogId);
            list.add(entry);
        }
        Collections.sort(list, (a, b) -> b.date - a.date);
        return list;
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    /**
     * Telegram sohbet kapanırken taslağı kaydeder (geri dönüşten SONRA); bu yüzden yalnız onResume yetmez.
     * Sunucudan gelen taslaklar newDraftReceived ile, bu cihazda yazılan/silinen taslaklar ise
     * MediaDataController.saveDraft sonunda gönderilen dialogsNeedReload ile bildirilir (yerel kayıtta
     * newDraftReceived GÖNDERİLMEZ); ikisinde de liste yeniden okunur.
     */
    @Override
    public boolean onFragmentCreate() {
        getNotificationCenter().addObserver(this, NotificationCenter.newDraftReceived);
        getNotificationCenter().addObserver(this, NotificationCenter.dialogsNeedReload);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        getNotificationCenter().removeObserver(this, NotificationCenter.newDraftReceived);
        getNotificationCenter().removeObserver(this, NotificationCenter.dialogsNeedReload);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if ((id == NotificationCenter.newDraftReceived || id == NotificationCenter.dialogsNeedReload) && listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    /** Sohbetten dönüldüğünde (taslak değişmiş olabilir) liste yeniden okunur. */
    @Override
    public void onResume() {
        super.onResume();
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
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
        return getString(R.string.CometgramDraftsHeader);
    }

    private static String oneLine(String text, int max) {
        final String flat = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        return flat.length() > max ? flat.substring(0, max) + "…" : flat;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        entries.clear();
        entries.addAll(collect(currentAccount));
        items.add(UItem.asHeader(getString(R.string.CometgramDraftsHeader)));
        if (entries.isEmpty()) {
            items.add(UItem.asButton(ID_EMPTY, getString(R.string.CometgramDraftsEmpty)));
        }
        for (int i = 0; i < entries.size(); i++) {
            final Entry entry = entries.get(i);
            final String preview = entry.locked ? CometgramChatLock.previewText() : oneLine(entry.text, 60);
            items.add(UItem.asButton(ID_BASE + i, oneLine(entry.name, 24) + " · " + preview));
        }
        items.add(UItem.asShadow(getString(R.string.CometgramDraftsInfo)));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        final int index = item.id - ID_BASE;
        if (item.id < ID_BASE || index < 0 || index >= entries.size() || getParentActivity() == null) {
            return;
        }
        final Entry entry = entries.get(index);
        final AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(entry.name);
        final String body = entry.locked ? CometgramChatLock.previewText() : (entry.text.length() > 400 ? entry.text.substring(0, 400) + "…" : entry.text);
        builder.setMessage(body);
        builder.setPositiveButton(getString(R.string.CometgramDraftsOpen), (dialog, which) -> openChat(entry.dialogId));
        builder.setNeutralButton(getString(R.string.Delete), (dialog, which) -> deleteDraft(entry.dialogId));
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    private void openChat(long dialogId) {
        final Bundle args = new Bundle();
        if (DialogObject.isUserDialog(dialogId)) {
            args.putLong("user_id", dialogId);
        } else {
            args.putLong("chat_id", -dialogId);
        }
        if (getMessagesController().checkCanOpenChat(args, CometgramDraftsActivity.this)) {
            presentFragment(new ChatActivity(args));
        }
    }

    /** Sohbette metni silmekle aynı yol: boş taslak kaydedilir (yerelde silinir, sunucuya boş taslak gider). */
    private void deleteDraft(long dialogId) {
        getMediaDataController().saveDraft(dialogId, 0L, "", null, null, null, null, 0L, false, false);
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }
}
