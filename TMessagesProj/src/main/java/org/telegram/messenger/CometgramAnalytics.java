package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.telephony.TelephonyManager;

import com.google.firebase.analytics.FirebaseAnalytics;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * wizardsoft: Anonim kullanim istatistikleri (Google Analytics for Firebase).
 *
 * Kurallar:
 * - Mesaj icerigi, telefon numarasi, kullanici adi, kisiler, dosyalar ASLA gonderilmez. Yalnizca GA4'un otomatik
 *   olaylari (acilis, oturum, ulke, cihaz turu) ve asagidaki birkac sayac olayi gonderilir.
 * - Reklam kimligi ve reklam amacli veri kapali (manifestte AD_ID izni de kaldirildi).
 * - AB/EEA/Ingiltere/Isvicre sinyali varsa (SIM, sebeke veya dil bolgesi) varsayilan KAPALI; digerlerinde ACIK.
 *   Kullanici Gizlilik ve Guvenlik'ten istedigi an degistirir; secim kalicidir.
 */
public class CometgramAnalytics {

    private static final String PREFS = "cometgram_prefs";
    private static final String KEY_ENABLED = "analytics_enabled";

    private static final Set<String> CONSENT_REGIONS = new HashSet<>(Arrays.asList(
            // AB uyeleri
            "AT", "BE", "BG", "HR", "CY", "CZ", "DK", "EE", "FI", "FR", "DE", "GR", "HU", "IE", "IT", "LV", "LT",
            "LU", "MT", "NL", "PL", "PT", "RO", "SK", "SI", "ES", "SE",
            // Fransa'nin denizasiri bolgeleri
            "GP", "MQ", "GF", "RE", "YT",
            // EEA
            "IS", "LI", "NO",
            // Ingiltere, Isvicre
            "GB", "CH"
    ));

    private static Context appContext;

    private static Context context() {
        return appContext != null ? appContext : ApplicationLoader.applicationContext;
    }

    private static SharedPreferences prefs() {
        return context().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Application.onCreate'ten cagrilir. */
    public static void init(Context context) {
        appContext = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        apply(isEnabled());
    }

    /** Kullanici secimi varsa o; yoksa bolgeye gore varsayilan. */
    public static boolean isEnabled() {
        try {
            SharedPreferences p = prefs();
            if (p.contains(KEY_ENABLED)) {
                return p.getBoolean(KEY_ENABLED, false);
            }
            return !isConsentRegion();
        } catch (Throwable e) {
            return false;
        }
    }

    public static void setEnabled(boolean enabled) {
        try {
            prefs().edit().putBoolean(KEY_ENABLED, enabled).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
        apply(enabled);
    }

    /** Giris sonucu: method = "code" | "qr". */
    public static void logLogin(String method, boolean ok) {
        log("cg_login", method, ok ? "ok" : "fail");
    }

    /** QR ile giris ekrani acildi. */
    public static void logQrStart() {
        log("cg_qr_start", "qr", null);
    }

    private static void log(String name, String method, String result) {
        if (!isEnabled()) {
            return;
        }
        try {
            Bundle b = new Bundle();
            b.putString("method", method);
            if (result != null) {
                b.putString("result", result);
            }
            FirebaseAnalytics.getInstance(context()).logEvent(name, b);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void apply(boolean enabled) {
        try {
            FirebaseAnalytics fa = FirebaseAnalytics.getInstance(context());
            Map<FirebaseAnalytics.ConsentType, FirebaseAnalytics.ConsentStatus> consent = new EnumMap<>(FirebaseAnalytics.ConsentType.class);
            consent.put(FirebaseAnalytics.ConsentType.ANALYTICS_STORAGE, enabled ? FirebaseAnalytics.ConsentStatus.GRANTED : FirebaseAnalytics.ConsentStatus.DENIED);
            consent.put(FirebaseAnalytics.ConsentType.AD_STORAGE, FirebaseAnalytics.ConsentStatus.DENIED);
            consent.put(FirebaseAnalytics.ConsentType.AD_USER_DATA, FirebaseAnalytics.ConsentStatus.DENIED);
            consent.put(FirebaseAnalytics.ConsentType.AD_PERSONALIZATION, FirebaseAnalytics.ConsentStatus.DENIED);
            fa.setConsent(consent);
            fa.setAnalyticsCollectionEnabled(enabled);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** Temkinli: herhangi bir sinyal listedeyse veya hic sinyal yoksa true (varsayilan kapali). */
    private static boolean isConsentRegion() {
        boolean anySignal = false;
        try {
            TelephonyManager tm = (TelephonyManager) context().getSystemService(Context.TELEPHONY_SERVICE);
            if (tm != null) {
                String sim = tm.getSimCountryIso();
                String net = tm.getNetworkCountryIso();
                if (sim != null && !sim.isEmpty()) {
                    anySignal = true;
                    if (CONSENT_REGIONS.contains(sim.toUpperCase(Locale.ROOT))) return true;
                }
                if (net != null && !net.isEmpty()) {
                    anySignal = true;
                    if (CONSENT_REGIONS.contains(net.toUpperCase(Locale.ROOT))) return true;
                }
            }
        } catch (Throwable ignore) {
        }
        String loc = Locale.getDefault().getCountry();
        if (loc != null && !loc.isEmpty()) {
            anySignal = true;
            if (CONSENT_REGIONS.contains(loc.toUpperCase(Locale.ROOT))) return true;
        }
        return !anySignal;
    }
}
