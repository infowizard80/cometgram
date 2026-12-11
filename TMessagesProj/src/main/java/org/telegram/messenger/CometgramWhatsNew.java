package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * wizardsoft: "Yenilikler" bildirimi ve tek seferlik Hikâyeler önerisi için durum bilgisi.
 *
 * Kurallar:
 * - Cihazda, "cometgram_prefs" dosyasında tutulur; hiçbir şey sunucuya gitmez, analiz olayı yoktur.
 * - Bunlar özellik anahtarı değil arayüz durumudur: yedeğe (CometgramBackup) girmez.
 * - Kart her açılışta bir kez çıkar; ilk iki gösterimde yalnız "Göster", 3. gösterimden itibaren "Bir daha gösterme" de sunulur. Seçilirse bir daha çıkmaz.
 * - Hikâyeler önerisi tek seferliktir.
 */
public class CometgramWhatsNew {

    /** Yenilikler içeriğinin sürümü: yeni vitrin maddeleri eklenirse artırılır ve bildirim bir kez daha çıkar. */
    public static final int CARD_VERSION = 1;

    /**
     * Cometgram'a özgü (Telegram'ın üstüne eklenen) isteğe bağlı özellik sayısı; Yenilikler kartında, sayfasında ve Ayarlar satırında gösterilir.
     * Kaynak: claude/magaza-gorselleri-ve-gorunurluk-plani.md §1 (31 madde). Yeni özellik eklenince burası ve CARD_VERSION birlikte artırılır.
     */
    public static final int FEATURE_COUNT = 31;

    private static final String PREFS = "cometgram_prefs";
    private static final String KEY_OFF_VERSION = "cg_whatsnew_off";
    private static final String KEY_COUNT_VERSION = "cg_whatsnew_count_ver";
    private static final String KEY_COUNT = "cg_whatsnew_count";
    private static final String KEY_STORIES_NUDGE_DONE = "cg_stories_nudge_done";

    /** "Bir daha gösterme" düğmesi, kart üçüncü kez çıkarken ve sonrasında sunulur (ilk iki gösterimde yok). */
    public static final int OPT_OUT_AFTER_SHOWS = 2;

    /** Bu uygulama oturumunda Yenilikler bildirimi gösterildi mi (oturum başına en çok bir kez). */
    private static boolean cardShownThisProcess;
    private static boolean cardScheduled;
    private static boolean nudgeScheduled;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Kullanıcı bu sürümün bildirimi için "Bir daha gösterme" dedi mi. */
    public static boolean isOptedOut() {
        return prefs().getInt(KEY_OFF_VERSION, 0) >= CARD_VERSION;
    }

    /** Bu sürüm için kart kaç oturumda gösterildi. */
    public static int shownCount() {
        final SharedPreferences p = prefs();
        return p.getInt(KEY_COUNT_VERSION, 0) == CARD_VERSION ? p.getInt(KEY_COUNT, 0) : 0;
    }

    /** Kart şu an gösterilecekse "Bir daha gösterme" düğmesi de olsun mu (3. gösterim ve sonrası). */
    public static boolean shouldOfferOptOut() {
        return shownCount() >= OPT_OUT_AFTER_SHOWS;
    }

    /** Yenilikler bildirimi bu oturumda henüz gösterilmedi ve kullanıcı kapatmadıysa true (Telegram'ın kendi ilk-açılış ipucu bu sırada araya girmesin diye). */
    public static boolean isCardPending() {
        return !cardShownThisProcess && !isOptedOut();
    }

    /** Yalnızca hata ayıklama derlemesindeki satırlar için. */
    public static void debugReset() {
        prefs().edit().remove(KEY_OFF_VERSION).remove(KEY_COUNT_VERSION).remove(KEY_COUNT).remove(KEY_STORIES_NUDGE_DONE).apply();
        cardShownThisProcess = false;
        cardScheduled = false;
        nudgeScheduled = false;
    }

    /** Yalnızca hata ayıklama derlemesi: bir sonraki kart "3. gösterim" gibi (bir daha gösterme düğmeli) çıksın. */
    public static void debugMakeNextCardThird() {
        prefs().edit().remove(KEY_OFF_VERSION).putInt(KEY_COUNT_VERSION, CARD_VERSION).putInt(KEY_COUNT, OPT_OUT_AFTER_SHOWS).apply();
        cardShownThisProcess = false;
        cardScheduled = false;
    }

    public static boolean shouldShowCard() {
        return !cardScheduled && isCardPending();
    }

    public static void markCardScheduled(boolean scheduled) {
        cardScheduled = scheduled;
    }

    public static void markCardShown() {
        final int count = shownCount() + 1;
        prefs().edit().putInt(KEY_COUNT_VERSION, CARD_VERSION).putInt(KEY_COUNT, count).apply();
        cardShownThisProcess = true;
        cardScheduled = false;
    }

    /** Kullanıcı "Bir daha gösterme" dedi: bu sürümün kartı bir daha çıkmaz (yeni sürümde yeni özellik olursa CARD_VERSION artınca yeniden çıkar). */
    public static void optOut() {
        prefs().edit().putInt(KEY_OFF_VERSION, CARD_VERSION).apply();
    }

    /** Hikâyeler önerisi: Yenilikler bildirimi daha önceki bir oturumda gösterilmişse, bir kez ve yalnız şerit görünürken. */
    public static boolean shouldNudgeStories() {
        final int shownBefore = shownCount() - (cardShownThisProcess ? 1 : 0);
        return !nudgeScheduled
                && shownBefore >= 1
                && !prefs().getBoolean(KEY_STORIES_NUDGE_DONE, false)
                && !CometgramSettings.hideStories();
    }

    public static void markNudgeScheduled(boolean scheduled) {
        nudgeScheduled = scheduled;
    }

    public static void markStoriesNudgeDone() {
        prefs().edit().putBoolean(KEY_STORIES_NUDGE_DONE, true).apply();
        nudgeScheduled = false;
    }
}
