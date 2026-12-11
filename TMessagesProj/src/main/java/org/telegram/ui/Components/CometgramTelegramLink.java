package org.telegram.ui.Components;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;

import org.telegram.messenger.FileLog;

/**
 * wizardsoft: Giriş yardımında "Telegram'ı aç / indir".
 * Resmî Telegram uygulaması kuruluysa açılır; değilse Google Play'deki sayfası açılır.
 * Uygulama hiçbir şey indirmez veya kurmaz (yalnızca Play mağaza sayfasına yönlendirir).
 * Paket görünürlüğü için manifestteki &lt;queries&gt; kullanılır; QUERY_ALL_PACKAGES izni YOKTUR.
 */
public class CometgramTelegramLink {

    private static final String[] PACKAGES = {"org.telegram.messenger", "org.telegram.messenger.web"};
    private static final String PLAY_PACKAGE = "org.telegram.messenger";

    private CometgramTelegramLink() {
    }

    private static Intent launchIntent(Context context) {
        PackageManager pm = context.getPackageManager();
        for (String pkg : PACKAGES) {
            try {
                Intent intent = pm.getLaunchIntentForPackage(pkg);
                if (intent != null) {
                    return intent;
                }
            } catch (Throwable ignore) {
            }
        }
        return null;
    }

    public static boolean isInstalled(Context context) {
        return context != null && launchIntent(context) != null;
    }

    public static void openOrGet(Context context) {
        if (context == null) {
            return;
        }
        try {
            Intent intent = launchIntent(context);
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
                return;
            }
            try {
                Intent market = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + PLAY_PACKAGE));
                market.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(market);
            } catch (ActivityNotFoundException e) {
                Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + PLAY_PACKAGE));
                web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(web);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }
}
