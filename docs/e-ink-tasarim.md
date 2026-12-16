# E-ink tasarım dili

İlk ekranlar bir tablet uygulaması gibi çizilmişti: gölgeler, gri dolgular, çerçeveli düğme ızgaraları, sayfanın üstünde yüzen denetimler. Hepsi e-ink'te bozuluyor. Gölge basamaklı gri bir leke oluyor, soluk çizgi ve açık gri yazı kayboluyor, ekranda değişen her şey bir yenileme daha istiyor.

## Kurallar

- **Gölge yok.** Yüzen her şey (kalem çubuğu, panel, seçim şeridi) düz bir çerçeve alır.
- **Çizgi ya tam mürekkep ya hiç.** Yarı saydam ayırıcılar panelde görünmez.
- **Seçim çerçeveyle ya da alt çizgiyle.** Gri dolgulu rozet ve sekme zemini yok.
- **Simge yerine sözcük** — birbirine benzeyen küçük simgeler e-ink'te ayırt edilmiyor. Kalem çubuğu istisna: uçlar simgeyle yazıdan daha hızlı tanınıyor.
- **Liste, ızgaradan iyidir.** Aynı yükseklikte satırlar; panel kaydırma gerektirmez.
- **Sayfanın üstünde bir şey durmaz.** Denetimler menüden açılır ve menüyle kapanır.
- **Dokunma hedefi en az 48 dp.** Kalem yuvaları ve sık kullanılan kalem düğmeleri 56 dp.
- **Animasyon yok.** Açılan, kapanan ya da değişen çubuklar tam yenilemeyle temizlenir ki simgeleri panelde iz bırakmasın.
- **Menü açılınca sayfa kaymaz.** Sayfanın yeniden dizilmesi tüm ekranın yenilenmesi demek.

## Ekran boyları

Uygulama tablette doğdu; telefonda ve yan tutulan telefonda da aynı kurallar geçerli, yalnız yerleşim değişir.

- **Telefon (480 dp'den dar):** üst çubukta uygulamanın adı yok, *Kitaplık* ve *Defterler* her zaman görünür. Dar kapağın altında yazarın yanına yalnız ilerleme yazılır.
- **Alçak ekran (480 dp'den kısa, yan tutulan telefon):** okunan kitap ve son defter kapakların üstünde değil yanında durur. Menü paneli sayfanın yerini tümüyle alır. Defterin başlığı ile araçları tek çubuktadır.
- **İki sütun** yalnız kitap 700 dp ya da daha genişse açılır; daha darında satıra dört kelime kalıyordu.
- **Bölünmüş görünüm** 700 dp'nin altında yan yana değil, *Kitap* ve *Defter* sekmeleriyle gösterilir.
- **Kapak ile altındaki yazı aynı sol kenarda** başlar.
- **Önemli bilgi kısaltılmaz:** kalan süre sığmazsa ikinci satıra iner.

## Renk

Kaleido 3 renkli panel renkleri soluk gösteriyor. Renk yalnız ek bilgi; seçili durum her zaman şekil, çerçeve ya da metinle de belli. Kâğıt sıcak beyaz, mürekkep koyu ve tek ton.
