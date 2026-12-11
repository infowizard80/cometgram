package org.telegram.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import org.telegram.messenger.CometgramSettings;
import org.telegram.messenger.R;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/**
 * wizardsoft: B21 - Mesaj menüsünde hangi öğelerin gizleneceğini seçtiren ekran (bkz. CometgramMessageMenu).
 */
public class CometgramMessageMenuActivity extends UniversalFragment {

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
        return getString(R.string.CometgramMessageMenu);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader(getString(R.string.CometgramMenuHeader)));
        for (int i = 0; i < CometgramMessageMenu.GROUPS.length; i++) {
            final int group = CometgramMessageMenu.GROUPS[i];
            items.add(UItem.asCheck(group, getString(CometgramMessageMenu.LABELS[i])).setChecked(CometgramSettings.menuHidden(group)));
        }
        items.add(UItem.asShadow(getString(R.string.CometgramMenuInfo)));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        for (int group : CometgramMessageMenu.GROUPS) {
            if (item.id == group) {
                CometgramSettings.toggleMenuHidden(group);
                listView.adapter.update(true);
                return;
            }
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
