# Ekran ve yenileme

Fumiha `onyxsdk-device` ile panelin yenileme kipini, tam yenilemeyi ve ön ışığı yönetir. Bu çağrılar yalnız cihaz BOOX olduğunda yapılır; diğer cihazlarda Android'in normal çizimi kullanılır.

## Profiller

| Profil | Dalga biçimi |
| --- | --- |
| Normal | GU |
| Regal | Metin sayfalarında REGAL, çizgi romanda GU |
| Hızlı | DU |

Profil, uygulamanın kendi kapsamında sayfa görünümünün varsayılan güncelleme kipine yazılır; firmware'in uygulama ayarları buna karışmaz.

## Tam yenileme

- Elle tam yenileme ve isteğe bağlı her N sayfada bir tam yenileme GC ister.
- **Cihaz varsayılanı** seçilirse aralık firmware'e bırakılır.
- Açılan, kapanan ya da değişen çubuklar ve paneller tam yenilemeyle temizlenir. Yoksa önceki simgeler panelde soluk bir iz olarak kalıyor.
- Defter açılıp kapanırken de tam yenileme yapılır.

## Kısmi güncelleme

Kalemle yazarken yalnız değişen bölge güncellenir. Yazı bittikten sonra sayfanın tamamı değil, yalnız çizilen alan geri verilir; sayfa çevirmek ikinci bir panel güncellemesi istemez. Bu geçişte el yazısı yenilemesi (`handwritingRepaint`) kullanılır ki sayfa yanıp sönmesin.

## Ön ışık

Note Air6 C'de parlaklık ve renk sıcaklığı firmware'in kendi sağlayıcılarıyla, cihazın gerçek kademeleri üzerinden ayarlanır. Panel açılınca değer cihazdan okunur, yazıldıktan sonra tekrar okunur, sistem panelinden dönülünce yeniden eşitlenir. İlk sürümdeki sürgüler ışığı hiç değiştirmiyordu; yanlış kanala yazıyorlardı.

PDF kontrastı ve beyazlatma ise belgenin çizimini değiştirir, panelle ilgisi yok. İkisi arayüzde ayrı etiketlenir.

## Dokunma bölgeleri

Kalem kullanılırken kapasitif dokunma belirli bölgelerde kapatılabilir (avuç içi). Bu bölge, kalemden çıkılan her yolda geri açılmalı: Bitti, Geri, belge değişimi, arka plana geçiş. İlk sürümde el kilidiyle çizip Bitti'ye basınca parmak dokunuşu kilitli kalıyordu; kalem kilidi ile kullanıcının dokunma tercihi aynı değeri paylaşıyordu. Şimdi ikisi ayrı tutulur.
