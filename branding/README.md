# Cometgram marka varlıkları

- Seçilen yön: **A · Kuyruklu yıldız kıvılcımı**. Kuyruklu yıldızın başı dört köşeli yapay zekâ kıvılcımı.
- Renkler: `#2563EB` → `#4338CA` (kobalt → indigo). Telegram mavisi (#2AABEE), kâğıt uçak ve daire ikon kullanılmaz.
- `generate_icons.py`: tüm Android ikonlarını üretir (`rsvg-convert` + Pillow gerekir). Çıktısı `out/res/`; `TMessagesProj/src/main/res/` içine kopyalanır.
- `store/play_icon_512.png`: Play Console uygulama ikonu (512×512, tam kare; köşeleri Play yuvarlar).
- `store/feature_graphic_1024x500.png`: Play Console öne çıkan görseli.
- Kelime logosu: Inter Bold (SIL OFL). `res/drawable/telegram_logo_2.xml` dosyasında vektör olarak duruyor (kaynak kodda kaynak adı aynı kaldı).
