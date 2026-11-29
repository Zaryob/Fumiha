# Şekil sürükleme

Kalem çubuğundaki şekiller (çizgi, dikdörtgen, elips, ok ve diğerleri) ile kalemle yapılan alt çizgi ve üstü çizili işaretler, kalem sürüklenirken önizlenmeli. Firmware bunları çizemiyor; önizlemeyi uygulama çizmek zorunda. Bunu Note Air6 C'de akıcı yapmak birkaç deneme sürdü. Sırasıyla:

1. **Her harekette bütün mürekkep yeniden çiziliyordu.** Şekil ilerledikçe sayfadaki tüm kayıtlı çizgiler cihazın kalem motoruyla baştan çiziliyordu. Kayıtlı çizgiler ayrı bir katmana alındı, yalnız çizilmekte olan şekil yenilendi.
2. **Panel normal kipte yenileniyordu.** Önizlemenin her karesi okuyucunun yenileme kipinden geçiyor, şekil kalemin arkasında kalıyordu. Sürükleme sırasında hızlı siyah-beyaz dalga biçimi denendi. Önceki karelerin panelde gri bir leke bırakmasıyla geri alındı.
3. **Normal yenilemeyi tutmak, yalnız şeklin alanını el yazısı yenilemesiyle güncellemek.** Cihazın kendi çizim örneklerindeki gibi. Yetmedi.
4. **Şekli sayfanın üstünde ayrı şeffaf bir yüzeye çizmek.** Kalem motorunun yüzeyi pencerenin arkasında durduğu için önizleme her harekette bütün sayfanın yeniden çizilmesinden geçiyordu. Ayrı bir yüzey eklendi, her karenin alanı panele elle gönderildi. Şekil yine ancak kalem kalkınca göründü.
5. **Loglar asıl sebebi gösterdi.** Önizleme her karede zamanında çiziliyordu, ama panel uygulamanın çizdiği hiçbir şeyi kalem kalkana kadar göstermiyordu. **Kalem motoru ekranı tutarken, panele başka hiçbir şeyin çizilmesine izin vermiyor.**

## Çözüm

Şekiller ve alt çizgi / üstü çizili işaretler için kalem motoru hiç devreye sokulmaz. Uygulama kalemi sıradan girdi olarak alır ve şekli kendisi çizer. Ayrı önizleme yüzeyi kaldırıldı. El yine yazmaz.

Sürükleme sırasında:

- Normal sayfa yenilemesi beklemeye alınır.
- Yalnız şeklin şu an kapladığı ve bir önceki karede kapladığı alan güncellenir, en hızlı dalga biçimiyle. Sayfanın geri kalanına dokunulmaz, leke kalmaz.
- Güncellemeler panelin yetişebileceğinden hızlı gönderilmez. Önceki denemede istekler kuyrukta birikiyor, şekil kalemden giderek daha çok geri kalıyordu. Her güncelleme bir öncekinden beri değişen her şeyi kapsar.
- Kalem kalkınca normal yenileme döner ve o alan bir kez temiz çizilir.

## Ders

Firmware'in çizebildiği her şeyi (mürekkep, silgi izi, kement halkası) firmware'e bırak. Çizemediği şeyde kalem motorunu tamamen kapat; ikisini aynı anda kullanmaya çalışma.
