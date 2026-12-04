package injecsia.pro.advanced.podcast

import injecsia.pro.core.model.PodcastEpisode
import injecsia.pro.core.model.PodcastFeed
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

data class ParsedRssPodcast(
    val feed: PodcastFeed,
    val episodes: List<PodcastEpisode>,
)

object RssFeedParser {

    private val PUBDATE_FORMATS = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "dd MMM yyyy HH:mm:ss Z",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
    )

    fun parse(rssUrl: String, xmlText: String): Result<ParsedRssPodcast> = runCatching {
        val cleanedXml = xmlText.trim().removePrefix("\uFEFF")
        if (!cleanedXml.contains("<rss", ignoreCase = true) &&
            !cleanedXml.contains("<feed", ignoreCase = true) &&
            !cleanedXml.contains("<channel", ignoreCase = true)
        ) {
            error("Etibarsız RSS / Podcast XML formatı.")
        }

        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isIgnoringComments = true
            isCoalescing = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val builder = factory.newDocumentBuilder()
        val document = builder.parse(InputSource(StringReader(cleanedXml)))
        val root = document.documentElement ?: error("XML kök elementi tapılmadı.")

        val channelNode = firstChildElement(root, "channel") ?: root
        var channelTitle = firstChildText(channelNode, "title").orEmpty()
        var channelAuthor = firstChildText(channelNode, "itunes:author", "author", "managingEditor").orEmpty()
        var channelDescription = firstChildText(channelNode, "description", "itunes:summary", "subtitle").orEmpty()
        var channelImage = firstChildAttribute(channelNode, listOf("itunes:image", "image"), "href")
            ?: firstChildElement(channelNode, "image")?.let { imgEl ->
                firstChildText(imgEl, "url")
            }
        val channelLanguage = firstChildText(channelNode, "language").orEmpty()

        val episodes = mutableListOf<PodcastEpisode>()
        val children = channelNode.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val el = node as Element
            val tagName = el.tagName.lowercase(Locale.US)
            if (tagName != "item" && tagName != "entry") continue

            val enc = firstChildElement(el, "enclosure")
            val linkEnc = childElements(el, "link").firstOrNull {
                it.getAttribute("rel").equals("enclosure", ignoreCase = true)
            }
            val audioEl = enc ?: linkEnc
            val epAudioUrl = when {
                enc != null -> enc.getAttribute("url").trim()
                linkEnc != null -> linkEnc.getAttribute("href").trim()
                else -> ""
            }
            val epMimeType = audioEl?.getAttribute("type")?.trim()?.takeIf { it.isNotBlank() } ?: "audio/mpeg"
            if (epAudioUrl.isBlank()) continue
            if (!epMimeType.startsWith("audio/", ignoreCase = true) &&
                !epMimeType.contains("mp3") &&
                !epMimeType.contains("m4a") &&
                !epMimeType.contains("ogg")
            ) {
                continue
            }

            val epTitle = decodeHtml(firstChildText(el, "title").orEmpty()).ifBlank { "Adsız epizod" }
            val epGuid = firstChildText(el, "guid", "id")?.takeIf { it.isNotBlank() } ?: epAudioUrl
            val epDesc = stripHtml(
                decodeHtml(
                    firstChildText(el, "description", "itunes:summary", "summary", "content:encoded").orEmpty(),
                ),
            )
            val epPubDate = firstChildText(el, "pubDate", "published", "updated").orEmpty()
            val epDurationMs = parseDurationMs(firstChildText(el, "itunes:duration").orEmpty())
            val epImageUrl = firstChildAttribute(el, listOf("itunes:image", "image"), "href") ?: channelImage

            episodes.add(
                PodcastEpisode(
                    podcastId = 0L,
                    guid = epGuid,
                    title = epTitle,
                    description = epDesc,
                    audioUrl = epAudioUrl,
                    mimeType = epMimeType,
                    imageUrl = epImageUrl,
                    pubDateText = epPubDate,
                    publishedAtMillis = parsePubDateMillis(epPubDate),
                    durationMillis = epDurationMs,
                ),
            )
        }

        channelTitle = decodeHtml(channelTitle)
        channelAuthor = decodeHtml(channelAuthor)
        channelDescription = stripHtml(decodeHtml(channelDescription))

        val feed = PodcastFeed(
            rssUrl = rssUrl.trim(),
            title = channelTitle.ifBlank { rssUrl },
            author = channelAuthor.ifBlank { "Naməlum müəllif" },
            description = channelDescription,
            imageUrl = channelImage,
            language = channelLanguage,
            lastRefreshedMillis = System.currentTimeMillis(),
        )
        ParsedRssPodcast(feed = feed, episodes = episodes)
    }

    private fun childElements(parent: Element, tagName: String): List<Element> {
        val result = mutableListOf<Element>()
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val el = n as Element
                if (el.tagName.equals(tagName, ignoreCase = true)) {
                    result.add(el)
                }
            }
        }
        return result
    }

    private fun firstChildElement(parent: Element, vararg names: String): Element? {
        val list = parent.childNodes
        for (target in names) {
            for (i in 0 until list.length) {
                val n = list.item(i)
                if (n.nodeType == Node.ELEMENT_NODE) {
                    val el = n as Element
                    if (el.tagName.equals(target, ignoreCase = true)) return el
                }
            }
        }
        return null
    }

    private fun firstChildText(parent: Element, vararg names: String): String? {
        val el = firstChildElement(parent, *names) ?: return null
        return el.textContent?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun firstChildAttribute(parent: Element, names: List<String>, attr: String): String? {
        for (name in names) {
            val el = firstChildElement(parent, name) ?: continue
            val value = el.getAttribute(attr).trim()
            if (value.isNotBlank()) return value
        }
        return null
    }

    fun parseDurationMs(raw: String): Long {
        val clean = raw.trim()
        if (clean.isEmpty()) return 0L
        if (!clean.contains(':')) {
            return (clean.toLongOrNull() ?: 0L).coerceAtLeast(0L) * 1_000L
        }
        val parts = clean.split(':').mapNotNull { it.trim().toLongOrNull() }
        return when (parts.size) {
            2 -> ((parts[0] * 60L) + parts[1]).coerceAtLeast(0L) * 1_000L
            3 -> ((parts[0] * 3_600L) + (parts[1] * 60L) + parts[2]).coerceAtLeast(0L) * 1_000L
            else -> 0L
        }
    }

    private fun parsePubDateMillis(raw: String): Long {
        if (raw.isBlank()) return 0L
        for (pattern in PUBDATE_FORMATS) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).parse(raw.trim())?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }

    private fun decodeHtml(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
    }

    private fun stripHtml(input: String): String {
        return input.replace(Regex("""<[^>]+>"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
