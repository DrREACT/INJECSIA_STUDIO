package injecsia.pro.data.audio

import android.content.Context
import injecsia.pro.advanced.AdvancedAudioPreferencesStore
import injecsia.pro.advanced.audiobook.AudiobookRepository
import injecsia.pro.advanced.cue.CueRepository
import injecsia.pro.advanced.lyrics.LyricsRepository
import injecsia.pro.advanced.podcast.PodcastRepository
import injecsia.pro.advanced.radio.RadioRepository
import injecsia.pro.advanced.timer.SleepTimerManager
import injecsia.pro.advanced.visualizer.AudioVisualizerAnalyzer
import injecsia.pro.audiophile.AudioCapabilitiesRepository
import injecsia.pro.audiophile.AudioDeviceManager
import injecsia.pro.audiophile.AudioOutputManager
import injecsia.pro.audiophile.AudioPathInspector
import injecsia.pro.audiophile.AudiophilePreferencesStore
import injecsia.pro.audiophile.BitPerfectController
import injecsia.pro.audiophile.DitherProcessor
import injecsia.pro.audiophile.HiResPlaybackController
import injecsia.pro.audiophile.MixerAttributesManager
import injecsia.pro.audiophile.ResamplerManager
import injecsia.pro.audiophile.UsbAudioController
import injecsia.pro.data.audio.files.MediaFileManager
import injecsia.pro.data.audio.tag.AudioTagBackend
import injecsia.pro.data.audio.tag.CoverArtManager
import injecsia.pro.data.audio.tag.TagLibAudioBackend
import injecsia.pro.data.audio.tag.TagManagementRepository
import injecsia.pro.data.local.InjecsiaAudioDatabase
import injecsia.pro.dsp.DspEngine
import injecsia.pro.dsp.DspPreferencesStore
import injecsia.pro.dsp.DspPresetRepository
import injecsia.pro.dsp.DspProfileManager
import injecsia.pro.dsp.InjecsiaMedia3AudioProcessor

class AudioDependencies(context: Context) {
    private val appContext = context.applicationContext
    val database: InjecsiaAudioDatabase = InjecsiaAudioDatabase.getInstance(appContext)
    val persistenceStore: PlaybackPersistenceStore = PlaybackPersistenceStore(appContext)
    val libraryPreferencesStore: LibraryPreferencesStore = LibraryPreferencesStore(appContext)
    val advancedPreferencesStore: AdvancedAudioPreferencesStore = AdvancedAudioPreferencesStore(appContext)
    val dspEngine: DspEngine = DspEngine()
    val resamplerManager: ResamplerManager = ResamplerManager()
    val ditherProcessor: DitherProcessor = DitherProcessor()
    val visualizerAnalyzer: AudioVisualizerAnalyzer = AudioVisualizerAnalyzer(advancedPreferencesStore)
    val media3AudioProcessor: InjecsiaMedia3AudioProcessor = InjecsiaMedia3AudioProcessor(
        dspEngine = dspEngine,
        resamplerManager = resamplerManager,
        ditherProcessor = ditherProcessor,
        visualizerAnalyzer = visualizerAnalyzer,
    )
    val dspPreferencesStore: DspPreferencesStore = DspPreferencesStore(appContext)
    val dspPresetRepository: DspPresetRepository = DspPresetRepository(
        context = appContext,
        dspDao = database.dspDao(),
    )
    val dspProfileManager: DspProfileManager = DspProfileManager(
        context = appContext,
        dspDao = database.dspDao(),
        presetRepository = dspPresetRepository,
        preferencesStore = dspPreferencesStore,
        dspEngine = dspEngine,
    )
    val mixerAttributesManager: MixerAttributesManager = MixerAttributesManager(appContext)
    val audioCapabilitiesRepository: AudioCapabilitiesRepository = AudioCapabilitiesRepository(
        context = appContext,
        mixerAttributesManager = mixerAttributesManager,
    )
    val audioDeviceManager: AudioDeviceManager = AudioDeviceManager(
        context = appContext,
        capabilitiesRepository = audioCapabilitiesRepository,
    )
    val audiophilePreferencesStore: AudiophilePreferencesStore = AudiophilePreferencesStore(appContext)
    val usbAudioController: UsbAudioController = UsbAudioController(database.audiophileDao())
    val hiResPlaybackController: HiResPlaybackController = HiResPlaybackController()
    val bitPerfectController: BitPerfectController = BitPerfectController(mixerAttributesManager)
    val audioPathInspector: AudioPathInspector = AudioPathInspector()
    val audioOutputManager: AudioOutputManager = AudioOutputManager(
        context = appContext,
        deviceManager = audioDeviceManager,
        capabilitiesRepository = audioCapabilitiesRepository,
        mixerAttributesManager = mixerAttributesManager,
        usbAudioController = usbAudioController,
        hiResPlaybackController = hiResPlaybackController,
        bitPerfectController = bitPerfectController,
        pathInspector = audioPathInspector,
        ditherProcessor = ditherProcessor,
        preferencesStore = audiophilePreferencesStore,
        dspEngine = dspEngine,
        dspProfileManager = dspProfileManager,
        media3AudioProcessor = media3AudioProcessor,
    )
    val sleepTimerManager: SleepTimerManager = SleepTimerManager(
        isBitPerfectLockedProvider = { audioOutputManager.configuration.value.bitPerfectRequested },
    )
    val mediaStoreDataSource: MediaStoreAudioDataSource = MediaStoreAudioDataSource(appContext)
    val safDataSource: SafAudioDataSource = SafAudioDataSource(appContext)
    val audioScanner: AudioScanner = AudioScanner(appContext, mediaStoreDataSource, safDataSource)
    val mediaLibraryRepository: MediaLibraryRepository = MediaLibraryRepository(
        context = appContext,
        persistenceStore = persistenceStore,
        mediaStoreDataSource = mediaStoreDataSource,
        safDataSource = safDataSource,
        scanner = audioScanner,
    )
    val playbackStatsTracker: PlaybackStatsTracker = PlaybackStatsTracker(
        statsDao = database.playbackStatsDao(),
        preferencesStore = libraryPreferencesStore,
    )
    val collectionRepository: MusicCollectionRepository = MusicCollectionRepository(
        mediaLibraryRepository = mediaLibraryRepository,
        favoriteDao = database.favoriteDao(),
        ratingDao = database.ratingDao(),
        statsDao = database.playbackStatsDao(),
        searchHistoryDao = database.searchHistoryDao(),
        preferencesStore = libraryPreferencesStore,
    )
    val playlistRepository: PlaylistRepository = PlaylistRepository(
        context = appContext,
        playlistDao = database.playlistDao(),
        smartPlaylistDao = database.smartPlaylistDao(),
        mediaLibraryRepository = mediaLibraryRepository,
        collectionRepository = collectionRepository,
    )
    val playbackRepository: PlaybackRepository = PlaybackRepository(
        context = appContext,
        persistenceStore = persistenceStore,
        audioScanner = audioScanner,
    )
    val tagBackend: AudioTagBackend = TagLibAudioBackend(appContext)
    val coverArtManager: CoverArtManager = CoverArtManager(appContext)
    val tagManagementRepository: TagManagementRepository = TagManagementRepository(
        backend = tagBackend,
        tagAuditDao = database.tagAuditDao(),
        mediaLibraryRepository = mediaLibraryRepository,
        playbackRepository = playbackRepository,
        appFilesDir = appContext.filesDir,
    )
    val mediaFileManager: MediaFileManager = MediaFileManager(
        context = appContext,
        mediaLibraryRepository = mediaLibraryRepository,
        playbackRepository = playbackRepository,
        playlistDao = database.playlistDao(),
        favoriteDao = database.favoriteDao(),
        ratingDao = database.ratingDao(),
        tagAuditDao = database.tagAuditDao(),
    )
    val lyricsRepository: LyricsRepository = LyricsRepository(
        context = appContext,
        lyricsDao = database.lyricsDao(),
        tagBackend = tagBackend,
        preferencesStore = advancedPreferencesStore,
    )
    val cueRepository: CueRepository = CueRepository(
        context = appContext,
        cueSheetDao = database.cueSheetDao(),
        mediaLibraryRepository = mediaLibraryRepository,
    )
    val audiobookRepository: AudiobookRepository = AudiobookRepository(
        context = appContext,
        audiobookDao = database.audiobookDao(),
    )
    val podcastRepository: PodcastRepository = PodcastRepository(
        context = appContext,
        podcastDao = database.podcastDao(),
    )
    val radioRepository: RadioRepository = RadioRepository(
        context = appContext,
        radioDao = database.radioDao(),
        preferencesStore = advancedPreferencesStore,
    )
}

object AudioModuleProvider {
    @Volatile
    private var instance: AudioDependencies? = null

    fun get(context: Context): AudioDependencies {
        return instance ?: synchronized(this) {
            instance ?: AudioDependencies(context.applicationContext).also { instance = it }
        }
    }
}
