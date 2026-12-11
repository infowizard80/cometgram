package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.tgnet.TLRPC;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * wizardsoft: "Tanımadığın kişilerden gelen yeni sohbetleri arşivle ve sessize al" (B03, seçenek A).
 *
 * Ne yapar: Seçenek açıkken, rehberinde olmayan bir kişi sana İLK KEZ yazdığında (yerel veritabanında o sohbet yoktu ve
 * ilk mesaj sana ait değil) sohbet Telegram'ın normal "arşivle" ve "sessize al" işlemleriyle arşive taşınır. İkisi de
 * Telegram'ın herkese açık, kullanıcı düzeyindeki işlemleridir (sunucuya sıradan "klasör değiştir" ve "bildirim ayarı"
 * olarak gider). Sessize alma gereklidir: Telegram, sessize alınmamış arşivli sohbeti yeni mesajda arşivden çıkarır.
 *
 * Ne YAPMAZ (API Şartları 1.4 ve gizlilik sınırı): mesajı okundu işaretlemez, "yazıyor"/çevrimiçi durumuna dokunmaz,
 * mesaj silmez, kişiyi engellemez veya şikâyet etmez. Yalnızca sohbetin görünürlüğünü ve bildirimini değiştirir.
 *
 * Geri alma: Sen o sohbete mesaj yazarsan ya da kişi rehberine eklenirse sohbet (yalnız bu özelliğin değiştirdiği
 * sohbetler için) arşivden çıkarılır ve sesi geri açılır.
 *
 * Kapsam (V1): yalnız şu an seçili hesap; yalnız birebir kullanıcı sohbetleri (bot, doğrulanmış hesap, destek, Telegram
 * servis hesabı, kayıtlı mesajlar, gizli sohbetler, grup/kanal hariç). Varsayılan KAPALI.
 */
public class CometgramUnknownChats {

    private static final String PREFS = "cometgram_prefs";
    private static final String FLAGGED_PREFIX = "cg_unk_dm_";
    private static final long TELEGRAM_SERVICE_ID = 777000L;
    private static final long APPLY_DELAY_MS = 1500;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String flaggedKey(int account) {
        return FLAGGED_PREFIX + account;
    }

    public static boolean enabled() {
        return CometgramSettings.get(CometgramSettings.KEY_UNKNOWN_DM_FILTER);
    }

    private static boolean isFlagged(int account, long dialogId) {
        final Set<String> set = prefs().getStringSet(flaggedKey(account), Collections.<String>emptySet());
        return set != null && !set.isEmpty() && set.contains(String.valueOf(dialogId));
    }

    private static void setFlagged(int account, long dialogId, boolean flagged) {
        final SharedPreferences prefs = prefs();
        final Set<String> current = prefs.getStringSet(flaggedKey(account), Collections.<String>emptySet());
        final Set<String> copy = current == null ? new HashSet<String>() : new HashSet<String>(current);
        final boolean changed = flagged ? copy.add(String.valueOf(dialogId)) : copy.remove(String.valueOf(dialogId));
        if (changed) {
            prefs.edit().putStringSet(flaggedKey(account), copy).apply();
        }
    }

    /** Rehberde olmayan, sıradan bir kişi mi? Emin değilsek (kullanıcı bilgisi yok) false döner: hiçbir şey yapılmaz. */
    private static boolean isUnknownPerson(int account, TLRPC.User user) {
        if (user == null || user.id <= 0 || user.id == TELEGRAM_SERVICE_ID) {
            return false;
        }
        if (user.self || user.bot || user.contact || user.mutual_contact || user.verified || user.support || user.deleted) {
            return false;
        }
        if (UserObject.isReplyUser(user)) {
            return false;
        }
        return !ContactsController.getInstance(account).isContact(user.id);
    }

    /**
     * MessagesController: yerel veritabanında kaydı olmayan (gerçekten yeni) bir sohbet ilk mesajla oluştuğunda çağrılır.
     */
    public static void onNewChat(int account, long dialogId, boolean firstMessageIsOut) {
        if (!enabled() || firstMessageIsOut || account != UserConfig.selectedAccount) {
            return;
        }
        if (!DialogObject.isUserDialog(dialogId)) {
            return;
        }
        final TLRPC.User user = MessagesController.getInstance(account).getUser(dialogId);
        if (!isUnknownPerson(account, user)) {
            return;
        }
        setFlagged(account, dialogId, true);
        // Sunucudan gelen sohbet kaydı (loadUnknownDialog) yerleşsin diye kısa bir süre sonra uygulanır.
        AndroidUtilities.runOnUIThread(() -> apply(account, dialogId), APPLY_DELAY_MS);
    }

    /**
     * MessagesController: bir sohbete yeni mesaj geldiğinde/gönderildiğinde çağrılır. Yalnız bu özelliğin işaretlediği
     * sohbetler için bir şey yapar: sen yazdıysan veya kişi artık rehberindeyse işlemi geri alır.
     */
    public static void onMessages(int account, long dialogId, MessageObject lastMessage) {
        if (lastMessage == null || !isFlagged(account, dialogId)) {
            return;
        }
        boolean restore = lastMessage.isOut();
        if (!restore) {
            final TLRPC.User user = MessagesController.getInstance(account).getUser(dialogId);
            restore = user != null && (user.contact || user.mutual_contact || ContactsController.getInstance(account).isContact(dialogId));
        }
        if (restore) {
            setFlagged(account, dialogId, false);
            AndroidUtilities.runOnUIThread(() -> restore(account, dialogId));
        }
    }

    private static void apply(int account, long dialogId) {
        if (!isFlagged(account, dialogId)) {
            return; // bu arada sen yazdın ya da kişi rehbere eklendi
        }
        final MessagesController messagesController = MessagesController.getInstance(account);
        final NotificationsController notificationsController = NotificationsController.getInstance(account);
        final TLRPC.Dialog dialog = messagesController.dialogs_dict.get(dialogId);
        if (dialog != null && dialog.folder_id != 1) {
            messagesController.addDialogToFolder(dialogId, 1, -1, 0);
        }
        if (!messagesController.isDialogMuted(dialogId, 0)) {
            notificationsController.setDialogNotificationsSettings(dialogId, 0, NotificationsController.SETTING_MUTE_FOREVER);
        }
        notificationsController.removeNotificationsForDialog(dialogId);
    }

    private static void restore(int account, long dialogId) {
        final MessagesController messagesController = MessagesController.getInstance(account);
        final TLRPC.Dialog dialog = messagesController.dialogs_dict.get(dialogId);
        if (dialog != null && dialog.folder_id == 1) {
            messagesController.addDialogToFolder(dialogId, 0, -1, 0);
        }
        if (messagesController.isDialogMuted(dialogId, 0)) {
            NotificationsController.getInstance(account).setDialogNotificationsSettings(dialogId, 0, NotificationsController.SETTING_MUTE_UNMUTE);
        }
    }
}
