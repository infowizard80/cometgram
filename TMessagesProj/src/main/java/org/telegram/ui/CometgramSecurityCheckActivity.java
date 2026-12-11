package org.telegram.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.Locale;

/**
 * wizardsoft: B26 - Güvenlik kontrolü.
 *
 * Yalnız OKUR: iki adımlı doğrulama durumu, uygulama parolası durumu ve açık oturumlar (Telegram'ın kendi
 * "hesap parolası" ve "oturumlar" istekleri, Ayarlar > Gizlilik ve Güvenlik ekranlarının kullandığıyla aynı).
 * Hiçbir şeyi kendiliğinden değiştirmez, oturum sonlandırmaz; değiştirmek için mevcut ekranlara götürür.
 * Hiçbir veri Telegram dışına gitmez.
 */
public class CometgramSecurityCheckActivity extends UniversalFragment {

    private static final int ID_TWO_STEP = 1;
    private static final int ID_PASSCODE = 2;
    private static final int ID_SESSIONS = 3;
    private static final int ID_MORE = 4;

    /** Bu süreden uzun kullanılmayan oturum "eski" sayılır. */
    private static final int STALE_SECONDS = 30 * 24 * 60 * 60;

    private TL_account.Password password;
    private boolean passwordFailed;
    private boolean loadingPassword;

    private boolean sessionsLoaded;
    private boolean sessionsFailed;
    private boolean loadingSessions;
    private int otherSessions;
    private int staleSessions;
    private int unconfirmedSessions;
    private int ttlDays;

    private boolean loadStarted;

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
        loadData();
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
        return getString(R.string.CometgramSecCheck);
    }

    @Override
    public void onResume() {
        super.onResume();
        // Değiştirme ekranlarından dönünce durumlar yeniden okunur
        if (loadStarted) {
            loadData();
        }
    }

    private void refresh() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    private void loadData() {
        loadStarted = true;
        if (!loadingPassword) {
            loadingPassword = true;
            final TL_account.getPassword req = new TL_account.getPassword();
            getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                loadingPassword = false;
                if (response instanceof TL_account.Password) {
                    password = (TL_account.Password) response;
                    passwordFailed = false;
                    TwoStepVerificationActivity.initPasswordNewAlgo(password);
                } else if (password == null) {
                    passwordFailed = true;
                }
                refresh();
            }), ConnectionsManager.RequestFlagFailOnServerErrors | ConnectionsManager.RequestFlagWithoutLogin);
        }
        if (!loadingSessions) {
            loadingSessions = true;
            final TL_account.getAuthorizations req = new TL_account.getAuthorizations();
            getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                loadingSessions = false;
                if (error == null && response instanceof TL_account.authorizations) {
                    final TL_account.authorizations res = (TL_account.authorizations) response;
                    final int now = getConnectionsManager().getCurrentTime();
                    int others = 0, stale = 0, unconfirmed = 0;
                    for (int a = 0, n = res.authorizations.size(); a < n; a++) {
                        final TLRPC.TL_authorization authorization = res.authorizations.get(a);
                        if ((authorization.flags & 1) != 0 || authorization.current || authorization.password_pending) {
                            continue;
                        }
                        others++;
                        if (authorization.unconfirmed) {
                            unconfirmed++;
                        }
                        if (now - authorization.date_active > STALE_SECONDS) {
                            stale++;
                        }
                    }
                    otherSessions = others;
                    staleSessions = stale;
                    unconfirmedSessions = unconfirmed;
                    ttlDays = res.authorization_ttl_days;
                    sessionsLoaded = true;
                    sessionsFailed = false;
                } else if (!sessionsLoaded) {
                    sessionsFailed = true;
                }
                refresh();
            }));
        }
    }

    private boolean passcodeOn() {
        return SharedConfig.passcodeHash != null && SharedConfig.passcodeHash.length() > 0;
    }

    private String twoStepValue() {
        if (password == null) {
            return getString(passwordFailed ? R.string.CometgramSecUnavailable : R.string.CometgramSecChecking);
        }
        return getString(password.has_password ? R.string.CometgramSecOn : R.string.CometgramSecOff);
    }

    private String sessionsValue() {
        if (!sessionsLoaded) {
            return getString(sessionsFailed ? R.string.CometgramSecUnavailable : R.string.CometgramSecChecking);
        }
        return String.valueOf(otherSessions);
    }

    /** Özet satırı + oturum ayrıntıları (alt not). */
    private String summaryText() {
        final boolean waiting = (password == null && !passwordFailed) || (!sessionsLoaded && !sessionsFailed);
        final StringBuilder sb = new StringBuilder();
        if (waiting) {
            sb.append(getString(R.string.CometgramSecChecking));
        } else {
            int total = 1;
            int good = passcodeOn() ? 1 : 0;
            if (password != null) {
                total++;
                if (password.has_password) {
                    good++;
                }
            }
            if (sessionsLoaded) {
                total++;
                if (staleSessions == 0 && unconfirmedSessions == 0) {
                    good++;
                }
            }
            sb.append(String.format(Locale.getDefault(), getString(R.string.CometgramSecSummary), good, total));
        }
        if (sessionsLoaded) {
            if (otherSessions == 0) {
                sb.append('\n').append(getString(R.string.CometgramSecSessionsNone));
            } else {
                if (staleSessions > 0) {
                    sb.append('\n').append(String.format(Locale.getDefault(), getString(R.string.CometgramSecSessionsStale), staleSessions));
                }
                if (unconfirmedSessions > 0) {
                    sb.append('\n').append(String.format(Locale.getDefault(), getString(R.string.CometgramSecSessionsUnconfirmed), unconfirmedSessions));
                }
            }
            if (ttlDays > 0) {
                sb.append('\n').append(String.format(Locale.getDefault(), getString(R.string.CometgramSecSessionsTtl), ttlDays));
            }
        }
        return sb.toString();
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader(getString(R.string.CometgramSecAccount)));
        items.add(UItem.asButton(ID_TWO_STEP, getString(R.string.CometgramSecTwoStep), twoStepValue()));
        items.add(UItem.asButton(ID_PASSCODE, getString(R.string.CometgramSecPasscode), getString(passcodeOn() ? R.string.CometgramSecOn : R.string.CometgramSecOff)));
        items.add(UItem.asButton(ID_SESSIONS, getString(R.string.CometgramSecSessions), sessionsValue()));
        items.add(UItem.asShadow(summaryText()));

        items.add(UItem.asButton(ID_MORE, getString(R.string.CometgramSecMore)));
        items.add(UItem.asShadow(getString(R.string.CometgramSecTips)));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        switch (item.id) {
            case ID_TWO_STEP:
                if (password == null) {
                    return;
                }
                if (password.has_password) {
                    final TwoStepVerificationActivity fragment = new TwoStepVerificationActivity();
                    fragment.setPassword(password);
                    presentFragment(fragment);
                } else {
                    final int type = TextUtils.isEmpty(password.email_unconfirmed_pattern)
                            ? TwoStepVerificationSetupActivity.TYPE_INTRO
                            : TwoStepVerificationSetupActivity.TYPE_EMAIL_CONFIRM;
                    presentFragment(new TwoStepVerificationSetupActivity(type, password));
                }
                return;
            case ID_PASSCODE:
                presentFragment(PasscodeActivity.determineOpenFragment());
                return;
            case ID_SESSIONS:
                presentFragment(new SessionsActivity(0));
                return;
            case ID_MORE:
                presentFragment(new PrivacySettingsActivity());
                return;
            default:
                return;
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
