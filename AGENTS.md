# INJECSIA PRO — Süni İntellekt Agentləri üçün Master Təlimat Kitabı (AGENTS.md)

> **DİL QAYDASI:** Bu fayl və `/docs/` qovluğundakı bütün layihə yaddaşı sənədləri **Azərbaycan dilində** saxlanılır (texniki sinif adları, kitabxana adları və konfiqurasiya açarları olduğu kimi qalır). Gələcək bütün AI modelləri və agentlər bu sənədləri oxumalı və yeniləmələri də Azərbaycan dilində aparmalıdır.

---

## 1. Layihənin Kimliyi və Dəyişdirilməz Sabitlər

- **Proqramın adı:** `INJECSIA PRO`
- **applicationId:** `injecsia.pro`
- **namespace / Kotlin əsas paketi:** `injecsia.pro`
- **Müəllif:** `INFECSIA`
- **Gradle `rootProject.name`:** `INJECSIA PRO`
- **Hədəf platforma:** Android (Kotlin, Jetpack Compose, Material Design 3)
- **SDK konfiqurasiyası:** `minSdk = 24`, `compileSdk = 36 (minorApiLevel = 1)`, `targetSdk = 36`, Java 11.

**QƏTİ QADAĞADIR:** İstifadəçi açıq şəkildə tələb etmədikcə `applicationId`, `namespace`, paket adını (`injecsia.pro`), müəllif adını (`INFECSIA`) və `metadata.json` içindəki `majorCapabilities` sahəsini dəyişməyin. `com.example` paketi və ya köhnə şablon istinadları layihəyə geri qaytarılmamalıdır.

---

## 2. İşə Başlamazdan Əvvəl Məcburi Yoxlama Ardıcıllığı

Hər yeni AI agenti və ya modeli bu repozitoriyada kod yazmazdan, səhv düzəltməzdən və ya memarlıq qərarı verməzdən **əvvəl** aşağıdakı faylları ardıcıllıqla oxumalıdır:

1. `/AGENTS.md` (bu fayl — ümumi qaydalar və memarlıq sərhədləri)
2. `/docs/PROJECT_SPEC.md` (məqsəd, funksional spesifikasiya, arxitektura, məhdudiyyətlər)
3. `/docs/ROADMAP.md` (mərhələlər xəritəsi, tamamlanmış və planlaşdırılan işlər)
4. `/docs/TASKS.md` (cari tapşırıq statusları: `Gözləyir`, `İşlənir`, `Tamamlanıb`, `Bloklanıb`)
5. `/docs/BUGS.md` (məlum xətalar, təhlükəsizlik riskləri və köhnəlmiş API xəbərdarlıqları)
6. `/docs/DECISIONS.md` (qəbul edilmiş texniki qərarlar — ADR qeydləri)
7. `/docs/CHANGELOG.md` (layihənin mərhələlər üzrə tarixçəsi)

Yalnız bu konteksti oxuduqdan sonra onların tələbləri əsasında mövcud mənbə kodlarını yoxlayıb dəyişiklik planlayın.

---

## 3. Memarlıq Prinsipləri və Qorunmalı İnvariantlar

### 3.1. UI və Naviqasiya Strukturu
- Tətbiqin əsas naviqasiyası **4 əsas bölmədən** ibarətdir:
  1. `Audio` (`AudioMainScreen` — tam işlək multimedia audio modulu)
  2. `Video` (`VideoHomeScreen` — hazırda Mərhələ 0.1 shell/planlaşdırılmış ekran)
  3. `Montaj` (`EditorHomeScreen` — hazırda Mərhələ 0.1 shell/planlaşdırılmış ekran)
  4. `Ayarlar` (`SettingsHomeScreen` — 7 alt bölmə: `Ümumi`, `Audio`, `Video`, `Montaj`, `Proqram haqqında`, `Müəllif haqqında`, `Lisenziya`)
- **Qoruma qaydası:** `SettingsLicenseScreen` istifadəçi tələbinə əsasən **qəsdən boş eksperimental bölmədir** — ora lisenziya açarı, aktivasiya, ödəniş və ya saxta yoxlama məntiqi əlavə etməyin.
- Naviqasiya `Navigation Compose` (`InjecsiaNavHost.kt` və `InjecsiaRoutes.kt`) üzərindən idarə olunur.
- İnteraktiv komponentlərdə `Modifier.testTag("snake_case_id")` və `contentDescription` tələbi qorunmalıdır. İstifadəçiyə görünən mətnlər mümkün qədər `res/values/strings.xml` üzərindən idarə edilməlidir.

### 3.2. Tək Playback Nüvəsi İnvariantı
- Bütün audio növləri (lokal musiqi, CUE virtual treklər, audiokitab fəsilləri, podkast epizodları, canlı internet radio) **tək `AudioPlaybackService` (`MediaSessionService`)** və **tək `ExoPlayer` instansiyası** üzərindən oxudulur.
- **İkinci paralel `MediaPlayer` və ya əlavə `ExoPlayer` yaratmayın.**
- Bütün repository və engine obyektləri `AudioModuleProvider` (`AudioDependencies` manual DI singleton) daxilində birləşdirilib.

### 3.3. DSP və Audiophile Çıxış İnvariantları
- Real-time audio emal zənciri `DefaultAudioSink` içərisinə bağlanmış `InjecsiaMedia3AudioProcessor` üzərindən işləyir:
  `ExoPlayer Decoder -> 64-bit Biquad DSP Chain (DspEngine) -> Polyphase Windowed Sinc Resampler -> TPDF Dither & Noise Shaping -> Read-Only Visualizer Ring Buffer -> AudioTrack`.
- **Bit-Perfect Kilidi:** `bitPerfectRequested` aktiv olduqda `DspEngine` avtomatik kilidlənir (istifadəçinin əvvəlki DSP konfiqurasiyası snapshot kimi saxlanılır və kilid söndürüləndə bərpa edilir), `player.volume = 1.0f` məcburi qorunur, resampler və dither bypass olunur, `SleepTimerManager` səs azaltma (fade-out) mərhələsi kilidi pozmamaq üçün səsi dəyişmir.
- DSP və ya audiophile PCM emalı aktiv olduqda Android `AudioOffload` dinamik şəkildə söndürülür (`applyAudioOffloadPolicy`).

### 3.4. Room Verilənlər Bazası Qaydası
- Mərkəzi verilənlər bazası `InjecsiaAudioDatabase` hazırda **v5** versiyasındadır (22 entity, 14 DAO).
- Cədvəl və ya sütun dəyişdirəndə **HƏMİŞƏ** versiya nömrəsini artırın, aşkar `Migration(old, new)` yazın və KSP tərəfindən `/app/schemas/` altına JSON sxem faylının çıxarılmasını təmin edin. `fallbackToDestructiveMigration()` istifadə etməyin.

### 3.5. Dürüstlük və Saxta Funksionallığa Qadağa (CRITICAL)
- Layihədə icrası texniki səbəbdən mümkün olmayan və ya hələ yazılmamış funksiyalar üçün **heç vaxt saxta UI, təsadüfi animasiya və ya mock məlumat yaratmayın**.
- Cari bloklanmış funksiyalar (məsələn, native DSD/DoP real audio dekodlanması, AI vokal/stem ayrılması, HLS/DASH radio) UI və kod səviyyəsində açıq şəkildə **`Bloklanıb` / `BLOCKED`** kimi işarələnib — bu dürüst statusu qoruyun.
- Saxta equalizer, saxta FFT visualizer (real PCM buffer olmadan), saxta USB DAC profili və ya saxta podcast/radio siyahısı yaratmaq qadağandır.

---

## 4. Build, Gradle, Keystore və Mühit Qaydaları

1. **Gradle əmri:** Bu mühitdə `./gradlew` deyil, sistem `gradle` əmrindən istifadə edin:
   - Təmiz yoxlama / testlər: `gradle :app:testDebugUnitTest --tests "injecsia.pro.*UnitTest"`
   - Debug APK yığımı: `gradle assembleDebug`
2. **Robolectric qeydi:** `InjecsiaNavigationRobolectricTest` `@Config(sdk = [36])` istifadə edir. İnternetsiz/sandbox mühitlərdə Robolectric Maven-dən SDK 36 instrument jar yükləməyə çalışanda `MavenArtifactFetcher` xətası verə bilər (bax: `/docs/BUGS.md`).
3. **Toxunulmaz fayllar:**
   - `debug.keystore`, `debug.keystore.base64` fayllarını və `app/build.gradle.kts` içindəki `signingConfigs` (`release`, `debugConfig`) hissələrini **heç vaxt silməyin və dəyişməyin**.
   - `local.properties` faylı yaratmayın.
   - `build.gradle.kts` (root/app), `settings.gradle.kts`, `AndroidManifest.xml` fayllarını silməyin.
4. **Təhlükəsizlik qaydaları (Açıq GitHub Repozitoriyası):**
   - Heç bir API açarı, token, şifrə və ya şəxsi məlumatı mənbə koduna və ya sənədlərə hardcoded yazmayın.
   - İcazələrdə minimum imtiyaz (`Least Privilege`) prinsipini qoruyun; media seçimi üçün geniş yaddaş icazələri əvəzinə Android Photo Picker / SAF istifadə edin.
   - Şəbəkə, fayl əməliyyatları və URI yönləndirmələrində input validasiyasını qoruyun.

---

## 5. Hər Tapşırıqdan Sonra Sənədləri Yeniləmə Qaydası (MƏCBURİ)

Hər hansı tapşırığı (yeni funksiya, refaktorinq, səhv düzəlişi) bitirdikdən sonra agent **aşağıdakı faylları mütləq yeniləməlidir**:

- `/docs/TASKS.md` — görülən işin statusunu `Tamamlanıb`, `İşlənir` və ya `Bloklanıb` olaraq yenilə, yeni yaranan alt tapşırıqları əlavə et.
- `/docs/BUGS.md` — yeni tapılan səhvləri əlavə et, həll edilmiş səhvləri `Həll edildi` kimi qeyd et.
- `/docs/DECISIONS.md` — yeni memarlıq və ya kitabxana seçimi edildisə, yeni `ADR-XXX` qeydi yaz.
- `/docs/CHANGELOG.md` — dəyişikliklərin xronoloji xülasəsini əlavə et.
- `/docs/PROJECT_SPEC.md` və `/docs/ROADMAP.md` — əgər yeni modul/mərhələ tamamlanıbsa və ya arxitektura dəyişibsə, uyğun bölmələri yenilə.

**Vacib:** Təqdim edilən sənədlərdə təsdiqlənmiş faktlarla ehtimalları (`Təsdiqlənmiş Fakt` vs `Hipotez / Runtime Yoxlaması Tələb Olunur`) həmişə aydın ayırın.
