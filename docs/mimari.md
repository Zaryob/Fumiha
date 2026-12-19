# Mimari

## Modüller

| Modül | İçerik |
| --- | --- |
| `app` | Android yaşam döngüsü, dosya erişimi (SAF), SQLite, belge motorunun Android tarafı, OCR, sözlük, sesli okuma, Calibre, BOOX köprüleri |
| `engine` | Biçim tanımları ve `DocumentEngine` sözleşmesi |
| `data` | Compose durumu ve tek yönlü durum güncellemesi (reducer) |
| `core-ui` | Tema, ölçüler, ortak bileşenler |
| `library` | Kitaplık ve defter listesi ekranları |
| `reader` | Okuma yüzeyi, menü panelleri, kalem çubuğu |

Uygulamanın girişi `ReadingActivity`. Kitap, not, görünüm ve gezinme komutları `ReadingModel` üzerinden geçer; arayüz modülleri yalnız durumu çizer ve olay gönderir.

## Belge motoru

`AndroidDocumentEngine` dosyanın biçimine bakıp uygun okuyucuyu seçer.

| Biçim | Nasıl açılıyor |
| --- | --- |
| PDF | Android `PdfRenderer`. Metin katmanı varsa oradan, yoksa ML Kit ile cihazda tanınan metin. |
| EPUB | EPUB motoru. Konum, motorun kendi konum kaydı (locator) olarak saklanır. |
| CBZ, CBR | Arşivdeki görüntüler sabit sayfa olarak. CBR yalnız sıkıştırmasız girdilerle. |
| TXT, FB2, MOBI | Fumiha'nın kendi sayfalı metin motoru. MOBI'de DRM'siz ve desteklenen sıkıştırmalar. |

## Veri

Katalog ve okuma verisi `SQLiteOpenHelper` ile yerel bir veritabanında. Kitabın kimliği dosya konumundan ayrı tutulur; dosya taşınırsa kitap yeniden bağlanabilir. Notlar, vurgular, yer imleri, kalem izleri, okuma oturumları ve defterler aynı veritabanında.

- **PDF** işaretleri sayfa numarası ve belge koordinatlarıyla saklanır; yakınlaştırma ve kırpma işaretleri kaydırmaz.
- **EPUB** işaretleri locator ve alıntı metniyle saklanır; yazı boyutu değişse de aynı pasaja döner.
- **Yedek** JSON olarak dışa ve içe aktarılır. Kitap dosyalarının kendisi yedeğe girmez.

Şema değişiklikleri sırayla uygulanan geçişlerle yapılır ve her geçiş iki kez çalışsa da bozulmayacak şekilde yazılır.
