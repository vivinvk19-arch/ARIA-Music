/*
 * SMusic Project Original (2026)
 * Licensed Under GPL-3.0 | see git history for contributors
 */



package com.devxrohan.smusic.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.innertube.models.SearchSuggestions
import com.devxrohan.smusic.innertube.models.YTItem
import com.devxrohan.smusic.innertube.models.filterExplicit
import com.devxrohan.smusic.innertube.models.filterVideo
import com.devxrohan.smusic.constants.HideExplicitKey
import com.devxrohan.smusic.constants.HideVideoKey
import com.devxrohan.smusic.db.MusicDatabase
import com.devxrohan.smusic.db.entities.SearchHistory
import com.devxrohan.smusic.utils.dataStore
import com.devxrohan.smusic.utils.getSuspend
import com.devxrohan.smusic.utils.get
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OnlineSearchSuggestionViewModel
@Inject
constructor(
    @ApplicationContext val context: Context,
    database: MusicDatabase,
) : ViewModel() {
    val query = MutableStateFlow("")
    private val _viewState = MutableStateFlow(SearchSuggestionViewState())
    val viewState = _viewState.asStateFlow()

    init {
        // Both sources belong to the same query. Cancel stale work when the user edits
        // the field, and never let a history update erase live suggestions.
        viewModelScope.launch {
            query.flatMapLatest { text ->
                val history = if (text.isBlank()) database.searchHistory()
                    else database.searchHistory(text).map { it.take(3) }
                val suggestions = if (text.isBlank()) flowOf<SearchSuggestions?>(null)
                    else flow<SearchSuggestions?> {
                        emit(null)
                        delay(250)
                        emit(YouTube.searchSuggestions(text).getOrNull())
                    }
                combine(history, suggestions) { entries, result ->
                    SearchSuggestionViewState(
                        history = entries,
                        suggestions = result?.queries?.distinct()
                            ?.filter { candidate -> entries.none { it.query == candidate } }.orEmpty(),
                        items = result?.recommendedItems
                            ?.filterExplicit(context.dataStore.getSuspend(HideExplicitKey, false))
                            ?.filterVideo(context.dataStore.getSuspend(HideVideoKey, false))
                            .orEmpty(),
                    )
                }
            }.collect { _viewState.value = it }
        }
    }
}

data class SearchSuggestionViewState(
    val history: List<SearchHistory> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val items: List<YTItem> = emptyList(),
)
