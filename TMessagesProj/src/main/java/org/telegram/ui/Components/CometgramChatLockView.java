package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.CometgramChatLock;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.LaunchActivity;

import java.util.concurrent.Executor;

/**
 * wizardsoft: Kilitli sohbetin üstüne gelen örtü (B13). Sohbetin içeriğini, üst çubuğun menüsünü ve profil kısayolunu
 * doğrulama yapılana kadar gizler. Doğrulama: parmak izi / yüz ya da ekran kilidi (sistem penceresi).
 * Bu bir gizlilik örtüsüdür, şifreleme değildir.
 */
public class CometgramChatLockView extends FrameLayout {

    /** Sohbet arka plana alınıp bu süreden uzun kalırsa tekrar kilitlenir. */
    private static final long RELOCK_AFTER_MS = 30 * 1000L;

    private final BaseFragment fragment;
    private final ViewGroup avatarContainer;
    private boolean locked;
    private boolean authRunning;
    private boolean autoPromptPending;
    private long pausedAt;

    private CometgramChatLockView(Context context, BaseFragment fragment, ViewGroup avatarContainer) {
        super(context);
        this.fragment = fragment;
        this.avatarContainer = avatarContainer;
        setClickable(true);
        setFocusable(true);
        setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));

        final LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        addView(column, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 32, 0, 32, 48));

        final ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.msg_secret);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon), PorterDuff.Mode.SRC_IN));
        column.addView(icon, LayoutHelper.createLinear(72, 72, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16));

        final TextView title = new TextView(context);
        title.setText(LocaleController.getString(R.string.CometgramChatLockTitle));
        title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        title.setTextSize(18);
        title.setTypeface(AndroidUtilities.bold());
        title.setGravity(Gravity.CENTER);
        column.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 8));

        final TextView subtitle = new TextView(context);
        subtitle.setText(LocaleController.getString(R.string.CometgramChatLockPromptSub));
        subtitle.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        subtitle.setTextSize(14);
        subtitle.setGravity(Gravity.CENTER);
        column.addView(subtitle, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 24));

        final TextView button = new TextView(context);
        button.setText(LocaleController.getString(R.string.CometgramChatLockUnlock));
        button.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText));
        button.setTextSize(15);
        button.setTypeface(AndroidUtilities.bold());
        button.setGravity(Gravity.CENTER);
        button.setPadding(AndroidUtilities.dp(28), 0, AndroidUtilities.dp(28), 0);
        button.setBackground(Theme.createSimpleSelectorRoundRectDrawable(AndroidUtilities.dp(8),
                Theme.getColor(Theme.key_featuredStickers_addButton), Theme.getColor(Theme.key_featuredStickers_addButtonPressed)));
        button.setOnClickListener(v -> startAuth());
        column.addView(button, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 44, Gravity.CENTER_HORIZONTAL));
    }

    /**
     * Sohbet ekranına örtüyü ekler. startLocked: true ise sohbet kilitli açılır (doğrulama istenir), false ise bu oturumda
     * kilitsiz kalır (kullanıcı sohbeti o an kilitledi); arka plana atılıp dönülünce ya da yeniden açılınca kilitlenir.
     */
    public static CometgramChatLockView attach(BaseFragment fragment, ViewGroup parent, ViewGroup avatarContainer, boolean startLocked) {
        final CometgramChatLockView view = new CometgramChatLockView(parent.getContext(), fragment, avatarContainer);
        parent.addView(view, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        if (startLocked) {
            view.setLocked(true);
            view.autoPromptPending = true;
        } else {
            view.setLocked(false);
        }
        return view;
    }

    public void detach() {
        setLocked(false);
        final ViewGroup parent = (ViewGroup) getParent();
        if (parent != null) {
            parent.removeView(this);
        }
    }

    public boolean isLocked() {
        return locked;
    }

    private void setLocked(boolean value) {
        locked = value;
        setVisibility(value ? View.VISIBLE : View.GONE);
        final ActionBar actionBar = fragment.getActionBar();
        if (actionBar != null) {
            // Üst çubuğun menüsü (silme, arama, kilidi kaldırma...) kilitliyken kullanılamaz
            actionBar.createMenu().setVisibility(value ? View.INVISIBLE : View.VISIBLE);
        }
        if (avatarContainer != null) {
            // Başlık/profil kısayolu (paylaşılan medya) kilitliyken kapalı
            avatarContainer.setVisibility(value ? View.INVISIBLE : View.VISIBLE);
        }
        if (value) {
            AndroidUtilities.hideKeyboard(fragment.getFragmentView());
        }
    }

    public void onResume() {
        if (!locked) {
            if (pausedAt != 0 && System.currentTimeMillis() - pausedAt > RELOCK_AFTER_MS) {
                setLocked(true);
                autoPromptPending = true;
            }
            pausedAt = 0;
        }
        if (locked && autoPromptPending && !authRunning) {
            if (ApplicationLoader.mainInterfacePaused || AndroidUtilities.needShowPasscode()) {
                // uygulama parolası ekranı açıkken sistem penceresi açılmaz; "Kilidi aç" düğmesi kullanılır
                return;
            }
            autoPromptPending = false;
            AndroidUtilities.runOnUIThread(this::startAuth, 250);
        }
    }

    public void onPause() {
        if (!locked) {
            pausedAt = System.currentTimeMillis();
        }
    }

    private void startAuth() {
        if (!locked || authRunning || !isAttachedToWindow()) {
            return;
        }
        if (!CometgramChatLock.canAuthenticate(getContext())) {
            // Cihazda ekran kilidi yok: doğrulama istenemez. Kullanıcıyı kilitli bırakmamak için bu oturumda açılır.
            Toast.makeText(getContext(), LocaleController.getString(R.string.CometgramChatLockNoCredentialOpen), Toast.LENGTH_LONG).show();
            setLocked(false);
            return;
        }
        authRunning = true;
        try {
            final Executor executor = ContextCompat.getMainExecutor(getContext());
            final BiometricPrompt prompt = new BiometricPrompt(LaunchActivity.instance, executor, new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                    FileLog.d("CometgramChatLock auth error " + errorCode + " " + errString);
                    authRunning = false;
                }

                @Override
                public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                    authRunning = false;
                    pausedAt = 0;
                    setLocked(false);
                }
            });
            final BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
                    .setTitle(LocaleController.getString(R.string.CometgramChatLockPrompt))
                    .setSubtitle(LocaleController.getString(R.string.CometgramChatLockPromptSub))
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK | BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                    .build();
            prompt.authenticate(info);
        } catch (Throwable e) {
            FileLog.e(e);
            authRunning = false;
        }
    }

    /**
     * Ayarlardaki "tüm kilitleri kaldır" gibi sohbet dışı işlemler için tek seferlik doğrulama. Başarılıysa onSuccess çalışır.
     * Cihazda ekran kilidi yoksa doğrulama istenemez; bu durumda hiçbir şey yapılmaz ve false döner.
     */
    public static boolean authenticateOnce(Context context, Runnable onSuccess) {
        if (!CometgramChatLock.canAuthenticate(context)) {
            return false;
        }
        try {
            final Executor executor = ContextCompat.getMainExecutor(context);
            final BiometricPrompt prompt = new BiometricPrompt(LaunchActivity.instance, executor, new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                    onSuccess.run();
                }
            });
            final BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
                    .setTitle(LocaleController.getString(R.string.CometgramChatLockPrompt))
                    .setSubtitle(LocaleController.getString(R.string.CometgramChatLockPromptSub))
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK | BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                    .build();
            prompt.authenticate(info);
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }
}
