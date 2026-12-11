package org.telegram.messenger;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.CometgramMessageMenu;

import java.util.ArrayList;

/**
 * wizardsoft: B12 - Cometgram ayarlarını küçük bir JSON dosyasına yedekler / dosyadan geri yükler.
 *
 * Yedeğe YALNIZ burada sayılan ayarlar girer (beyaz liste): açma/kapama anahtarları, mesaj menüsünde gizlenenler,
 * sessize alınan sözcükler, mesaj şablonları, foto HD ve sistem emojisi. Sohbetler, mesajlar, kilitli sohbet listesi,
 * hesap bilgisi ve anahtarlar yedeğe girmez. Dosyanın konumunu kullanıcı seçer (sistem dosya seçicisi); izin gerekmez.
 * Geri yüklemede de yalnız bu beyaz listedeki, doğru türdeki değerler uygulanır.
 */
public class CometgramBackup {

    public static final int FORMAT = 1;
    public static final int MAX_BYTES = 64 * 1024;
    public static final String FILE_NAME = "cometgram-settings.json";
    private static final String TYPE = "cometgram-settings";

    private static final String[] BOOL_KEYS = {
            CometgramSettings.KEY_HIDE_AI_BUTTON,
            CometgramSettings.KEY_HIDE_STORIES,
            CometgramSettings.KEY_AMOLED,
            CometgramSettings.KEY_UNKNOWN_DM_FILTER,
            CometgramSettings.KEY_CONFIRM_STICKER,
            CometgramSettings.KEY_CONFIRM_GIF,
            CometgramSettings.KEY_STRIP_EXIF,
            CometgramSettings.KEY_VIDEO_MSG_BACK_CAMERA,
            CometgramSettings.KEY_VIDEO_BEST_QUALITY,
            CometgramSettings.KEY_HIDE_PHONE,
            CometgramSettings.KEY_CONFIRM_CALL,
    };

    /** Yedek dosyasının metni; oluşturulamazsa null. */
    public static String export() {
        try {
            final JSONObject root = new JSONObject();
            root.put("type", TYPE);
            root.put("format", FORMAT);
            root.put("app", ApplicationLoader.applicationContext.getPackageName());
            final JSONObject flags = new JSONObject();
            for (String key : BOOL_KEYS) {
                flags.put(key, CometgramSettings.get(key));
            }
            root.put("flags", flags);
            final JSONArray hidden = new JSONArray();
            for (int group : CometgramMessageMenu.GROUPS) {
                if (CometgramSettings.menuHidden(group)) {
                    hidden.put(group);
                }
            }
            root.put("menuHidden", hidden);
            root.put("notifWords", CometgramSettings.notifWordsRaw());
            final JSONArray templates = new JSONArray();
            for (String text : CometgramTemplates.list()) {
                templates.put(text);
            }
            root.put("templates", templates);
            final JSONObject main = new JSONObject();
            main.put("photoHighQuality", SharedConfig.photoHighQualityDefault);
            main.put("systemEmoji", SharedConfig.useSystemEmoji);
            root.put("main", main);
            return root.toString(2);
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    /** Dosyanın geçerli bir Cometgram ayar yedeği olup olmadığı (hiçbir şeyi uygulamaz). */
    public static boolean isValid(String json) {
        try {
            final JSONObject root = new JSONObject(json);
            final int format = root.optInt("format", 0);
            return TYPE.equals(root.optString("type")) && format >= 1 && format <= FORMAT;
        } catch (Exception e) {
            return false;
        }
    }

    /** Yedeği uygular. @return uygulanan bölüm sayısı; dosya geçerli değilse -1. */
    public static int restore(String json) {
        if (!isValid(json)) {
            return -1;
        }
        final JSONObject root;
        try {
            root = new JSONObject(json);
        } catch (Exception e) {
            return -1;
        }
        int applied = 0;
        final JSONObject flags = root.optJSONObject("flags");
        if (flags != null) {
            for (String key : BOOL_KEYS) {
                final Object value = flags.opt(key);
                if (value instanceof Boolean) {
                    CometgramSettings.set(key, (Boolean) value);
                    applied++;
                }
            }
        }
        final JSONArray hidden = root.optJSONArray("menuHidden");
        if (hidden != null) {
            for (int group : CometgramMessageMenu.GROUPS) {
                boolean want = false;
                for (int i = 0; i < hidden.length(); i++) {
                    if (hidden.optInt(i, -1) == group) {
                        want = true;
                        break;
                    }
                }
                if (CometgramSettings.menuHidden(group) != want) {
                    CometgramSettings.toggleMenuHidden(group);
                }
            }
            applied++;
        }
        if (root.has("notifWords")) {
            final String words = root.optString("notifWords", "");
            CometgramSettings.setNotifWordsRaw(words.length() > 600 ? words.substring(0, 600) : words);
            applied++;
        }
        final JSONArray templates = root.optJSONArray("templates");
        if (templates != null) {
            final ArrayList<String> list = new ArrayList<>();
            for (int i = 0; i < templates.length(); i++) {
                list.add(templates.optString(i, ""));
            }
            CometgramTemplates.replaceAll(list);
            applied++;
        }
        final JSONObject main = root.optJSONObject("main");
        if (main != null) {
            final Object hd = main.opt("photoHighQuality");
            if (hd instanceof Boolean) {
                if ((Boolean) hd != SharedConfig.photoHighQualityDefault) {
                    SharedConfig.togglePhotoHighQualityDefault();
                }
                applied++;
            }
            final Object emoji = main.opt("systemEmoji");
            if (emoji instanceof Boolean) {
                if ((Boolean) emoji != SharedConfig.useSystemEmoji) {
                    SharedConfig.toggleSystemEmoji();
                }
                applied++;
            }
        }
        return applied;
    }
}
