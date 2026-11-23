# Konsept

Fumiha'nın çıkış noktası basit: e-ink tablette okurken not almak, iki ayrı uygulama arasında gidip gelmek gibi hissettirmemeli. Kitap, kalem ve defter tek bir akışın parçaları.

## Üç yüzey

**Kitaplık.** Açılışta karşılayan ekran. Son okunan kitap kaldığı yerde, son defter kaldığı sayfada açılır. Kitaplar Android'in klasör izniyle bulunur; dosyalar yerinde kalır, Fumiha yalnız kataloğu ve okuma verisini tutar.

**Okuyucu.** Sayfa odakta. Okurken ekranda yalnız durum satırı (saat, pil, bölümdeki yer) kalır. Ortaya dokununca menü açılır; menüdeki her bölüm (Gezin, Görünüm, Kalem, Defter, Diğer) kendi küçük panelini getirir ve okumaya dönünce kaybolur.

**Defter.** Okurken işaretlenen pasaj deftere alıntı olarak düşer. Yanına kalemle yazılır, altına klavyeyle not eklenir. Alıntı kaynağını unutmaz: dokununca kitaptaki yerine gidilir, oradan aynı defter sayfasına dönülür. Yatay ekranda kitap solda, defter sağda yan yana açılabilir.

## İlkeler

- **Yerel önce.** Kitap okuma, not, OCR, sözlük ve sesli okuma ağsız çalışır. Ağ yalnız kullanıcı Calibre kataloğunu açtığında kullanılır.
- **Sayfa kutsal.** Okuma sayfasının üstünde kalıcı hiçbir şey durmaz.
- **E-ink'e göre çiz.** Gölge, soluk gri, sürekli animasyon yok. Her fazladan değişiklik fazladan bir panel yenilemesi demek. [E-ink tasarım dili](e-ink-tasarim.md)
- **Kalem birinci sınıf.** Yazı kalemin ucundan geride kalmamalı, kalem kalkınca da değişmemeli. Bu yüzden BOOX'ta mürekkebi firmware'e çizdiriyoruz. [Kalem](boox/kalem.md)
