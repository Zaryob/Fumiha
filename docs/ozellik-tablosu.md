# Android ve iOS özellik tablosu

Fumiha'nın iki uygulamasında neyin olduğu, neyin eksik ya da farklı olduğu. **Var**: aynı işi görüyor. **Kısmen**: var ama bir yanı eksik. **Yok**: o platformda yok. Ortak koddan (FumihaKit) gelenler iki tarafta da aynı ekranla çalışır.

## Kitaplık

| Özellik | Android | iOS | Not |
| --- | --- | --- | --- |
| Dosya ve klasör ekleme | Var | Kısmen | iOS klasörü bir kez kopyalar; klasör sonradan izlenmez. |
| Klasörleri tarama, klasör görünümü | Var | Yok | |
| Raflar, sıralama, filtre, arama | Var | Var | Ortak ekran. |
| Calibre / OPDS | Var | Var | iOS'ta yerel ağ izni sorulabilir. |
| Kitaplık yedeği (v2) | Var | Var | Aynı dosya iki tarafta açılır. |
| Okuma istatistiği ve günlük hedef | Var | Var | |

## Biçimler

| Biçim | Android | iOS | Not |
| --- | --- | --- | --- |
| PDF | Var | Var | Android Pdfium, iOS PDFKit. |
| EPUB | Var | Var | iOS WebKit ile gösterir. |
| TXT, FB2, MOBI/AZW3 | Var | Var | |
| CBZ, CBR | Var | Kısmen | iOS sıkıştırılmış RAR'ı açmaz, yalnız saklanmış (stored) RAR'ı. |
| DjVu | Var | Var | Ortak çözücü. |
| Aozora metin dosyaları | Var | Yok | |

## Okuyucu

| Özellik | Android | iOS | Not |
| --- | --- | --- | --- |
| Vurgu, altı çizili, üstü çizili, dalgalı, not | Var | Var | Kayıt biçimi ortak (`ReadingRecords.kt`). |
| Seçim menüsü, sözlük, çeviri kartları | Var | Var | Ortak ekran. |
| Dikey Japonca (EPUB) | Var | Kısmen | iOS dikey yazar; satır satır sayfalama Android'de. |
| Furigana'yı gizleme | Var | Yok | |
| PDF otomatik kırpma, çift sayfa bölme | Var | Kısmen | iOS elle kırpma ve okuma bölgesi tutar. |
| PDF yeniden akış (reflow) | Var | Yok | |
| Taranmış PDF'te OCR | Var | Var | Android ML Kit, iOS Vision; Türkçe onarım ikisinde de. |
| Yerel sözlük: TSV, StarDict | Var | Var | |
| Yomitan sözlükleri | Var | Yok | |
| Çevrimdışı çeviri | Var | Var | Android ML Kit, iOS Apple Translation. |
| Türkçe heceleme | Var | Kısmen | |

## Sesli okuma

| Özellik | Android | iOS | Not |
| --- | --- | --- | --- |
| Cihaz sesi | Var | Var | |
| Doğal ses (cihazda üretilir) | Var | Yok | iOS Premium/Siri seslerini tercih eder. |
| Seçilen yerden okuma, cümle takibi | Var | Var | |
| Tek cümle görünümü | Var | Var | Okunan cümle ekranın ortasında, öncekisi soluk. |
| Hız (0,8×–2×) | Var | Var | |
| Okunuş sözlüğü | Var | Var | Ortak düzenleyici. |
| Uyku zamanlayıcısı | Var | Kısmen | |

## Kalem ve defter

| Özellik | Android | iOS | Not |
| --- | --- | --- | --- |
| Sayfaya yazma | Var | Var | BOOX'ta cihazın kalem motoru, iPad'de Apple Pencil (basınç, eğim). |
| Defter rafı, sayfalar, kâğıt şablonları | Var | Var | Ortak ekran. |
| Çizgiyi metne hizalama | Var | Var | |
| Defteri PDF / Markdown / TXT dışa aktarma | Var | Var | |
| E-ink yenileme ayarları | Var | Yok | Yalnız BOOX. |

## Sistem

| Özellik | Android | iOS | Not |
| --- | --- | --- | --- |
| Ana ekran widget'ı | Var | Var | iOS WidgetKit. |
| Kilit ekranı / Akıllı Yığın widget'ı | Yok | Var | |
| Saat uygulaması (sayfa çevirme, istatistik, komplikasyon) | Yok | Var | Apple Watch. |
| Eşitleme | Var | Var | Kullanıcının kendi Google Drive'ı (Android ve iOS) ya da iCloud (iOS); ikisinden yalnız biri. Sunucu yok. |
| Yakındaki cihaza kitap gönderme | Var | Var | QR kodla; iPhone ile iPad arasında Multipeer, Android'e onun açtığı geçici ağla. |
| `fumiha://` bağlantıları | Var | Var | |
| Paylaşım menüsünden kitap açma | Var | Var | |
| Üç dil: Türkçe, İngilizce, Japonca | Var | Var | `scripts/check-translations.py` eksik metin bırakmaz. |
