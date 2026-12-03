package com.gappulse.app.data.remote

import com.gappulse.app.domain.model.RawSignal
import com.gappulse.app.domain.model.SourceKind
import com.gappulse.app.domain.scoring.TextUtils
import com.gappulse.app.util.AppLog
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.LocalDate
import java.time.OffsetDateTime

/** A free/open data connector. Each fetch returns Unified Signal Objects. */
interface SignalSource {
    val name: String
    /** Disabled sources (e.g. patents without an API key) are skipped, not counted as failures. */
    fun isEnabled(): Boolean = true
    suspend fun fetch(): List<RawSignal>
}

/**
 * Runs [fetchOne] for every input and keeps whatever succeeded.
 * Only throws when *every* input failed, so one dead feed never empties a source.
 */
internal suspend fun <T> collectPartial(
    source: String,
    inputs: List<String>,
    fetchOne: suspend (String) -> List<T>,
): List<T> {
    val out = ArrayList<T>()
    var ok = 0
    var lastError: Exception? = null
    for (input in inputs) {
        try {
            out += fetchOne(input)
            ok++
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            // Throttled or blocked: stop hitting this source right away so it can be paused.
            if (e.rateLimited || e.restricted) throw e
            lastError = e
            AppLog.w("source_input_failed", e, "source" to source, "input" to input)
        } catch (e: Exception) {
            lastError = e
            AppLog.w("source_input_failed", e, "source" to source, "input" to input)
        }
    }
    val error = lastError
    if (ok == 0 && error != null) throw error
    return out
}

private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

private fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key, "")

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONArray.strings(): List<String> = (0 until length()).mapNotNull { optString(it, null) }

// ---------------------------------------------------------------- arXiv (papers)

class ArxivSource(private val http: HttpClient) : SignalSource {
    override val name = "arXiv"

    // Two batched queries per sync: quantum-AI, then AI/code/security together.
    private val queries = listOf(
        "cat:quant-ph AND (abs:learning OR abs:neural OR abs:\"machine learning\")",
        "cat:cs.AI OR cat:cs.LG OR cat:cs.SE OR cat:cs.CR",
    )

    override suspend fun fetch(): List<RawSignal> = collectPartial(name, queries) { q ->
        val url = "https://export.arxiv.org/api/query?search_query=${enc(q)}" +
            "&sortBy=submittedDate&sortOrder=descending&max_results=25"
        FeedParser.parse(http.get(url)).map { e ->
            val arxivId = e.id.substringAfterLast("/abs/").substringBefore('v').ifBlank { e.id }
            RawSignal(
                source = "arxiv",
                kind = SourceKind.PAPER,
                sourceId = arxivId,
                title = TextUtils.collapse(e.title),
                rawText = TextUtils.collapse(e.summary),
                url = e.link.ifBlank { "https://arxiv.org/abs/$arxivId" },
                tags = e.categories,
                engagement = 0,
                publishedAtMillis = e.published ?: System.currentTimeMillis(),
                imageUrl = e.image,
            )
        }
    }
}

// ---------------------------------------------------------------- GitHub REST (repos, releases, issues)

/**
 * Unauthenticated GitHub REST: 60 core requests/hour and 10 search requests/minute.
 * Per sync this makes 2 search calls + 1 call per watched repo (about 6 calls total).
 */
class GitHubSource(private val http: HttpClient) : SignalSource {
    override val name = "GitHub"

    private val headers = mapOf(
        "Accept" to "application/vnd.github+json",
        "X-GitHub-Api-Version" to "2022-11-28",
    )

    /** Releases from these repos show up as AI/code release signals. Edit to taste. */
    private val watchedRepos = listOf(
        "vllm-project/vllm",
        "huggingface/transformers",
        "Qiskit/qiskit",
        "ollama/ollama",
    )

    override suspend fun fetch(): List<RawSignal> {
        val since = LocalDate.now().minusDays(30).toString()
        val inputs = listOf("repos", "issues") + watchedRepos.map { "release:$it" }
        return collectPartial(name, inputs) { input ->
            when {
                input == "repos" -> newRepos(since)
                input == "issues" -> painIssues(since)
                else -> latestRelease(input.removePrefix("release:"))
            }
        }
    }

    /** One batched search: new, already-starred repos across quantum, LLM, agents and dev tooling. */
    private suspend fun newRepos(since: String): List<RawSignal> {
        val q = "quantum OR llm OR agent OR copilot created:>$since stars:>15"
        val url = "https://api.github.com/search/repositories?q=${enc(q)}&sort=stars&order=desc&per_page=30"
        val items = JSONObject(http.get(url, headers)).optJSONArray("items") ?: JSONArray()
        return items.objects().map { o ->
            val fullName = o.str("full_name")
            val description = o.str("description")
            RawSignal(
                source = "github",
                kind = SourceKind.CODE,
                sourceId = fullName,
                title = if (description.isBlank()) fullName else "${o.str("name")}: $description",
                rawText = description,
                url = o.str("html_url"),
                tags = (o.optJSONArray("topics")?.strings() ?: emptyList()) +
                    listOfNotNull(o.str("language").ifBlank { null }),
                engagement = o.optInt("stargazers_count", 0),
                publishedAtMillis = FeedParser.parseDate(o.str("created_at")) ?: System.currentTimeMillis(),
                imageUrl = githubCard(fullName),
            )
        }
    }

    /** Developer pain points: open feature requests with lots of reactions. */
    private suspend fun painIssues(since: String): List<RawSignal> {
        val q = "is:issue is:open \"feature request\" llm created:>$since"
        val url = "https://api.github.com/search/issues?q=${enc(q)}&sort=reactions&order=desc&per_page=20"
        val items = JSONObject(http.get(url, headers)).optJSONArray("items") ?: JSONArray()
        return items.objects().mapNotNull { o ->
            val htmlUrl = o.str("html_url")
            if (htmlUrl.isBlank()) return@mapNotNull null
            val repo = htmlUrl.substringAfter("github.com/").substringBefore("/issues")
            val reactions = o.optJSONObject("reactions")?.optInt("total_count", 0) ?: 0
            RawSignal(
                source = "github-issues",
                kind = SourceKind.FORUM,
                sourceId = htmlUrl.substringAfter("github.com/"),
                title = "${o.str("title")} ($repo)",
                rawText = TextUtils.clip(TextUtils.stripHtml(o.str("body")), 1000),
                url = htmlUrl,
                tags = (o.optJSONArray("labels")?.objects()?.map { it.str("name") } ?: emptyList()) + "issue",
                engagement = reactions + o.optInt("comments", 0),
                publishedAtMillis = FeedParser.parseDate(o.str("created_at")) ?: System.currentTimeMillis(),
                imageUrl = githubCard(htmlUrl.substringAfter("github.com/")),
            )
        }
    }

    /** GitHub's free auto-generated social preview card for a repo / issue path. */
    private fun githubCard(path: String): String? =
        if (path.isBlank()) null else "https://opengraph.githubassets.com/1/$path"

    /** Latest release of a watched repo (1 call). */
    private suspend fun latestRelease(repo: String): List<RawSignal> {
        val url = "https://api.github.com/repos/$repo/releases?per_page=1"
        val releases = JSONArray(http.get(url, headers))
        return releases.objects().mapNotNull { r ->
            val tag = r.str("tag_name")
            if (tag.isBlank() || r.optBoolean("draft", false)) return@mapNotNull null
            val notes = TextUtils.stripHtml(r.str("body")).replace(Regex("[#*`>-]+"), " ")
            RawSignal(
                source = "github-release",
                kind = SourceKind.CODE,
                sourceId = "$repo@$tag",
                title = "${repo.substringAfter('/')} ${r.str("name").ifBlank { tag }} released",
                rawText = TextUtils.clip(notes, 1000),
                url = r.str("html_url"),
                tags = listOf("release", repo),
                engagement = 0,
                publishedAtMillis = FeedParser.parseDate(r.str("published_at")) ?: System.currentTimeMillis(),
                imageUrl = githubCard(repo),
            )
        }
    }
}

// ---------------------------------------------------------------- OpenAlex (research)

/**
 * OpenAlex works search. Answers without a key on a small daily budget; a free key
 * (openalex.org/settings/api) raises it 10x. Uses `select` so each call stays cheap.
 */
class OpenAlexSource(
    private val http: HttpClient,
    private val apiKey: () -> String,
) : SignalSource {
    override val name = "OpenAlex"

    private val searches = listOf("quantum machine learning", "large language model agents")

    override suspend fun fetch(): List<RawSignal> {
        val since = LocalDate.now().minusDays(21).toString()
        val key = apiKey()
        return collectPartial(name, searches) { search ->
            val url = buildString {
                append("https://api.openalex.org/works?search=").append(enc(search))
                append("&filter=").append(enc("from_publication_date:$since"))
                append("&sort=").append(enc("publication_date:desc"))
                append("&per-page=20")
                append("&select=").append(enc("id,display_name,publication_date,cited_by_count,doi,abstract_inverted_index,primary_location"))
                if (key.isNotBlank()) append("&api_key=").append(enc(key))
            }
            val results = JSONObject(http.get(url)).optJSONArray("results") ?: JSONArray()
            results.objects().mapNotNull { w ->
                val id = w.str("id").substringAfterLast('/')
                val title = w.str("display_name")
                if (id.isBlank() || title.isBlank()) return@mapNotNull null
                val landing = w.optJSONObject("primary_location")?.str("landing_page_url").orEmpty()
                val doi = w.str("doi")
                RawSignal(
                    source = "openalex",
                    kind = SourceKind.PAPER,
                    // Prefer DOI as the canonical id so the same paper from two feeds dedups.
                    sourceId = doi.ifBlank { id },
                    title = title,
                    rawText = rebuildAbstract(w.optJSONObject("abstract_inverted_index")),
                    url = landing.ifBlank { doi.ifBlank { "https://openalex.org/$id" } },
                    tags = listOf("openalex", search),
                    engagement = w.optInt("cited_by_count", 0),
                    publishedAtMillis = runCatching {
                        LocalDate.parse(w.str("publication_date")).toEpochDay() * 86_400_000L
                    }.getOrDefault(System.currentTimeMillis()),
                )
            }
        }
    }

    /** OpenAlex ships abstracts as {word: [positions]}; put the words back in order. */
    private fun rebuildAbstract(index: JSONObject?): String {
        if (index == null) return ""
        val words = ArrayList<Pair<Int, String>>()
        val keys = index.keys()
        while (keys.hasNext()) {
            val word = keys.next()
            val positions = index.optJSONArray(word) ?: continue
            for (i in 0 until positions.length()) words += positions.optInt(i) to word
        }
        return TextUtils.clip(words.sortedBy { it.first }.joinToString(" ") { it.second }, 1200)
    }
}

// ---------------------------------------------------------------- Hacker News Algolia (forum)

class HackerNewsSource(private val http: HttpClient) : SignalSource {
    override val name = "Hacker News"

    private val urls = listOf(
        "https://hn.algolia.com/api/v1/search?tags=front_page&hitsPerPage=30",
        "https://hn.algolia.com/api/v1/search_by_date?tags=ask_hn&numericFilters=${enc("points>5")}&hitsPerPage=25",
        // Founder threads: recent Ask HN posts about starting/running a company.
        "https://hn.algolia.com/api/v1/search?query=founder&tags=ask_hn&hitsPerPage=15",
    )

    override suspend fun fetch(): List<RawSignal> = collectPartial(name, urls) { url ->
        val hits = JSONObject(http.get(url)).optJSONArray("hits") ?: JSONArray()
        hits.objects().mapNotNull { o ->
            val id = o.str("objectID")
            val title = o.str("title")
            if (id.isBlank() || title.isBlank()) return@mapNotNull null
            val itemUrl = "https://news.ycombinator.com/item?id=$id"
            val linkUrl = o.str("url")
            val domain = if (linkUrl.isBlank()) "" else runCatching {
                java.net.URL(linkUrl).host.removePrefix("www.")
            }.getOrDefault("")
            val points = o.optInt("points", 0)
            val comments = o.optInt("num_comments", 0)
            val storyText = TextUtils.stripHtml(o.str("story_text"))
            RawSignal(
                source = "hn",
                kind = SourceKind.FORUM,
                sourceId = id,
                title = title,
                // Link posts carry no text: describe the discussion so the card still has a summary.
                rawText = storyText.ifBlank {
                    "Trending on Hacker News" + (if (domain.isNotBlank()) " (link to $domain)" else "") +
                        " with $points points and $comments comments. " +
                        "Open the full story to read the article and what builders are saying about it."
                },
                url = o.str("url").ifBlank { itemUrl },
                tags = o.optJSONArray("_tags")?.strings()?.filterNot { it.startsWith("author_") || it.startsWith("story_") }
                    ?: emptyList(),
                engagement = o.optInt("points", 0) + o.optInt("num_comments", 0) / 2,
                publishedAtMillis = o.optLong("created_at_i", 0L).takeIf { it > 0 }?.times(1000)
                    ?: System.currentTimeMillis(),
            )
        }
    }
}

// ---------------------------------------------------------------- Lobsters (forum)

class LobstersSource(private val http: HttpClient) : SignalSource {
    override val name = "Lobsters"

    override suspend fun fetch(): List<RawSignal> {
        val items = JSONArray(http.get("https://lobste.rs/hottest.json"))
        return items.objects().mapNotNull { o ->
            val id = o.str("short_id")
            val title = o.str("title")
            if (id.isBlank() || title.isBlank()) return@mapNotNull null
            RawSignal(
                source = "lobsters",
                kind = SourceKind.FORUM,
                sourceId = id,
                title = title,
                rawText = TextUtils.stripHtml(o.str("description")).ifBlank {
                    val tags = o.optJSONArray("tags")?.strings()?.joinToString(", ").orEmpty()
                    "Hot on Lobsters" + (if (tags.isNotBlank()) " in $tags" else "") +
                        " with ${o.optInt("score", 0)} votes and ${o.optInt("comment_count", 0)} comments. " +
                        "Open the full story to read it and the discussion."
                },
                url = o.str("url").ifBlank { o.str("short_id_url") },
                tags = o.optJSONArray("tags")?.strings() ?: emptyList(),
                engagement = o.optInt("score", 0) + o.optInt("comment_count", 0) / 2,
                publishedAtMillis = runCatching { OffsetDateTime.parse(o.str("created_at")).toInstant().toEpochMilli() }
                    .getOrDefault(System.currentTimeMillis()),
            )
        }
    }
}

// ---------------------------------------------------------------- PatentsView PatentSearch (patents)

/**
 * USPTO PatentsView PatentSearch API. Free, but needs an API key (X-Api-Key header),
 * requested from the PatentsView service desk. Enter it in Settings; without it this is skipped.
 */
class PatentsViewSource(
    private val http: HttpClient,
    private val apiKey: () -> String,
) : SignalSource {
    override val name = "Patents"

    override fun isEnabled(): Boolean = apiKey().isNotBlank()

    private val topics = listOf(
        "quantum machine learning",
        "large language model",
        "autonomous drone",
        "customer service chatbot",
    )

    override suspend fun fetch(): List<RawSignal> {
        val key = apiKey()
        if (key.isBlank()) return emptyList()
        val since = LocalDate.now().minusYears(2).toString()
        return collectPartial(name, topics) { topic ->
            val q = JSONObject().put(
                "_and",
                JSONArray()
                    .put(JSONObject().put("_gte", JSONObject().put("patent_date", since)))
                    .put(JSONObject().put("_text_all", JSONObject().put("patent_abstract", topic)))
            )
            val f = JSONArray(listOf("patent_id", "patent_title", "patent_abstract", "patent_date"))
            val s = JSONArray().put(JSONObject().put("patent_date", "desc"))
            val o = JSONObject().put("size", 15)
            val url = "https://search.patentsview.org/api/v1/patent/?q=${enc(q.toString())}" +
                "&f=${enc(f.toString())}&s=${enc(s.toString())}&o=${enc(o.toString())}"
            val body = JSONObject(http.get(url, mapOf("X-Api-Key" to key, "Accept" to "application/json")))
            val patents = body.optJSONArray("patents") ?: JSONArray()
            patents.objects().mapNotNull { p ->
                val id = p.str("patent_id")
                if (id.isBlank()) return@mapNotNull null
                RawSignal(
                    source = "patentsview",
                    kind = SourceKind.PATENT,
                    sourceId = id,
                    title = p.str("patent_title"),
                    rawText = p.str("patent_abstract"),
                    url = "https://patents.google.com/patent/US$id",
                    tags = listOf("patent", topic),
                    engagement = 0,
                    publishedAtMillis = runCatching {
                        LocalDate.parse(p.str("patent_date")).toEpochDay() * 86_400_000L
                    }.getOrDefault(System.currentTimeMillis()),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- RSS / Atom feeds (market + news)

class RssSource(
    override val name: String,
    private val http: HttpClient,
    private val kind: SourceKind,
    private val feeds: List<String>,
) : SignalSource {

    override suspend fun fetch(): List<RawSignal> = collectPartial(name, feeds) { feedUrl ->
        val host = runCatching { java.net.URL(feedUrl).host.removePrefix("www.") }.getOrDefault("rss")
        FeedParser.parse(http.get(feedUrl)).take(25).map { e ->
            RawSignal(
                source = "rss:$host",
                kind = kind,
                sourceId = TextUtils.canonicalUrl(e.link.ifBlank { e.id }),
                title = TextUtils.stripHtml(e.title),
                rawText = TextUtils.clip(TextUtils.stripHtml(e.summary), 1200),
                url = e.link,
                tags = e.categories.take(6),
                engagement = 0,
                publishedAtMillis = e.published ?: System.currentTimeMillis(),
                imageUrl = e.image,
            )
        }
    }
}

/** Default connector set. Edit the feed lists here to add/remove sources. */
object SourceRegistry {

    val MARKET_FEEDS = listOf(
        "https://news.crunchbase.com/feed/",
        "https://techcrunch.com/category/venture/feed/",
        "https://techcrunch.com/category/startups/feed/",
    )

    val NEWS_FEEDS = listOf(
        "https://huggingface.co/blog/feed.xml",
        "https://thequantuminsider.com/feed/",
        "https://defensescoop.com/feed/",
        "https://www.cxtoday.com/feed/",
    )

    /**
     * Keyless patent/IP news. Keeps the PATENTS lane alive when PatentsView has no key,
     * rate-limits us, or blocks the request.
     */
    val PATENT_NEWS_FEEDS = listOf(
        "https://ipwatchdog.com/feed/",
    )

    fun default(
        http: HttpClient,
        patentsKey: () -> String,
        openAlexKey: () -> String,
    ): List<SignalSource> = listOf(
        ArxivSource(http),
        OpenAlexSource(http, openAlexKey),
        GitHubSource(http),
        HackerNewsSource(http),
        LobstersSource(http),
        PatentsViewSource(http, patentsKey),
        RssSource("Patent/IP news", http, SourceKind.PATENT, PATENT_NEWS_FEEDS),
        RssSource("Market feeds", http, SourceKind.MARKET, MARKET_FEEDS),
        RssSource("Tech news feeds", http, SourceKind.NEWS, NEWS_FEEDS),
    )
}
