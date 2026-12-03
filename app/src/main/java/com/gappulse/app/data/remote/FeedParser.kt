package com.gappulse.app.data.remote

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** One parser for RSS 2.0 and Atom (arXiv's API speaks Atom). Uses the platform pull parser. */
object FeedParser {

    data class Entry(
        val id: String,
        val title: String,
        val summary: String,
        val link: String,
        val published: Long?,
        val categories: List<String>,
        /** Header image from media:content / media:thumbnail / enclosure / first <img>. https only. */
        val image: String? = null,
    )

    private val IMG_SRC = Regex("""<img[^>]+src=["'](https://[^"']+)["']""", RegexOption.IGNORE_CASE)

    fun parse(xml: String): List<Entry> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        val out = ArrayList<Entry>()
        var inItem = false
        var id = ""
        var title = ""
        var summary = ""
        var link = ""
        var published = ""
        var updated = ""
        var image: String? = null
        var content = ""
        val categories = ArrayList<String>()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                val name = parser.name.lowercase()
                if (name == "item" || name == "entry") {
                    inItem = true
                    id = ""; title = ""; summary = ""; link = ""; published = ""; updated = ""
                    image = null; content = ""
                    categories.clear()
                } else if (inItem) {
                    when (name) {
                        "title" -> title = text(parser)
                        "summary", "description" -> if (summary.isBlank()) summary = text(parser)
                        "content:encoded", "content" -> {
                            content = text(parser)
                            if (summary.isBlank()) summary = content
                        }
                        "media:content", "media:thumbnail" -> {
                            val url = parser.getAttributeValue(null, "url")
                            val type = parser.getAttributeValue(null, "type").orEmpty()
                            val isMedia = type.startsWith("video") || type.startsWith("audio")
                            if (image == null && url != null && url.startsWith("https://") && !isMedia) image = url
                        }
                        "enclosure" -> {
                            val url = parser.getAttributeValue(null, "url")
                            val type = parser.getAttributeValue(null, "type").orEmpty()
                            if (image == null && url != null && url.startsWith("https://") && type.startsWith("image")) {
                                image = url
                            }
                        }
                        "id", "guid" -> id = text(parser)
                        "link" -> {
                            val href = parser.getAttributeValue(null, "href")
                            if (href != null) {
                                val rel = parser.getAttributeValue(null, "rel")
                                if (rel == null || rel == "alternate") link = href
                            } else {
                                link = text(parser)
                            }
                        }
                        "published", "pubdate" -> published = text(parser)
                        "updated", "dc:date" -> updated = text(parser)
                        "category" -> {
                            val term = parser.getAttributeValue(null, "term")
                            val value = term ?: text(parser)
                            if (value.isNotBlank()) categories += value
                        }
                    }
                }
            } else if (event == XmlPullParser.END_TAG) {
                val name = parser.name.lowercase()
                if ((name == "item" || name == "entry") && inItem) {
                    inItem = false
                    if (title.isNotBlank() && (link.isNotBlank() || id.isNotBlank())) {
                        out += Entry(
                            id = id.ifBlank { link },
                            title = title,
                            summary = summary,
                            link = link.ifBlank { id },
                            published = parseDate(published.ifBlank { updated }),
                            categories = categories.toList(),
                            image = image
                                ?: IMG_SRC.find(summary)?.groupValues?.get(1)
                                ?: IMG_SRC.find(content)?.groupValues?.get(1),
                        )
                    }
                }
            }
            event = parser.next()
        }
        return out
    }

    /** Reads element text; tolerates nested markup by returning "" instead of crashing the feed. */
    private fun text(parser: XmlPullParser): String =
        try {
            parser.nextText().trim()
        } catch (e: Exception) {
            ""
        }

    fun parseDate(value: String): Long? {
        val s = value.trim()
        if (s.isEmpty()) return null
        return runCatching { Instant.parse(s).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching {
                ZonedDateTime.parse(s, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
            }.getOrNull()
    }
}
