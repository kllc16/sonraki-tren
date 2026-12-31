# Sonraki Tren

[English](README.md) | **Türkçe**

Tek bir soruya bir bakışta cevap veren Android uygulaması: **Sonraki trene kaç dakika var?**

Duraktaki tren saatlerinin fotoğrafını çekersin. Uygulama saatleri telefonun içinde okur ve her yön için tam ekran bir geri sayım hazırlar.

<p>
  <img src="docs/screenshots/green.png" width="24%" alt="Yeşil geri sayım ekranı: trene 11 dakika var">
  <img src="docs/screenshots/yellow.png" width="24%" alt="Sarı geri sayım ekranı: trene 7 dakika var">
  <img src="docs/screenshots/red.png" width="24%" alt="Kırmızı geri sayım ekranı: son 4 dakika">
  <img src="docs/screenshots/overview.png" width="24%" alt="Bütün yönleri kıvrılan bir hat üzerinde gösteren panel">
</p>
<p>
  <img src="docs/screenshots/home.png" width="24%" alt="Kayıtlı yönlerin listelendiği ana ekran">
  <img src="docs/screenshots/review.png" width="24%" alt="Fotoğraftan okunan saatlerin kontrol ekranı">
  <img src="docs/screenshots/widget.png" width="24%" alt="İki geri sayım gösteren ana ekran widget'ı">
  <img src="docs/screenshots/tour.png" width="24%" alt="Dokunarak denenen tanıtımın ilk adımı">
</p>

Uygulama, Ankara'daki Sincan–Kayaş banliyö hattının tabelaları temel alınarak tasarlandı.

## Özellikler

- **Fotoğraftan tarife.** Tek fotoğraftan iki yönü de okur; eğik, yan duran ve kırpılmış fotoğraflar dahil. Kaydetmeden önce saatleri kontrol edersin.
- **PDF'ten tarife.** TCDD'nin Başkentray hafta içi ve hafta sonu PDF'lerini birlikte seç, sonra durağını seç. Yeni PDF yüklenince kayıtlı durakların saatleri de yenilenir.
- **Bir bakışta geri sayım.** Yeşil, sarı ve kırmızı, acele etmen gerekip gerekmediğini gösterir. Sınırlar değiştirilebilir.
- **Varış saati.** İneceğin durağı seç, her trenin oraya kaçta vardığını gör. "Yetişmem gerek" ekranı da belli bir saat için en geç hangi trene bineceğini söyler. İkisi de PDF tarifesi ister.
- **Yürüme süresi.** Durağa kaç dakikada vardığını ayarlarsan o durağın renkleri buna göre değişir.
- **Genel bakış paneli.** Aşağı çekince bütün yönler bir arada görünür. Dokununca açılır, basılı tutup sürükleyince sırası değişir.
- **Ana ekran widget'ı.** Telefonu uyandırmadan her dakika yenilenir.
- **Hatırlatma.** Trenin yanındaki zile dokununca kalkmadan önce haber verir.
- **Hafta içi ve hafta sonu için ayrı tarife.** Gece yarısından sonraki trenler de doğru hesaplanır.

## Fotoğraf okuma nasıl çalışıyor?

Yazı tanıma tek başına yetmiyor: parlama, kâğıt kıvrımı ve kesik kenarlar yüzünden bazı saatler eksik ya da yanlış okunuyor.

1. **ML Kit** yazıları ve yerlerini telefonun içinde bulur. Yan ya da ters duran fotoğraf çevrilip yeniden okunur.
2. [`TimetableParser`](android/app/src/main/kotlin/com/sonrakitren/app/scan/TimetableParser.kt) saatleri sütunlara, sütunları yönlere ayırır. Her satır yalnızca bir üsttekiyle karşılaştırılır, bu yüzden eğik fotoğraf sütunu bozmaz.
3. [`SequenceSolver`](android/app/src/main/kotlin/com/sonrakitren/app/scan/SequenceSolver.kt) eksikleri tamamlar. Tarifeler düzenli aralıklarla ilerler (12, 12, 12, 15, 15…); dinamik programlamayla aralığın en az değiştiği dizi aranır. Okunan bir rakamı değiştirmenin bedeli vardır, bu yüzden net okunan saatlere dokunulmaz.
4. Tahmin edilen ya da düzeltilen saatler kontrol ekranında işaretlenir.

Geliştirmede kullanılan fotoğrafta 146 seferin 6'sı net okunamadı. Bu adımdan sonra 146'sı da doğru çıktı.

Tanınmayan düzenler için isteğe bağlı bir Gemini desteği var. Yalnızca dokununca çalışır ve kendi API anahtarını ister.

## PDF okuma nasıl çalışıyor?

PDF'te yazı hazır durduğu için tahmin yapılmaz. PdfBox-Android kelimeleri yerleriyle verir, [`PdfTimetableParser`](android/app/src/main/kotlin/com/sonrakitren/app/scan/PdfTimetableParser.kt) satırları duraklara, sütunları trenlere ayırır. Eksik hücre, farklı durak listesi ya da geri giden saat varsa dosya hiç kaydedilmez. Sonuç telefonda `tarife.json` olarak saklanır; başka durak eklemek için PDF yeniden gerekmez.

## Gizlilik

- Hesap ya da uygulamaya ait bir sunucu yok. Tarifeler telefonda saklanır.
- Fotoğraflar ve PDF'ler telefonda okunur. Yalnızca Gemini desteğini seçersen Google'a gönderilir; öncesinde yeniden kaydedildiği için konum bilgisi silinir.
- Gemini anahtarı uygulamanın kendi alanında durur ve yedeklere girmez.
- ML Kit, Google'a kullanım istatistiği gönderebilir.

## Kullanılan teknolojiler

Kotlin, Jetpack Compose, ML Kit Text Recognition, PdfBox-Android, RemoteViews (widget), AlarmManager (hatırlatma), Gradle ve R8.

## Derleme ve çalıştırma

JDK 21 ve Android SDK (platform 37) gerekir. Uygulama Android 10 ve üstünde çalışır.

```bash
cd android
./gradlew :app:assembleDebug        # uygulamayı derler
./gradlew :app:installDebug         # bağlı telefona kurar
./gradlew :app:testDebugUnitTest    # birim testleri
./gradlew :app:connectedDebugAndroidTest   # arayüz testleri, telefon ya da emülatör ister
```

Gradle SDK'yı bulamazsa `ANDROID_HOME` değişkenini ayarla ya da `android` klasörünü Android Studio'da aç.

Uygulama bir mağazada yayınlanmadığı için release sürümü yerel debug anahtarıyla imzalanır. Dağıtacaksan kendi anahtarını kullan.

## Proje yapısı

```
android/app/src/
  main/kotlin/com/sonrakitren/app/
    scan/       fotoğraf okuma, tarife ayrıştırma, Gemini desteği
    schedule/   yönler, geri sayım hesabı, kayıt
    ui/         Compose ekranları, sayfa geçişi ve panel
    widget/     ana ekran widget'ı
    reminder/   bildirimler
  test/         birim testleri
  androidTest/  arayüz ve dokunma testleri
  sharedTest/   ikisinin de kullandığı sahte Gemini sunucusu
```

## Bilinen sınırlar

- Uygulama, eklediğin tarifeyi gösterir. Tarife değişirse yeni fotoğraf çekmek ya da yeni PDF yüklemek gerekir.
- PDF okuma yalnız TCDD'nin Başkentray tablosunun düzenini tanır.
- Resmî tatilleri bilmez.
- Saatin yanına yalnızca dakikaları yazan tabelalar telefonda okunamaz.
- Android 16'da bir Galaxy S22 Ultra'da ve emülatörde, Android 12'de bir OPPO Reno4 Lite'ta denendi.

## Lisans

[MIT](LICENSE). Bricolage Grotesque yazı tipi ayrı olarak [SIL Open Font License](android/app/src/main/assets/bricolage-lisans.txt) ile lisanslıdır.

Bu bağımsız bir projedir, hiçbir demiryolu işletmesiyle bağlantısı yoktur.
