package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;

/**
 * wizardsoft: B35 - sık gönderilen metinler için cihazda saklanan şablon listesi.
 * Şablonlar yalnız bu cihazdaki "cometgram_prefs" dosyasında durur; hiçbir yere gönderilmez, mesaj kutusuna kullanıcı
 * dokununca eklenir (kendiliğinden gönderim yok).
 */
public class CometgramTemplates {

    public static final int MAX_COUNT = 30;
    public static final int MAX_LENGTH = 1000;
    private static final String KEY = "cg_templates";

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("cometgram_prefs", Context.MODE_PRIVATE);
    }

    public static ArrayList<String> list() {
        final ArrayList<String> result = new ArrayList<>();
        try {
            final JSONArray array = new JSONArray(prefs().getString(KEY, "[]"));
            for (int i = 0; i < array.length() && result.size() < MAX_COUNT; i++) {
                final String text = array.optString(i, "").trim();
                if (!text.isEmpty()) {
                    result.add(text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) : text);
                }
            }
        } catch (Exception ignore) {
        }
        return result;
    }

    private static void save(ArrayList<String> list) {
        final JSONArray array = new JSONArray();
        for (String text : list) {
            array.put(text);
        }
        prefs().edit().putString(KEY, array.toString()).apply();
    }

    /** Yeni şablon ekler; boş, yinelenen ya da sınır aşıldıysa false döner. */
    public static boolean add(String text) {
        final String clean = clean(text);
        final ArrayList<String> list = list();
        if (clean.isEmpty() || list.size() >= MAX_COUNT || list.contains(clean)) {
            return false;
        }
        list.add(clean);
        save(list);
        return true;
    }

    /** Listeyi topluca değiştirir (yedekten geri yükleme): boşlar ve yinelenenler atılır, en fazla MAX_COUNT tutulur. */
    public static void replaceAll(java.util.List<String> texts) {
        final ArrayList<String> list = new ArrayList<>();
        if (texts != null) {
            for (String text : texts) {
                final String clean = clean(text);
                if (!clean.isEmpty() && !list.contains(clean) && list.size() < MAX_COUNT) {
                    list.add(clean);
                }
            }
        }
        save(list);
    }

    /** Şablonu günceller; metin boşaltılırsa şablon silinir. */
    public static void update(int index, String text) {
        final ArrayList<String> list = list();
        if (index < 0 || index >= list.size()) {
            return;
        }
        final String clean = clean(text);
        if (clean.isEmpty()) {
            list.remove(index);
        } else {
            list.set(index, clean);
        }
        save(list);
    }

    public static void remove(int index) {
        final ArrayList<String> list = list();
        if (index >= 0 && index < list.size()) {
            list.remove(index);
            save(list);
        }
    }

    /** Listede tek satır gösterim: boşluk/satır sonları tek boşluğa iner, uzunsa kısaltılır. */
    public static String preview(String text) {
        final String flat = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        return flat.length() > 60 ? flat.substring(0, 60) + "\u2026" : flat;
    }

    private static String clean(String text) {
        final String trimmed = text == null ? "" : text.trim();
        return trimmed.length() > MAX_LENGTH ? trimmed.substring(0, MAX_LENGTH) : trimmed;
    }
}
