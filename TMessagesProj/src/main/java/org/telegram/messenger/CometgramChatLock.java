package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.biometric.BiometricManager;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * wizardsoft: Sohbet kilidi (B13). Kilitli sohbetin listesi cihazda, "cometgram_prefs" dosyasında tutulur; sunucuya gitmez.
 *
 * Kilit bir gizlilik örtüsüdür, şifreleme değildir: kilitli sohbet açılırken parmak izi / yüz / ekran kilidi istenir,
 * sohbet listesindeki ve bildirimdeki önizleme metni gizlenir. Mesajlar Telegram'ın kendi depolamasında olduğu gibi durur.
 * Hesap başına (hesap sırası) tutulur.
 */
public class CometgramChatLock {

    private static final String PREFS = "cometgram_prefs";
    private static final String KEY_PREFIX = "cg_locked_chats_";

    /** hesap sırası -> kilitli sohbet kimlikleri. Küme hiç değiştirilmez, değişince yenisiyle değiştirilir (liste çiziminde kilitsiz okunur). */
    private static final ConcurrentHashMap<Integer, Set<Long>> cache = new ConcurrentHashMap<>();

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static Set<Long> load(int account) {
        Set<Long> set = cache.get(account);
        if (set != null) {
            return set;
        }
        final HashSet<Long> loaded = new HashSet<>();
        final Set<String> raw = prefs().getStringSet(KEY_PREFIX + account, null);
        if (raw != null) {
            for (String s : raw) {
                try {
                    loaded.add(Long.parseLong(s));
                } catch (NumberFormatException ignore) {
                }
            }
        }
        final Set<Long> previous = cache.putIfAbsent(account, loaded);
        return previous != null ? previous : loaded;
    }

    private static void persist(int account, Set<Long> set) {
        final HashSet<String> raw = new HashSet<>();
        for (Long id : set) {
            raw.add(String.valueOf(id));
        }
        prefs().edit().putStringSet(KEY_PREFIX + account, raw).apply();
        cache.put(account, set);
    }

    public static boolean isLocked(int account, long dialogId) {
        return dialogId != 0 && load(account).contains(dialogId);
    }

    public static int count(int account) {
        return load(account).size();
    }

    /** Tüm hesaplardaki kilitli sohbet sayısı. */
    public static int countAll() {
        int total = 0;
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            total += load(a).size();
        }
        return total;
    }

    public static synchronized void setLocked(int account, long dialogId, boolean locked) {
        if (dialogId == 0) {
            return;
        }
        final HashSet<Long> copy = new HashSet<>(load(account));
        final boolean changed = locked ? copy.add(dialogId) : copy.remove(dialogId);
        if (!changed) {
            return;
        }
        persist(account, copy);
        notifyChanged(account);
    }

    public static synchronized void clearAll() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (!load(a).isEmpty()) {
                persist(a, new HashSet<>());
                notifyChanged(a);
            }
        }
    }

    private static void notifyChanged(int account) {
        AndroidUtilities.runOnUIThread(() -> NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload));
    }

    /** Sohbet listesi satırında ve bildirimde önizleme yerine gösterilen metin. */
    public static String previewText() {
        return LocaleController.getString(R.string.CometgramChatLockPreview);
    }

    /** Cihazda doğrulama yapılabiliyor mu (parmak izi/yüz ya da ekran kilidi: PIN, desen, parola). */
    public static boolean canAuthenticate(Context context) {
        if (Build.VERSION.SDK_INT < 23) {
            return false;
        }
        try {
            return BiometricManager.from(context).canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK | BiometricManager.Authenticators.DEVICE_CREDENTIAL
            ) == BiometricManager.BIOMETRIC_SUCCESS;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }
}
