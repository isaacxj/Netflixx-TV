package com.github.damontecres.wholphin.services

import android.content.Context
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.model.MovieResult
import com.github.damontecres.wholphin.api.seerr.model.TvResult
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.filter.DiscoverFilter
import com.github.damontecres.wholphin.data.filter.DiscoverSort
import com.github.damontecres.wholphin.data.filter.DiscoverSortAndDirection
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import com.github.damontecres.wholphin.util.DiscoverRequestType
import com.github.damontecres.wholphin.util.GetItemsRequestHandler
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random
import kotlin.time.Duration.Companion.minutes

/** Where a row sits on the Discover page. */
enum class DiscoverFeedSection {
    /** One row per streaming service: what's on top there right now. */
    TOP_10,

    /** Rows that rotate and lean on what this user watches. */
    FOR_YOU,

    /** Fixed browsing rows: upcoming releases. */
    BROWSE,
}

data class DiscoverFeedRow(
    val key: String,
    val title: String,
    val items: List<DiscoverItem>,
    val viewMore: Destination? = null,
)

/** One row of the Discover page and how to fill it. A null or empty result hides the row. */
class DiscoverFeedRowSpec(
    val key: String,
    val section: DiscoverFeedSection,
    val load: suspend () -> DiscoverFeedRow?,
)

/** A streaming service, by its TMDB watch-provider id in the US. */
data class StreamingService(
    val providerId: Int,
    val name: String,
)

/**
 * Builds the Discover page's rows from Seerr (TMDB underneath), the Netflixx server's
 * Netflix Top 10 feed, and the user's Jellyfin watch history.
 *
 * Rows are cached for [ROTATE_HOURS]. Each new window also reseeds what the rotating rows
 * pick (which recently watched title, which genres, which page of results), so the page
 * changes through the day while staying anchored to what's popular and what the user
 * watches. Personal and rotating rows skip titles already in the library.
 */
@Singleton
class DiscoverFeedService
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val seerrService: SeerrService,
        private val seerrServerRepository: SeerrServerRepository,
        private val serverRepository: ServerRepository,
        private val jellyfinApi: ApiClient,
        @param:StandardOkHttpClient private val okHttpClient: OkHttpClient,
    ) {
        private val cache = ConcurrentHashMap<String, CachedRow>()

        private class CachedRow(
            val row: DiscoverFeedRow?,
        )

        private val json = Json { ignoreUnknownKeys = true }

        private val feedClient by lazy {
            okHttpClient
                .newBuilder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
        }

        /** The current rotation window; changes every [ROTATE_HOURS]. */
        private val window: Long get() = Instant.now().epochSecond / (ROTATE_HOURS * 3600)

        /** A random source that's stable for one row within one window. */
        private fun random(key: String) = Random(window * 31 + key.hashCode())

        private val today: LocalDate get() = LocalDate.now()

        private fun LocalDate.iso() = toString()

        /** Every row, in page order. Load each with [DiscoverFeedRowSpec.load]. */
        fun rows(): List<DiscoverFeedRowSpec> =
            buildList {
                add(spec("top10_netflix", DiscoverFeedSection.TOP_10) { netflixTop10() })
                OTHER_SERVICES.forEach { service ->
                    add(spec("popular_${service.providerId}", DiscoverFeedSection.TOP_10) { popularOn(service) })
                }
                add(spec("trending", DiscoverFeedSection.FOR_YOU) { trending() })
                add(spec("because_0", DiscoverFeedSection.FOR_YOU) { becauseYouWatched(0) })
                add(spec("new_on_services", DiscoverFeedSection.FOR_YOU) { newOnServices() })
                add(spec("genre_0", DiscoverFeedSection.FOR_YOU) { genrePicks(0) })
                add(spec("seasonal", DiscoverFeedSection.FOR_YOU) { seasonal() })
                add(spec("because_1", DiscoverFeedSection.FOR_YOU) { becauseYouWatched(1) })
                add(spec("acclaimed", DiscoverFeedSection.FOR_YOU) { acclaimed() })
                add(spec("genre_1", DiscoverFeedSection.FOR_YOU) { genrePicks(1) })
                add(spec("hidden_gems", DiscoverFeedSection.FOR_YOU) { hiddenGems() })
                add(spec("upcoming_movies", DiscoverFeedSection.BROWSE) { upcomingMovies() })
                add(spec("upcoming_tv", DiscoverFeedSection.BROWSE) { upcomingTv() })
            }

        private fun spec(
            key: String,
            section: DiscoverFeedSection,
            build: suspend () -> DiscoverFeedRow?,
        ) = DiscoverFeedRowSpec(key, section) { cached(key, build) }

        private suspend fun cached(
            key: String,
            build: suspend () -> DiscoverFeedRow?,
        ): DiscoverFeedRow? {
            val userId = serverRepository.currentUser?.id
            val cacheKey = "$key|$userId|$window"
            cache[cacheKey]?.let { return it.row }
            val row = build()?.takeIf { it.items.isNotEmpty() }
            cache.keys.removeAll { it.startsWith("$key|") }
            cache[cacheKey] = CachedRow(row)
            return row
        }

        // ------------------------------------------------------------------ Top 10

        @Serializable
        private data class NetflixFeed(
            val week: String? = null,
            val items: List<NetflixFeedItem> = emptyList(),
        )

        @Serializable
        private data class NetflixFeedItem(
            val rank: Int,
            val category: String,
            val title: String,
            val tmdbId: Int? = null,
        )

        /**
         * Netflix's official weekly Top 10, from the Netflixx server's top10 service, which
         * runs next to Seerr on port [TOP10_PORT]. Shows and films alternate by rank. When
         * the feed can't be reached, falls back to TMDB's view of what's popular on Netflix.
         */
        private suspend fun netflixTop10(): DiscoverFeedRow? {
            val feed =
                try {
                    fetchNetflixFeed()
                } catch (ex: Exception) {
                    Timber.w(ex, "Netflix Top 10 feed unavailable, using TMDB")
                    null
                }
            if (feed == null || feed.items.none { it.tmdbId != null }) {
                return popularOn(NETFLIX)
            }
            val ranked =
                feed.items
                    .filter { it.tmdbId != null }
                    .sortedWith(compareBy({ it.rank }, { if (it.category == "tv") 0 else 1 }))
                    .distinctBy { it.category to it.tmdbId }
                    .take(10)
            val items =
                coroutineScope {
                    ranked
                        .map { entry ->
                            async {
                                try {
                                    val item =
                                        if (entry.category == "tv") {
                                            seerrService.createDiscoverItem(
                                                seerrService.api.tvApi.tvTvIdGet(tvId = entry.tmdbId!!),
                                            )
                                        } else {
                                            seerrService.createDiscoverItem(
                                                seerrService.api.moviesApi.movieMovieIdGet(movieId = entry.tmdbId!!),
                                            )
                                        }
                                    item.copy(
                                        subtitle = context.getString(R.string.discover_rank_on, entry.rank, NETFLIX.name),
                                    )
                                } catch (ex: Exception) {
                                    Timber.w(ex, "Couldn't load Netflix Top 10 entry %s", entry.title)
                                    null
                                }
                            }
                        }.awaitAll()
                        .filterNotNull()
                }
            return DiscoverFeedRow(
                key = "top10_netflix",
                title = context.getString(R.string.discover_top10_netflix),
                items = items,
            )
        }

        private suspend fun fetchNetflixFeed(): NetflixFeed? {
            val seerrUrl = seerrServerRepository.currentServer.first()?.url ?: return null
            val url =
                seerrUrl
                    .toHttpUrlOrNull()
                    ?.newBuilder()
                    ?.scheme("http")
                    ?.port(TOP10_PORT)
                    ?.encodedPath("/netflix")
                    ?.query(null)
                    ?.build() ?: return null
            val request = Request.Builder().url(url).build()
            return feedClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Timber.w("Netflix Top 10 feed: HTTP %s", response.code)
                    null
                } else {
                    json.decodeFromString(NetflixFeed.serializer(), response.body.string())
                }
            }
        }

        /**
         * What's popular on a service now: TMDB popularity, limited to titles from the last
         * couple of years with enough votes. Without those limits TMDB's list is dominated by
         * long-running back catalogue (NCIS, Law & Order) instead of what people are watching.
         */
        private suspend fun popularOn(service: StreamingService): DiscoverFeedRow {
            val popular = DiscoverSortAndDirection(DiscoverSort.POPULARITY, SortOrder.DESCENDING)
            val tvFilter =
                DiscoverFilter(
                    watchProviders = listOf(service.providerId),
                    sortBy = popular,
                    releasedAfter = today.minusMonths(18).iso(),
                    voteCountGte = 50,
                )
            val movieFilter =
                tvFilter.copy(
                    releasedAfter = today.minusMonths(24).iso(),
                    voteCountGte = 100,
                )
            val items = mergeByPopularity(tvFilter, movieFilter, page = 1, keepAvailable = true).take(10)
            return DiscoverFeedRow(
                key = "popular_${service.providerId}",
                title = context.getString(R.string.discover_popular_on, service.name),
                items = items,
                viewMore =
                    Destination.DiscoverMoreResult(
                        type = DiscoverRequestType.DISCOVER_TV,
                        startIndex = 0,
                        initialFilter = tvFilter,
                        titleOverride =
                            StringStringProvider(
                                context.getString(R.string.discover_popular_on, service.name),
                            ),
                    ),
            )
        }

        // ---------------------------------------------------------------- For you

        private suspend fun trending(): DiscoverFeedRow =
            DiscoverFeedRow(
                key = "trending",
                title = context.getString(R.string.trending),
                items =
                    seerrService
                        .trending()
                        .filter { it.type != SeerrItemType.PERSON }
                        .notInLibrary(),
                viewMore = Destination.DiscoverMoreResult(type = DiscoverRequestType.TRENDING),
            )

        private data class Seed(
            val name: String,
            val type: SeerrItemType,
            val tmdbId: Int,
        )

        /**
         * TMDB recommendations for something the user watched recently. Slot 0 picks from the
         * three most recent titles, slot 1 from further back, both reshuffled each window.
         */
        private suspend fun becauseYouWatched(slot: Int): DiscoverFeedRow? {
            val seeds = recentSeeds()
            val pool = if (slot == 0) seeds.take(3) else seeds.drop(3).ifEmpty { seeds.drop(1) }
            val seed = pool.randomOrNull(random("because_$slot")) ?: return null
            val items =
                when (seed.type) {
                    SeerrItemType.MOVIE -> {
                        seerrService.api.moviesApi
                            .movieMovieIdRecommendationsGet(movieId = seed.tmdbId)
                            .results
                            .orEmpty()
                            .map { seerrService.createDiscoverItem(it) }
                    }

                    else -> {
                        seerrService.api.tvApi
                            .tvTvIdRecommendationsGet(tvId = seed.tmdbId)
                            .results
                            .orEmpty()
                            .map { seerrService.createDiscoverItem(it) }
                    }
                }
            return DiscoverFeedRow(
                key = "because_$slot",
                title = context.getString(R.string.discover_because_you_watched, seed.name),
                items = items.notInLibrary(),
            )
        }

        private suspend fun newOnServices(): DiscoverFeedRow {
            val filter =
                DiscoverFilter(
                    watchProviders = ALL_SERVICES.map { it.providerId },
                    sortBy = DiscoverSortAndDirection(DiscoverSort.POPULARITY, SortOrder.DESCENDING),
                    releasedAfter = today.minusDays(120).iso(),
                    releasedBefore = today.iso(),
                    voteCountGte = 20,
                )
            val page = 1 + random("new_on_services").nextInt(2)
            return DiscoverFeedRow(
                key = "new_on_services",
                title = context.getString(R.string.discover_new_on_services),
                items = mergeByPopularity(filter, filter.copy(voteCountGte = 30), page),
                viewMore =
                    Destination.DiscoverMoreResult(
                        type = DiscoverRequestType.DISCOVER_MOVIES,
                        startIndex = 0,
                        initialFilter = filter,
                        titleOverride = StringStringProvider(context.getString(R.string.discover_new_on_services)),
                    ),
            )
        }

        private suspend fun acclaimed(): DiscoverFeedRow {
            val r = random("acclaimed")
            val popular = DiscoverSortAndDirection(DiscoverSort.POPULARITY, SortOrder.DESCENDING)
            val movieFilter = DiscoverFilter(sortBy = popular, voteAverageGte = 8, voteCountGte = 3000)
            val tvFilter = DiscoverFilter(sortBy = popular, voteAverageGte = 8, voteCountGte = 1500)
            val items =
                coroutineScope {
                    val movies = async { movies(movieFilter, page = 1 + r.nextInt(5)) }
                    val tv = async { tv(tvFilter, page = 1 + r.nextInt(3)) }
                    interleave(movies.await(), tv.await())
                }
            return DiscoverFeedRow(
                key = "acclaimed",
                title = context.getString(R.string.discover_acclaimed),
                items = items.notInLibrary().shuffled(r),
                viewMore =
                    Destination.DiscoverMoreResult(
                        type = DiscoverRequestType.DISCOVER_MOVIES,
                        startIndex = 0,
                        initialFilter = movieFilter,
                        titleOverride = StringStringProvider(context.getString(R.string.discover_acclaimed)),
                    ),
            )
        }

        /** Well rated, on a service, but with few votes: films people missed. */
        private suspend fun hiddenGems(): DiscoverFeedRow {
            val r = random("hidden_gems")
            val filter =
                DiscoverFilter(
                    watchProviders = ALL_SERVICES.map { it.providerId },
                    sortBy = DiscoverSortAndDirection(DiscoverSort.TMDB_VOTE, SortOrder.DESCENDING),
                    voteAverageGte = 7,
                    voteCountGte = 300,
                    voteCountLte = 2500,
                    releasedAfter = today.minusYears(6).iso(),
                    withRuntimeGte = 75.minutes,
                )
            return DiscoverFeedRow(
                key = "hidden_gems",
                title = context.getString(R.string.discover_hidden_gems),
                items = movies(filter, page = 1 + r.nextInt(3)).notInLibrary().shuffled(r),
                viewMore =
                    Destination.DiscoverMoreResult(
                        type = DiscoverRequestType.DISCOVER_MOVIES,
                        startIndex = 0,
                        initialFilter = filter,
                        titleOverride = StringStringProvider(context.getString(R.string.discover_hidden_gems)),
                    ),
            )
        }

        private data class Season(
            val title: Int,
            val keywordId: Int,
        )

        /** A themed row for the time of year (TMDB keywords), or none between seasons. */
        private fun currentSeason(date: LocalDate): Season? =
            when {
                date.month == Month.DECEMBER -> {
                    Season(R.string.discover_seasonal_holiday, KEYWORD_CHRISTMAS)
                }

                date.month == Month.JANUARY && date.dayOfMonth <= 7 -> {
                    Season(R.string.discover_seasonal_new_year, KEYWORD_NEW_YEARS_EVE)
                }

                date.month == Month.FEBRUARY && date.dayOfMonth <= 14 -> {
                    Season(R.string.discover_seasonal_date_night, KEYWORD_VALENTINES_DAY)
                }

                date.month in listOf(Month.JUNE, Month.JULY, Month.AUGUST) -> {
                    Season(R.string.discover_seasonal_summer, KEYWORD_SUMMER)
                }

                date.month == Month.OCTOBER -> {
                    Season(R.string.discover_seasonal_halloween, KEYWORD_HALLOWEEN)
                }

                date.month == Month.NOVEMBER && date.dayOfMonth >= 15 -> {
                    Season(R.string.discover_seasonal_thanksgiving, KEYWORD_THANKSGIVING)
                }

                else -> {
                    null
                }
            }

        private suspend fun seasonal(): DiscoverFeedRow? {
            val season = currentSeason(today) ?: return null
            val r = random("seasonal")
            val filter =
                DiscoverFilter(
                    keywordIds = listOf(season.keywordId),
                    sortBy = DiscoverSortAndDirection(DiscoverSort.POPULARITY, SortOrder.DESCENDING),
                    voteCountGte = 200,
                )
            val title = context.getString(season.title)
            return DiscoverFeedRow(
                key = "seasonal",
                title = title,
                items = movies(filter, page = 1 + r.nextInt(2)).shuffled(r),
                viewMore =
                    Destination.DiscoverMoreResult(
                        type = DiscoverRequestType.DISCOVER_MOVIES,
                        startIndex = 0,
                        initialFilter = filter,
                        titleOverride = StringStringProvider(title),
                    ),
            )
        }

        /**
         * Recent, popular titles in a genre the user watches. The user's genres are ranked by
         * how often they show up in the watch history; each window picks two of the top five.
         */
        private suspend fun genrePicks(slot: Int): DiscoverFeedRow? {
            val r = random("genres")
            val movieGenres =
                seerrService.api.searchApi
                    .discoverGenresliderMovieGet()
                    .mapNotNull { g -> g.id?.let { id -> g.name?.let { it to id } } }
                    .toMap()
            val tvGenres =
                seerrService.api.searchApi
                    .discoverGenresliderTvGet()
                    .mapNotNull { g -> g.id?.let { id -> g.name?.let { it to id } } }
                    .toMap()
            val watched = favoriteGenres().filter { it in movieGenres }
            val pool = watched.take(5).ifEmpty { movieGenres.keys.toList() }
            val picks = pool.shuffled(r).take(2)
            val genre = picks.getOrNull(slot) ?: return null
            val movieFilter =
                DiscoverFilter(
                    genreIds = listOf(movieGenres.getValue(genre)),
                    sortBy = DiscoverSortAndDirection(DiscoverSort.POPULARITY, SortOrder.DESCENDING),
                    releasedAfter = today.minusYears(5).iso(),
                    voteCountGte = 200,
                )
            val page = 1 + random("genre_$slot").nextInt(3)
            val tvGenreId = tvGenres[genre]
            val items =
                if (tvGenreId != null) {
                    mergeByPopularity(movieFilter.copy(genreIds = listOf(tvGenreId)), movieFilter, page)
                } else {
                    movies(movieFilter, page).notInLibrary()
                }
            val title = context.getString(R.string.discover_genre_picks, genre)
            return DiscoverFeedRow(
                key = "genre_$slot",
                title = title,
                items = items,
                viewMore =
                    Destination.DiscoverMoreResult(
                        type = DiscoverRequestType.DISCOVER_MOVIES,
                        startIndex = 0,
                        initialFilter = movieFilter,
                        titleOverride = StringStringProvider(title),
                    ),
            )
        }

        // ---------------------------------------------------------------- Browse

        private suspend fun upcomingMovies() =
            DiscoverFeedRow(
                key = "upcoming_movies",
                title = context.getString(R.string.upcoming_movies),
                items = seerrService.upcomingMovies(),
                viewMore = Destination.DiscoverMoreResult(type = DiscoverRequestType.UPCOMING_MOVIES),
            )

        private suspend fun upcomingTv() =
            DiscoverFeedRow(
                key = "upcoming_tv",
                title = context.getString(R.string.upcoming_tv),
                items = seerrService.upcomingTv(),
                viewMore = Destination.DiscoverMoreResult(type = DiscoverRequestType.UPCOMING_TV),
            )

        // ---------------------------------------------------------------- Helpers

        private suspend fun movies(
            filter: DiscoverFilter,
            page: Int,
        ): List<DiscoverItem> =
            filter
                .discoverMovies(seerrService.api.searchApi, page)
                .results
                .orEmpty()
                .map { seerrService.createDiscoverItem(it) }

        private suspend fun tv(
            filter: DiscoverFilter,
            page: Int,
        ): List<DiscoverItem> =
            filter
                .discoverTv(seerrService.api.searchApi, page)
                .results
                .orEmpty()
                .map { seerrService.createDiscoverItem(it) }

        /** Shows and films for two filters, as one list ordered by TMDB popularity. */
        private suspend fun mergeByPopularity(
            tvFilter: DiscoverFilter,
            movieFilter: DiscoverFilter,
            page: Int,
            keepAvailable: Boolean = false,
        ): List<DiscoverItem> =
            coroutineScope {
                val tv = async { tvFilter.discoverTv(seerrService.api.searchApi, page).results.orEmpty() }
                val movies = async { movieFilter.discoverMovies(seerrService.api.searchApi, page).results.orEmpty() }
                val ranked: List<Pair<Double, Any>> =
                    tv.await().map { (it.popularity?.toDouble() ?: 0.0) to (it as Any) } +
                        movies.await().map { (it.popularity?.toDouble() ?: 0.0) to (it as Any) }
                ranked
                    .sortedByDescending { it.first }
                    .map {
                        when (val result = it.second) {
                            is TvResult -> seerrService.createDiscoverItem(result)
                            is MovieResult -> seerrService.createDiscoverItem(result)
                            else -> seerrService.createDiscoverItem(result)
                        }
                    }.let { if (keepAvailable) it else it.notInLibrary() }
            }

        private fun <T> interleave(
            a: List<T>,
            b: List<T>,
        ): List<T> =
            buildList {
                for (i in 0 until maxOf(a.size, b.size)) {
                    a.getOrNull(i)?.let(::add)
                    b.getOrNull(i)?.let(::add)
                }
            }

        private fun List<DiscoverItem>.notInLibrary() = filter { it.availability != SeerrAvailability.AVAILABLE }

        /** Recently played items from Jellyfin, newest first, with episodes counted as their series. */
        private suspend fun recentHistory(): List<BaseItemDto> {
            val userId = serverRepository.currentUser?.id ?: return emptyList()
            cachedHistory?.let { (at, items) ->
                if (at == window) return items
            }
            val played =
                GetItemsRequestHandler
                    .execute(
                        jellyfinApi,
                        GetItemsRequest(
                            userId = userId,
                            includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE),
                            recursive = true,
                            isPlayed = true,
                            sortBy = listOf(ItemSortBy.DATE_PLAYED),
                            sortOrder = listOf(SortOrder.DESCENDING),
                            fields = listOf(ItemFields.PROVIDER_IDS, ItemFields.GENRES),
                            limit = 60,
                            enableTotalRecordCount = false,
                            imageTypeLimit = 0,
                        ),
                    ).content.items
                    .orEmpty()
            val seriesIds = played.mapNotNull { it.seriesId }.distinct()
            val series =
                if (seriesIds.isEmpty()) {
                    emptyMap()
                } else {
                    GetItemsRequestHandler
                        .execute(
                            jellyfinApi,
                            GetItemsRequest(
                                userId = userId,
                                ids = seriesIds,
                                fields = listOf(ItemFields.PROVIDER_IDS, ItemFields.GENRES),
                                enableTotalRecordCount = false,
                                imageTypeLimit = 0,
                            ),
                        ).content.items
                        .orEmpty()
                        .associateBy { it.id }
                }
            val history =
                played
                    .mapNotNull { item -> item.seriesId?.let { series[it] } ?: item.takeIf { it.seriesId == null } }
                    .distinctBy { it.id }
            cachedHistory = window to history
            return history
        }

        @Volatile
        private var cachedHistory: Pair<Long, List<BaseItemDto>>? = null

        private suspend fun recentSeeds(): List<Seed> =
            try {
                recentHistory().mapNotNull { item ->
                    val tmdbId = item.providerIds?.get("Tmdb")?.toIntOrNull() ?: return@mapNotNull null
                    val type = if (item.type == BaseItemKind.MOVIE) SeerrItemType.MOVIE else SeerrItemType.TV
                    Seed(item.name ?: return@mapNotNull null, type, tmdbId)
                }
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't read watch history")
                emptyList()
            }

        /** Genre names from the watch history, most watched first. */
        private suspend fun favoriteGenres(): List<String> =
            try {
                recentHistory()
                    .flatMap { it.genres.orEmpty() }
                    .groupingBy { it }
                    .eachCount()
                    .entries
                    .sortedByDescending { it.value }
                    .map { it.key }
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't read watch history")
                emptyList()
            }

        companion object {
            const val ROTATE_HOURS = 3L

            /** The Netflixx server's top10 service, on the same host as Seerr. */
            const val TOP10_PORT = 5056

            val NETFLIX = StreamingService(8, "Netflix")

            /** US TMDB watch-provider ids, in the order their rows appear. */
            val OTHER_SERVICES =
                listOf(
                    StreamingService(337, "Disney+"),
                    StreamingService(1899, "Max"),
                    StreamingService(9, "Prime Video"),
                    StreamingService(15, "Hulu"),
                    StreamingService(2303, "Paramount+"),
                    StreamingService(350, "Apple TV+"),
                    StreamingService(386, "Peacock"),
                )

            val ALL_SERVICES = listOf(NETFLIX) + OTHER_SERVICES

            // TMDB keyword ids
            private const val KEYWORD_CHRISTMAS = 207317
            private const val KEYWORD_NEW_YEARS_EVE = 613
            private const val KEYWORD_VALENTINES_DAY = 160404
            private const val KEYWORD_SUMMER = 13088
            private const val KEYWORD_HALLOWEEN = 3335
            private const val KEYWORD_THANKSGIVING = 4543
        }
    }
