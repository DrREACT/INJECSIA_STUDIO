# INJECSIA PRO — Tapşırıq İzləmə Lövhəsi (TASKS.md)

**İcazə verilən statuslar:** Yalnız `Gözləyir`, `İşlənir`, `Tamamlanıb`, `Bloklanıb`.

---

## 1. Tamamlanmış Tapşırıqlar (`Tamamlanıb`)

| ID | Mərhələ | Tapşırıq | Status |
|---|---|---|---|
| TASK-001 | 0.1 | Layihə kimliyinin (`INJECSIA PRO`, `injecsia.pro`, `INFECSIA`), adaptive ikonun, M3 temanın və şriftlərin qurulması | Tamamlanıb |
| TASK-002 | 0.1 | 4 əsas bölmə naviqasiyası (`Audio`, `Video`, `Montaj`, `Ayarlar`) və 7 Ayarlar alt bölməsinin qurulması | Tamamlanıb |
| TASK-003 | 1.0 | `AudioPlaybackService` (`MediaSessionService`) + `ExoPlayer` + Notification & Background Playback | Tamamlanıb |
| TASK-004 | 1.0 | `MediaStore` & `SAF` (`OPEN_DOCUMENT_TREE`) audio skaneri, Queue idarəetməsi, Now Playing və DataStore state bərpası | Tamamlanıb |
| TASK-005 | 2.0 | 13 kateqoriyalı Audio Kitabxana, fuzzy çoxsahəli axtarış, sıralama, filtrlər və axtarış tarixçəsi | Tamamlanıb |
| TASK-006 | 2.0 | Room `v1` (`playlists`, `playlist_tracks`, `favorites`, `ratings`, `playback_history`, `track_stats`, `search_history`, `smart_playlists`), M3U/M3U8 import/export | Tamamlanıb |
| TASK-007 | 3.0 | `TagLib 1.0.5` native backend, container inspektoru, fərdi & toplu (Batch) Tag redaktoru, Cover Art meneceri | Tamamlanıb |
| TASK-008 | 3.0 | Android 11+ Scoped Storage icazə axını (`MediaStore.createWriteRequest`/`createDeleteRequest`), `MediaFileManager`, Room `v2` (`tag_audit_history`, `metadata_snapshots`) + Undo/Redo | Tamamlanıb |
| TASK-009 | 4.0 | Real-time 64-bit Biquad `InjecsiaMedia3AudioProcessor` & `DspEngine` (GEQ 10/15/20/31, 8-növlü Parametric EQ, Gain/AGC, Tonal, M/S Width, Compressor/Limiter/Clipper, Dedicated Filters) | Tamamlanıb |
| TASK-010 | 4.0 | 15 zavod DSP preseti, CRUD/Import/Export və output route üzrə avtomatik profil dəyişməsi (Room `v3`) | Tamamlanıb |
| TASK-011 | 5.0 | `AudioDeviceManager`, `AudioCapabilitiesRepository`, USB DAC profil yaddaşı (Room `v4`), API 34+ `AudioMixerAttributes` / `Bit-Perfect` kontrolleri | Tamamlanıb |
| TASK-012 | 5.0 | Windowed Sinc Polyphase & Linear `ResamplerManager`, TPDF & Noise Shaping `DitherProcessor`, 6-mərhələli `AudioPathInspector`, DSF/DFF başlıq inspektoru | Tamamlanıb |
| TASK-013 | 6.0 | Lyrics & Karaoke sistemi (LRC, Enhanced LRC `<mm:ss.xx>`, SRT, VTT, TXT, SAF/embedded/import/export/offset), CUE Sheet parser & virtual treklər | Tamamlanıb |
| TASK-014 | 6.0 | Audiokitablar (fəsil, bookmark, resume, 0.5x–3.0x), Podkastlar (DOM RSS parser + OkHttp offline yükləmə), İnternet Radio (IcyInfo + ConnectivityManager + auto-reconnect) | Tamamlanıb |
| TASK-015 | 6.0 | Real-time Lock-free Ring Buffer + Radix-2 FFT `AudioVisualizerAnalyzer` (22 rejim), `SleepTimerManager`, `ExtendedMetadataReader`, Room `v5` (22 entity) | Tamamlanıb |
| TASK-016 | 1.0–6.0 | 7 vahid test toplusunun (`InjecsiaStructureUnitTest`, `AudioCoreUnitTest`, `AudioPhase2..6UnitTest` — 43 test) yaradılması | Tamamlanıb |
| TASK-017 | Docs | Layihə yaddaşı və idarəetmə sənədlərinin (`AGENTS.md` + `/docs/*.md`) yaradılması | Tamamlanıb |

---

## 2. İşlənən / Qismən Tamamlanmış Tapşırıqlar (`İşlənir`)

| ID | Mərhələ | Tapşırıq | Status | Qeyd |
|---|---|---|---|---|
| TASK-018 | 0.1 / 6.0 | `SettingsAudioScreen` bölməsinin genişləndirilməsi | İşlənir | DSP Studio, Audiophile Output və Path Inspector keçidləri hazırdır; Lyrics/Visualizer/Radio/Podcast/Sleep Timer və playback davranış ayarları əlavə edilməlidir. |
| TASK-019 | Test | Avtomatlaşdırılmış UI və Robolectric test əhatəsi | İşlənir | Pure unit testlər (43) keçir; `InjecsiaNavigationRobolectricTest` offline SDK 36 jar yükləmə xətasına görə sandbox mühitdə işləmir (bax: `BUG-003`). |

---

## 3. Gözləyən Tapşırıqlar (`Gözləyir`)

| ID | Mərhələ | Tapşırıq | Status | Prioritet |
|---|---|---|---|---|
| TASK-020 | 6.5 | `MediaFileManager.relinkTrackUriEverywhere` daxilində Room v5 (`lyrics`, `cue`, `audiobook`, `stats`, `history`) URI yeniləməsinin əlavə edilməsi | Gözləyir | P0 |
| TASK-021 | 6.5 | `AndroidManifest.xml` qlobal `usesCleartextTraffic="true"` əvəzinə `network_security_config.xml` təhlükəsizlik konfiqurasiyası | Gözləyir | P0 |
| TASK-022 | 6.5 | `backup_rules.xml` və `data_extraction_rules.xml` fayllarının real qaydalarla doldurulması (köhnə URI/cache sızmasının qarşısını almaq) | Gözləyir | P0 |
| TASK-023 | 6.5 | Kotlin compiler deprecation/opt-in xəbərdarlıqlarının (`AutoMirrored`, `ExperimentalCoroutinesApi`, `setEnableAudioTrackPlaybackParams`, unnecessary safe call) təmizlənməsi | Gözləyir | P1 |
| TASK-024 | 6.5 | Room schema `2.json` faylının bərpası / schema tarixçəsinin yoxlanması | Gözləyir | P2 |
| TASK-025 | 6.5 | `ExtendedMetadataReader` ilə oxunan ReplayGain dəyərlərinin `GainProcessor` üzərindən avtomatik səs səviyyələndirməyə qoşulması | Gözləyir | P2 |
| TASK-026 | 7.0 | Video Player modulunun sıfırdan qurulması (`MediaStore.Video` + SAF + ExoPlayer Video + Subtitrlər + Jestlər + PiP) | Gözləyir | P1 |
| TASK-027 | 7.0 | `SettingsVideoScreen` ekranının real video ayarları ilə əvəz edilməsi | Gözləyir | P1 |
| TASK-028 | 8.0 | Audio / Video Montaj modulunun qurulması (Trim, Merge, Format Convert, Audio Effects) | Gözləyir | P2 |
| TASK-029 | 8.0 | Visualizer-dan Video (`MP4`) ixrac mexanizminin qurulması | Gözləyir | P2 |
| TASK-030 | 8.0 | `SettingsEditorScreen` ekranının real montaj ayarları ilə əvəz edilməsi | Gözləyir | P2 |
| TASK-031 | 9.0 | `SettingsGeneralScreen` ekranının real tətbiq ayarları (Tema, Dil, Başlanğıc tabı, Keş təmizliyi, Kolleksiya Backup) ilə qurulması | Gözləyir | P1 |
| TASK-032 | 9.0 | Release build sərtləşdirməsi: R8/ProGuard qaydaları (`isMinifyEnabled = true`), istifadə olunmayan şablon konfiqurasiyaların (`secrets`/`google-services`/unused `metadata.json` capability) təmizlənməsi | Gözləyir | P1 |
| TASK-033 | 6.x | Podcast `OkHttpClient` instansiyasının paylaşılması, download max-size/timeout yoxlaması və tətbiq bağlananda/silinəndə təmizlənməsi | Gözləyir | P2 |

---

## 4. Bloklanmış Tapşırıqlar (`Bloklanıb`)

| ID | Mərhələ | Tapşırıq | Status | Bloklanma Səbəbi |
|---|---|---|---|---|
| TASK-034 | 5.0 | Native DSD (.dsf/.dff) DSD-to-PCM və DoP (DSD over PCM) real audio oxudulması | Bloklanıb | Layihədə NDK/C++ native DSD dekoderi və ya FFmpeg modulu yoxdur; yalnız header/format analizi işləkdir. |
| TASK-035 | 6.0 | Karaoke real-time vokal silmə / AI stem ayrılması | Bloklanıb | On-device ML/DSP vokal stem separation modeli yoxdur; yalnız Enhanced LRC söz zamanlaması aktivdir. |
| TASK-036 | 6.0 | İnternet Radio HLS (`.m3u8`) və DASH (`.mpd`) axın dəstəyi | Bloklanıb | `media3-exoplayer-hls` və `media3-exoplayer-dash` asılılıqları əlavə edilməyib; yalnız progressive HTTP/Icecast dəstəklənir. |
| TASK-037 | 0.1 | `SettingsLicenseScreen` funksional lisenziya/ödəniş sistemi | Bloklanıb | İstifadəçi qərarı ilə bu bölmə qəsdən boş eksperimental sahə kimi saxlanılır. |
