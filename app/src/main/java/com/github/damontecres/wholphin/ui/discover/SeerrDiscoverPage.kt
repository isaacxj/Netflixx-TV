package com.github.damontecres.wholphin.ui.discover

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.filter.DiscoverFilter
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.DiscoverRating
import com.github.damontecres.wholphin.data.model.QuickDetailsData
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.DiscoverFeedRow
import com.github.damontecres.wholphin.services.DiscoverFeedSection
import com.github.damontecres.wholphin.services.DiscoverFeedService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.components.Genre
import com.github.damontecres.wholphin.ui.components.HeaderUtils
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.detail.discover.getDiscoverRating
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.listToDotString
import com.github.damontecres.wholphin.ui.main.HomePageHeader
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.EmptyStringProvider
import com.github.damontecres.wholphin.ui.util.ResProviderStringProvider
import com.github.damontecres.wholphin.ui.util.ResStringProvider
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.StringProvider
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.DiscoverRequestType
import com.github.damontecres.wholphin.util.successValue
import com.google.common.cache.CacheBuilder
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.ImageType
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class SeerrDiscoverViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val seerrService: SeerrService,
        val navigationManager: NavigationManager,
        private val backdropService: BackdropService,
        private val discoverFeedService: DiscoverFeedService,
    ) : ViewModel() {
        val state = MutableStateFlow<DiscoverState>(DiscoverState())
        val rating = MutableStateFlow<Map<Int, DiscoverRating>>(mapOf())

        init {
            viewModelScope.launchIO {
                backdropService.clearBackdrop()
            }
            loadRows()
            viewModelScope.launchIO {
                val movieGenres =
                    try {
                        val result = seerrService.api.searchApi.discoverGenresliderMovieGet()
                        val genres =
                            result
                                .filter { it.id != null && it.name != null }
                                .map {
                                    val id = it.id!!.toUUID()
                                    val imageUrl =
                                        it.backdrops?.randomOrNull()?.let { path ->
                                            seerrService.createImageUrl(
                                                imageType = ImageType.BACKDROP,
                                                path = path,
                                                mediaInfo = null,
                                                // Don't need high resolution
                                                backdropWidth = 1280,
                                                backdropHeight = 720,
                                            )
                                        }
                                    Genre(
                                        id = id,
                                        name = it.name!!,
                                        imageUrl = imageUrl,
                                    )
                                }
                        Timber.v("Got %s movie genres", genres.size)
                        DataLoadingState.Success(genres)
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error getting movie genres")
                        DataLoadingState.Error(ex)
                    }
                state.update {
                    it.copy(
                        movieGenres = movieGenres,
                    )
                }
            }

            viewModelScope.launchIO {
                val tvGenres =
                    try {
                        val result = seerrService.api.searchApi.discoverGenresliderTvGet()
                        val genres =
                            result
                                .filter { it.id != null && it.name != null }
                                .map {
                                    val id = it.id!!.toUUID()
                                    val imageUrl =
                                        it.backdrops?.randomOrNull()?.let { path ->
                                            seerrService.createImageUrl(
                                                imageType = ImageType.BACKDROP,
                                                path = path,
                                                mediaInfo = null,
                                                // Don't need high resolution
                                                backdropWidth = 1280,
                                                backdropHeight = 720,
                                            )
                                        }
                                    Genre(
                                        id = id,
                                        name = it.name!!,
                                        imageUrl = imageUrl,
                                    )
                                }
                        Timber.v("Got %s tv genres", genres.size)
                        DataLoadingState.Success(genres)
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error getting tv genres")
                        DataLoadingState.Error(ex)
                    }
                state.update {
                    it.copy(
                        tvGenres = tvGenres,
                    )
                }
            }
        }

        private val specs = discoverFeedService.rows()
        private val loaded = MutableStateFlow<Map<String, DataLoadingState<DiscoverFeedRow?>>>(mapOf())

        /**
         * Loads every row at once; each shows up as soon as it's ready. Rows come from
         * [DiscoverFeedService]'s cache when it's still fresh, so reopening the page is quick
         * and the rows change when the service's rotation window does.
         */
        private fun loadRows() {
            loaded.value = specs.associate { it.key to DataLoadingState.Loading }
            publishRows()
            specs.forEach { spec ->
                viewModelScope.launchIO {
                    val result =
                        try {
                            DataLoadingState.Success(spec.load())
                        } catch (ex: Exception) {
                            Timber.e(ex, "Error loading discover row %s", spec.key)
                            DataLoadingState.Error(ex)
                        }
                    loaded.update { it + (spec.key to result) }
                    publishRows()
                }
            }
        }

        /**
         * Turns the loaded rows into what the page shows, in the service's order. Rows that
         * failed or came back empty are left out. The rotating rows don't repeat a title an
         * earlier rotating row already shows; the Top 10 rows are left whole, they're rankings.
         */
        @Synchronized
        private fun publishRows() {
            val current = loaded.value
            val seen = mutableSetOf<Pair<SeerrItemType, Int>>()
            val rows =
                specs.mapNotNull { spec ->
                    when (val state = current[spec.key]) {
                        null, DataLoadingState.Pending, DataLoadingState.Loading -> {
                            FeedRow(spec.key, spec.section, DiscoverRowData.EMPTY.copy(items = DataLoadingState.Loading))
                        }

                        is DataLoadingState.Error -> {
                            null
                        }

                        is DataLoadingState.Success -> {
                            val row = state.data ?: return@mapNotNull null
                            val items =
                                if (spec.section == DiscoverFeedSection.FOR_YOU) {
                                    row.items.filter { seen.add(it.type to it.id) }
                                } else {
                                    row.items
                                }
                            if (items.size < MIN_ROW_ITEMS && spec.section == DiscoverFeedSection.FOR_YOU) {
                                return@mapNotNull null
                            }
                            FeedRow(
                                spec.key,
                                spec.section,
                                DiscoverRowData(
                                    title = StringStringProvider(row.title),
                                    items = DataLoadingState.Success(items),
                                    type = DiscoverRequestType.UNKNOWN,
                                    viewMore = row.viewMore,
                                ),
                            )
                        }
                    }
                }
            state.update { it.copy(rows = rows) }
        }

        fun updateBackdrop(item: DiscoverFocusedItem?) {
            viewModelScope.launchIO {
                if (item != null) {
                    backdropService.submit("discover_${item.id}", item.backDropUrl)
                    if (item is DiscoverFocusedItem.Item) {
                        fetchRating(item.id, item.item.type)
                    }
                } else {
                    backdropService.clearBackdrop()
                }
            }
        }

        private val ratingCache =
            CacheBuilder
                .newBuilder()
                .maximumSize(100)
                .build<Int, DiscoverRating>()

        // TODO this is not very efficient
        fun fetchRating(
            id: Int,
            type: SeerrItemType,
        ) {
            viewModelScope.launchIO {
                val cachedResult = ratingCache.getIfPresent(id)
                if (cachedResult != null) {
                    return@launchIO
                }
                val result =
                    getDiscoverRating(id) {
                        when (type) {
                            SeerrItemType.MOVIE -> {
                                DiscoverRating(
                                    seerrService.api.moviesApi.movieMovieIdRatingsGet(movieId = id),
                                )
                            }

                            SeerrItemType.TV -> {
                                DiscoverRating(seerrService.api.tvApi.tvTvIdRatingsGet(tvId = id))
                            }

                            SeerrItemType.PERSON -> {
                                DiscoverRating(null, null)
                            }

                            SeerrItemType.UNKNOWN -> {
                                DiscoverRating(null, null)
                            }
                        }
                    } ?: DiscoverRating(null, null)

                ratingCache.put(id, result)
                rating.update {
                    ratingCache.asMap().toMap()
                }
            }
        }
    }

fun Int.toUUID() = UUID(0L, toLong())

fun UUID.toInt() = leastSignificantBits.toInt()

data class DiscoverRowData(
    val title: StringProvider,
    val items: DataLoadingState<List<DiscoverItem>>,
    val type: DiscoverRequestType,
    /** Where "View more" goes; when null, the [type]'s full list (if it has one). */
    val viewMore: Destination? = null,
) {
    companion object {
        val EMPTY =
            DiscoverRowData(
                EmptyStringProvider,
                DataLoadingState.Pending,
                DiscoverRequestType.UNKNOWN,
            )
    }
}

/** A row on the Discover page, as built by [DiscoverFeedService]. */
data class FeedRow(
    val key: String,
    val section: DiscoverFeedSection,
    val data: DiscoverRowData,
)

data class DiscoverState(
    val rows: List<FeedRow> = emptyList(),
    val movieGenres: DataLoadingState<List<Genre>> = DataLoadingState.Pending,
    val tvGenres: DataLoadingState<List<Genre>> = DataLoadingState.Pending,
)

/** A rotating row with fewer titles than this, after removing repeats, is left out. */
private const val MIN_ROW_ITEMS = 4

/** What the Discover page's column shows, in order. */
private sealed interface PageEntry {
    val key: String

    data class Header(
        val section: DiscoverFeedSection,
    ) : PageEntry {
        override val key = "header_${section.name}"
    }

    data class Feed(
        val row: FeedRow,
    ) : PageEntry {
        override val key = row.key
    }

    data class Genres(
        val type: SeerrItemType,
    ) : PageEntry {
        override val key = "genres_${type.name}"
    }
}

/**
 * The page: the Top 10 section (one row per streaming service), then the rotating rows,
 * the genre browsers, and upcoming releases. Rows that are still loading hold their place.
 */
private fun pageEntries(state: DiscoverState): List<PageEntry> =
    buildList {
        var lastSection: DiscoverFeedSection? = null

        fun header(section: DiscoverFeedSection) {
            if (section != lastSection) {
                add(PageEntry.Header(section))
                lastSection = section
            }
        }
        state.rows.filter { it.section != DiscoverFeedSection.BROWSE }.forEach {
            header(it.section)
            add(PageEntry.Feed(it))
        }
        header(DiscoverFeedSection.BROWSE)
        add(PageEntry.Genres(SeerrItemType.MOVIE))
        add(PageEntry.Genres(SeerrItemType.TV))
        state.rows.filter { it.section == DiscoverFeedSection.BROWSE }.forEach { add(PageEntry.Feed(it)) }
    }

private val DiscoverFeedSection.title
    get() =
        when (this) {
            DiscoverFeedSection.TOP_10 -> R.string.discover_section_top10
            DiscoverFeedSection.FOR_YOU -> R.string.discover_section_for_you
            DiscoverFeedSection.BROWSE -> R.string.discover_section_browse
        }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SeerrDiscoverPage(
    preferences: UserPreferences,
    positionCallback: (RowColumn) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SeerrDiscoverViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val ratingMap by viewModel.rating.collectAsState()

    val entries = remember(state) { pageEntries(state) }
    val focusRequesters = remember { mutableMapOf<String, FocusRequester>() }

    fun focusRequester(key: String) = focusRequesters.getOrPut(key) { FocusRequester() }

    // Focus is remembered by row key, so rows that load (or drop out) above it don't move it.
    var focusedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var focusedColumn by rememberSaveable { mutableStateOf(-1) }
    val focusedItem: DiscoverFocusedItem? =
        remember(focusedKey, focusedColumn, state) {
            when (val entry = entries.firstOrNull { it.key == focusedKey }) {
                is PageEntry.Feed -> {
                    (entry.row.data.items as? DataLoadingState.Success)
                        ?.data
                        ?.getOrNull(focusedColumn)
                        ?.let { DiscoverFocusedItem.Item(it) }
                }

                is PageEntry.Genres -> {
                    val genres = if (entry.type == SeerrItemType.MOVIE) state.movieGenres else state.tvGenres
                    genres.successValue
                        ?.getOrNull(focusedColumn)
                        ?.let {
                            DiscoverFocusedItem.Genre(
                                id = it.id.toInt(),
                                name = it.name,
                                type = entry.type,
                                backDropUrl = it.imageUrl,
                            )
                        }
                }

                else -> {
                    null
                }
            }
        }
    LaunchedEffect(focusedItem) {
        viewModel.updateBackdrop(focusedItem)
    }

    fun onFocus(
        key: String,
        column: Int,
    ) {
        focusedKey = key
        focusedColumn = column
        val row = entries.filter { it !is PageEntry.Header }.indexOfFirst { it.key == key }
        positionCallback.invoke(RowColumn(row, column))
    }

    // Focus the first row once it has titles; when coming back to the page, the row last used.
    var firstFocused by rememberSaveable { mutableStateOf(false) }
    val firstReady =
        entries.firstOrNull {
            it is PageEntry.Feed && it.row.data.items is DataLoadingState.Success<*>
        }
    LaunchedEffect(firstReady?.key) {
        if (!firstFocused && firstReady != null) {
            firstFocused = focusRequester(firstReady.key).tryRequestFocus("discover")
        } else if (firstFocused) {
            focusedKey?.let { focusRequesters[it] }?.tryRequestFocus()
        }
    }

    Column(
        modifier = modifier,
    ) {
        val details =
            remember(focusedItem, ratingMap) {
                (focusedItem as? DiscoverFocusedItem.Item)?.let { focusedItem ->
                    buildList {
                        focusedItem.item
                            .releaseDate
                            ?.year
                            ?.toString()
                            ?.let(::add)
                    }.let {
                        val rating = focusedItem.id.let { ratingMap[it] }
                        val str =
                            listToDotString(
                                it,
                                rating?.audienceRating,
                                rating?.criticRating?.toFloat(),
                            )
                        QuickDetailsData(str)
                    }
                }
            }
        HomePageHeader(
            title = focusedItem?.title?.getString(),
            subtitle = focusedItem?.subtitle,
            overview = focusedItem?.overview,
            overviewTwoLines = false,
            quickDetails = details,
            timeRemaining = null,
            endsAt = null,
            showLogo = preferences.appPreferences.interfacePreferences.showLogos,
            logoImageUrl = focusedItem?.logoUrl,
            modifier =
                Modifier
                    .padding(
                        top = HeaderUtils.topPadding,
                        // Intentionally no bottom padding because of tabs
                        bottom = 0.dp,
                        start = HeaderUtils.startPadding,
                    ).height(HeaderUtils.height),
        )

        val density = LocalDensity.current
        val spaceAbovePx =
            with(density) {
                // The size of the row titles & spacing
                50.dp.toPx()
            }
        val defaultBringIntoViewSpec = LocalBringIntoViewSpec.current

        @Composable
        fun discoverItemRow(entry: PageEntry.Feed) {
            val key = entry.key
            val row = entry.row.data
            CompositionLocalProvider(LocalBringIntoViewSpec provides defaultBringIntoViewSpec) {
                DiscoverRow(
                    row = row,
                    onClickItem = { index, item ->
                        onFocus(key, index)
                        viewModel.navigationManager.navigateTo(item.destination)
                    },
                    onLongClickItem = { index, item -> },
                    onCardFocus = { index -> onFocus(key, index) },
                    focusRequester = focusRequester(key),
                    enableViewMore = row.viewMore != null || row.type != DiscoverRequestType.UNKNOWN,
                    onClickViewMore = {
                        (row.items as? DataLoadingState.Success<List<DiscoverItem>>)?.data?.size?.let {
                            onFocus(key, it)
                        }
                        viewModel.navigationManager.navigateTo(
                            row.viewMore ?: Destination.DiscoverMoreResult(type = row.type),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        @Composable
        fun genreRow(entry: PageEntry.Genres) {
            val type = entry.type
            val isMovie = type == SeerrItemType.MOVIE
            CompositionLocalProvider(LocalBringIntoViewSpec provides defaultBringIntoViewSpec) {
                DiscoverGenreRow(
                    title =
                        remember(type) {
                            ResProviderStringProvider(
                                R.string.genres_in,
                                ResStringProvider(if (isMovie) R.string.movies_title else R.string.tv_shows_title),
                            )
                        },
                    items = if (isMovie) state.movieGenres else state.tvGenres,
                    onClickItem = { index, genre ->
                        onFocus(entry.key, index)
                        viewModel.navigationManager.navigateTo(
                            Destination.DiscoverMoreResult(
                                type = if (isMovie) DiscoverRequestType.DISCOVER_MOVIES else DiscoverRequestType.DISCOVER_TV,
                                initialFilter = DiscoverFilter(genreIds = listOf(genre.id.toInt())),
                                titleOverride = discoverGenreTitle(genre.name, type),
                                startIndex = 0,
                            ),
                        )
                    },
                    onCardFocus = { index -> onFocus(entry.key, index) },
                    modifier = Modifier.focusRequester(focusRequester(entry.key)),
                )
            }
        }

        CompositionLocalProvider(
            LocalBringIntoViewSpec provides ScrollToTopBringIntoViewSpec(spaceAbovePx),
        ) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
                modifier =
                    Modifier
                        .focusRestorer()
                        .fillMaxSize(),
            ) {
                items(entries, key = { it.key }) { entry ->
                    when (entry) {
                        is PageEntry.Header -> {
                            Text(
                                text = stringResource(entry.section.title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 16.dp),
                            )
                        }

                        is PageEntry.Feed -> {
                            discoverItemRow(entry)
                        }

                        is PageEntry.Genres -> {
                            genreRow(entry)
                        }
                    }
                }
            }
        }
    }
}
