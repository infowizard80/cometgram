package org.telegram.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;
import android.view.View;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.CometgramAnalytics;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * wizardsoft: B25 - Güven panosu.
 *
 * Kural: Bu ekranda yalnız ya (a) çalışan uygulamadan o anda okunan bir değer (paket adı, sürüm, imza, bildirilen
 * izinler, analiz anahtarının durumu) ya da (b) kodda doğrulanmış bir olgu gösterilir. Hiçbir şey sunucudan çekilmez,
 * hiçbir veri dışarı gönderilmez.
 */
public class CometgramTrustActivity extends UniversalFragment {

    private static final int ID_PACKAGE = 10;
    private static final int ID_VERSION = 11;
    private static final int ID_SIGNATURE = 12;
    private static final int ID_SOURCE = 13;
    private static final int ID_ANALYTICS = 14;
    private static final int ID_PERM_BASE = 100;
    private static final int ID_ABSENT_BASE = 200;

    /** Bir izin grubu: bildirilen izin adları, başlık ve "neden" metni. */
    private static final class PermInfo {
        final String[] names;
        final int label;
        final int reason;

        PermInfo(int label, int reason, String... names) {
            this.names = names;
            this.label = label;
            this.reason = reason;
        }
    }

    private static final PermInfo[] PERMS = new PermInfo[]{
            new PermInfo(R.string.CometgramTrustPermInternet, R.string.CometgramTrustPermInternetWhy, "android.permission.INTERNET"),
            new PermInfo(R.string.CometgramTrustPermCamera, R.string.CometgramTrustPermCameraWhy, "android.permission.CAMERA"),
            new PermInfo(R.string.CometgramTrustPermMic, R.string.CometgramTrustPermMicWhy, "android.permission.RECORD_AUDIO"),
            new PermInfo(R.string.CometgramTrustPermContacts, R.string.CometgramTrustPermContactsWhy, "android.permission.READ_CONTACTS", "android.permission.WRITE_CONTACTS"),
            new PermInfo(R.string.CometgramTrustPermMedia, R.string.CometgramTrustPermMediaWhy, "android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO", "android.permission.READ_MEDIA_AUDIO", "android.permission.READ_EXTERNAL_STORAGE"),
            new PermInfo(R.string.CometgramTrustPermLocation, R.string.CometgramTrustPermLocationWhy, "android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION"),
            new PermInfo(R.string.CometgramTrustPermNotifications, R.string.CometgramTrustPermNotificationsWhy, "android.permission.POST_NOTIFICATIONS"),
            new PermInfo(R.string.CometgramTrustPermPhone, R.string.CometgramTrustPermPhoneWhy, "android.permission.READ_PHONE_STATE", "android.permission.READ_PHONE_NUMBERS"),
            new PermInfo(R.string.CometgramTrustPermBluetooth, R.string.CometgramTrustPermBluetoothWhy, "android.permission.BLUETOOTH_CONNECT", "android.permission.BLUETOOTH"),
            new PermInfo(R.string.CometgramTrustPermOverlay, R.string.CometgramTrustPermOverlayWhy, "android.permission.SYSTEM_ALERT_WINDOW"),
            new PermInfo(R.string.CometgramTrustPermBiometric, R.string.CometgramTrustPermBiometricWhy, "android.permission.USE_BIOMETRIC", "android.permission.USE_FINGERPRINT"),
    };

    /** Bu uygulamada OLMAMASI beklenen izinler; durum her açılışta kurulu uygulamadan okunur. */
    private static final class AbsentInfo {
        final String[] names;
        final int label;

        AbsentInfo(int label, String... names) {
            this.names = names;
            this.label = label;
        }
    }

    private static final AbsentInfo[] ABSENT = new AbsentInfo[]{
            new AbsentInfo(R.string.CometgramTrustAbsentInstall, "android.permission.REQUEST_INSTALL_PACKAGES"),
            new AbsentInfo(R.string.CometgramTrustAbsentCallLog, "android.permission.READ_CALL_LOG"),
            new AbsentInfo(R.string.CometgramTrustAbsentSms, "android.permission.READ_SMS", "android.permission.RECEIVE_SMS", "android.permission.SEND_SMS"),
            new AbsentInfo(R.string.CometgramTrustAbsentLocation, "android.permission.ACCESS_BACKGROUND_LOCATION"),
            new AbsentInfo(R.string.CometgramTrustAbsentAdId, "com.google.android.gms.permission.AD_ID"),
    };

    private String signatureFull;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public android.view.View createView(Context context) {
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
        return getString(R.string.CometgramTrust);
    }

    // --- okunan değerler -------------------------------------------------------------------------------------

    private static PackageInfo packageInfo(int flags) {
        try {
            final Context context = ApplicationLoader.applicationContext;
            return context.getPackageManager().getPackageInfo(context.getPackageName(), flags);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static String versionText() {
        final PackageInfo info = packageInfo(0);
        if (info == null) {
            return "?";
        }
        final long code = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        return info.versionName + " (" + code + ")";
    }

    /** Kurulu uygulamanın imza sertifikasının SHA-256 değeri (iki nokta üst üste ile ayrılmış, büyük harf). */
    private static String signatureSha256() {
        try {
            final Signature[] signatures;
            if (Build.VERSION.SDK_INT >= 28) {
                final PackageInfo info = packageInfo(PackageManager.GET_SIGNING_CERTIFICATES);
                final SigningInfo signingInfo = info == null ? null : info.signingInfo;
                signatures = signingInfo == null ? null : signingInfo.getApkContentsSigners();
            } else {
                final PackageInfo info = packageInfo(PackageManager.GET_SIGNATURES);
                signatures = info == null ? null : info.signatures;
            }
            if (signatures == null || signatures.length == 0) {
                return null;
            }
            final byte[] digest = MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray());
            final StringBuilder sb = new StringBuilder();
            for (int i = 0; i < digest.length; i++) {
                if (i > 0) {
                    sb.append(':');
                }
                sb.append(String.format(Locale.US, "%02X", digest[i]));
            }
            return sb.toString();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static Set<String> requestedPermissions() {
        final PackageInfo info = packageInfo(PackageManager.GET_PERMISSIONS);
        final Set<String> set = new HashSet<>();
        if (info != null && info.requestedPermissions != null) {
            set.addAll(Arrays.asList(info.requestedPermissions));
        }
        return set;
    }

    /** İznin bu Android sürümünde anlamı var mı? (yoksa "verilmedi" diye yanıltmamak için sayılmaz) */
    private static boolean appliesOnThisDevice(String permission) {
        final int sdk = Build.VERSION.SDK_INT;
        switch (permission) {
            case "android.permission.READ_MEDIA_IMAGES":
            case "android.permission.READ_MEDIA_VIDEO":
            case "android.permission.READ_MEDIA_AUDIO":
            case "android.permission.POST_NOTIFICATIONS":
                return sdk >= 33;
            case "android.permission.READ_EXTERNAL_STORAGE":
                return sdk <= 32;
            case "android.permission.BLUETOOTH_CONNECT":
                return sdk >= 31;
            case "android.permission.BLUETOOTH":
                return sdk <= 30;
            case "android.permission.READ_PHONE_NUMBERS":
                return sdk >= 26;
            default:
                return true;
        }
    }

    private static boolean isGranted(String permission) {
        try {
            return ApplicationLoader.applicationContext.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable e) {
            return false;
        }
    }

    // --- liste -----------------------------------------------------------------------------------------------

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        final Context context = ApplicationLoader.applicationContext;

        // 1) Bu uygulama
        items.add(UItem.asHeader(getString(R.string.CometgramTrustApp)));
        items.add(UItem.asButton(ID_PACKAGE, getString(R.string.CometgramTrustPackage), context.getPackageName()));
        items.add(UItem.asButton(ID_VERSION, getString(R.string.CometgramTrustVersion), versionText()));
        if (signatureFull == null) {
            signatureFull = signatureSha256();
        }
        if (signatureFull != null) {
            final String shortSig = signatureFull.substring(0, 11) + "..." + signatureFull.substring(signatureFull.length() - 5);
            items.add(UItem.asButton(ID_SIGNATURE, getString(R.string.CometgramTrustSignature), shortSig));
            items.add(UItem.asShadow(getString(R.string.CometgramTrustSignatureInfo) + "\n\n" + signatureFull));
        } else {
            items.add(UItem.asShadow(getString(R.string.CometgramTrustSignatureUnavailable)));
        }
        items.add(UItem.asButton(ID_SOURCE, getString(R.string.CometgramTrustSource), "GPL v2"));
        items.add(UItem.asShadow(getString(R.string.CometgramTrustAbout)));

        // 2) Verilerin nereye gider
        items.add(UItem.asHeader(getString(R.string.CometgramTrustData)));
        items.add(UItem.asShadow(getString(R.string.CometgramTrustFlowTelegram)));
        items.add(UItem.asShadow(getString(R.string.CometgramTrustFlowGoogle)));
        items.add(UItem.asButton(ID_ANALYTICS, getString(R.string.CometgramAnalytics),
                getString(CometgramAnalytics.isEnabled() ? R.string.CometgramTrustOn : R.string.CometgramTrustOff)));
        items.add(UItem.asShadow(getString(R.string.CometgramAnalyticsInfo) + "\n\n" + getString(R.string.CometgramTrustFlowLinks)));

        // 3) Kullandığı izinler (kurulu uygulamadan okunur)
        final Set<String> requested = requestedPermissions();
        items.add(UItem.asHeader(getString(R.string.CometgramTrustPermissions)));
        for (int i = 0; i < PERMS.length; i++) {
            final PermInfo info = PERMS[i];
            int total = 0;
            int granted = 0;
            for (String name : info.names) {
                if (requested.contains(name) && appliesOnThisDevice(name)) {
                    total++;
                    if (isGranted(name)) {
                        granted++;
                    }
                }
            }
            if (total == 0) {
                continue;
            }
            final int state = granted == total ? R.string.CometgramTrustGranted : (granted == 0 ? R.string.CometgramTrustNotGranted : R.string.CometgramTrustPartly);
            items.add(UItem.asButton(ID_PERM_BASE + i, getString(info.label), getString(state)));
        }
        items.add(UItem.asShadow(String.format(Locale.getDefault(), getString(R.string.CometgramTrustPermissionsInfo), requested.size())));

        // 4) Bu uygulamada olmayan izinler
        items.add(UItem.asHeader(getString(R.string.CometgramTrustAbsentHeader)));
        for (int i = 0; i < ABSENT.length; i++) {
            boolean present = false;
            for (String name : ABSENT[i].names) {
                if (requested.contains(name)) {
                    present = true;
                    break;
                }
            }
            items.add(UItem.asButton(ID_ABSENT_BASE + i, getString(ABSENT[i].label), getString(present ? R.string.CometgramTrustAbsentPresent : R.string.CometgramTrustAbsentNone)));
        }
        items.add(UItem.asShadow(getString(R.string.CometgramTrustAbsentInfo)));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_SIGNATURE) {
            if (signatureFull != null) {
                AndroidUtilities.addToClipboard(signatureFull);
                if (getParentActivity() != null) {
                    Toast.makeText(getParentActivity(), getString(R.string.CometgramTrustCopied), Toast.LENGTH_SHORT).show();
                }
            }
        } else if (item.id == ID_SOURCE) {
            if (getParentActivity() != null) {
                Browser.openUrl(getParentActivity(), getString(R.string.CometgramTrustSourceUrl));
            }
        } else if (item.id == ID_ANALYTICS) {
            presentFragment(new PrivacySettingsActivity());
        } else if (item.id >= ID_PERM_BASE && item.id < ID_PERM_BASE + PERMS.length) {
            final PermInfo info = PERMS[item.id - ID_PERM_BASE];
            if (getParentActivity() != null) {
                final AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
                builder.setTitle(getString(info.label));
                builder.setMessage(getString(info.reason));
                builder.setPositiveButton(getString(R.string.OK), null);
                showDialog(builder.create());
            }
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
