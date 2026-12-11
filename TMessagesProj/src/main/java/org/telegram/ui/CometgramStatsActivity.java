package org.telegram.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import org.telegram.messenger.CometgramStats;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Locale;

/**
 * wizardsoft: B19 - Kişisel istatistikler (salt okuma; bkz. CometgramStats). Yalnız bu cihazdaki önbellekten hesaplanır.
 */
public class CometgramStatsActivity extends UniversalFragment {

    private static final int ID_BASE = 1;
    private static final int ID_TOP_BASE = 100;

    private CometgramStats.Result result;
    private CometgramStats.ChatResult chatResult;
    /** 0: kişisel (tüm sohbetler) istatistikler; aksi halde yalnız bu sohbetin istatistikleri. */
    private long dialogId;
    private boolean started;
    private boolean destroyed;

    public CometgramStatsActivity() {
    }

    public CometgramStatsActivity(long dialogId) {
        this.dialogId = dialogId;
    }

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
        if (!started) {
            started = true;
            if (dialogId != 0) {
                CometgramStats.computeChat(currentAccount, dialogId, r -> {
                    if (destroyed) {
                        return;
                    }
                    chatResult = r;
                    if (listView != null && listView.adapter != null) {
                        listView.adapter.update(true);
                    }
                });
            } else {
                CometgramStats.compute(currentAccount, r -> {
                    if (destroyed) {
                        return;
                    }
                    result = r;
                    if (listView != null && listView.adapter != null) {
                        listView.adapter.update(true);
                    }
                });
            }
        }
        return fragmentView;
    }

    @Override
    public void onFragmentDestroy() {
        destroyed = true;
        super.onFragmentDestroy();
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
        return getString(dialogId != 0 ? R.string.CometgramChatStats : R.string.CometgramStats);
    }

    private String number(long value) {
        return NumberFormat.getInstance(Locale.getDefault()).format(value);
    }

    private String chatName(long dialogId) {
        if (DialogObject.isUserDialog(dialogId)) {
            if (dialogId == getUserConfig().getClientUserId()) {
                return getString(R.string.SavedMessages);
            }
            final TLRPC.User user = getMessagesController().getUser(dialogId);
            return user == null ? null : UserObject.getUserName(user);
        }
        final TLRPC.Chat chat = getMessagesController().getChat(-dialogId);
        return chat == null ? null : chat.title;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (dialogId != 0) {
            fillChatItems(items);
            return;
        }
        if (result == null) {
            items.add(UItem.asHeader(getString(R.string.CometgramStatsHeaderTotal)));
            items.add(UItem.asShadow(getString(R.string.CometgramStatsLoading)));
            return;
        }
        if (!result.ok) {
            items.add(UItem.asHeader(getString(R.string.CometgramStatsHeaderTotal)));
            items.add(UItem.asShadow(getString(R.string.CometgramStatsFailed)));
            return;
        }
        int id = ID_BASE;
        items.add(UItem.asHeader(getString(R.string.CometgramStatsHeaderTotal)));
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsSent), number(result.totalSent)));
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsReceived), number(result.totalReceived)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.CometgramStatsLast7)));
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsSent), number(result.sent7)));
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsReceived), number(result.received7)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.CometgramStatsLast30)));
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsSent), number(result.sent30)));
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsReceived), number(result.received30)));
        final int hour = result.busiestHour();
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsBusyHour), hour < 0 ? getString(R.string.CometgramDlNone) : String.format(Locale.getDefault(), "%02d:00 - %02d:00", hour, (hour + 1) % 24)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.CometgramStatsTopChats)));
        int shown = 0;
        for (int i = 0; i < result.topChats.size() && shown < CometgramStats.TOP_CHATS; i++) {
            final long[] entry = result.topChats.get(i);
            final String name = chatName(entry[0]);
            if (name == null || name.trim().isEmpty()) {
                continue;
            }
            items.add(UItem.asButton(ID_TOP_BASE + shown, name, number(entry[1])));
            shown++;
        }
        if (shown == 0) {
            items.add(UItem.asButton(ID_TOP_BASE + 50, getString(R.string.CometgramDlNone)));
        }
        items.add(UItem.asShadow(getString(R.string.CometgramStatsInfo)));
    }

    private void fillChatItems(ArrayList<UItem> items) {
        items.add(UItem.asHeader(getString(R.string.CometgramChatStatsHeader)));
        if (chatResult == null) {
            items.add(UItem.asShadow(getString(R.string.CometgramStatsLoading)));
            return;
        }
        if (!chatResult.ok) {
            items.add(UItem.asShadow(getString(R.string.CometgramStatsFailed)));
            return;
        }
        final CometgramStats.ChatResult r = chatResult;
        int id = ID_BASE;
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsTotal), number(r.sent + r.received)));
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsSent), number(r.sent)));
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsReceived), number(r.received)));
        items.add(UItem.asButton(id++, getString(R.string.CometgramChatStatsFirst), r.firstDate > 0
                ? java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(new java.util.Date(r.firstDate * 1000L))
                : getString(R.string.CometgramDlNone)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.CometgramStatsLast7)));
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsSent), number(r.sent7)));
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsReceived), number(r.received7)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.CometgramStatsLast30)));
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsSent), number(r.sent30)));
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsReceived), number(r.received30)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.CometgramChatStatsHabits)));
        final int hour = r.busiestHour();
        items.add(UItem.asButton(id++, getString(R.string.CometgramStatsBusyHour), hour < 0 ? getString(R.string.CometgramDlNone) : String.format(Locale.getDefault(), "%02d:00 - %02d:00", hour, (hour + 1) % 24)));
        final int weekday = r.busiestWeekday();
        items.add(UItem.asButton(id++, getString(R.string.CometgramChatStatsBusyDay), weekday < 0 ? getString(R.string.CometgramDlNone) : java.text.DateFormatSymbols.getInstance(Locale.getDefault()).getWeekdays()[weekday + 1]));
        items.add(UItem.asShadow(getString(R.string.CometgramChatStatsInfo)));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
