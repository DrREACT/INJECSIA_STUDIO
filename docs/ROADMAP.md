# INJECSIA PRO — İnkişaf Yol Xəritəsi (ROADMAP.md)

Bu sənəd **INJECSIA PRO** tətbiqinin tamamlanmış mərhələlərini, qarşıdakı inkişaf mərhələlərini və prioritetlərini müəyyən edir.

---

## 1. Mərhələlər Xülasəsi

| Mərhələ | Modul / Mövzu | Status | Prioritet |
|---|---|---|---|
| Mərhələ 0.1 | Təməl struktur, identifikasiya, M3 tema, 4 tab & Ayarlar qabığı | Tamamlanıb | P0 |
| Mərhələ 1.0 | Audio Nüvə: Media3 ExoPlayer, Service, Scanner, Queue, Now Playing | Tamamlanıb | P0 |
| Mərhələ 2.0 | Audio Kitabxana, Axtarış, Filtrlər, Playlist-lər, M3U, Statistika | Tamamlanıb | P0 |
| Mərhələ 3.0 | Tag Editor (TagLib 1.0.5), Cover Art, Batch Editor, Fayl İdarəetməsi | Tamamlanıb | P1 |
| Mərhələ 4.0 | Peşəkar Equalizer & 64-bit DSP Engine + Output Route Profilləri | Tamamlanıb | P1 |
| Mərhələ 5.0 | Audiophile Engine, Hi-Res PCM, USB DAC, Bit-Perfect, Resampler, Dither | Tamamlanıb (DSD/DoP native bloklu) | P1 |
| Mərhələ 6.0 | Lyrics/Karaoke, CUE Sheet, Audiokitab, Podkast, Radio, Visualizer, Sleep Timer | Tamamlanıb (AI stem/HLS bloklu) | P1 |
| Mərhələ 6.5 | Sabitləşdirmə, Təhlükəsizlik Sərtləşdirmə, Deprecation & Bug Həlli | Gözləyir | P0 |
| Mərhələ 7.0 | Video Player Modulu (`VideoHomeScreen` + `SettingsVideoScreen`) | Gözləyir | P1 |
| Mərhələ 8.0 | Audio / Video Montaj Modulu (`EditorHomeScreen` + `SettingsEditorScreen` + Visualizer Video Export) | Gözləyir | P2 |
| Mərhələ 9.0 | Ayarlar (`Ümumi`), Ehtiyat Nüsxə Qaydaları və Release/Play Store Hazırlığı | Gözləyir | P1 |

---

## 2. Gələcək Mərhələlərin Ətraflı Planı

### Mərhələ 6.5 — Audio Nüvə Sabitləşdirmə və Təhlükəsizlik Auditinin İcrası (Prioritet: P0)
- `MediaFileManager.relinkTrackUriEverywhere` metodunu Room v5 cədvəllərini (`lyrics_entries`, `cue_sheets`, `audiobooks`, `track_stats`, `playback_history`) də əhatə edəcək şəkildə tamamlamaq.
- `AndroidManifest.xml`-də qlobal `android:usesCleartextTraffic="true"` əvəzinə məhdudlaşdırılmış `network_security_config.xml` qurmaq (istifadəçi yalnız HTTPS və ya öz seçdiyi açıq radio/RSS axınları üçün nəzarətli HTTP icazəsi almalı).
- `backup_rules.xml` və `data_extraction_rules.xml` fayllarını konfiqurasiya etmək (köhnə cihaza bağlı `content://` URI və keş fayllarının təsadüfi köçürülməsinin qarşısını almaq).
- Kotlin compiler xəbərdarlıqlarını (`Icons.AutoMirrored`, `@OptIn(ExperimentalCoroutinesApi::class)`, `DefaultAudioSink` deprecated API) təmizləmək.
- `InjecsiaNavigationRobolectricTest` üçün offline/CI uyğun SDK konfiqurasiyası və ya lokal Robolectric dependency həlli qurmaq.
- `SettingsAudioScreen` daxilinə Mərhələ 6.0 bölmələri (Lyrics, Visualizer, Radio, Podcast, Sleep Timer) və audio davranış ayarları (Gapless, Crossfade, ReplayGain tətbiqi) üçün sürətli keçidlər əlavə etmək.

### Mərhələ 7.0 — Video Player Modulu (Prioritet: P1)
- `Media3 ExoPlayer` və video `Surface` / Compose `PlayerView` inteqrasiyası (tək xidmət və ya video playback sessiyası qərarı ADR ilə rəsmiləşdirilməlidir).
- Video kitabxana skaneri (`MediaStore.Video` + SAF qovluqları, qovluq/format/tarix qruplaşdırması).
- Subtitr dəstəyi (`SRT`, `VTT`, `ASS/SSA` üslub, sinxronizasiya sürüşdürməsi), çoxlu audio trek seçimi, jestlərlə parlaqlıq/səs/irəli-geri idarəetməsi, PiP (Picture-in-Picture) və DSP Engine ilə əlaqəli audio çıxış.
- `SettingsVideoScreen` alt bölməsinin real ayarlarla doldurulması.

### Mərhələ 8.0 — Audio və Video Montaj Modulu (Prioritet: P2)
- `Media3 Transformer` və ya FFmpeg-əsaslı kəsmə (trim), birləşdirmə (merge), fade-in/fade-out, səs səviyyəsi normallaşdırma və format çevirmə (`WAV`/`FLAC`/`AAC`/`MP3`).
- Mərhələ 6.0 `AudioVisualizerAnalyzer` + Canvas rejimlərinin video fayla (`MP4`) render/ixrac edilməsi.
- `SettingsEditorScreen` alt bölməsinin export keyfiyyəti, default format və müvəqqəti fayl təmizliyi ayarları ilə doldurulması.

### Mərhələ 9.0 — Ümumi Ayarlar, İstehsal (Release) Build və Opsional Genişlənmələr (Prioritet: P1/P2)
- `SettingsGeneralScreen`: Tətbiq dili, tema rejimi (System / Dark / Light / Dynamic Color), başlatma tabı, keş ölçüsü və təmizlənməsi, library backup/restore (JSON/M3U ixrac).
- **Audio Genişlənmə Opsiyaları (İstifadəçi təsdiqindən asılı):**
  - Native DSD/DoP dekoderi və/və ya FFmpeg inteqrasiyası (lisenziya və APK ölçüsü qərarı tələb edir).
  - `media3-exoplayer-hls` və `media3-exoplayer-dash` əlavəsi ilə HLS/DASH internet radio dəstəyi.
  - ReplayGain / Loudness aktiv audio gücləndirmə qatının `DspEngine`-ə bağlanması (hazırda `ExtendedMetadataReader` yalnız oxuyur).
  - Release build üçün R8/ProGuard (`isMinifyEnabled = true`) qaydalarının yazılması və yoxlanması.
