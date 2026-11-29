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

## Renk

Kaleido 3 renkli panel renkleri soluk gösteriyor. Renk yalnız ek bilgi; seçili durum her zaman şekil, çerçeve ya da metinle de belli. Kâğıt sıcak beyaz, mürekkep koyu ve tek ton.
