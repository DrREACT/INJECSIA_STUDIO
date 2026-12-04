# INJECSIA PRO — Layihənin Texniki və Funksional Spesifikasiyası (PROJECT_SPEC.md)

- **Proqramın adı:** INJECSIA PRO
- **Paket / Application ID:** `injecsia.pro` (`namespace = "injecsia.pro"`)
- **Müəllif:** INFECSIA
- **Platforma:** Android (Kotlin, Jetpack Compose, Material Design 3)
- **Cari Versiya:** `1.0` (`versionCode = 1`, `minSdk = 24`, `compileSdk = 36.1`, `targetSdk = 36`)
- **Sənəd əsası:** *INJECSIA PRO — AUDIO PLAYER MODULU (v2.0)* funksional kataloqu və Mərhələ 0.1–6.0 texniki tapşırıqları.

---

## 1. Proqramın Məqsədi və Ümumi Vizyonu

**INJECSIA PRO** yerli və şəbəkə mənbəli media fayllarını idarə etmək üçün yaradılmış çoxmodullu peşəkar Android multimedia tətbiqidir. Tətbiqin ümumi strukturu 3 əsas media sütunu (`Audio`, `Video`, `Montaj`) və mərkəzləşdirilmiş `Ayarlar` bölməsi üzərində qurulub:

1. **Audio Player Modulu (Tamamlanıb: Mərhələ 1.0 – 6.0):** Poweramp, Neutron, USB Audio Player PRO, Musicolet və Symfonium səviyyəsində — real Media3 ExoPlayer nüvəsi, geniş audio kitabxana/kolleksiya sistemi, TagLib əsaslı metadata və fayl idarəetməsi, 64-bit Biquad DSP Studio, Audiophile/USB DAC/Bit-Perfect çıxış nəzarəti, eləcə də Lyrics/Karaoke, CUE Sheet, Audiokitab, Podkast, İnternet Radio və real-time FFT Visualizer imkanlarını vahid tətbiqdə birləşdirir.
2. **Video Player Modulu (Planlaşdırılıb — Mərhələ 0.1 shell):** Video faylların oxudulması, subtitrlər və rəng/səs tənzimləmələri üçün nəzərdə tutulub.
3. **Montaj (Audio / Video Editor) Modulu (Planlaşdırılıb — Mərhələ 0.1 shell):** Audio/video kəsmə, birləşdirmə və Visualizer animasiyalarının video kimi ixracı üçün nəzərdə tutulub.

---

## 2. Texnologiya Steki

| Kateqoriya | Texnologiya / Kitabxana | Versiya / Təfərrüat |
|---|---|---|
| Proqramlaşdırma dili | Kotlin | `2.4.21` (Java 11 bytecode target) |
| UI Framework | Jetpack Compose + Material 3 | Compose BOM `2024.09.00`, Adaptive + Edge-to-Edge |
| Naviqasiya | AndroidX Navigation Compose | `2.8.9` (`InjecsiaRoutes`, `InjecsiaNavHost`) |
| Şriftlər | Lokal `.ttf` (`Inter`, `Space Grotesk`) | `/app/src/main/res/font/` |
| Audio Engine & Session | AndroidX Media3 (`exoplayer`, `session`, `common`) | `1.11.1` |
| Verilənlər bazası | AndroidX Room + KSP | `2.7.0` (`InjecsiaAudioDatabase` v5, 22 entity, 14 DAO) |
| Ayar saxlama | Jetpack DataStore Preferences | `1.1.7` (Playback, Library, DSP, Audiophile, Advanced) |
| Metadata (Tag I/O) | `io.github.kyant0:taglib` (native C++ TagLib) | `1.0.5` |
| Şəbəkə & Yükləmə | OkHttp | `4.10.0` (Podkast RSS + epizod yükləmə) |
| Şəkil yükləmə | Coil Compose | `2.7.0` (`AudioArtworkLoader` + Cover cache) |
| Asinxronluq | Kotlin Coroutines & StateFlow | `1.10.2` |
| Testlər | JUnit 4 + Coroutines Test + Robolectric | `4.13.2` / `4.16.1` |
| Gradle / Build | AGP `9.1.1`, KSP `2.3.14` | Secrets Gradle Plugin, Google Services (WARN mode) |

---

## 3. Mövcud Arxitektura və Paket Strukturu

Bütün Kotlin mənbələri `app/src/main/java/injecsia/pro/` altında funksional paketlərə bölünüb:

- **`core/`**
  - `designsystem/` — Material 3 rəng sxemi (`Color.kt`), şrift tipləri (`Type.kt`), formalar (`Shape.kt`), tema (`Theme.kt`) və ümumi UI komponentləri (`InjecsiaComponents.kt`).
  - `model/` — Bütün domain modelləri: `AudioTrack`, `PlaybackState`, `PlaybackQueue`, `LibraryModels`, `TagModels`, `DspModels`, `AudiophileModels`, `AdvancedAudioModels`, `AppMetadata`, `ModuleSection`.
  - `ui/` — Adaptiv layout utilitləri (`AdaptiveLayout.kt` — Compact / Medium / Expanded Window Size Classes).
- **`domain/`** — `GetAppMetadataUseCase.kt` (tətbiq və müəllif metadatası).
- **`data/`**
  - `local/` — `InjecsiaAudioDatabase.kt` (Room v5), bütün DAO və Entity-lər (`AudioLibraryDao`, `TagAuditDao`, `DspProfileDao`, `AudiophileDao`, `AdvancedAudioDao`).
  - `audio/` — `AudioModuleProvider.kt` (mərkəzi manual DI konteyner), `MediaStoreAudioDataSource`, `SafAudioDataSource`, `AudioScanner`, `MediaLibraryRepository`, `MusicCollectionRepository`, `PlaylistRepository`, `M3uPlaylistParser`, `PlaybackRepository`, `PlaybackPersistenceStore`, `PlaybackStatsTracker`, `LibraryPreferencesStore`.
  - `audio/tag/` — `AudioTagBackend`, `TagLibAudioBackend`, `AudioContainerInspector`, `TagDiffAndPlanner`, `CoverArtManager`, `TagManagementRepository`.
  - `audio/files/` — `MediaFileManager` (SAF & MediaStore fayl/qovluq əməliyyatları və audit).
- **`media/`**
  - `service/` — `AudioPlaybackService` (`MediaSessionService` + foreground notification + audio offload + device route + MediaSession resumption + Icecast IcyInfo dinləyicisi), `MediaItemMapper`.
  - `artwork/` — `AudioArtworkLoader` (embedded cover + MediaStore album art + LRU/URI keş).
- **`dsp/`** — `InjecsiaMedia3AudioProcessor`, `DspEngine`, `BiquadFilter`, `EqualizerProcessor`, `ParametricEqProcessor`, `GainProcessor`, `TonalControlProcessor`, `ChannelProcessor`, `DynamicsProcessor`, `DedicatedFiltersProcessor`, `DspPresetsCatalog`, `DspPresetRepository`, `DspProfileManager`, `DspPreferencesStore`.
- **`audiophile/`** — `AudioOutputManager`, `AudioDeviceManager`, `AudioCapabilitiesRepository`, `UsbAudioController`, `HiResPlaybackController`, `BitPerfectController`, `MixerAttributesManager` (API 34+), `ResamplerManager` (Windowed Sinc + Linear), `DitherProcessor` (TPDF + Noise Shaping), `DsdAnalyzerAndDopPacketizer`, `AudioPathInspector`, `AudiophilePreferencesStore`.
- **`advanced/`**
  - `lyrics/` — `LyricsParserAndSerializer` (LRC, Enhanced LRC `<mm:ss.xx>`, SRT, VTT, TXT), `LyricsRepository`.
  - `cue/` — `CueSheetParser`, `CueRepository`.
  - `audiobook/` — `AudiobookRepository` (fəsil, əlfəcin, resume, 0.5x–3.0x sürət).
  - `podcast/` — `RssFeedParser` (DOM XML), `PodcastRepository` (abunəlik + OkHttp offline yükləmə).
  - `radio/` — `RadioRepository` (canlı stream + IcyInfo + `ConnectivityManager` + auto-reconnect).
  - `visualizer/` — `AudioVisualizerAnalyzer` (Lock-free ring buffer + Radix-2 FFT + 22 rejim).
  - `timer/` — `SleepTimerManager` (müddət, trek sonu, albom sonu, fade-out, Bit-Perfect aware).
  - `metadata/` — `ExtendedMetadataReader` (ReplayGain, BPM, InitialKey, AcoustID, MusicBrainz).
  - `AdvancedAudioPreferencesStore.kt`.
- **`feature/`**
  - `audio/` — `AudioHomeScreen`, `AudioViewModel`, `AudioComponents`, `TagEditorSheet`, `BatchTagEditorSheet`, `FileManagerSheet`, `DspStudioScreen`, `DspViewModel`, `AudiophileOutputScreen`, `AudioPathInspectorScreen`, `AudiophileViewModel`, `LyricsScreen`, `CueSheetsScreen`, `AudiobooksScreen`, `PodcastsScreen`, `RadioScreen`, `VisualizerScreen`, `AdvancedAudioViewModel`, `NowPlayingSheets`, `AudioCollectionSheets`.
  - `video/` — `VideoHomeScreen` (Mərhələ 0.1 shell).
  - `editor/` — `EditorHomeScreen` (Mərhələ 0.1 shell).
  - `settings/` — `SettingsHomeScreen`, `SettingsDetailScreens`.
- **`navigation/`** — `InjecsiaRoutes.kt`, `InjecsiaNavHost.kt`.

---

## 4. İş Prinsipi (Data & Audio Axını)

1. **Kitabxana və Mənbələr:** `AudioScanner` həm Android `MediaStore` (API uyğun `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE <=32` icazələri ilə), həm də `SAF` (`OPEN_DOCUMENT_TREE` persistable URI icazələri) üzərindən faylları skan edir və `dedupSignature` ilə dublikatları aradan qaldırır.
2. **Playback İdarəetməsi:** UI `PlaybackRepository` (`MediaController`) vasitəsilə `AudioPlaybackService` (`MediaSessionService`) ilə əlaqə saxlayır. Bütün növbə (`Queue`), mövqe, repeat/shuffle vəziyyəti DataStore-da saxlanılır və xidmət yenidən başladıqda (`onPlaybackResumption`) bərpa olunur.
3. **Real-Time PCM Emal Zənciri:**
   `ExoPlayer Decoder` -> `InjecsiaMedia3AudioProcessor`:
   - Əgər `Bit-Perfect` kilidi aktivdirsə və formatlar eynidirsə: sıfır yuvarlaqlaşdırma ilə birbaşa `ByteBuffer` ötürülməsi (+ yalnız visualizer aktiv olduqda read-only tap).
   - Əks halda: 64-bit `Double` normallaşdırma -> `DspEngine` (Preamp, AGC, Subsonic/HPF/LPF/Ultrasonic, 10/15/20/31-band GEQ, Parametric EQ, Bass/Treble, Channel Balance/M-S Width, Dynamics Compressor/Limiter/Clipper) -> `ResamplerManager` -> `AudioVisualizerAnalyzer` tap -> `DitherProcessor` -> çıxış PCM kodlanması -> `AudioTrack`.
4. **Cihaz və Çıxış İdarəetməsi:** `AudioDeviceManager` + `AudioCapabilitiesRepository` USB DAC, Wired, Bluetooth, Built-in cihazları aşkarlayır; API 34+ cihazlarda `MixerAttributesManager` `AudioMixerAttributes` / `MIXER_BEHAVIOR_BIT_PERFECT` tətbiq etməyə çalışır və nəticəni 6-mərhələli `AudioPathInspector`-da dürüst göstərir.

---

## 5. Aşkar Texniki Məhdudiyyətlər və Bloklanmış İmkanlar

1. **Native DSD / DSD-to-PCM / DoP Audio Çıxışı (`BLOCKED`):** Layihədə NDK/C++ native DSD dekoderi və ya FFmpeg kitabxanası yoxdur. `.dsf` və `.dff` fayllarının başlıqları (`header`) real olaraq oxunur və `AudioPathInspector`-da göstərilir, lakin real DSD/DoP audio oxudulması bloklanmış statusdadır.
2. **Karaoke Vokal Silmə / AI Stem Ayrılması (`BLOCKED`):** Real-time səs (vokal) ayrılması üçün neyron şəbəkə/ML və ya FFT phase-cancellation stem ayırıcı əlavə edilməyib. Söz səviyyəli karaoke vurğulaması yalnız zaman kodlu Enhanced LRC (`<mm:ss.xx>`) faylları ilə işləyir.
3. **HLS / DASH Radio Axınları və Offline Radio (`Məhdud / Bloklanıb`):** `media3-exoplayer-hls` və `media3-exoplayer-dash` asılılıqları əlavə edilməyib; internet radio yalnız progressive HTTP/HTTPS/Icecast (`MP3`, `AAC/ADTS`, `Ogg`, `FLAC`) axınlarını dəstəkləyir və canlı radio offline işləmir.
4. **USB DAC Bit-Perfect İcrası Cihaz/ROM Asılıdır:** `AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT` Android 14 (API 34+) və uyğun HAL/DAC sürücüsü tələb edir; köhnə API-lərdə və ya Android sistem mikseri məhdudiyyətində Bit-Perfect təminatı sistem səviyyəsində məhdudlaşır və app bunu dürüst hesabatlayır.
5. **Android 11+ Scoped Storage Məhdudiyyəti:** MediaStore fayllarına tag yazmaq və ya silmək üçün Android sistem təsdiqi (`MediaStore.createWriteRequest` / `createDeleteRequest`) tələb olunur.
6. **Video və Montaj Modulları Hələ İmplementasiya Edilməyib:** `VideoHomeScreen` və `EditorHomeScreen` yalnız naviqasiya və dizayn qabığıdır; `Visualizer`-dan video ixracı `Editor` modulundan asılıdır.
