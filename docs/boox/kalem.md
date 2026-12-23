# Kalem

E-ink panel uygulamanın çizdiğini saniyede birkaç kez gösterebilir. Uygulama kalemi kendisi çizerse yazı geride kalır, ince ve kesik çıkar. BOOX'ta bunun çözümü mürekkebi firmware'e çizdirmek: `onyxsdk-pen` içindeki `TouchHelper` ham çizimi (*raw drawing*) açar, firmware kalemin altındaki çizgiyi doğrudan panele basar, uygulama çizgiyi kalem kalkınca örnekleriyle birlikte alıp kaydeder.

Kâğıt üzerinde bu kadar. Cihazda ortaya çıkan sorunlar aşağıda.

## Firmware yanlış kalemle çiziyordu

`TouchHelper` üzerinden uç, kalınlık ve renk verilse de firmware her çizgiyi firmware'de en son hangi kalem seçiliyse onunla çiziyordu. Sebep: SDK'nın stil ayarları yalnız uygulama tarafında kalıyor, firmware'in fırça motoruna ulaşmıyor.

Çözüm, fırçayı firmware'in kendi el yazısı sınıfına (`android.onyx.ViewUpdateHelper`) doğrudan vermek. Bu sınıf SDK'da yok, yansıma ile çağrılıyor; her çağrı ayrı denenir ki eksik olan biri diğerlerini durdurmasın. Önce başka bir uygulamanın bıraktığı bölge ayarı temizlenir.

Uç, kalınlık ya da renk değişince ham çizim kapatılıp yeniden açılır. Dikkat: `setRawDrawingEnabled(true)` render ayarını sıfırlıyor ve kalemi varsayılana çeviriyor, stil bu çağrıdan **sonra** yeniden uygulanmalı.

Kalem arayüzü değişirken (çubuk açılırken, panel gelirken) ham çizim duraklatılır ve arayüz panele ulaştıktan sonra geri açılır. Yoksa firmware çubuğun üstüne yazıyor.

## Kaydedilen çizgi, firmware'in çizdiğine benzemeli

Kalem kalktıktan yaklaşık bir saniye sonra firmware'in çizdiği izin yerini uygulamanın yeniden çizdiği kayıtlı çizgi alır. İkisi farklı görünürse kullanıcı çizginin kalem kalkınca değiştiğini görüyor. Her uç için ayrı ayar gerekti:

| Uç | Firmware'de | Kayıtlı çizginin çizimi |
| --- | --- | --- |
| Dolma kalem | Fountain, basınca duyarlı | Firmware'in aynı basınçta çizdiği genişlikte, üst üste binen yuvarlak izlerle |
| Tükenmez | Fountain, basınç duyarlılığı 0 | Tek genişlikte, üst üste binen yuvarlak izlerle |
| Kurşun kalem | Charcoal, eğim ölçeği 1 | `NeoCharcoalPen`, aynı eğim ölçeğiyle; ince taneli, tam mürekkep |
| Kömür | Charcoal V2 | `NeoCharcoalPenV2`, kalemin eğimiyle; iri taneli, tam mürekkep |
| Fırça | Neo Brush | `NeoBrushPen` |
| Fosforlu | Marker | Sabit genişlik |

Yol boyunca öğrenilenler:

- Düz kurşun kalem stilini firmware canlı çizmiyor; çizgi ancak sayfa yenilenince görünüyordu. Tükenmez ve kurşun kalem bu yüzden firmware'in çizebildiği motorlara bağlandı.
- Tükenmez ve dolma aynı motoru kullanıyor. Aradaki farkı firmware'e verilen basınç duyarlılığı belirliyor: tükenmezde 0, bu yüzden bastırınca kalınlaşmıyor.
- Dolma kalkınca inceliyordu, çünkü kayıtlı çizgi eski `NeoFountainPen` ile çiziliyordu ve o motor orta basıncı yarıya yakın indiriyor. Genişlik şimdi firmware'in motorundan ölçülen eğriyle bulunuyor: basıncın 0,6'ncı kuvveti, en az iki piksel.
- Kayıtlı noktaları firmware'in yeni dolma motoruna vermek kenarı tırtıklı yapıyor. Noktalar sık ve tam sayıya yuvarlanmış; motor her küçük adımı kalemin dönüşü sanıyor.
- Kurşunla kömür aynı taneyle çizilince ayırt edilmiyordu. Şimdi ayrı motorlardalar.
- Bu ayarları firmware bütün uygulamalar için ortak tutuyor. Ham çizim kapanırken eski değerler geri veriliyor.
- Kurşun kalem ve kömürü firmware yazarken tam mürekkeple çiziyor; soluk yeniden çizilince kalem kalkınca açılıyordu.

## Silgi ve kement

Silginin izini de firmware çizer: çizgi silgide yumuşak bir bant, alan silgisinde kesik çizgi. Mürekkep kalem kalkınca silinir ve ekran kısa bir süre sonra geri verilir ki iz de gitsin. Üç kip var: bütün çizgiyi silmek, kapalı alanı temizlemek ve yalnız dokunduğu kısmı silmek.

Kementin halkasını uygulama çizince e-ink'te yenileme yenileme takılıyordu. Şimdi firmware alan silgisinin kesik çizgisiyle çiziyor.

## El ve kalem

Parmağın yazıp yazmayacağını kalem çubuğu belirler. Çubuk açıkken parmak eldeki kalemle yazar. Çubuk katlıyken sayfa çevirir ve menüyü açar. Kalem sayfaya yaklaşınca çubuk kendiliğinden katlanır, bu yüzden yazarken sayfaya yaslanan el iz bırakmaz. Dokunma kilidi açıkken parmak hiç yazmaz.

Kalem motoru parmağı okumuyor. `TouchHelper.enableFingerTouch`, SDK'nın firmware'e çizdiren yolunda (`SFTouchRender`) boş bir çağrı. Parmak çizgisini uygulama kendisi çizer. Motor ekranı tutarken uygulamanın çizdiği görünmediği için parmak değince `setRawDrawingRenderEnabled(false)` çağrılır. Motor ekranı parmak kalktıktan 1,2 saniye sonra ya da kalem yaklaşınca geri alır.

Parmaktan basınç gelmez ve `Neo*` kalemleri basınçsız çizgiyi çizmez. Fırça düz bir çizgiye dönüyor, kömür dokusunu kaybediyordu. Basınçsız çizgiye şimdi uçlarda azalan, ortada 0,6 olan bir basınç veriliyor.

Yuvarlak kalem düğmesiyle açılan çubuk, motora ayrı adlarla bildirilmeli. İkisi aynı adla kaydedilince yalnız son yerleşen dışarıda kalıyor ve kalem öbürünün üstüne yazıyor.

## Çizim alanı

`TouchHelper` örnekleri hedef görünümün koordinatlarında verir. Fumiha sayfanın görünen bölgesini hesaplar, yüzen denetimleri dışarıda bırakır (`setLimitRect` ile istisnalar) ve örnekleri sayfa koordinatlarına çevirir. Kalem indiği anda hedef yüzey ve araç sabitlenir; çizgi teslim edildiğinde hâlâ aynı yüzeyde olup olmadığına bakılır. Böylece geç gelen bir çizgi yeni sayfaya yazılmaz.

Kitap sayfası, defter ve hızlı not aynı köprüyü kullanır.

## Şekiller

Firmware şekil çizmez. Dikdörtgen, ok, alt çizgi gibi şekiller uygulama tarafından çizilir; bunun hikâyesi ayrı: [Şekil sürükleme](sekil-surukleme.md).
