# Play Console — Ön plan hizmeti (foreground service) beyanları

Fumiha iki ön plan hizmeti kullanır. Bu dosya, Play Console'un "Foreground service
permissions and declarations" bölümünde her tür için verilecek yanıtları ve beyan için
çekilecek kısa videonun senaryosunu içerir.

Kaynaklar: `app/src/main/AndroidManifest.xml`, `VoicePrepare.kt`, `ReadAloudService.kt`.

## Ortak bilgiler

| Alan | VoicePrepareService | ReadAloudService |
| --- | --- | --- |
| Bildirimdeki hizmet türü | `dataSync` | `mediaPlayback` |
| Manifest bildirimi | `android:foregroundServiceType="dataSync"` | `android:foregroundServiceType="mediaPlayback"` |
| Kullanıcı başlatır mı? | Evet — "Bölümü dinlemeye hazırla" | Evet — "Sesli oku" |
| Bildirim (bildirim izni verildiyse görünür) | "prepare_speech" kanalı, ilerleme çubuğu ve "Bitir" düğmesi | "read_aloud" kanalı, kapak, başlık, duraklat/önceki/sonraki/bitir |
| Hizmet başladıktan sonra | Ekran kapanabilir, kitap kapanabilir | Ekran kapanabilir, uygulamadan çıkılabilir |
| Veri ağa gider mi? | Hayır — iş tamamen cihazda | Hayır — ses cihazda üretilir/çalınır |

Her iki hizmet de kullanıcının eylemiyle, uygulama ön plandayken başlatılır. Başlatma
reddedilirse uygulama çökmez; özellik yalnız uygulama açıkken çalışır.

Android 13 ve sonrasında bildirim izni, okuyucu sesli okumayı ya da bölüm hazırlamayı ilk
başlattığında sorulur. İzin verilirse bildirim görünür; reddedilirse iki hizmet de
çalışmayı sürdürür, yalnız bildirim ve üzerindeki düğmeler görünmez.

## 1. VoicePrepareService — `dataSync`

### Ne yapar?

Doğal ses (ONNX Runtime) seçiliyken, bir bölümün sesi okunmadan önce cihazda üretilir ve
uygulamanın kendi deposuna yazılır. Yavaş cihazlarda okuma sırasında duraklama olmaması
için yapılır. Bölüm hazırlanırken ekran kapanabilir veya kitap kapatılabilir; hazırlanan
parçalar saklanır ve yarıda kalan işlem bir sonraki başlatmada kaldığı yerden sürer.

Hizmet **ağdan veri indirmez veya yüklemez**. Yaptığı iş, cihazda uzun süren bir toplu
veri üretimi ve yerel dosyaya yazmadır; `dataSync` türü bu uzun süreli, kullanıcı
başlatmalı veri hazırlama işi için bildirilmiştir. Ses modeli indirmesi bu hizmetin
dışında, uygulama süreci içinde yapılır; yarıda kalan indirme uygulama açılınca sürer.

**Açık karar — `dataSync` mi, `mediaProcessing` mi?** Play'in `dataSync` tanımı veri
aktarımı ve yerel dosya işleme üzerinedir; bu hizmet ağ kullanmadığı için inceleyen kişi
türün neden `mediaProcessing` (Android 15 ve sonrası) olmadığını sorabilir. Gönderimden
önce tür ya gerekçesiyle `dataSync` olarak bırakılmalı ya da değiştirilmelidir; karar
verilene dek bu beyan taslaktır.

### Play beyanı — kullanıcıya faydası

> Doğal sesle sesli okuma, bölümün sesini cihazda önceden üretir. Bu işlem dakikalar
> sürebilir; ekran kapalıyken sürdüğü için kullanıcı kitabı dinlemeye başladığında
> cümleler arasında beklemez. İşlem kullanıcı tarafından "Bölümü dinlemeye hazırla" ile
> başlatılır ve bildirimden ya da uygulamanın içinden durdurulabilir.

### Play beyanı — gecikirse ne olur?

> Ses önceden hazırlanmazsa okuma yine çalışır, ancak yavaş cihazlarda cümleler arasında
> kısa duraklamalar olabilir. Hiçbir kullanıcı verisi kaybolmaz; hazırlanan parçalar
> diskte kalır ve işlem daha sonra sürdürülebilir.

### Teknik notlar (inceleme için)

- Android 15'in altı saatlik `dataSync` sınırı `onTimeout` ile karşılanır: iş durdurulur,
  o ana kadar üretilen ses saklanır.
- Hizmet `START_NOT_STICKY` döner; sistem öldürürse kendiliğinden yeniden başlamaz.
- `PARTIAL_WAKE_LOCK` yalnız hazırlama sürerken tutulur, iş bitince bırakılır.
- Bildirim "Bitir" eylemiyle kullanıcıya durdurma imkânı verir; bildirim izni
  verilmediyse hazırlama uygulamanın içinden ("Bölümü hazırlamayı durdur") durdurulur.

## 2. ReadAloudService — `mediaPlayback`

### Ne yapar?

Sesli okuma başlatıldığında, ekran kapalıyken veya uygulamadan çıkıldığında okumayı
sürdürür. Medya oturumu ve bildirim üzerinden duraklatma, önceki/sonraki cümle ve bitirme
denetimi verir; kulaklık düğmelerini yanıtlar; ses odağı ve uyanık kalma kilidini yönetir.
Ses, cihazın konuşma motoruyla ya da cihazdaki doğal ses modeliyle üretilir.

### Play beyanı — kullanıcıya faydası

> Sesli okuma, kullanıcı ekranı kapatsa veya başka bir uygulamaya geçse de devam eder.
> Bildirim ve kilit ekranı denetimleriyle duraklatılabilir, atlanabilir veya durdurulabilir.
> Bu, okuyucunun temel işlevlerinden biridir.

### Play beyanı — gecikirse ne olur?

> Hizmet çalışmazsa sesli okuma yalnız uygulama ön plandayken sürer; ekran kapanınca veya
> uygulamadan çıkılınca durur. Kullanıcı verisi kaybolmaz; okuma konumu korunur ve
> kaldığı yerden devam edilebilir.

### Teknik notlar (inceleme için)

- Medya oturumu (`MediaSession`) ve `AudioFocus` kullanılır; ses `USAGE_MEDIA` /
  `CONTENT_TYPE_SPEECH` olarak çalınır.
- `PARTIAL_WAKE_LOCK` yalnız okuma sürerken tutulur; duraklatma, bitiş veya görev
  kaldırılınca bırakılır.
- Uygulama son kullanılan uygulamalardan kaydırılırsa okuma durur (`onTaskRemoved`).
- Hizmet `START_NOT_STICKY` döner.

## Beyan videosu — senaryo

Amaç: İki hizmet türünü de kullanıcı eylemiyle, bildirimi görünür şekilde ve ekran
kapalıyken gösteren tek bir kısa video (30–60 sn). Videoda konuşma veya kişisel veri
bulunmasın.

### Çekim öncesi

- Cihazda doğal ses modeli indirilmiş olsun (sesli okuma araçlarındaki "Sesler" sayfası).
- Bildirim izni verilmiş olsun; temiz kurulumda izin, sesli okuma ya da bölüm hazırlama
  ilk başlatıldığında sorulur — videoda "İzin ver" seçilsin.
- Ekran kaydı temiz bir kütüphaneyle başlasın; kitap adları kişisel olmasın.

### VoicePrepareService (0:00–0:25)

1. Bir kitap açın, sesli okuma ayarlarından doğal sesi seçin.
2. "Bölümü dinlemeye hazırla"ya dokunun — kullanıcı eylemi net görünsün.
3. Bildirimin çıktığını ve ilerleme çubuğunu gösterin; "Bitir" düğmesi görünsün.
4. Güç düğmesiyle ekranı kapatın (kayıt ekran kapalıyken de sürsün) veya uygulamadan
   çıkın; birkaç saniye sonra bildirimde ilerlemenin sürdüğünü gösterin.
5. Ekranı açın, hazırlamanın bittiğini ve sesli okumanın beklemeden başladığını gösterin.

### ReadAloudService (0:25–0:50)

1. Sesli okumayı başlatın; cümlenin ekranda vurgulandığını gösterin.
2. Güç düğmesiyle ekranı kilitleyin; kilit ekranında medya denetimlerini ve okumanın
   sürdüğünü gösterin.
3. Bildirimden duraklatın, sonra devam ettirin; "Bitir" ile durdurun.
4. Okuma durunca bildirimin kaybolduğunu gösterin.

### Yükleme

- Videoyu listelenmemiş (unlisted) olarak yükleyin; bağlantıyı Play Console'daki her iki
  hizmet beyanına da yapıştırın.
- Video açıklamasına şunu yazın: "Fumiha — VoicePrepareService (dataSync) ve
  ReadAloudService (mediaPlayback) kullanıcı eylemiyle başlar; bildirim izni
  verildiğinde bildirim görünür."
