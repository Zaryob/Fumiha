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
| Dolma kalem | Fountain | `NeoFountainPen`, firmware'in kurduğu genişlikle |
| Tükenmez | Fountain (hızlı kalem, düşük basınç duyarlılığı) | Basınç çizgi boyunca yumuşatılır, üst üste binen yuvarlak izlerle çizilir |
| Kurşun kalem | Charcoal V2 | `NeoCharcoalPenV2`, kalemin eğimiyle; tam mürekkep |
| Kömür | Charcoal | `NeoCharcoalPen`; tam mürekkep |
| Fırça | Neo Brush | `NeoBrushPen` |
| Fosforlu | Marker | Sabit genişlik |

Yol boyunca öğrenilenler:

- Düz kurşun kalem stilini firmware canlı çizmiyor; çizgi ancak sayfa yenilenince görünüyordu. Tükenmez ve kurşun kalem bu yüzden firmware'in çizebildiği motorlara bağlandı.
- Tükenmezi tam basınçla yeniden çizmek çizgiyi kalınlaştırıyordu; firmware'in hızlı kalemi basınca az da olsa uyuyor.
- Kurşun kalem ve kömürü firmware yazarken tam mürekkeple çiziyor; soluk yeniden çizilince kalem kalkınca açılıyordu.

## Silgi ve kement

Silginin izini de firmware çizer: çizgi silgide yumuşak bir bant, alan silgisinde kesik çizgi. Mürekkep kalem kalkınca silinir ve ekran kısa bir süre sonra geri verilir ki iz de gitsin. Üç kip var: bütün çizgiyi silmek, kapalı alanı temizlemek ve yalnız dokunduğu kısmı silmek.

Kementin halkasını uygulama çizince e-ink'te yenileme yenileme takılıyordu. Şimdi firmware alan silgisinin kesik çizgisiyle çiziyor.

## El ve kalem

Ham çizim açıkken sayfaya yaslanan el kendi mürekkebini bırakıyordu. BOOX kalem motoru olan cihazda parmak artık yazmaz, yalnız dokunur. Kalem motoru olmayan cihazda parmakla yazmak açık kalır.

## Çizim alanı

`TouchHelper` örnekleri hedef görünümün koordinatlarında verir. Fumiha sayfanın görünen bölgesini hesaplar, yüzen denetimleri dışarıda bırakır (`setLimitRect` ile istisnalar) ve örnekleri sayfa koordinatlarına çevirir. Kalem indiği anda hedef yüzey ve araç sabitlenir; çizgi teslim edildiğinde hâlâ aynı yüzeyde olup olmadığına bakılır. Böylece geç gelen bir çizgi yeni sayfaya yazılmaz.

Kitap sayfası, defter ve hızlı not aynı köprüyü kullanır.

## Şekiller

Firmware şekil çizmez. Dikdörtgen, ok, alt çizgi gibi şekiller uygulama tarafından çizilir; bunun hikâyesi ayrı: [Şekil sürükleme](sekil-surukleme.md).
