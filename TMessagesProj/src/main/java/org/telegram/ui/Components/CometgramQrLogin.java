/*
 * Cometgram (wizardsoft): QR kodla giriş.
 *
 * 2026'dan beri Telegram, resmî olmayan istemcilere giriş kodunu çoğu zaman hiç göndermiyor
 * (auth.sendCode -> sentCodeTypeApp döner, kod hiçbir cihaza ulaşmaz). QR ile girişte kod gerekmez:
 * Cometgram bir giriş belirteci (auth.exportLoginToken) alır ve QR olarak gösterir; kullanıcı başka bir
 * cihazdaki resmî Telegram'da Ayarlar > Cihazlar > "Masaüstü cihaz bağla" ile okutur.
 * Belirteç kabul edilince auth.exportLoginToken tekrar çağrıldığında loginTokenSuccess döner.
 * Hesap başka bir veri merkezindeyse loginTokenMigrateTo gelir ve auth.importLoginToken ile tamamlanır.
 */
package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.zxing.EncodeHintType;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.TelegramQRCodeWriter;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

import java.util.HashMap;

public class CometgramQrLogin {

    public interface Callback {
        /** userId 0 olabilir; hata yoksa auth TL_auth_authorization'dır. "CANCELLED" iptal demektir. */
        void run(long userId, TLObject auth, String error);
    }

    // Her auth.exportLoginToken çağrısı önceki belirteci geçersiz kılar. Bu yüzden sürekli sorgulamıyoruz:
    // yalnızca belirtecin süresi dolunca ya da sunucu updateLoginToken gönderince (kod okutuldu) yeniden çağırıyoruz.
    private static final android.util.SparseArray<CometgramQrLogin> active = new android.util.SparseArray<>();

    /** ConnectionsManager, updateLoginToken geldiğinde çağırır (UI iş parçacığında). */
    public static void onLoginTokenUpdate(int account) {
        CometgramQrLogin login = active.get(account);
        if (login != null && !login.finished) {
            login.statusView.setText(LocaleController.getString(R.string.CometgramQrLoginConfirming));
            login.schedulePoll(0);
        }
    }

    private final Context context;
    private final int currentAccount;
    private final Callback callback;

    private AlertDialog dialog;
    private ImageView qrView;
    private TextView statusView;

    private boolean finished;
    private int requestId;
    private int displayedExpires;
    private String displayedLink;
    private final Runnable pollRunnable = this::poll;

    public static Runnable show(Context context, int currentAccount, Callback callback) {
        CometgramQrLogin login = new CometgramQrLogin(context, currentAccount, callback);
        login.open();
        return login::cancel;
    }

    private CometgramQrLogin(Context context, int currentAccount, Callback callback) {
        this.context = context;
        this.currentAccount = currentAccount;
        this.callback = callback;
    }

    private void open() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(8), AndroidUtilities.dp(24), 0);

        qrView = new ImageView(context);
        qrView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrView.setBackgroundColor(0xffffffff);
        qrView.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(10), AndroidUtilities.dp(10), AndroidUtilities.dp(10));
        layout.addView(qrView, LayoutHelper.createLinear(220, 220, Gravity.CENTER_HORIZONTAL));

        TextView stepsView = new TextView(context);
        stepsView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        stepsView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        stepsView.setLineSpacing(AndroidUtilities.dp(3), 1.0f);
        stepsView.setText(AndroidUtilities.replaceTags(LocaleController.getString(R.string.CometgramQrLoginSteps)));
        layout.addView(stepsView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 16, 0, 0));

        statusView = new TextView(context);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        statusView.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        statusView.setGravity(Gravity.CENTER_HORIZONTAL);
        statusView.setText(LocaleController.getString(R.string.CometgramQrLoginWaiting));
        layout.addView(statusView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 4));

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(LocaleController.getString(R.string.CometgramQrLoginTitle));
        builder.setView(layout);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), (d, w) -> cancel());
        dialog = builder.create();
        dialog.setOnCancelListener(d -> cancel());
        dialog.show();

        active.put(currentAccount, this);
        poll();
    }

    private void cancel() {
        if (finished) return;
        finish(0, null, "CANCELLED");
    }

    private void finish(long userId, TLObject auth, String error) {
        if (finished) return;
        finished = true;
        if (active.get(currentAccount) == this) {
            active.remove(currentAccount);
        }
        AndroidUtilities.cancelRunOnUIThread(pollRunnable);
        if (requestId != 0) {
            ConnectionsManager.getInstance(currentAccount).cancelRequest(requestId, true);
            requestId = 0;
        }
        try {
            if (dialog != null && dialog.isShowing()) {
                dialog.dismiss();
            }
        } catch (Exception ignore) {
        }
        callback.run(userId, auth, error);
    }

    private void schedulePoll(long delay) {
        if (finished) return;
        AndroidUtilities.cancelRunOnUIThread(pollRunnable);
        AndroidUtilities.runOnUIThread(pollRunnable, delay);
    }

    private void poll() {
        if (finished || requestId != 0) return;
        TLRPC.TL_auth_exportLoginToken req = new TLRPC.TL_auth_exportLoginToken();
        req.api_id = BuildVars.APP_ID;
        req.api_hash = BuildVars.APP_HASH;
        requestId = ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            requestId = 0;
            if (finished) return;
            if (error != null) {
                handleError(error);
                return;
            }
            handleToken(response);
        }), ConnectionsManager.RequestFlagWithoutLogin | ConnectionsManager.RequestFlagFailOnServerErrors);
    }

    private void handleToken(TLObject response) {
        if (response instanceof TLRPC.TL_auth_loginToken) {
            TLRPC.TL_auth_loginToken token = (TLRPC.TL_auth_loginToken) response;
            int now = ConnectionsManager.getInstance(currentAccount).getCurrentTime();
            // Yeni belirteç her zaman gösterilir (öncekiler artık geçersiz). Süresi dolunca yenisi istenir.
            displayedLink = "tg://login?token=" + Base64.encodeToString(token.token, Base64.URL_SAFE | Base64.NO_WRAP);
            displayedExpires = token.expires;
            Bitmap bitmap = createQr(displayedLink);
            if (bitmap != null) {
                qrView.setImageBitmap(bitmap);
            }
            statusView.setText(LocaleController.getString(R.string.CometgramQrLoginWaiting));
            int seconds = displayedExpires - now;
            schedulePoll(Math.max(5, Math.min(seconds, 60)) * 1000L);
        } else if (response instanceof TLRPC.TL_auth_loginTokenMigrateTo) {
            TLRPC.TL_auth_loginTokenMigrateTo migrate = (TLRPC.TL_auth_loginTokenMigrateTo) response;
            statusView.setText(LocaleController.getString(R.string.CometgramQrLoginConfirming));
            ConnectionsManager.getInstance(currentAccount).setDefaultDatacenterId(migrate.dc_id);
            TLRPC.TL_auth_importLoginToken req = new TLRPC.TL_auth_importLoginToken();
            req.token = migrate.token;
            requestId = ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response1, error1) -> AndroidUtilities.runOnUIThread(() -> {
                requestId = 0;
                if (finished) return;
                if (error1 != null) {
                    handleError(error1);
                } else {
                    handleToken(response1);
                }
            }), ConnectionsManager.RequestFlagWithoutLogin | ConnectionsManager.RequestFlagFailOnServerErrors);
        } else if (response instanceof TLRPC.TL_auth_loginTokenSuccess) {
            TLRPC.auth_Authorization authorization = ((TLRPC.TL_auth_loginTokenSuccess) response).authorization;
            if (authorization instanceof TLRPC.TL_auth_authorization) {
                TLRPC.TL_auth_authorization auth = (TLRPC.TL_auth_authorization) authorization;
                finish(auth.user != null ? auth.user.id : 0, auth, null);
            } else {
                finish(0, null, "UNSUPPORTED_AUTHORIZATION");
            }
        } else {
            schedulePoll(5000);
        }
    }

    private void handleError(TLRPC.TL_error error) {
        String text = error.text != null ? error.text : "";
        if (text.contains("SESSION_PASSWORD_NEEDED")) {
            // Kod okutuldu, hesapta iki adımlı doğrulama var: şifre ekranına geç.
            finish(0, null, "SESSION_PASSWORD_NEEDED");
        } else if (text.startsWith("FLOOD_WAIT_")) {
            int seconds = 10;
            try {
                seconds = Integer.parseInt(text.substring("FLOOD_WAIT_".length()));
            } catch (Exception ignore) {
            }
            schedulePoll(Math.max(3, Math.min(seconds, 60)) * 1000L);
        } else if (text.contains("AUTH_TOKEN_EXPIRED") || text.contains("AUTH_TOKEN_INVALID")) {
            displayedLink = null;
            schedulePoll(500);
        } else {
            FileLog.e("qr login error " + text);
            statusView.setText(LocaleController.getString(R.string.ErrorOccurred) + " " + text);
            displayedLink = null;
            schedulePoll(5000);
        }
    }

    private Bitmap createQr(String link) {
        try {
            HashMap<EncodeHintType, Object> hints = new HashMap<>();
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 0);
            return new TelegramQRCodeWriter().encode(link, 768, 768, hints, null);
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }
}
