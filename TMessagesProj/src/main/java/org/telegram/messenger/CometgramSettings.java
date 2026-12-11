package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * wizardsoft: Cometgram'a özel ayarlar.
 *
 * Kurallar:
 * - Hepsi cihazda, "cometgram_prefs" dosyasında (CometgramAnalytics ile aynı dosya) saklanır; ayarların kendisi sunucuya gitmez.
 *   (Tek istisna: KEY_UNKNOWN_DM_FILTER açıkken Telegram'ın normal "arşivle" ve "sessize al" işlemleri kullanılır.)
 * - Her anahtar varsayılan olarak KAPALI: güncellemeden sonra kimsenin gördüğü bir şey kendiliğinden değişmez.
 * - Hesaptan bağımsızdır (tüm hesaplar için geçerli).
 */
public class CometgramSettings {

    private static final String PREFS = "cometgram_prefs";

    /** Mesaj yazma alanındaki yapay zekâ düğmesini gizler. */
    public static final String KEY_HIDE_AI_BUTTON = "cg_hide_ai_button";
    /** Sohbet listesinin üstündeki Hikâyeler şeridini gizler (hikâyeler Telegram'da durur, yalnız şerit görünmez). */
    public static final String KEY_HIDE_STORIES = "cg_hide_stories";
    /** "Night" temasının koyu gri yüzeylerini saf siyaha çeker (AMOLED). Tema yeniden uygulanınca (uygulama açılışı) geçerli olur. */
    public static final String KEY_AMOLED = "cg_amoled";
    /** Rehberde olmayan kişilerin yeni sohbetlerini arşivler ve sessize alır (bkz. CometgramUnknownChats). */
    public static final String KEY_UNKNOWN_DM_FILTER = "cg_unknown_dm_filter";
    /** Panelden sticker'a dokununca göndermeden önce onay ister (kazara gönderimi önler). */
    public static final String KEY_CONFIRM_STICKER = "cg_confirm_sticker";
    /** Panelden GIF'e dokununca göndermeden önce onay ister. */
    public static final String KEY_CONFIRM_GIF = "cg_confirm_gif";
    /** Dosya olarak gönderilen fotoğraflardan (JPEG/PNG/WebP) konum, kamera ve zaman bilgisini siler (bkz. CometgramPrivacy). */
    public static final String KEY_STRIP_EXIF = "cg_strip_exif";
    /** Yuvarlak video mesaj kaydı arka kamerayla başlar (ön kameraya geçiş düğmesi yine çalışır). */
    public static final String KEY_VIDEO_MSG_BACK_CAMERA = "cg_video_msg_back_camera";
    /** Videolar gönderilirken varsayılan kalite düzeyi Telegram'ın sunduğu en yüksek düzey olur (kullanıcı yine düşürebilir). */
    public static final String KEY_VIDEO_BEST_QUALITY = "cg_video_best_quality";
    /** Ayarlar sayfasındaki başlıkta (avatar altı) telefon numarası gizlenir; yalnızca @kullanıcı adı görünür. */
    public static final String KEY_HIDE_PHONE = "cg_hide_phone";
    /** Bir kişiyle sesli/görüntülü arama başlamadan önce onay ister (kazara aramayı önler). Grup aramalarını ve gelen aramaları etkilemez. */
    public static final String KEY_CONFIRM_CALL = "cg_confirm_call";

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean get(String key) {
        return prefs().getBoolean(key, false);
    }

    public static void set(String key, boolean value) {
        prefs().edit().putBoolean(key, value).apply();
    }

    public static boolean toggle(String key) {
        final boolean value = !get(key);
        set(key, value);
        return value;
    }

    public static boolean hideAiButton() {
        return get(KEY_HIDE_AI_BUTTON);
    }

    public static boolean hideStories() {
        return get(KEY_HIDE_STORIES);
    }

    public static boolean amoled() {
        return get(KEY_AMOLED);
    }

    public static boolean confirmSticker() {
        return get(KEY_CONFIRM_STICKER);
    }

    public static boolean confirmGif() {
        return get(KEY_CONFIRM_GIF);
    }

    public static boolean confirmCall() {
        return get(KEY_CONFIRM_CALL);
    }

    public static boolean stripExif() {
        return get(KEY_STRIP_EXIF);
    }

    public static boolean videoMessageBackCamera() {
        return get(KEY_VIDEO_MSG_BACK_CAMERA);
    }

    public static boolean videoBestQuality() {
        return get(KEY_VIDEO_BEST_QUALITY);
    }

    public static boolean hidePhone() {
        return get(KEY_HIDE_PHONE);
    }

    /** Mesaj menüsünde gizlenen öğe grupları (bkz. CometgramMessageMenu): her grup için ayrı anahtar, varsayılan görünür. */
    private static final String KEY_MENU_HIDE_PREFIX = "cg_menu_hide_";

    /** Bildirimde gizlenecek sözcükler (virgül veya satır başıyla ayrılmış ham metin). Boş = özellik kapalı. */
    private static final String KEY_NOTIF_WORDS = "cg_notif_words";
    private static String notifWordsCacheRaw;
    private static String[] notifWordsCache = new String[0];

    public static boolean menuHidden(int group) {
        return get(KEY_MENU_HIDE_PREFIX + group);
    }

    public static boolean toggleMenuHidden(int group) {
        return toggle(KEY_MENU_HIDE_PREFIX + group);
    }

    public static String notifWordsRaw() {
        return prefs().getString(KEY_NOTIF_WORDS, "");
    }

    public static void setNotifWordsRaw(String raw) {
        prefs().edit().putString(KEY_NOTIF_WORDS, raw == null ? "" : raw.trim()).apply();
    }

    /** Ayrıştırılmış, küçük harfe çevrilmiş, tekrarsız sözcükler. */
    public static synchronized String[] notifWords() {
        final String raw = notifWordsRaw();
        if (!raw.equals(notifWordsCacheRaw)) {
            final java.util.ArrayList<String> list = new java.util.ArrayList<>();
            for (String part : raw.split("[,\\n]")) {
                final String word = part.trim().toLowerCase(java.util.Locale.ROOT);
                if (!word.isEmpty() && !list.contains(word)) {
                    list.add(word);
                }
            }
            notifWordsCache = list.toArray(new String[0]);
            notifWordsCacheRaw = raw;
        }
        return notifWordsCache;
    }

    /**
     * Bu mesajın BİLDİRİMİ kullanıcının sözcüklerinden birini içerdiği için gösterilmesin mi?
     * Yalnız bildirimi etkiler: mesaj gelir, sohbette okunmamış kalır, hiçbir şey okundu işaretlenmez/silinmez.
     * Giden mesajlara ve Telegram'ın kendi hesabından (777000: giriş kodları) gelenlere asla uygulanmaz.
     */
    public static boolean notifWordsMuted(MessageObject message) {
        if (message == null || message.messageOwner == null || message.isStoryPush || message.isOauthPush || message.isOutOwner()) {
            return false;
        }
        if (message.getDialogId() == 777000L) {
            return false;
        }
        final String[] words = notifWords();
        if (words.length == 0) {
            return false;
        }
        CharSequence text = message.messageOwner.message;
        if (android.text.TextUtils.isEmpty(text)) {
            text = message.messageText;
        }
        if (android.text.TextUtils.isEmpty(text)) {
            return false;
        }
        final String lower = text.toString().toLowerCase(java.util.Locale.ROOT);
        for (String word : words) {
            if (lower.contains(word)) {
                return true;
            }
        }
        return false;
    }

    /** Saf siyaha çekilen "Night" yüzey anahtarları (attheme dosyasındaki adlar). Metin ve vurgu renklerine dokunulmaz. */
    private static final java.util.Set<String> AMOLED_BLACK_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
            "windowBackgroundWhite", "actionBarDefault", "actionBarDefaultArchived", "actionBarActionModeDefault",
            "actionBarActionModeDefaultTop", "chats_menuBackground", "dialogBackground", "chat_wallpaper",
            "chat_messagePanelBackground", "chat_emojiPanelBackground", "graySection", "chat_topPanelBackground",
            "inappPlayerBackground", "chat_compact_fadeEdge", "player_background"
    ));

    /**
     * "Night" temasının (night.attheme) renklerini yüklerken çağrılır: AMOLED açıksa yüzey renklerini siyaha, ayırıcı
     * çizgiyi çok hafif griye çevirir; kapalıysa rengi olduğu gibi döndürür.
     */
    public static int amoledColor(String key, int color) {
        if (!amoled()) {
            return color;
        }
        if (AMOLED_BLACK_KEYS.contains(key)) {
            return 0xFF000000;
        }
        if ("divider".equals(key)) {
            return 0xFF1A1A1A;
        }
        return color;
    }
}
