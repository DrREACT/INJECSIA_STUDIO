package injecsia.pro.advanced.podcast

import android.content.Context
import android.net.Uri
import injecsia.pro.core.model.AudioSourceType
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.EpisodeDownloadStatus
import injecsia.pro.core.model.MediaItemCategory
import injecsia.pro.core.model.PodcastEpisode
import injecsia.pro.core.model.PodcastFeed
import injecsia.pro.data.local.PodcastDao
import injecsia.pro.data.local.PodcastEpisodeEntity
import injecsia.pro.data.local.PodcastFeedEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class PodcastRepository(
    context: Context,
    private val podcastDao: PodcastDao,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val activeDownloadJobs = ConcurrentHashMap<Long, Job>()

    val allPodcasts: Flow<List<PodcastFeed>> = podcastDao.observeAllPodcasts().map { list ->
        list.map { it.toDomain() }
    }

    val allEpisodes: Flow<List<PodcastEpisode>> = podcastDao.observeAllEpisodes().map { list ->
        list.map { it.toDomain() }
    }

    val downloadedEpisodes: Flow<List<PodcastEpisode>> = podcastDao.observeDownloadedEpisodes().map { list ->
        list.map { it.toDomain() }
    }

    val recentlyPlayedEpisodes: Flow<List<PodcastEpisode>> = podcastDao.observeRecentlyPlayedEpisodes().map { list ->
        list.map { it.toDomain() }
    }

    fun observeEpisodesForPodcast(podcastId: Long): Flow<List<PodcastEpisode>> {
        return podcastDao.observeEpisodesForPodcast(podcastId).map { list -> list.map { it.toDomain() } }
    }

    suspend fun subscribeAndFetchRss(rssUrl: String): Result<PodcastFeed> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = rssUrl.trim()
            require(cleanUrl.startsWith("http://", ignoreCase = true) || cleanUrl.startsWith("https://", ignoreCase = true)) {
                "Podcast RSS linki http:// və ya https:// ilə başlamalıdır."
            }

            val request = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", "INJECSIA-PRO/1.0 PodcastClient")
                .build()

            val bodyText = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("RSS server cavabı xətası (HTTP ${response.code}).")
                }
                response.body?.string() ?: error("RSS server boş cavab qaytardı.")
            }

            val parsed = RssFeedParser.parse(cleanUrl, bodyText).getOrThrow()
            val existingFeed = podcastDao.getPodcastByUrl(cleanUrl)
            val feedEntity = PodcastFeedEntity(
                id = existingFeed?.id ?: 0L,
                rssUrl = cleanUrl,
                title = parsed.feed.title,
                author = parsed.feed.author,
                description = parsed.feed.description,
                imageUrl = parsed.feed.imageUrl,
                language = parsed.feed.language,
                lastRefreshedMillis = System.currentTimeMillis(),
            )
            val feedId = podcastDao.upsertPodcast(feedEntity).let { inserted ->
                if (feedEntity.id > 0L) feedEntity.id else inserted
            }

            parsed.episodes.forEach { ep ->
                val existingEp = podcastDao.getEpisodeByGuid(feedId, ep.guid)
                if (existingEp == null) {
                    podcastDao.insertEpisode(
                        PodcastEpisodeEntity(
                            podcastId = feedId,
                            guid = ep.guid,
                            title = ep.title,
                            description = ep.description,
                            audioUrl = ep.audioUrl,
                            mimeType = ep.mimeType,
                            imageUrl = ep.imageUrl,
                            pubDateText = ep.pubDateText,
                            publishedAtMillis = ep.publishedAtMillis,
                            durationMillis = ep.durationMillis,
                        ),
                    )
                }
            }
            podcastDao.getPodcastById(feedId)!!.toDomain()
        }
    }

    fun startEpisodeDownload(episode: PodcastEpisode) {
        if (activeDownloadJobs.containsKey(episode.id)) return
        val job = scope.launch {
            val dir = File(appContext.filesDir, "podcasts").apply { mkdirs() }
            val ext = guessAudioExtension(episode.audioUrl, episode.mimeType)
            val tempFile = File(dir, "ep_${episode.id}.part")
            val finalFile = File(dir, "ep_${episode.id}.$ext")

            try {
                podcastDao.updateDownloadState(
                    episodeId = episode.id,
                    status = EpisodeDownloadStatus.DOWNLOADING.name,
                    progress = 0f,
                    localFilePath = null,
                )

                val request = Request.Builder()
                    .url(episode.audioUrl)
                    .header("User-Agent", "INJECSIA-PRO/1.0 PodcastClient")
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("Yükləmə xətası (HTTP ${response.code}).")
                    }
                    val body = response.body ?: error("Boş fayl axını.")
                    val totalBytes = body.contentLength()
                    var downloaded = 0L
                    var lastReportPercent = -1

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read < 0) break
                                output.write(buf, 0, read)
                                downloaded += read
                                if (totalBytes > 0L) {
                                    val fraction = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    val pct = (fraction * 100).toInt()
                                    if (pct != lastReportPercent && (pct % 4 == 0 || pct == 100)) {
                                        lastReportPercent = pct
                                        podcastDao.updateDownloadState(
                                            episodeId = episode.id,
                                            status = EpisodeDownloadStatus.DOWNLOADING.name,
                                            progress = fraction,
                                            localFilePath = null,
                                        )
                                    }
                                }
                            }
                            output.flush()
                        }
                    }
                }

                if (finalFile.exists()) finalFile.delete()
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }
                podcastDao.updateDownloadState(
                    episodeId = episode.id,
                    status = EpisodeDownloadStatus.COMPLETED.name,
                    progress = 1f,
                    localFilePath = finalFile.absolutePath,
                )
            } catch (_: CancellationException) {
                runCatching { tempFile.delete() }
                podcastDao.updateDownloadState(
                    episodeId = episode.id,
                    status = EpisodeDownloadStatus.PAUSED.name,
                    progress = 0f,
                    localFilePath = null,
                )
            } catch (_: Throwable) {
                runCatching { tempFile.delete() }
                podcastDao.updateDownloadState(
                    episodeId = episode.id,
                    status = EpisodeDownloadStatus.FAILED.name,
                    progress = 0f,
                    localFilePath = null,
                )
            } finally {
                activeDownloadJobs.remove(episode.id)
            }
        }
        activeDownloadJobs[episode.id] = job
    }

    fun cancelDownload(episodeId: Long) {
        activeDownloadJobs.remove(episodeId)?.cancel()
    }

    suspend fun deleteDownloadedFile(episode: PodcastEpisode) = withContext(Dispatchers.IO) {
        cancelDownload(episode.id)
        episode.localFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        podcastDao.updateDownloadState(
            episodeId = episode.id,
            status = EpisodeDownloadStatus.NOT_DOWNLOADED.name,
            progress = 0f,
            localFilePath = null,
        )
    }

    suspend fun deletePodcast(podcastId: Long) = withContext(Dispatchers.IO) {
        podcastDao.deletePodcast(podcastId)
    }

    suspend fun toggleBookmark(episode: PodcastEpisode) {
        podcastDao.setEpisodeBookmarked(episode.id, !episode.isBookmarked)
    }

    suspend fun updateEpisodeProgress(episodeId: Long, positionMs: Long, durationMs: Long) {
        val safeDur = durationMs.coerceAtLeast(0L)
        val completed = safeDur > 10_000L && positionMs >= (safeDur * 0.95).toLong()
        podcastDao.updatePlaybackProgress(
            episodeId = episodeId,
            positionMs = positionMs.coerceAtLeast(0L),
            playedAtMillis = System.currentTimeMillis(),
            isPlayed = completed,
        )
    }

    fun toPlayableTrack(podcast: PodcastFeed?, episode: PodcastEpisode): AudioTrack {
        val localFile = episode.localFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        val playUri = if (localFile != null) {
            Uri.fromFile(localFile).toString()
        } else {
            episode.audioUrl
        }
        return AudioTrack(
            id = "podcast://${episode.id}",
            contentUri = playUri,
            title = episode.title,
            artist = podcast?.title ?: "Podcast",
            album = podcast?.author ?: "Podcast Epizodu",
            albumArtist = podcast?.author ?: "",
            genre = "Podcast",
            durationMillis = episode.durationMillis,
            fileSizeBytes = localFile?.length() ?: 0L,
            mimeType = episode.mimeType.ifBlank { "audio/mpeg" },
            displayName = episode.title,
            dateAddedSeconds = episode.publishedAtMillis / 1000L,
            trackNumber = 1,
            folderName = if (localFile != null) "Offline Podcast" else "Online Podcast",
            folderKey = "podcast_${episode.podcastId}",
            sourceType = AudioSourceType.SAF,
            mediaCategory = MediaItemCategory.PODCAST,
            sourceEntityId = episode.id,
        )
    }

    private fun guessAudioExtension(url: String, mime: String): String {
        val fromUrl = url.substringBefore('?').substringAfterLast('.', "").lowercase()
        if (fromUrl in setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav")) return fromUrl
        return when {
            mime.contains("mp4", true) || mime.contains("m4a", true) -> "m4a"
            mime.contains("ogg", true) -> "ogg"
            mime.contains("opus", true) -> "opus"
            mime.contains("flac", true) -> "flac"
            else -> "mp3"
        }
    }

    private fun PodcastFeedEntity.toDomain() = PodcastFeed(
        id = id,
        rssUrl = rssUrl,
        title = title,
        author = author,
        description = description,
        imageUrl = imageUrl,
        language = language,
        lastRefreshedMillis = lastRefreshedMillis,
    )

    private fun PodcastEpisodeEntity.toDomain() = PodcastEpisode(
        id = id,
        podcastId = podcastId,
        guid = guid,
        title = title,
        description = description,
        audioUrl = audioUrl,
        mimeType = mimeType,
        imageUrl = imageUrl,
        pubDateText = pubDateText,
        publishedAtMillis = publishedAtMillis,
        durationMillis = durationMillis,
        localFilePath = localFilePath,
        downloadStatus = runCatching { EpisodeDownloadStatus.valueOf(downloadStatus) }
            .getOrDefault(EpisodeDownloadStatus.NOT_DOWNLOADED),
        downloadProgress = downloadProgress,
        lastPositionMs = lastPositionMs,
        isBookmarked = isBookmarked,
        isPlayed = isPlayed,
        lastPlayedAtMillis = lastPlayedAtMillis,
    )
}
