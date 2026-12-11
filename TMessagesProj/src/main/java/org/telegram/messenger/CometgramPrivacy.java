package org.telegram.messenger;

import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Locale;

/**
 * wizardsoft: B51 - Dosya olarak gönderilen fotoğraflardan (JPEG, PNG, WebP) konum, telefon/kamera ve zaman bilgisini siler.
 *
 * Kullanıcının asıl dosyasına ASLA dokunmaz: önce uygulamanın önbelleğine kopyalar, temizlemeyi kopyada yapar ve kopyayı gönderir.
 * Fotoğrafın dönüklüğü (Orientation) korunur. Dönüş değeri:
 *  - aynı yol: bu dosya türü kapsam dışı (video, belge vb.) ya da temizlenecek bilgi yok → olduğu gibi gönderilir;
 *  - yeni yol: temizlenmiş kopya;
 *  - null: kapsamdaki bir fotoğraf temizlenemedi → GÖNDERİLMEZ (bilgi sızdırmamak için eski haliyle gönderilmez).
 */
public class CometgramPrivacy {

    /** Silinen EXIF alanları (androidx ExifInterface'in kullandığı etiket adları). "Orientation" bilerek yok. */
    private static final String[] TAGS = {
            "GPSAltitude", "GPSAltitudeRef", "GPSAreaInformation", "GPSDateStamp", "GPSDestBearing", "GPSDestBearingRef",
            "GPSDestDistance", "GPSDestDistanceRef", "GPSDestLatitude", "GPSDestLatitudeRef", "GPSDestLongitude",
            "GPSDestLongitudeRef", "GPSDifferential", "GPSDOP", "GPSHPositioningError", "GPSImgDirection", "GPSImgDirectionRef",
            "GPSLatitude", "GPSLatitudeRef", "GPSLongitude", "GPSLongitudeRef", "GPSMapDatum", "GPSMeasureMode",
            "GPSProcessingMethod", "GPSSatellites", "GPSSpeed", "GPSSpeedRef", "GPSStatus", "GPSTimeStamp", "GPSTrack",
            "GPSTrackRef", "GPSVersionID",
            "Make", "Model", "Software", "Artist", "Copyright", "ImageDescription", "UserComment", "MakerNote",
            "CameraOwnerName", "BodySerialNumber", "LensMake", "LensModel", "LensSerialNumber", "LensSpecification",
            "DateTime", "DateTimeOriginal", "DateTimeDigitized", "OffsetTime", "OffsetTimeOriginal", "OffsetTimeDigitized",
            "SubSecTime", "SubSecTimeOriginal", "SubSecTimeDigitized", "ImageUniqueID"
    };

    /** Yalnız debug derlemede: son birkaç temizleme/gönderim satırını saklar ve günlüğe yazar (Cometgram ayarlarında gösterilir). */
    public static void debugLog(String line) {
        if (!BuildVars.DEBUG_VERSION) {
            return;
        }
        android.util.Log.d("CometgramPrivacy", line);
        try {
            final android.content.SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences("cometgram_prefs", android.content.Context.MODE_PRIVATE);
            final String old = prefs.getString("cg_dbg_clean", "");
            final StringBuilder sb = new StringBuilder(new java.text.SimpleDateFormat("HH:mm:ss", Locale.US).format(new java.util.Date())).append(' ').append(line);
            if (!old.isEmpty()) {
                final String[] parts = old.split("\n");
                for (int i = 0; i < parts.length && i < 9; i++) {
                    sb.append('\n').append(parts[i]);
                }
            }
            prefs.edit().putString("cg_dbg_clean", sb.toString()).apply();
        } catch (Throwable ignore) {
        }
    }

    public static String debugLogText() {
        try {
            final String text = ApplicationLoader.applicationContext.getSharedPreferences("cometgram_prefs", android.content.Context.MODE_PRIVATE).getString("cg_dbg_clean", "");
            return text.isEmpty() ? "(no entries yet)" : text;
        } catch (Throwable e) {
            return "(error)";
        }
    }

    public static String stripPhotoMetadata(String path) {
        if (path == null || !CometgramSettings.stripExif()) {
            return path;
        }
        final String lower = path.toLowerCase(Locale.ROOT);
        if (!(lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp"))) {
            return path;
        }
        final File source = new File(path);
        if (!source.isFile()) {
            return path;
        }
        File copy = null;
        try {
            final File dir = new File(new File(FileLoader.checkDirectory(FileLoader.MEDIA_DIR_CACHE), "cg_clean"), String.valueOf(System.nanoTime()));
            if (!dir.mkdirs() && !dir.isDirectory()) {
                return null;
            }
            copy = new File(dir, source.getName());
            try (FileInputStream in = new FileInputStream(source); FileOutputStream out = new FileOutputStream(copy)) {
                final byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
            }
            final ExifInterface exif = new ExifInterface(copy.getAbsolutePath());
            final boolean hadGps = BuildVars.DEBUG_VERSION && exif.getLatLong() != null;
            final String hadModel = BuildVars.DEBUG_VERSION ? exif.getAttribute("Model") : null;
            boolean changed = false;
            for (String tag : TAGS) {
                if (exif.getAttribute(tag) != null) {
                    exif.setAttribute(tag, null);
                    changed = true;
                }
            }
            if (changed) {
                exif.saveAttributes();
            }
            if (BuildVars.DEBUG_VERSION) {
                boolean stillGps = false;
                try {
                    stillGps = new ExifInterface(copy.getAbsolutePath()).getLatLong() != null;
                } catch (Throwable ignore) {
                }
                debugLog("clean " + source.getName() + " srcBytes=" + source.length() + " copyBytes=" + copy.length()
                        + " srcHadGps=" + hadGps + " srcModel=" + hadModel + " changed=" + changed + " copyStillGps=" + stillGps);
            }
            return copy.getAbsolutePath();
        } catch (Throwable e) {
            FileLog.e(e);
            if (copy != null) {
                try {
                    copy.delete();
                } catch (Throwable ignore) {
                }
            }
            return null;
        }
    }
}
