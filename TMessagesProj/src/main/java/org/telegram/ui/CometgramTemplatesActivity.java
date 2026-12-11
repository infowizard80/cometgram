package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.InputFilter;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import org.telegram.messenger.CometgramTemplates;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/**
 * wizardsoft: B35 - mesaj şablonlarını ekleme / düzenleme / silme ekranı (bkz. CometgramTemplates).
 * Şablon eklemek sohbette de mümkündür (⋮ menüsü > Mesaj şablonları).
 */
public class CometgramTemplatesActivity extends UniversalFragment {

    private static final int ID_ADD = 1;
    private static final int ID_ITEM_BASE = 100;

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
        return getString(R.string.CometgramTemplates);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader(getString(R.string.CometgramTemplates)));
        final ArrayList<String> list = CometgramTemplates.list();
        for (int i = 0; i < list.size(); i++) {
            items.add(UItem.asButton(ID_ITEM_BASE + i, CometgramTemplates.preview(list.get(i))));
        }
        if (list.size() < CometgramTemplates.MAX_COUNT) {
            items.add(UItem.asButton(ID_ADD, getString(R.string.CometgramTemplatesAdd)));
        }
        items.add(UItem.asShadow(getString(R.string.CometgramTemplatesManageInfo)));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_ADD) {
            showEditDialog(-1);
        } else if (item.id >= ID_ITEM_BASE) {
            showEditDialog(item.id - ID_ITEM_BASE);
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    private void refresh() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    /** index < 0: yeni şablon; aksi halde var olan şablonu düzenler (metni boşaltıp kaydetmek ya da Sil şablonu kaldırır). */
    private void showEditDialog(final int index) {
        if (getParentActivity() == null) {
            return;
        }
        final ArrayList<String> list = CometgramTemplates.list();
        final boolean editing = index >= 0 && index < list.size();
        final AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(editing ? R.string.CometgramTemplatesEdit : R.string.CometgramTemplatesAdd));
        final EditTextBoldCursor editText = new EditTextBoldCursor(getParentActivity());
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        editText.setText(editing ? list.get(index) : "");
        editText.setHint(getString(R.string.CometgramTemplatesHint));
        ThemeBind.textColor(editText, Theme.key_dialogTextBlack, getResourceProvider());
        editText.setGravity(Gravity.TOP | Gravity.START);
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editText.setMinLines(3);
        editText.setMaxLines(8);
        editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(CometgramTemplates.MAX_LENGTH)});
        editText.setBackground(Theme.createEditTextDrawable(getParentActivity(), true));
        builder.setView(editText);
        builder.setPositiveButton(getString(R.string.Save), (dialog, which) -> {
            final String text = editText.getText().toString();
            if (editing) {
                CometgramTemplates.update(index, text);
            } else {
                CometgramTemplates.add(text);
            }
            refresh();
        });
        if (editing) {
            builder.setNeutralButton(getString(R.string.Delete), (dialog, which) -> {
                CometgramTemplates.remove(index);
                refresh();
            });
        }
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
        final ViewGroup.MarginLayoutParams layoutParams = (ViewGroup.MarginLayoutParams) editText.getLayoutParams();
        if (layoutParams != null) {
            if (layoutParams instanceof FrameLayout.LayoutParams) {
                ((FrameLayout.LayoutParams) layoutParams).gravity = Gravity.CENTER_HORIZONTAL;
            }
            layoutParams.rightMargin = layoutParams.leftMargin = dp(24);
            editText.setLayoutParams(layoutParams);
        }
        editText.setSelection(editText.getText().length());
    }
}
