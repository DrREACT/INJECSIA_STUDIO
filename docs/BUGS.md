# INJECSIA PRO — Məlum Səhvlər, Risklər və Texniki Borclar (BUGS.md)

Bu fayl kod auditindən və test icrasından aşkar edilmiş real problemləri, təhlükəsizlik risklərini və düzəliş təkliflərini sənədləşdirir. Hər qeyddə fakt və ya runtime doğrulama statusu açıq göstərilir.

---

## BUG-001 — Fayl Adı Dəyişdirildikdə / Köçürüldükdə Room v5 Cədvəllərində URI Əlaqəsi Yenilənmir
- **Ciddilik:** Yüksək (Funksional / Məlumat Bütövlüyü)
- **Status:** Təsdiqlənmiş Fakt (`Açıq`)
- **Mənbə:** `app/src/main/java/injecsia/pro/data/audio/files/MediaFileManager.kt` (`relinkTrackUriEverywhere`, sətir 727–750)
- **Kök Səbəb:** `MediaFileManager.relinkTrackUriEverywhere()` fayl adı dəyişdirildikdə və ya köçürüldükdə yalnız `playlistDao`, `favoriteDao`, `ratingDao` və `tagAuditDao` cədvəllərini yeniləyir. Mərhələ 2.0-da yaradılmış `playback_history` / `track_stats` və Mərhələ 6.0-da əlavə edilmiş `lyrics_entries`, `cue_sheets`, `audiobooks` cədvəllərindəki URI istinadları köhnə URI olaraq qalır.
- **Təsir:** İstifadəçi trekin adını dəyişdikdən və ya başqa qovluğa köçürdükdən sonra həmin trekin yadda saxlanılmış sözləri (lyrics), CUE əlaqəsi, audiokitab proqresi və ya oxutma statistikası itmiş kimi görünə bilər.
- **Təklif olunan Həll:** `MediaFileManager`-ə uyğun DAO metodları əlavə edib `relinkTrackUriEverywhere` daxilində bütün URI əsaslı Room cədvəllərini (`lyricsDao`, `cueSheetDao`, `audiobookDao`, `playbackStatsDao`) atomik transaction içərisində yeniləmək.

---

## BUG-002 — `AndroidManifest.xml`-də Qlobal `usesCleartextTraffic="true"` Təhlükəsizlik Riski
- **Ciddilik:** Yüksək (Təhlükəsizlik / Play Store Audit)
- **Status:** Təsdiqlənmiş Fakt (`Açıq`)
- **Mənbə:** `app/src/main/AndroidManifest.xml` (sətir 30)
- **Kök Səbəb:** HTTP əsaslı internet radio axınları və bəzi köhnə podkast RSS linkləri üçün `<application>` səviyyəsində qlobal `android:usesCleartextTraffic="true"` aktivləşdirilib.
- **Təsir:** Tətbiqdəki bütün şəbəkə sorğuları (təkcə radio/podkast deyil, gələcək API və ya Coil şəkilləri də) TLS/HTTPS olmadan şifrələnməmiş trafikə icazə verir. Bu, açıq repozitoriyalarda və Google Play təhlükəsizlik yoxlamalarında xəbərdarlıq/risk yaradır.
- **Təklif olunan Həll:** `res/xml/network_security_config.xml` yaradaraq default olaraq `cleartextTrafficPermitted="false"` təyin etmək; yalnız zəruri media axınları üçün ayrıca nəzarətli siyasət və ya istifadəçiyə açıq HTTP xəbərdarlığı vermək.

---

## BUG-003 — `InjecsiaNavigationRobolectricTest` Offline Mühitdə Uğursuz Olur
- **Ciddilik:** Orta (Test İnfrastrukturu)
- **Status:** Təsdiqlənmiş Fakt (`Açıq`)
- **Mənbə:** `app/src/test/java/injecsia/pro/InjecsiaNavigationRobolectricTest.kt` (`@Config(sdk = [36])`)
- **Kök Səbəb:** `gradle :app:testDebugUnitTest --tests "injecsia.pro.InjecsiaNavigationRobolectricTest"` icrasında Robolectric runtime zamanı Maven Central-dan Android SDK 36 instrument jar yükləməyə çalışır və internetsiz/sandbox mühitdə `MavenArtifactFetcher.java:129 -> IOException` xətası ilə dayanır (`44 tests completed, 1 failed` — 43 pure unit test keçir, 1 Robolectric suite fails).
- **Təsir:** Offline və ya məhdud şəbəkəli CI/CD mühitlərində UI naviqasiya testləri avtomatik işə düşmür.
- **Təklif olunan Həll:** Lokal Robolectric SDK jar keşləməsini (`robolectric.offline=true` + `robolectric.dependency.dir`) və ya CI gradle konfiqurasiyasında əvvəlcədən SDK artifact-larının yüklənməsini təmin etmək; həmçinin `@Config(sdk = [34])` kimi mühitdə artıq keşlənmiş SDK ilə test etmək.

---

## BUG-004 — Ehtiyat Nüsxə Qaydaları (`backup_rules.xml` və `data_extraction_rules.xml`) Şablon Vəziyyətindədir
- **Ciddilik:** Orta (Təhlükəsizlik & Məlumat Uyğunsuzluğu)
- **Status:** Təsdiqlənmiş Fakt (`Açıq`)
- **Mənbə:** `app/src/main/AndroidManifest.xml` (sətir 22–24), `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml`
- **Kök Səbəb:** `android:allowBackup="true"` aktiv olsa da, XML qayda faylları boş `<!-- TODO -->` şablonlarıdır.
- **Təsir:** Başqa cihaza bərpa edildikdə cihaz-spesifik SAF `content://` URI-ləri, yerli podkast fayl yolları (`filesDir/podcasts/`) və keş verilənləri köhnəlmiş/əlçatmaz vəziyyətdə bərpa edilə bilər.
- **Təklif olunan Həll:** `backup_rules.xml` və `data_extraction_rules.xml` daxilində keş qovluqlarını və cihaza bağlı müvəqqəti yolları xaric (`exclude`) etmək, yaxud `allowBackup="false"` siyasətinə keçmək.

---

## BUG-005 — Room Verilənlər Bazası Sxem Tarixçəsində `2.json` Faylı Çatışmır
- **Ciddilik:** Aşağı / Orta (DB Miqrasiya Tarixçəsi)
- **Status:** Təsdiqlənmiş Fakt (`Açıq`)
- **Mənbə:** `/app/schemas/injecsia.pro.data.local.InjecsiaAudioDatabase/` (`1.json`, `3.json`, `4.json`, `5.json` mövcuddur; `2.json` yoxdur)
- **Kök Səbəb:** Mərhələ 3.0 (`version = 2`) zamanı Room KSP sxem ixracı saxlanılmayıb və ya növbəti mərhələdə yenilənib.
- **Təsir:** `MIGRATION_1_2` və `MIGRATION_2_3` üçün avtomatik `MigrationTestHelper` sxem əsaslı unit testləri yazmaq istədikdə `2.json` çatışmazlığı əngəl yarada bilər.
- **Təklif olunan Həll:** `version = 2` entity definisiyasına uyğun `2.json` sxemini bərpa etmək və bütün miqrasiyalar üçün `MigrationTestHelper` testi əlavə etmək.

---

## BUG-006 — `Bit-Perfect` Rejimi ilə Android `AudioOffload` Siyasəti Arasında Çarpaz Qarşılıqlı Təsir
- **Ciddilik:** Orta (Audio Çıxış Davranışı)
- **Status:** Hipotez / Real Cihazda Runtime Yoxlaması Tələb Olunur
- **Mənbə:** `AudioOutputManager.kt` (sətir 529–533) və `AudioPlaybackService.kt` (sətir 128–143, 225–239)
- **Kök Səbəb:** `AudioOutputManager.recomputeAllState` daxilində `(bitPerfectLockActive && bpEval.status == BitPerfectStatusCode.FRAMEWORK_ACCEPTED)` şərti `_requiresPcmProcessorPipeline = true` təyin edir. `AudioPlaybackService` isə `requiresPcmProcessorPipeline == true` olduqda `AUDIO_OFFLOAD_MODE_DISABLED` tətbiq edir.
- **Təsir:** Android 14+ cihazda framework Bit-Perfect qəbul edildikdə offload söndürülərək PCM processor pipeline üzərindən sıfır-dəyişiklik `ByteBuffer` ötürülür. Bu `InjecsiaMedia3AudioProcessor`-də visualizer tap-i saxlamağa imkan versə də, bəzi USB DAC/HAL kombinasiyalarında offload rejimindən fərqli davranış göstərə bilər.
- **Təklif olunan Həll:** Real Android 14+ USB DAC cihazında `dumpsys media.audio_flinger` ilə bit-exact çıxışın pozulmadığını yoxlamaq və ehtiyac olduqda visualizer bağlı olduqda processor-u tam bypass etmək.

---

## BUG-007 — Kotlin Compiler Deprecation və Opt-In Xəbərdarlıqları
- **Ciddilik:** Aşağı (Kod Keyfiyyəti)
- **Status:** Təsdiqlənmiş Fakt (`Açıq`)
- **Mənbə (Gradle compiler çıxışı ilə təsdiqlənib):**
  - `AudioPlaybackService.kt:117` — `DefaultAudioSink.Builder.setEnableAudioTrackPlaybackParams(Boolean)` köhnəlib (`Deprecated in Java`).
  - `AudioHomeScreen.kt:599, 913` — `Icons.Filled.ViewList` və `Icons.Outlined.TrendingDown` köhnəlib (`Icons.AutoMirrored.*` istifadə edilməlidir).
  - `AudiobooksScreen.kt:183` — `Icons.Filled.MenuBook` köhnəlib (`Icons.AutoMirrored.Filled.MenuBook`).
  - `DspStudioScreen.kt:143` — `Icons.Filled.CompareArrows` köhnəlib (`Icons.AutoMirrored.Filled.CompareArrows`).
  - `AudiobookViewModel.kt:41, 47` və `PodcastViewModel.kt:44` — `@OptIn(ExperimentalCoroutinesApi::class)` xəbərdarlığı.
  - `AudiobookViewModel.kt:112` — `AudioTrack` non-null obyekti üzərində lazımsız `?.` operatoru.
- **Təklif olunan Həll:** Bütün ikonları `AutoMirrored` variantlarına keçirmək, opt-in annotasiyalarını əlavə etmək, lazımsız `?.`-ni silmək və Media3 `DefaultAudioSink` yeniləməsini yoxlamaq.

---

## BUG-008 — `PodcastRepository` və `RadioRepository`-də Şəbəkə Resursları və Təhlükəsizlik Məhdudiyyətləri
- **Ciddilik:** Aşağı / Orta (Resurs İdarəetməsi & Təhlükəsizlik)
- **Status:** Təsdiqlənmiş Fakt (`Açıq`)
- **Mənbə:** `PodcastRepository.kt` (sətir 36–40, 122–211), `RadioRepository.kt` (sətir 55–88, 216–238)
- **Kök Səbəb:**
  1. `PodcastRepository` ayrı `OkHttpClient` və `SupervisorJob` scope yaradır, fayl yükləmədə maksimum ölçü (`Content-Length` / byte limiti) qoyulmayıb.
  2. İstifadəçi tərəfindən daxil edilən `http://` / `https://` URL-lər üçün lokal şəbəkə (məs. `127.0.0.1`, `169.254.x.x`) və ya redirect təhlükəsizlik yoxlaması yoxdur.
  3. `PodcastRepository.deletePodcast(podcastId)` DB-dən podkastı sildikdə `filesDir/podcasts/` qovluğundakı yüklənmiş epizod fayllarını diskdən təmizləmir (yetim fayl qala bilər).
- **Təklif olunan Həll:** Podkast silinəndə əlaqəli yerli `.mp3/.m4a` fayllarını da diskdən silmək, maksimum download limiti/boş yer yoxlaması əlavə etmək və ortaq `OkHttpClient` istifadə etmək.

---

## BUG-009 — İstifadə Edilməyən Şablon Konfiqurasiyaları və Release Minify Söndürülüb
- **Ciddilik:** Orta (Release Təhlükəsizliyi / Konfiqurasiya Təmizliyi)
- **Status:** Təsdiqlənmiş Fakt (`Açıq`)
- **Mənbə:** `app/build.gradle.kts` (sətir 7–8, 46, 80–86), `app/proguard-rules.pro`, `metadata.json`
- **Kök Səbəb:**
  - `release` build tipində `isMinifyEnabled = false` saxlanılıb və `proguard-rules.pro` boş şablondur.
  - Layihədə Firebase / Gemini API çağırışı olmadığı halda `google.services` + `secrets` pluginləri aktivdir (uyğunsuzluğu gizlətmək üçün `MissingGoogleServicesStrategy.WARN` istifadə olunur) və `metadata.json` platforma şablonundan `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` daşıyır.
- **Təsir:** Release APK kod qarışdırma (`obfuscation`) və istifadə olunmayan kodun kəsilməsi (`shrinking`) olmadan yığılır; yeni gələn developerlər tətbiqin Firebase/Gemini işlətdiyini səhvən zənn edə bilər.
- **Qeyd:** `metadata.json` AI Studio platforma metadata faylıdır — platforma tələblərinə uyğun olaraq user/platforma qərarı olmadan `majorCapabilities` silinməməlidir; lakin `isMinifyEnabled = true` və ProGuard qaydaları Release mərhələsində mütləq hazırlanmalıdır.

---

## BUG-010 — `AudioPlaybackService` `exported="true"` Çağırış Nəzarəti
- **Ciddilik:** Aşağı (Təhlükəsizlik Yoxlaması)
- **Status:** Təsdiqlənmiş Fakt (`Review Tələb Olunur`)
- **Mənbə:** `AndroidManifest.xml` (sətir 45–53), `AudioPlaybackService.kt` (`onGetSession`, sətir 241–243)
- **Kök Səbəb:** `MediaSessionService` sistem/Bluetooth/Android Auto bağlantısı üçün `exported="true"` tələb edir, lakin `onGetSession()` hazırda `controllerInfo`-nu yoxlamadan bütün qoşulanlara tam `MediaSession` verir.
- **Təklif olunan Həll:** `MediaSession.Callback.onConnect()` daxilində icazəli sistem nəzarətçiləri (`MediaSession.ConnectionResult`) üçün minimum təhlükəsizlik yoxlaması əlavə etməyi nəzərdən keçirmək.
