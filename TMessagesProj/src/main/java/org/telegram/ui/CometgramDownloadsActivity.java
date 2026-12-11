package org.telegram.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.Locale;

/**
 * wizardsoft: B09 - İndirme merkezi.
 *
 * Seçili hesaptaki sürmekte olan indirmeleri gösterir ve tek dokunuşla durdurur; depolama boyutunu hesaplar
 * (Telegram'ın kendi önbellek hesabıyla) ve büyükse uyarır; Telegram'ın depolama ve otomatik indirme ekranlarına götürür.
 * Hiçbir dosya silmez, otomatik indirme ayarlarını kendiliğinden DEĞİŞTİRMEZ, hiçbir veri Telegram dışına gitmez.
 */
public class CometgramDownloadsActivity extends UniversalFragment implements NotificationCenter.NotificationCenterDelegate {

    private static final int ID_ACTIVE = 1;
    private static final int ID_STOP_ALL = 2;
    private static final int ID_STORAGE = 3;
    private static final int ID_AUTO = 4;

    /** Bu boyuttan büyük depolama için uyarı gösterilir. */
    private static final long LARGE_STORAGE_BYTES = 2L * 1024 * 1024 * 1024;

    private Long storageSize;
    private boolean storageStarted;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public boolean onFragmentCreate() {
        getNotificationCenter().addObserver(this, NotificationCenter.onDownloadingFilesChanged);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        getNotificationCenter().removeObserver(this, NotificationCenter.onDownloadingFilesChanged);
        super.onFragmentDestroy();
    }

    @Override
    public android.view.View createView(Context context) {
        setHasOwnBackground(true);
        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        loadStorage();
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
        return getString(R.string.CometgramDownloads);
    }

    @Override
    public void onResume() {
        super.onResume();
        // Depolama ekranından dönünce boyut yeniden hesaplanır
        if (storageStarted) {
            storageSize = null;
            storageStarted = false;
            loadStorage();
        }
        refresh();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.onDownloadingFilesChanged) {
            refresh();
        }
    }

    private void refresh() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    private void loadStorage() {
        if (storageStarted) {
            return;
        }
        storageStarted = true;
        CacheControlActivity.calculateTotalSize(size -> {
            storageSize = size;
            refresh();
        });
    }

    /** Sürmekte olan indirmeler (Telegram'ın "indirilenler" listesinin etkin bölümü; belge tabanlı). */
    private ArrayList<MessageObject> activeDownloads() {
        return new ArrayList<>(getDownloadController().downloadingFiles);
    }

    private void stopAll() {
        final ArrayList<MessageObject> active = activeDownloads();
        int stopped = 0;
        for (int i = 0; i < active.size(); i++) {
            final MessageObject message = active.get(i);
            final TLRPC.Document document = message != null ? message.getDocument() : null;
            if (document == null) {
                continue;
            }
            getFileLoader().cancelLoadFile(document);
            stopped++;
        }
        if (getParentActivity() != null) {
            android.widget.Toast.makeText(getParentActivity(),
                    String.format(Locale.getDefault(), getString(R.string.CometgramDlStopped), stopped),
                    android.widget.Toast.LENGTH_SHORT).show();
        }
        // Liste, Telegram'ın bildirimiyle güncellenir; yine de kısa süre sonra yeniden çiz
        AndroidUtilities.runOnUIThread(this::refresh, 500);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        final int active = activeDownloads().size();

        items.add(UItem.asHeader(getString(R.string.CometgramDlHeader)));
        items.add(UItem.asButton(ID_ACTIVE, getString(R.string.CometgramDlActive), active > 0 ? String.valueOf(active) : getString(R.string.CometgramDlNone)));
        if (active > 0) {
            items.add(UItem.asButton(ID_STOP_ALL, getString(R.string.CometgramDlStopAll)));
        }
        items.add(UItem.asShadow(getString(R.string.CometgramDlStopInfo)));

        items.add(UItem.asHeader(getString(R.string.CometgramDlStorageHeader)));
        items.add(UItem.asButton(ID_STORAGE, getString(R.string.CometgramDlStorage),
                storageSize == null ? getString(R.string.CometgramDlCalculating) : AndroidUtilities.formatFileSize(storageSize)));
        final StringBuilder info = new StringBuilder(getString(R.string.CometgramDlStorageInfo));
        if (storageSize != null && storageSize >= LARGE_STORAGE_BYTES) {
            info.append('\n').append(String.format(Locale.getDefault(), getString(R.string.CometgramDlStorageLarge), AndroidUtilities.formatFileSize(storageSize)));
        }
        info.append('\n').append(String.format(Locale.getDefault(), getString(R.string.CometgramDlWhere), MediaController.PUBLIC_MEDIA_FOLDER));
        items.add(UItem.asShadow(info.toString()));

        items.add(UItem.asButton(ID_AUTO, getString(R.string.CometgramDlAuto)));
        items.add(UItem.asShadow(getString(R.string.CometgramDlAutoInfo)));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        switch (item.id) {
            case ID_ACTIVE:
                refresh();
                return;
            case ID_STOP_ALL:
                stopAll();
                return;
            case ID_STORAGE:
                presentFragment(new CacheControlActivity());
                return;
            case ID_AUTO:
                presentFragment(new DataSettingsActivity());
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
