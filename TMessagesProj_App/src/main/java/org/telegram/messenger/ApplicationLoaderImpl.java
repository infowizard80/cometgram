package org.telegram.messenger;

import org.telegram.messenger.regular.BuildConfig;

public class ApplicationLoaderImpl extends ApplicationLoader {
    @Override
    public void onCreate() {
        super.onCreate();
        // wizardsoft: anonim kullanim istatistikleri (varsayilan bolgeye gore, kullanici Gizlilik'ten degistirir)
        CometgramAnalytics.init(this);
    }

    @Override
    protected String onGetApplicationId() {
        return BuildConfig.APPLICATION_ID;
    }
}
