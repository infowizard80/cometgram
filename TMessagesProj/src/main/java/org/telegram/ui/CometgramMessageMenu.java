package org.telegram.ui;

import org.telegram.messenger.CometgramSettings;
import org.telegram.messenger.R;

import java.util.ArrayList;

/**
 * wizardsoft: B21 - Mesaj menüsünden (mesaja basılı tutunca açılan menü) az kullanılan öğeleri gizleme.
 *
 * Yalnız aşağıdaki "güvenli" öğeler gizlenebilir; Yanıtla, İlet, Kopyala, Düzenle, Sil ve Şikâyet et hiçbir zaman gizlenmez
 * (Play kullanıcı içeriği politikası için uygulama içi şikâyet yolu da her zaman görünür kalır). Varsayılan: hiçbiri gizli değil.
 * Gizleme yalnız menüde görünümdür; hiçbir mesaja, sohbete veya sunucuya bir şey olmaz.
 */
public class CometgramMessageMenu {

    /** Gizlenebilir öğe grupları (kimlik = ayar anahtarının sonu). */
    public static final int[] GROUPS = {1, 2, 3, 4, 5, 6, 7, 8};

    /** Grup adları (GROUPS ile aynı sırada). */
    public static final int[] LABELS = {
            R.string.CometgramMenuTranslate, R.string.CometgramMenuTranscribe, R.string.CometgramMenuCopyLink,
            R.string.CometgramMenuPin, R.string.CometgramMenuStats, R.string.CometgramMenuGif,
            R.string.CometgramMenuFavSticker, R.string.CometgramMenuSpeedPromo
    };

    private static int groupOf(int option) {
        switch (option) {
            case ChatActivity.OPTION_TRANSLATE:
                return 1;
            case ChatActivity.OPTION_TRANSCRIBE:
                return 2;
            case ChatActivity.OPTION_COPY_LINK:
                return 3;
            case ChatActivity.OPTION_PIN:
            case ChatActivity.OPTION_UNPIN:
                return 4;
            case ChatActivity.OPTION_STATISTICS:
                return 5;
            case ChatActivity.OPTION_ADD_TO_GIFS:
                return 6;
            case ChatActivity.OPTION_ADD_STICKER_TO_FAVORITES:
            case ChatActivity.OPTION_DELETE_STICKER_FROM_FAVORITES:
                return 7;
            case ChatActivity.OPTION_SPEED_PROMO:
                return 8;
            default:
                return 0;
        }
    }

    public static int hiddenCount() {
        int count = 0;
        for (int group : GROUPS) {
            if (CometgramSettings.menuHidden(group)) {
                count++;
            }
        }
        return count;
    }

    /** Menü listelerinden (üçü aynı sırada, aynı uzunlukta) gizlenen öğeleri çıkarır. Hiçbiri gizli değilse hiçbir şey yapmaz. */
    public static void filter(ArrayList<CharSequence> items, ArrayList<Integer> options, ArrayList<Integer> icons) {
        if (hiddenCount() == 0) {
            return;
        }
        for (int i = options.size() - 1; i >= 0; i--) {
            final int group = groupOf(options.get(i));
            if (group != 0 && CometgramSettings.menuHidden(group)) {
                options.remove(i);
                items.remove(i);
                icons.remove(i);
            }
        }
    }
}
