package org.telegram.ui;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;

/**
 * wizardsoft: "Bağlantı doktoru". Adım adım kontrol: internet, DNS, Telegram sunucularına doğrudan TCP bağlantısı,
 * seçili proxy ve uygulamanın kendi bağlantı durumu; sonunda ne yapılacağını söyler.
 *
 * Kurallar: hiçbir veri dışarı gönderilmez (yalnızca telegram.org adı çözülür ve Telegram'ın kendi sunucu
 * adreslerine boş bir TCP bağlantısı açılıp kapatılır). VPN/proxy sağlanmaz, hazır liste yoktur.
 */
public class CometgramConnectionDoctorActivity extends UniversalFragment {

    private static final int STEP_NETWORK = 0, STEP_DNS = 1, STEP_TCP = 2, STEP_PROXY = 3, STEP_APP = 4, STEP_COUNT = 5;

    private static final int ID_STEP_BASE = 10;
    private static final int ID_RERUN = 100;

    private static final int S_WAITING = 0, S_RUNNING = 1, S_OK = 2, S_FAIL = 3, S_SKIPPED = 4;

    /** Telegram istemcisinin kendi (üretim) veri merkezi adreslerinden ikisi: DC2 ve DC4. */
    private static final String[] TELEGRAM_IPS = {"149.154.167.51", "149.154.167.91"};

    private final int[] state = new int[STEP_COUNT];
    private final long[] millis = new long[STEP_COUNT];
    private int runId;
    private boolean running;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        runChecks();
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
        return getString(R.string.CometgramConnectionDoctor);
    }

    private String stepTitle(int step) {
        switch (step) {
            case STEP_NETWORK: return getString(R.string.CometgramDoctorStepNetwork);
            case STEP_DNS: return getString(R.string.CometgramDoctorStepDns);
            case STEP_TCP: return getString(R.string.CometgramDoctorStepTcp);
            case STEP_PROXY: return getString(R.string.CometgramDoctorStepProxy);
            default: return getString(R.string.CometgramDoctorStepApp);
        }
    }

    private String stepValue(int step) {
        switch (state[step]) {
            case S_RUNNING: return getString(R.string.CometgramDoctorRunning);
            case S_OK: return millis[step] > 0 ? formatString(R.string.CometgramDoctorOkMs, millis[step]) : getString(R.string.CometgramDoctorOk);
            case S_FAIL: return getString(R.string.CometgramDoctorFail);
            case S_SKIPPED: return getString(R.string.CometgramDoctorSkipped);
            default: return getString(R.string.CometgramDoctorWaiting);
        }
    }

    /** Sonuca göre tek cümlelik yönlendirme; kontroller bitmediyse boş. */
    private CharSequence advice() {
        if (running) {
            return null;
        }
        if (state[STEP_NETWORK] == S_FAIL) {
            return getString(R.string.CometgramDoctorAdviceNoNet);
        }
        if (state[STEP_DNS] == S_FAIL) {
            return getString(R.string.CometgramDoctorAdviceDns);
        }
        if (state[STEP_PROXY] == S_FAIL) {
            return getString(R.string.CometgramDoctorAdviceProxy);
        }
        if (state[STEP_TCP] == S_FAIL && state[STEP_PROXY] != S_OK) {
            return getString(R.string.CometgramDoctorAdviceTcp);
        }
        if (state[STEP_APP] == S_FAIL) {
            return getString(R.string.CometgramDoctorAdviceApp);
        }
        return getString(R.string.CometgramDoctorAdviceOk);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader(getString(R.string.CometgramDoctorHeader)));
        for (int i = 0; i < STEP_COUNT; i++) {
            items.add(UItem.asButton(ID_STEP_BASE + i, stepTitle(i), stepValue(i)));
        }
        items.add(UItem.asShadow(advice()));
        items.add(UItem.asButton(ID_RERUN, getString(R.string.CometgramDoctorRerun)).setEnabled(!running));
        items.add(UItem.asShadow(null));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_RERUN && !running) {
            runChecks();
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    private void update() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    private void set(int id, int step, int newState, long ms) {
        AndroidUtilities.runOnUIThread(() -> {
            if (id != runId) {
                return;
            }
            state[step] = newState;
            millis[step] = ms;
            update();
        });
    }

    private void finish(int id) {
        AndroidUtilities.runOnUIThread(() -> {
            if (id != runId) {
                return;
            }
            running = false;
            update();
        });
    }

    private void runChecks() {
        final int id = ++runId;
        running = true;
        for (int i = 0; i < STEP_COUNT; i++) {
            state[i] = S_WAITING;
            millis[i] = 0;
        }
        state[STEP_NETWORK] = S_RUNNING;
        update();

        Utilities.globalQueue.postRunnable(() -> {
            // 1) İnternet var mı?
            boolean hasInternet = false;
            try {
                final ConnectivityManager cm = (ConnectivityManager) ApplicationLoader.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE);
                final Network network = cm.getActiveNetwork();
                final NetworkCapabilities caps = network == null ? null : cm.getNetworkCapabilities(network);
                hasInternet = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            } catch (Throwable ignore) {
            }
            set(id, STEP_NETWORK, hasInternet ? S_OK : S_FAIL, 0);
            if (!hasInternet) {
                for (int i = STEP_DNS; i < STEP_PROXY; i++) {
                    set(id, i, S_SKIPPED, 0);
                }
                AndroidUtilities.runOnUIThread(() -> runProxyAndApp(id));
                return;
            }

            // 2) Ad çözümleme
            set(id, STEP_DNS, S_RUNNING, 0);
            boolean dnsOk = false;
            long t = SystemClock.elapsedRealtime();
            try {
                InetAddress.getByName("telegram.org");
                dnsOk = true;
            } catch (Throwable ignore) {
            }
            set(id, STEP_DNS, dnsOk ? S_OK : S_FAIL, SystemClock.elapsedRealtime() - t);

            // 3) Telegram sunucularına doğrudan TCP (proxy kullanılmaz; yalnızca bağlanıp kapatılır)
            set(id, STEP_TCP, S_RUNNING, 0);
            boolean tcpOk = false;
            long tcpMs = 0;
            for (String ip : TELEGRAM_IPS) {
                final Socket socket = new Socket();
                try {
                    final long start = SystemClock.elapsedRealtime();
                    socket.connect(new InetSocketAddress(ip, 443), 5000);
                    tcpMs = SystemClock.elapsedRealtime() - start;
                    tcpOk = true;
                    break;
                } catch (Throwable ignore) {
                } finally {
                    try {
                        socket.close();
                    } catch (Throwable ignore) {
                    }
                }
            }
            set(id, STEP_TCP, tcpOk ? S_OK : S_FAIL, tcpMs);

            AndroidUtilities.runOnUIThread(() -> runProxyAndApp(id));
        });
    }

    /** 4) Seçili proxy ve 5) uygulamanın kendi bağlantı durumu (ana iş parçacığında). */
    private void runProxyAndApp(int id) {
        if (id != runId) {
            return;
        }
        final int app = getConnectionsManager().getConnectionState();
        final boolean appOk = app == ConnectionsManager.ConnectionStateConnected || app == ConnectionsManager.ConnectionStateUpdating;
        state[STEP_APP] = appOk ? S_OK : S_FAIL;
        millis[STEP_APP] = 0;

        if (!SharedConfig.isProxyEnabled() || SharedConfig.currentProxy == null) {
            state[STEP_PROXY] = S_SKIPPED;
            running = false;
            update();
            return;
        }
        state[STEP_PROXY] = S_RUNNING;
        update();
        getConnectionsManager().checkProxy(SharedConfig.currentProxy.settings, time -> AndroidUtilities.runOnUIThread(() -> {
            if (id != runId) {
                return;
            }
            state[STEP_PROXY] = time == -1 ? S_FAIL : S_OK;
            millis[STEP_PROXY] = time == -1 ? 0 : time;
            running = false;
            update();
        }));
    }

    @Override
    public void onFragmentDestroy() {
        runId++; // sürmekte olan kontrolün sonuçlarını yok say
        super.onFragmentDestroy();
    }
}
