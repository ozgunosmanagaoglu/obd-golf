# Revora (obd-golf): kod haritası

ELM327 adaptörüyle arabanın verilerini gösteren Android uygulaması. Kotlin ve Jetpack Compose. Repo **herkese açık**. Ayrıntı: `README.md`, ekran kuralları: `docs/DESIGN.md`.

## İki modül
- `core/`: Android'siz saf Kotlin. OBD mantığı, metinler, birimler, sürüş analizi. İleride iOS'ta da kullanılacak, bu yüzden Android bağımlılığı girmez.
- `app/`: ekranlar, bağlantılar, servis. Paket kökü `app/src/main/java/app/obdgolf/`.

## Verinin yolu
Adaptör → `Transport` (Bluetooth, BLE ya da Wi-Fi) → `TransportElmIo` → `LoggingElmIo` → `ObdSession.poll()` → `ObdViewModel` (StateFlow) → Compose ekranları.

## core dosyaları (`core/src/main/kotlin/app/obdgolf/core/`)
| Dosya | İş |
|---|---|
| `ObdSession.kt` | Kurulum, desteklenen PID'leri bulma, okuma döngüsü, arıza kodu okuma/silme, VW blokları |
| `Transport.kt`, `PushTransport.kt`, `TcpTransport.kt`, `ElmIo.kt` | Bayt taşıma ve ELM327 komut/cevap |
| `Elm327.kt`, `AdapterCheck.kt`, `ElmLog.kt` | Hata sözcükleri ve protokoller, adaptör güveni, paylaşılan günlük (VIN gizli) |
| `Pid.kt`, `CarData.kt`, `Vehicle.kt` | Standart PID'ler, anlık değerler, VIN çözme |
| `BrandProfile.kt`, `BlockValue.kt`, `Tp20.kt`, `UnitInfo.kt` | VW grubu: UDS değerleri, ölçüm blokları, TP2.0, beyin kimlikleri |
| `VagFault.kt` | VW grubu: bütün beyinlerin arıza hafızasını çözme, VW kodlarının metinleri |
| `Dtc.kt`, `DtcSeverity.kt`, `Readiness.kt`, `DtcInfo.kt` | Arıza kodları ve açıklamaları; diller `DtcDe.kt` gibi dosyalarda |
| `Explain.kt` | Değerin sade açıklaması ve normal aralığı |
| `DashboardLayout.kt`, `DashboardGrid.kt` | Gösterge düzeni, kaydı ve yerleşimi |
| `DriveRecorder.kt`, `DriveAnalysis.kt` | Sürüş kaydı ve yorumu |
| `I18n.kt`, `Units.kt` | Metin listesi `Str` (İngilizce taban), birimler; çeviriler `I18nTr.kt` gibi dosyalarda |
| `DemoElmIo.kt`, `Tp20Sim.kt` | Demo modu ve testler için sahte araba |

## app dosyaları
| Dosya | İş |
|---|---|
| `ObdViewModel.kt` | Uygulamanın durumu: bağlanma, ayarlar, arıza, sürüşler |
| `MainActivity.kt` | İzinler, sekmeler, ekran iskeleti |
| `LinkService.kt`, `BootReceiver.kt`, `DriveStore.kt` | Arka planda bağlı kalma, araçla açılma, sürüş dosyaları |
| `bt/`, `ble/`, `wifi/` | Üç bağlantı türü |
| `ui/Dashboard.kt`, `ui/Gauges.kt` | Gösterge paneli ve çizimi |
| `ui/DetailsScreen.kt`, `ui/FaultScreen.kt`, `ui/VagScanCard.kt`, `ui/HistoryScreen.kt`, `ui/Screens.kt` | Veriler, arıza, geçmiş, bağlantı ve ayarlar |
| `ui/Theme.kt` | Renk, yazı ve boşluk değişkenleri |

## Nerede değiştirilir
- **Yeni PID:** `Pid.kt`, `Explain.kt`, `I18n.kt` ve bütün çeviri dosyaları.
- **Yeni metin:** `Str` içine İngilizcesi, sonra bütün `I18n*.kt` dosyaları. Ekranda `s(Str.X)`.
- **Yeni VW arıza metni:** `VagFault.kt` içindeki `TEXTS`, `I18n.kt` (`VF_`) ve bütün çeviri dosyaları.
- **Yeni marka değeri:** `BrandProfile.kt` (yalnızca mantıklı aralıkta gelen değer gösterilir).
- **Yeni ekran:** `docs/DESIGN.md` kuralları ve `app/src/test/java/app/obdgolf/ScreenshotTest.kt`.

## Komutlar
```
CORE_ONLY=1 ./gradlew :core:test         # Android SDK istemez
./gradlew :app:recordRoborazziDebug      # ekran görüntüleri, SDK ister
./gradlew :app:assembleDebug
```
CI (`.github/workflows/build.yml`) hepsini çalıştırır. `main`'e her birleşme "latest" sürümünü yeni APK ile değiştirir.

## Kurallar
- Arabaya yazan komut ekleme. Tek istisna, kullanıcının başlattığı arıza kodu silme (mod 04).
- Uygulama içinde her şey metriktir; birim yalnızca gösterimde çevrilir.
- Desteklenmeyen ya da saçma değer "—" gösterilir, uydurma 0 değil.
- Ekranda sabit renk kullanma, `ui/Theme.kt` değişkenlerini kullan. Renk tek başına anlam taşımaz.
- Araç markası adı ve logosu uygulama kimliğinde kullanılmaz (mağaza kuralı).
- `applicationId` (`app.revora`) değişmez.

## Kararlar ve tuzaklar
- 2026-12-22: `app/debug.keystore` bilerek repoda; yeni APK eskisinin üstüne kurulsun diye. Play yükleme anahtarı yalnızca GitHub Secrets'ta durur, repoya girmez.
- 2026-12-22: Kod paketi `app.obdgolf`, uygulama kimliği `app.revora`. Fark bilerek.
- Golf Mk6 gibi eski VW'ler UDS yağ sıcaklığına çoğunlukla cevap vermez; değer ölçüm bloğundan gelir.
- 2026-12-24: TP2.0 mantıksal adresi VCDS numarası değildir (Mk6'da merkezi elektrik 09 → 0x20, direksiyon 44 → 0x09); `ControlUnit.tpAddress` kullan. Gösterge, airbag ve klimanın adresleri doğrulanmadı, Mk6'da bunlar zaten UDS konuşur.
- 2026-12-24: VW arıza taraması gerçek arabada henüz denenmedi. Okunamayan cevap asla "arıza yok" gösterilmez.

## Bu dosya nasıl güncel kalır
- İşe başlarken önce bunu oku, sonra yalnızca haritanın gösterdiği dosyaları aç. Bütün kodu baştan okuma.
- Harita ile kod çelişirse kod doğrudur; haritayı aynı değişiklikte düzelt.
- Dosya eklenir, silinir, taşınır ya da akış, komut veya kural değişirse bu dosyayı aynı commit'te güncelle.
- Sonraki oturumun bilmesi gereken bir karar ya da tuzak çıkarsa "Kararlar ve tuzaklar"a tarihli tek satır ekle. Koddan görüneni, yapılan işin günlüğünü ve gizli bilgiyi yazma.
- 150 satırı geçirme; eskiyen satırı sil.
