# INJECSIA PRO — Dəyişikliklər Tarixçəsi (CHANGELOG.md)

Bütün böyük mərhələlər və layihə yaddaşı yeniləmələri xronoloji ardıcıllıqla burada qeyd olunur.

---

## [Mərhələ Docs-1.0] — Layihə Yaddaşı və İdarəetmə Sisteminin Yaradılması
- **Əlavə edildi:**
  - `/AGENTS.md` — Bütün gələcək süni intellekt agentləri üçün master təlimat və qaydalar kitabı.
  - `/docs/PROJECT_SPEC.md` — Funksional spesifikasiya, texnologiya steki, paket arxitekturası və texniki məhdudiyyətlər.
  - `/docs/ROADMAP.md` — Tamamlanmış və gələcək mərhələlər üzrə yol xəritəsi.
  - `/docs/TASKS.md` — `Tamamlanıb`, `İşlənir`, `Gözləyir`, `Bloklanıb` statusları ilə tapşırıq izləmə lövhəsi.
  - `/docs/BUGS.md` — Kod auditi, təhlükəsizlik yoxlaması, compiler xəbərdarlıqları və test nəticələri üzrə aşkar edilmiş səhvlər.
  - `/docs/DECISIONS.md` — Memarlıq qərarları reyestri (ADR-001 – ADR-010).
  - `/docs/CHANGELOG.md` — Xronoloji dəyişikliklər tarixçəsi.
- **Audit Qeydi:** Mövcud Android mənbə kodlarına, Gradle fayllarına və resurslara heç bir dəyişiklik edilmədi.

---

## [Mərhələ 6.0] — Qabaqcıl Audio İmkanları (Advanced Multimedia Audio Platform)
- **Əlavə edildi:**
  - **Lyrics & Karaoke Engine:** LRC, Enhanced LRC (`<mm:ss.xx>` söz səviyyəli vurğulama), SRT, VTT, TXT parser/serializer; fayl daxili/SAF/import/export dəstəyi; ±30s sinxronizasiya sürüşdürməsi; şrift və vurğu rəngi tənzimləmələri. (AI vokal silmə açıq şəkildə `BLOCKED`).
  - **CUE Sheet Dəstəyi:** 75fps (`MM:SS:FF`) CUE parser, böyük audio faylların Media3 `ClippingConfiguration` ilə virtual fərdi treklərə bölünməsi.
  - **Audiokitab Modulu:** Fəsil siyahısı, fəsilə keçid, qalınan mövqenin saxlanması, əlfəcinlər (bookmarks) və 0.5x–3.0x sürət (pitch qoruma ilə).
  - **Podkast Modulu:** DOM XML `RssFeedParser`, abunəlik idarəetməsi, `OkHttp` ilə `filesDir/podcasts/` altına offline yükləmə, tərəqqi və bookmark.
  - **İnternet Radio:** Canlı MP3/AAC/Ogg/FLAC stream oxutma, Icecast `IcyInfo` metadata oxunması, `ConnectivityManager` şəbəkə nəzarəti və avtomatik yenidən qoşulma.
  - **Audio Visualizer:** Zero-allocation ring buffer + Radix-2 FFT + 22 vizualizasiya rejimi (`AudioVisualizerAnalyzer`, Compose `Canvas`).
  - **Sleep Timer & Extended Metadata:** Fade-out və Bit-Perfect kilidinə uyğun yuxu taymeri (`SleepTimerManager`), ReplayGain/BPM/InitialKey/AcoustID oxuyucusu (`ExtendedMetadataReader`).
  - **Verilənlər bazası:** Room `v5` (`MIGRATION_4_5`, 9 yeni cədvəl) və `AudioPhase6UnitTest`.

---

## [Mərhələ 5.0] — Audiophile Engine, Hi-Res PCM, USB DAC & Bit-Perfect
- **Əlavə edildi:**
  - `AudioDeviceManager` və `AudioCapabilitiesRepository` — çıxış cihazlarının (USB DAC, Wired, Bluetooth, Speaker) və sample rate/bit depth imkanlarının aşkarlanması.
  - `UsbAudioController` — `deviceKey` üzrə təcrid olunmuş USB DAC profilləri (Room `v4`, `MIGRATION_3_4`).
  - `MixerAttributesManager` & `BitPerfectController` — Android 14 (API 34+) `AudioMixerAttributes` / `MIXER_BEHAVIOR_BIT_PERFECT` idarəetməsi və `DspEngine` Bit-Perfect kilidi (snapshot bərpası ilə).
  - `ResamplerManager` (Windowed Sinc Polyphase / Linear) və `DitherProcessor` (TPDF + Noise Shaping).
  - `DsdAnalyzerAndDopPacketizer` (DSF/DFF real header analizi; native DSD/DoP dekodlanması dürüst `BLOCKED`).
  - 6-mərhələli `AudioPathInspectorScreen`, `AudiophileOutputScreen` və `AudioPhase5UnitTest`.

---

## [Mərhələ 4.0] — Peşəkar Equalizer & 64-bit DSP Engine
- **Əlavə edildi:**
  - Media3 `DefaultAudioSink`-ə qoşulan real-time `InjecsiaMedia3AudioProcessor` və 64-bit `DspEngine`.
  - `EqualizerProcessor` (10/15/20/31 band), `ParametricEqProcessor` (8 filtr növü), `GainProcessor` (Preamp, RG, AGC), `TonalControlProcessor` (Bass/Treble), `ChannelProcessor` (Balance, M/S Width, Mono), `DynamicsProcessor` (Compressor, Limiter, Clipper), `DedicatedFiltersProcessor` (Subsonic, HPF, LPF, Ultrasonic).
  - 15 zavod preseti (`DspPresetsCatalog`), CRUD, JSON import/export, output route üzrə avtomatik DSP profil keçidi (`Room v3`, `MIGRATION_2_3`), `DspStudioScreen` və `AudioPhase4UnitTest`.

---

## [Mərhələ 3.0] — Audio Tag Editor & Media File Management
- **Əlavə edildi:**
  - `io.github.kyant0:taglib` (`1.0.5`) əsaslı `TagLibAudioBackend`, `AudioContainerInspector` və `CoverArtManager`.
  - Fərdi və toplu (Batch) metadata redaktəsi, doğrulama, ehtiyat nüsxə (`tag_backups`/`tag_staging`) və Android 11+ `MediaStore.createWriteRequest`/`createDeleteRequest` icazə axını.
  - `MediaFileManager` (SAF/MediaStore rename, copy, move, delete, qovluq yaratma/silmə) və `Room v2` (`tag_audit_history`, `metadata_snapshots`, Undo/Redo) + `AudioPhase3UnitTest`.

---

## [Mərhələ 2.0] — Audio Kitabxana, Axtarış, Playlist-lər və Kolleksiya Sistemi
- **Əlavə edildi:**
  - 13 kateqoriyalı kitabxana (`AudioCategoryTab`), çoxsahəli fuzzy axtarış, sıralama, filtrlər və axtarış tarixçəsi.
  - Room `v1` (Playlist, Smart Playlist, Favoritlər, Reytinqlər, Oxutma Tarixçəsi, Trek Statistikası), M3U/M3U8 import/export/relink və `AudioPhase2UnitTest`.

---

## [Mərhələ 1.0] — Audio Player Nüvəsi (Media3 Engine)
- **Əlavə edildi:**
  - `AudioPlaybackService` (`MediaSessionService`), `ExoPlayer`, notification idarəetməsi, `AudioArtworkLoader`.
  - `MediaStoreAudioDataSource`, `SafAudioDataSource`, `AudioScanner` (dublikat təmizlənməsi ilə).
  - `PlaybackRepository` (`MediaController`), `PlaybackPersistenceStore` (DataStore növbə/mövqe bərpası), Now Playing, Queue ekranı və `AudioCoreUnitTest`.

---

## [Mərhələ 0.1] — Layihənin Təməl Strukturu və Naviqasiya Sistemi
- **Əlavə edildi:**
  - Layihə kimliyinin `INJECSIA PRO` (`injecsia.pro`, müəllif `INFECSIA`) olaraq konfiqurasiyası.
  - Adaptiv Material 3 tema (`Color`, `Type`, `Shape`, `Theme`), lokal `Inter` & `Space Grotesk` şriftləri, custom adaptive launcher ikon.
  - 4 əsas tab (`Audio`, `Video`, `Montaj`, `Ayarlar`), 7 Ayarlar alt bölməsi (`SettingsLicenseScreen` qəsdən boş eksperimental), `InjecsiaStructureUnitTest` və `InjecsiaNavigationRobolectricTest`.
