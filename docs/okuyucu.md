# Okuyucu

## Menü

Sayfanın ortasına dokununca alttan tek bir şerit açılır.

- **Gezin** — içindekiler, sayfaya git, kitap içi arama, yer imleri, sayfa önizleme ızgarası. İçindekileri olmayan PDF'te doğrudan önizlemeye geçilir. Bir yere atlayınca önceki konuma dönüş burada durur.
- **Görünüm** — PDF'te sığdırma, kırpma, sütun düzeni, ton; EPUB'da yazı boyutu, yazı tipi, aralıklar.
- **Kalem** — kalem çubuğunu sayfaya getirir.
- **Defter** — kitabın defterini açar.
- **Diğer** — sesli okuma, OCR, ekran ve yenileme ayarları gibi seyrek işler.

Sayfa çevirmek için kenarlara dokunulur, ses tuşları ya da cihazın sayfa tuşları kullanılır. Ses tuşları varsayılan olarak sayfa çevirir.

## PDF

- Sığdırma ve yakınlaştırma, otomatik ve elle kırpma (tek ve çift sayfalar için ayrı), özel bölgeler.
- Makale sütunlarının algılanması ve sütun sütun okuma.
- Sağdan sola çizgi roman düzeni, çift sayfa görünümü.
- Kontrast ve beyazlatma; sürüklerken önizlenir, bırakınca kaydedilir. Görünüm kitap başına ya da klasör başına hatırlanır.
- **Metin görünümü.** Sayfa koordinatlarından yeniden dizilmiş metin; şekiller ve altyazıları yerinde kalır.
- **Karşılaştırma bölmesi.** Aynı ya da başka bir PDF ikinci bölmede, kendi konumuyla açılır.

## OCR

Metin katmanı olmayan taranmış sayfalar cihazda ML Kit ile tanınır. Sonuç önbelleğe yazılır; arama, metin seçimi, alıntı ve sesli okuma bu metni kullanır.

Çift sayfa taramaları ayrı sorun çıkardı: bütün kare tek seferde tanınınca iki yarının harfleri de küçülüyor ve okuma sırası karışıyordu. Şimdi üç kip var: tek kare, otomatik ve elle bölme. Otomatik kip, satırlar ayrım çizgisinin iki yanında güvenle toplanabiliyorsa tek kareyi kullanır, yoksa iki yarıyı ayrı tanır. Her durumda sol sayfa önce okunur ve kutular özgün PDF koordinatlarında kalır. Satır sonunda tireyle bölünen sözcükler birleşik aranır.

## Sesli okuma

EPUB, düz metin, DjVu ve PDF'ler cihazdaki çevrimdışı seslerle okunur. PDF'te metin sırasıyla gömülü katmandan, önbellekteki OCR'dan ya da o anda yapılan tanımadan gelir. Sonraki sayfa, geçerli sayfa okunurken hazırlanır. Şekil içindeki yazılar ve satır sonu tireleri konuşmaya girmez.

Okuma ekranda görünen ilk satırdan başlar. Sıradaki cümle, söylenen cümle bitmeden ses motoruna verilir; cümleler arasında boşluk duyulmaz. Söylenen cümle sayfada işaretlenir ve sayfa cümleyle birlikte çevrilir; düz metinde sayfa sonuna taşan cümle bölünmeden okunur.

Ekran kapanınca ya da başka bir uygulamaya geçilince okuma sürer. Bunun için okuma boyunca bir ön plan hizmeti çalışır; bildirimden, kulaklık ve Bluetooth tuşlarından duraklatılır, sürdürülür, durdurulur. Arama gelince ya da başka bir uygulama ses çalınca okuma bekler, kulaklık çıkarılınca duraklar. Okuma durunca hizmet de kapanır.

**Tek cümle görünümü.** Sesli okuma şeridindeki **Tek cümle** düğmesi sayfayı kaldırır: okunan cümle ekranın ortasında büyük harflerle tek başına durur, bir önceki cümle üstte soluk kalır. Uzaktan dinlerken ya da yalnız göz ucuyla takip ederken sayfanın küçük harfleri yerine bunu okumak kolaydır. Tireler kaldırılır, cümle bölünmez. **Sayfa** düğmesi sayfa görünümüne döner.

**Hız ve uyku.** Hız 0,8× ile 2× arasında seçilir. Uyku zamanlayıcısı okumayı 15, 30 ya da 60 dakika sonra ya da bölüm bitince durdurur; bölüm sonunda ses kısılarak biter.

<p align="center">
  <img src="images/tr-08.jpg" width="31%" alt="Tek cümle görünümü">
  <img src="images/tr-11.jpg" width="31%" alt="Hız ve uyku">
  <img src="images/ios/iphone-04.jpg" width="20%" alt="iPhone'da tek cümle görünümü">
</p>

## İşaretler

Metin seçilince seçimin altına yaslanan bir şerit açılır: vurgu, alt çizgi, üstü çizili, dalgalı çizgi, deftere ekle, sözlük, kopyala, paylaş. Bir vurguya el yazısıyla not eklenebilir. Kalemle yapılan fosforlu ve alt çizgi işaretleri en yakın metin satırına oturur ve Notlar'da kapsadıkları sözcüklerle listelenir.

Notlar HTML, Markdown ya da PDF olarak dışa aktarılır. Kalem izleri PDF'e sayfa etiketleriyle geçer.

## Dikey Japonca

Japonca ve Çince sağdan sola kitaplar dikey yazıyla, furiganasıyla açılır. EPUB motoru bu kitapları kaydırmalı kipe alıp sütun yüksekliğini yatay bir satırın uzunluğuyla sınırlıyor; metin ekranın ortasında dar bir bant olarak kalıyordu. Fumiha sayfa yüklenince bu sınırı kaldırır, sütun ekranın boyunu doldurur.

## Sözlük

StarDict (`.ifo`, `.idx`/`.idx.gz`, `.dict`/`.dict.dz`, isteğe bağlı `.syn`) ve TSV sözlükleri içe aktarılır; arama tamamen cihazda yapılır.
