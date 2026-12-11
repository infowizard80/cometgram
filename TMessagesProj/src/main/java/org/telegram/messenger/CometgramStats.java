package org.telegram.messenger;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.SQLite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.TimeZone;

/**
 * wizardsoft: B19 - kişisel istatistikler. Yalnız bu cihazdaki yerel mesaj veritabanını (geçerli hesap) okur;
 * sonuçlar hiçbir yere gönderilmez, kaydedilmez. Gizli sohbetler (negatif mesaj kimliği) ve henüz gönderilmemiş
 * yerel mesajlar sayılmaz. Değerler yaklaşıktır: yalnız önbellekteki mesajlar vardır, hizmet iletileri de dahil olabilir.
 */
public class CometgramStats {

    public static final int TOP_CHATS = 5;

    public static final class Result {
        public boolean ok;
        public long totalSent;
        public long totalReceived;
        public int sent7, received7, sent30, received30;
        /** Son 30 günde gönderilenlerin yerel saate göre saatlik dağılımı. */
        public final int[] hourSent = new int[24];
        /** En çok gönderilen sohbetler (son 30 gün): {diyalog kimliği, adet}, çoktan aza. */
        public final ArrayList<long[]> topChats = new ArrayList<>();

        /** Son 30 günde en çok gönderilen saat (0-23); hiç gönderim yoksa -1. */
        public int busiestHour() {
            int best = -1;
            int bestCount = 0;
            for (int h = 0; h < 24; h++) {
                if (hourSent[h] > bestCount) {
                    bestCount = hourSent[h];
                    best = h;
                }
            }
            return best;
        }
    }

    public interface Callback {
        void onResult(Result result);
    }

    /** Hesaplama depolama kuyruğunda yapılır; sonuç ana iş parçacığında verilir. */
    public static void compute(final int account, final Callback callback) {
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        storage.getStorageQueue().postRunnable(() -> {
            final Result result = new Result();
            SQLiteCursor cursor = null;
            try {
                final SQLiteDatabase database = storage.getDatabase();
                cursor = database.queryFinalized("SELECT out, COUNT(*) FROM messages_v2 WHERE mid > 0 GROUP BY out");
                while (cursor.next()) {
                    final long count = cursor.longValue(1);
                    if (cursor.intValue(0) == 1) {
                        result.totalSent += count;
                    } else {
                        result.totalReceived += count;
                    }
                }
                cursor.dispose();
                cursor = null;

                final long nowMillis = System.currentTimeMillis();
                final int now = (int) (nowMillis / 1000);
                final int since30 = now - 30 * 86400;
                final int since7 = now - 7 * 86400;
                final int zoneSeconds = TimeZone.getDefault().getOffset(nowMillis) / 1000;
                final HashMap<Long, Integer> perChat = new HashMap<>();
                cursor = database.queryFinalized("SELECT out, date, uid FROM messages_v2 WHERE mid > 0 AND date >= ?", since30);
                while (cursor.next()) {
                    final boolean sent = cursor.intValue(0) == 1;
                    final int date = cursor.intValue(1);
                    final long uid = cursor.longValue(2);
                    if (sent) {
                        result.sent30++;
                        if (date >= since7) {
                            result.sent7++;
                        }
                        final int secondOfDay = (((date + zoneSeconds) % 86400) + 86400) % 86400;
                        result.hourSent[secondOfDay / 3600]++;
                        if (!DialogObject.isEncryptedDialog(uid)) {
                            final Integer old = perChat.get(uid);
                            perChat.put(uid, old == null ? 1 : old + 1);
                        }
                    } else {
                        result.received30++;
                        if (date >= since7) {
                            result.received7++;
                        }
                    }
                }
                final ArrayList<Map.Entry<Long, Integer>> entries = new ArrayList<>(perChat.entrySet());
                Collections.sort(entries, (a, b) -> b.getValue() - a.getValue());
                for (int i = 0; i < entries.size() && i < TOP_CHATS * 3; i++) {
                    result.topChats.add(new long[]{entries.get(i).getKey(), entries.get(i).getValue()});
                }
                result.ok = true;
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) {
                    cursor.dispose();
                }
            }
            AndroidUtilities.runOnUIThread(() -> callback.onResult(result));
        });
    }

    /** Tek bir sohbetin cihazdaki mesajlarından hesaplanan özet (salt okuma; yaklaşık). */
    public static final class ChatResult {
        public boolean ok;
        public long sent;
        public long received;
        /** Cihazdaki en eski mesajın tarihi (unix saniye); yoksa 0. */
        public int firstDate;
        public int sent7, received7, sent30, received30;
        /** Tüm cihazdaki mesajların yerel saate göre saatlik dağılımı. */
        public final int[] hourAll = new int[24];
        /** Haftanın gününe göre dağılım; 0 = pazar. */
        public final int[] weekdayAll = new int[7];

        public int busiestHour() {
            int best = -1;
            int bestCount = 0;
            for (int h = 0; h < 24; h++) {
                if (hourAll[h] > bestCount) {
                    bestCount = hourAll[h];
                    best = h;
                }
            }
            return best;
        }

        /** 0 = pazar ... 6 = cumartesi; mesaj yoksa -1. */
        public int busiestWeekday() {
            int best = -1;
            int bestCount = 0;
            for (int d = 0; d < 7; d++) {
                if (weekdayAll[d] > bestCount) {
                    bestCount = weekdayAll[d];
                    best = d;
                }
            }
            return best;
        }
    }

    public interface ChatCallback {
        void onResult(ChatResult result);
    }

    /** Depolama kuyruğunda tek sorgu (gönderen/alan + tarih); sonuç ana iş parçacığında verilir. Gizli sohbetler için çağrılmaz. */
    public static void computeChat(final int account, final long dialogId, final ChatCallback callback) {
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        storage.getStorageQueue().postRunnable(() -> {
            final ChatResult result = new ChatResult();
            SQLiteCursor cursor = null;
            try {
                final long nowMillis = System.currentTimeMillis();
                final int now = (int) (nowMillis / 1000);
                final int since30 = now - 30 * 86400;
                final int since7 = now - 7 * 86400;
                final int zoneSeconds = TimeZone.getDefault().getOffset(nowMillis) / 1000;
                cursor = storage.getDatabase().queryFinalized("SELECT out, date FROM messages_v2 WHERE uid = ? AND mid > 0", dialogId);
                while (cursor.next()) {
                    final boolean sent = cursor.intValue(0) == 1;
                    final int date = cursor.intValue(1);
                    if (sent) {
                        result.sent++;
                    } else {
                        result.received++;
                    }
                    if (result.firstDate == 0 || date < result.firstDate) {
                        result.firstDate = date;
                    }
                    final long local = (long) date + zoneSeconds;
                    final int secondOfDay = (int) (((local % 86400) + 86400) % 86400);
                    result.hourAll[secondOfDay / 3600]++;
                    final long day = local / 86400;
                    result.weekdayAll[(int) (((day + 4) % 7 + 7) % 7)]++;
                    if (date >= since30) {
                        if (sent) {
                            result.sent30++;
                            if (date >= since7) {
                                result.sent7++;
                            }
                        } else {
                            result.received30++;
                            if (date >= since7) {
                                result.received7++;
                            }
                        }
                    }
                }
                result.ok = true;
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) {
                    cursor.dispose();
                }
            }
            AndroidUtilities.runOnUIThread(() -> callback.onResult(result));
        });
    }
}
