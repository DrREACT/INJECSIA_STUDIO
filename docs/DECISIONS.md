# INJECSIA PRO — Memarlıq və Texniki Qərarlar Reyestri (DECISIONS.md)

Bu sənəd layihədə qəbul edilmiş əsas memarlıq və texniki qərarları (ADR — Architecture Decision Records) səbəbləri ilə birlikdə saxlayır.

---

## ADR-001 — Kotlin + Jetpack Compose + Material 3 + Adaptiv Layout
- **Status:** Qəbul edilib və tətbiq olunub (Mərhələ 0.1)
- **Qərar:** Bütün UI yalnız Jetpack Compose və Material Design 3 üzərində qurulur; köhnə XML View layihəsi istifadə edilmir (`enableEdgeToEdge` + `WindowSizeClass` dəstəyi ilə Compact/Medium/Expanded ekranlara uyğunlaşma).
- **Səbəb:** Deklarativ UI, dinamik rəng palitrası (`InjecsiaProTheme`), Navigation Rail / Bottom Bar adaptivliyi və test edilə bilən `testTag` strukturu təmin edir.

## ADR-002 — Tək `AudioPlaybackService` və Tək `ExoPlayer` Arxitekturası
- **Status:** Qəbul edilib və tətbiq olunub (Mərhələ 1.0 → 6.0)
- **Qərar:** Lokal musiqi, CUE virtual treklər, audiokitablar, podkastlar və canlı internet radio daxil olmaqla bütün audio növləri tək `AudioPlaybackService` (`MediaSessionService`) və tək `ExoPlayer` instansiyası üzərindən idarə olunur.
- **Səbəb:** Audio focus konfliktlərini aradan qaldırmaq, kilid ekranı/bildiriş idarəetməsini vahid saxlamaq və DSP / Audiophile processor zəncirini bütün mənbələrə tətbiq etmək.

## ADR-003 — Sadə Konstruktor İnjektsiyası və Manual DI (`AudioModuleProvider`)
- **Status:** Qəbul edilib və tətbiq olunub (Mərhələ 1.0 → 6.0)
- **Qərar:** Hilt/Koin əvəzinə `AudioModuleProvider` (`AudioDependencies`) singleton konteyneri ilə manual konstruktor injektsiyası istifadə olunur.
- **Səbəb:** Build sürətini yüksək saxlamaq, annotasiya prosessoru yükünü azaltmaq və repository/DSP asılılıqlarını şəffaf bir faylda toplamaq.

## ADR-004 — Mərkəzləşdirilmiş Room v5 DB + DataStore Preferences
- **Status:** Qəbul edilib və tətbiq olunub (Mərhələ 2.0 → 6.0)
- **Qərar:** Relasiyalı kolleksiya və tarixçə məlumatları (Playlist, Smart Playlist, Tag Audit, DSP Route Profilləri, USB DAC Profilləri, Lyrics, CUE, Audiobook, Podcast, Radio) `InjecsiaAudioDatabase` (Room v5, 22 entity, 14 DAO) daxilində; istifadəçi seçimləri və playback snapshot isə DataStore Preferences-də saxlanılır.
- **Səbəb:** Cədvəllər arası SQL sorğuları (`JOIN`/`Flow`) və versiyalı miqrasiyalarla məlumat itkisinin qarşısını almaq.
- **Qeyd:** Hazırkı bütün məlumatlar cihaz-daxili lokal yaddaşdadır; bulud sinxronizasiyası/Firebase Auth hələ qoşulmayıb.

## ADR-005 — `TagLib 1.0.5` + Scoped Storage Təsdiq Axını və Ehtiyat Nüsxə
- **Status:** Qəbul edilib və tətbiq olunub (Mərhələ 3.0)
- **Qərar:** Tag və üz qabığı redaktəsi üçün native C++ `io.github.kyant0:taglib` (`1.0.5`) kitabxanası seçilib. Yazmadan əvvəl staging ehtiyat nüsxə (`tag_staging` / `tag_backups`), yazmadan sonra yenidən oxuyaraq doğrulama və Android 11+ MediaStore faylları üçün `MediaStore.createWriteRequest` consent axını tətbiq olunub.
- **Səbəb:** `MP3`, `FLAC`, `M4A`, `OGG`, `OPUS`, `WAV` formatlarında sürətli və etibarlı metadata redaktəsi aparmaq və zədələnmə riskini sıfıra endirmək.

## ADR-006 — SAF Qovluq İdarəetməsində Birbaşa `DocumentsContract` İstifadəsi
- **Status:** Qəbul edilib və tətbiq olunub (Mərhələ 3.0 & 6.0)
- **Qərar:** `androidx.documentfile:documentfile` əvəzinə birbaşa `DocumentsContract` sorğuları (`MediaFileManager`, `SafAudioDataSource`, `LyricsRepository`) istifadə edilir.
- **Səbəb:** Böyük qovluqlarda `DocumentFile`-ın yaratdığı performans itkisindən qaçmaq və `COLUMN_FLAGS` (`FLAG_SUPPORTS_RENAME`, `MOVE`, `DELETE`) üzərindən dəqiq imkan yoxlaması aparmaq.

## ADR-007 — Real-Time 64-bit Biquad DSP + Polyphase Sinc Resampler + TPDF Dither
- **Status:** Qəbul edilib və tətbiq olunub (Mərhələ 4.0 & 5.0)
- **Qərar:** Android sistem `Equalizer` API-si yerinə ExoPlayer `DefaultAudioSink` içərisinə `InjecsiaMedia3AudioProcessor` (`BaseAudioProcessor`) qoşulub. Bütün filtrlər 64-bit `Double` dəqiqlikdə hesablanır; `Bit-Perfect` aktiv olduqda sıfır dəyişiklik `ByteBuffer` pass-through icra olunur.
- **Səbəb:** Sistem EQ məhdudiyyətlərindən (5-band məhdudiyyəti, cihazdan asılı qeyri-sabitlik) tam müstəqil, peşəkar audiophile siqnal zənciri qurmaq.

## ADR-008 — Dürüstlük Prinsipi: Native DSD/DoP və AI Vokal Silmənin `BLOCKED` Saxlanması
- **Status:** Qəbul edilib və qüvvədədir (Mərhələ 5.0 & 6.0)
- **Qərar:** Native DSD/DoP audio dekoderi və AI/ML karaoke vokal silmə mühərriki kitabxanasız saxta şəkildə simulyasiya edilmir; bunun əvəzinə DSF/DFF başlıq inspektoru real işlək saxlanılır, dekodlama və stem ayrılması isə açıq şəkildə `BLOCKED` kimi təqdim olunur.
- **Səbəb:** Müəllif və texniki spesifikasiya tələbi — yalnız real işləyən funksionallıq göstərilməli, saxta nəticə yaradılmamalıdır.

## ADR-009 — Podkast RSS Üçün Standart Android DOM XML Parser
- **Status:** Qəbul edilib və tətbiq olunub (Mərhələ 6.0)
- **Qərar:** `RssFeedParser` üçün əlavə 3-cü tərəf XML kitabxanası qoşulmadan Android-in standart `javax.xml.parsers.DocumentBuilderFactory` DOM parseri seçilib.
- **Səbəb:** APK ölçüsünü kiçik saxlamaq, namespace-li (`itunes:*`, `content:*`) podkast RSS axınlarını etibarlı oxumaq.

## ADR-010 — Lock-Free Ring Buffer + Radix-2 FFT Visualizer
- **Status:** Qəbul edilib və tətbiq olunub (Mərhələ 6.0)
- **Qərar:** `AudioVisualizerAnalyzer` audio thread-də sıfır heap ayırması (zero-allocation) ilə sabit ölçülü ring buffer-ə yazır və yalnız Visualizer ekranı/komponenti aktiv müşahidə olunanda (`shouldCaptureAudio()`) Radix-2 FFT hesablayır.
- **Səbəb:** Audio thread-də GC pause və səs qırılmalarının (dropout/underrun) qarşısını almaq, batareya sərfiyyatını qorumaq.
