package org.telegram.messenger;

import android.content.ContentResolver;
import android.net.Uri;
import android.provider.DocumentsContract;

import org.json.JSONObject;
import org.telegram.SQLite.SQLiteCursor;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;

import java.io.BufferedWriter;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;

/**
 * wizardsoft: B18 - sohbet dışa aktarma (sade). Yalnız bu cihazdaki yerel mesaj veritabanını okur ve kullanıcının
 * sistem dosya seçicisinde seçtiği dosyaya yazar. Ağ isteği yok, hiçbir şey başka yere gönderilmez.
 * Kapsam: metin + medya türü etiketi + dosya adı; medya dosyaları ve hizmet iletileri dahil değildir; gizli sohbetler
 * ve korumalı (iletme/kaydetme yasaklı) sohbetler arayüzde sunulmaz; korumalı tek tek mesajların içeriği yazılmaz.
 * Sayfa sayfa (400 mesaj) okunur; depolama kuyruğu sayfalar arasında diğer işlere açılır.
 */
public class CometgramChatExport {

    public static final int FORMAT_TEXT = 0;
    public static final int FORMAT_JSON = 1;
    private static final int PAGE = 400;

    public interface Listener {
        /** Ana iş parçacığında çağrılır. */
        void onFinished(int count, boolean ok, boolean cancelled);
    }

    public static final class Job {
        public volatile boolean cancelled;
    }

    private static final class State {
        int account;
        long dialogId;
        String title;
        int format;
        Uri uri;
        Listener listener;
        Job job;
        MessagesStorage storage;
        BufferedWriter writer;
        int count;
        int lastDate = -1;
        int lastMid = 0;
        boolean firstJson = true;
        SimpleDateFormat dateFormat;
        final HashMap<Long, String> names = new HashMap<>();
    }

    public static void start(int account, long dialogId, String title, int format, Uri uri, Job job, Listener listener) {
        final State s = new State();
        s.account = account;
        s.dialogId = dialogId;
        s.title = title == null ? "" : title;
        s.format = format;
        s.uri = uri;
        s.job = job;
        s.listener = listener;
        s.storage = MessagesStorage.getInstance(account);
        s.dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        s.storage.getStorageQueue().postRunnable(() -> {
            try {
                final OutputStream out = ApplicationLoader.applicationContext.getContentResolver().openOutputStream(uri, "wt");
                if (out == null) {
                    finish(s, false, false);
                    return;
                }
                s.writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8), 32 * 1024);
                writeHeader(s);
            } catch (Exception e) {
                FileLog.e(e);
                finish(s, false, false);
                return;
            }
            page(s);
        });
    }

    private static void page(final State s) {
        s.storage.getStorageQueue().postRunnable(() -> {
            if (s.job != null && s.job.cancelled) {
                finish(s, false, true);
                return;
            }
            int rows = 0;
            SQLiteCursor cursor = null;
            try {
                cursor = s.storage.getDatabase().queryFinalized(
                        "SELECT mid, date, data FROM messages_v2 WHERE uid = ? AND mid > 0 AND (date > ? OR (date = ? AND mid > ?)) ORDER BY date ASC, mid ASC LIMIT " + PAGE,
                        s.dialogId, s.lastDate, s.lastDate, s.lastMid);
                while (cursor.next()) {
                    rows++;
                    final int mid = cursor.intValue(0);
                    final int date = cursor.intValue(1);
                    s.lastMid = mid;
                    s.lastDate = date;
                    final NativeByteBuffer data = cursor.byteBufferValue(2);
                    if (data == null) {
                        continue;
                    }
                    TLRPC.Message message = null;
                    try {
                        message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                    } finally {
                        data.reuse();
                    }
                    if (message == null || message instanceof TLRPC.TL_messageService) {
                        continue;
                    }
                    writeMessage(s, message, mid, date);
                }
            } catch (Exception e) {
                FileLog.e(e);
                if (cursor != null) {
                    cursor.dispose();
                }
                finish(s, false, false);
                return;
            }
            cursor.dispose();
            if (rows < PAGE) {
                finish(s, true, false);
            } else {
                page(s);
            }
        });
    }

    private static void writeHeader(State s) throws Exception {
        final String now = s.dateFormat.format(new Date());
        if (s.format == FORMAT_JSON) {
            final JSONObject chat = new JSONObject();
            chat.put("id", s.dialogId);
            chat.put("title", s.title);
            s.writer.write("{\"type\":\"cometgram-chat-export\",\"format\":1,\"exportedAt\":" + JSONObject.quote(now) + ",\"chat\":" + chat.toString()
                    + ",\"note\":" + JSONObject.quote(LocaleController.getString(R.string.CometgramExportNote)) + ",\"messages\":[");
        } else {
            s.writer.write(String.format(Locale.US, LocaleController.getString(R.string.CometgramExportHeader), s.title, String.valueOf(s.dialogId), now));
            s.writer.write("\n");
            s.writer.write(LocaleController.getString(R.string.CometgramExportNote));
            s.writer.write("\n------------------------------------------------------------\n");
        }
    }

    private static void writeMessage(State s, TLRPC.Message message, int mid, int date) throws Exception {
        final boolean protectedMessage = message.noforwards;
        final String sender = senderName(s, message);
        final String text = protectedMessage ? "" : (message.message == null ? "" : message.message);
        String mediaLabel = null;
        String fileName = null;
        final TLRPC.MessageMedia media = MessageObject.getMedia(message);
        if (media != null && !(media instanceof TLRPC.TL_messageMediaEmpty)) {
            if (media instanceof TLRPC.TL_messageMediaPhoto) {
                mediaLabel = LocaleController.getString(R.string.AttachPhoto);
            } else if (media instanceof TLRPC.TL_messageMediaDocument && media.document != null) {
                final TLRPC.Document doc = media.document;
                if (MessageObject.isStickerDocument(doc)) {
                    mediaLabel = LocaleController.getString(R.string.AttachSticker);
                } else if (MessageObject.isRoundVideoDocument(doc)) {
                    mediaLabel = LocaleController.getString(R.string.AttachRound);
                } else if (MessageObject.isVoiceDocument(doc)) {
                    mediaLabel = LocaleController.getString(R.string.AttachAudio);
                } else if (MessageObject.isGifDocument(doc)) {
                    mediaLabel = LocaleController.getString(R.string.AttachGif);
                } else if (MessageObject.isVideoDocument(doc)) {
                    mediaLabel = LocaleController.getString(R.string.AttachVideo);
                } else if (MessageObject.isMusicDocument(doc)) {
                    mediaLabel = LocaleController.getString(R.string.AttachMusic);
                } else {
                    mediaLabel = LocaleController.getString(R.string.AttachDocument);
                }
                if (!protectedMessage && doc.attributes != null) {
                    for (int i = 0; i < doc.attributes.size(); i++) {
                        final TLRPC.DocumentAttribute attribute = doc.attributes.get(i);
                        if (attribute instanceof TLRPC.TL_documentAttributeFilename && attribute.file_name != null) {
                            fileName = attribute.file_name;
                            break;
                        }
                    }
                }
            } else if (media instanceof TLRPC.TL_messageMediaGeo || media instanceof TLRPC.TL_messageMediaGeoLive || media instanceof TLRPC.TL_messageMediaVenue) {
                mediaLabel = LocaleController.getString(R.string.AttachLocation);
            } else if (media instanceof TLRPC.TL_messageMediaContact) {
                mediaLabel = LocaleController.getString(R.string.AttachContact);
            } else if (media instanceof TLRPC.TL_messageMediaPoll) {
                mediaLabel = LocaleController.getString(R.string.Poll);
            } else {
                mediaLabel = LocaleController.getString(R.string.CometgramExportOtherMedia);
            }
        }
        if (text.isEmpty() && mediaLabel == null && !protectedMessage) {
            return;
        }
        if (s.format == FORMAT_JSON) {
            final JSONObject o = new JSONObject();
            o.put("id", mid);
            o.put("date", date);
            o.put("from", sender);
            o.put("fromId", MessageObject.getFromChatId(message));
            o.put("out", message.out);
            if (protectedMessage) {
                o.put("protected", true);
            } else {
                o.put("text", text);
            }
            if (mediaLabel != null) {
                o.put("media", mediaLabel);
            }
            if (fileName != null) {
                o.put("file", fileName);
            }
            if (message.reply_to != null && message.reply_to.reply_to_msg_id != 0 && !message.reply_to.forum_topic) {
                o.put("replyTo", message.reply_to.reply_to_msg_id);
            }
            if (message.fwd_from != null) {
                o.put("forwarded", true);
            }
            if (!s.firstJson) {
                s.writer.write(",");
            }
            s.firstJson = false;
            s.writer.write("\n");
            s.writer.write(o.toString());
        } else {
            final StringBuilder line = new StringBuilder();
            line.append('[').append(s.dateFormat.format(new Date(date * 1000L))).append("] ").append(sender).append(": ");
            if (protectedMessage) {
                line.append('[').append(LocaleController.getString(R.string.CometgramExportProtected)).append(']');
            } else {
                if (mediaLabel != null) {
                    line.append('[').append(mediaLabel);
                    if (fileName != null) {
                        line.append(": ").append(fileName);
                    }
                    line.append(']');
                    if (!text.isEmpty()) {
                        line.append(' ');
                    }
                }
                line.append(text.replace("\r\n", "\n").replace("\n", "\n    "));
            }
            line.append('\n');
            s.writer.write(line.toString());
        }
        s.count++;
    }

    private static String senderName(State s, TLRPC.Message message) {
        final long fromId = MessageObject.getFromChatId(message);
        if (fromId == 0) {
            return s.title;
        }
        String name = s.names.get(fromId);
        if (name == null) {
            final MessagesController controller = MessagesController.getInstance(s.account);
            if (fromId > 0) {
                final TLRPC.User user = controller.getUser(fromId);
                name = user != null ? UserObject.getUserName(user) : null;
            } else {
                final TLRPC.Chat chat = controller.getChat(-fromId);
                name = chat != null ? chat.title : null;
            }
            if (name == null || name.trim().isEmpty()) {
                name = "id" + fromId;
            }
            s.names.put(fromId, name);
        }
        return name;
    }

    private static void finish(final State s, final boolean ok, final boolean cancelled) {
        boolean success = ok;
        try {
            if (s.writer != null) {
                if (ok && s.format == FORMAT_JSON) {
                    s.writer.write("\n],\"count\":" + s.count + "}\n");
                }
                s.writer.flush();
                s.writer.close();
            }
        } catch (Exception e) {
            FileLog.e(e);
            success = false;
        }
        if (!success) {
            try {
                final ContentResolver resolver = ApplicationLoader.applicationContext.getContentResolver();
                DocumentsContract.deleteDocument(resolver, s.uri);
            } catch (Throwable ignore) {
            }
        }
        final boolean finalOk = success;
        AndroidUtilities.runOnUIThread(() -> s.listener.onFinished(s.count, finalOk, cancelled));
    }
}
