# Defter

Defter, kitaplardan alınan alıntıları ve kullanıcının kendi notlarını sabit boyutlu kâğıt sayfalarında toplar.

## Sayfa

Her sayfa 3:4 oranlı sabit bir mantıksal alan (1000 × 1333). Alıntılar, metin kutuları ve kalem izleri bu alana göre konumlanır; ekran dönse ya da defter kitabın yanında daralsa da kompozisyon değişmez.

Sayfaya üç şey konur:

- **Alıntı kartı.** Kitaptaki seçimden gelir; kitap adı ve sayfa ya da bölüm bilgisini taşır. Dokununca kaynağa gidilir, oradan aynı defter sayfasına dönülür. Kitap dosyası kaybolsa da alıntının metni okunur.
- **El yazısı.** Okuyucudaki kalemlerin aynısı: aynı uç, basınç ve eğim, aynı çizim kodu. Kitap sayfasında ve defterde yazılan çizgi aynı görünür.
- **Metin.** Sayfada bir yere dokunup klavyeyle yazılır.

## Kitapla birlikte

Okuyucudan tek dokunuşla kitabın defteri açılır. Yatayda kitap solda, defter sağda durur. Defter açılıp kapandığında panel tam yenilemeyle temizlenir; yoksa e-ink'te önceki ekranın izi kalıyor.

Hızlı not da aynı kalem motoruyla yazılır. İlk sürümde hızlı notun yazı alanını uygulama kendisi çiziyordu; e-ink'te kalemi saniyede birkaç kez takip edebildiği için yazı ince ve kesik çıkıyordu. Şimdi yazı alanının konumu okuyucuya bildiriliyor ve mürekkebi cihazın kalem motoru çiziyor. [Kalem](boox/kalem.md)

## Kâğıt şablonları

İlk dört desen (nokta, çizgili, kareli, boş) e-ink'te neredeyse görünmüyordu: çizgiler %12 siyah, noktalar yarı saydamdı. Şablonlar yeniden çizildi:

- Kategorili yerleşik şablon kataloğu ve görsel seçici.
- İsteğe bağlı **kapak**: seçilirse defterin ilk sayfası kapak olur, içerik ikinci sayfadan başlar.
- **Özel şablon**: bir resimden ya da PDF'in seçilen sayfasından kâğıt eklenir.
- Şablon sayfa başına değiştirilebilir; yeni sayfa bir öncekinin kâğıdıyla açılır.

Bütün şablonlar ve kapaklar Compose'dan bağımsız tek bir `Canvas` çizicisinden geçer; tam sayfa, defter listesindeki küçük önizleme ve ileride ana ekran bileşeni aynı kodu kullanır. Desen esnetilmez, döşenir. Özel şablon görselleri ana iş parçacığı dışında çözülür.
