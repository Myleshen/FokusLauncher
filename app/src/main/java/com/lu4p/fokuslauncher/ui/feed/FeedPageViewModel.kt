package com.lu4p.fokuslauncher.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lu4p.fokuslauncher.data.local.PreferencesManager
import com.lu4p.fokuslauncher.data.model.FeedEntry
import com.lu4p.fokuslauncher.data.repository.MinifluxRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

data class FeedPageUiState(
        val configured: Boolean = false,
        val loading: Boolean = false,
        val refreshing: Boolean = false,
        val entries: List<FeedEntry> = emptyList(),
        val total: Int = 0,
        val error: String? = null,
        val markingAll: Boolean = false,
)

@HiltViewModel
class FeedPageViewModel
@Inject
constructor(
        private val repository: MinifluxRepository,
        preferences: PreferencesManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedPageUiState())
    val uiState: StateFlow<FeedPageUiState> = _uiState.asStateFlow()

    private var loadingMore = false

    init {
        viewModelScope.launch {
            combine(
                            preferences.minifluxBaseUrlFlow,
                            preferences.minifluxApiTokenFlow,
                    ) { baseUrl, token -> baseUrl.isNotBlank() && token.isNotBlank() }
                    .distinctUntilChanged()
                    .collect { configured ->
                        val wasConfigured = _uiState.value.configured
                        _uiState.value = _uiState.value.copy(configured = configured)
                        if (configured && !wasConfigured) refresh()
                    }
        }
    }

    fun refresh() {
        if (_uiState.value.refreshing) return
        _uiState.value =
                _uiState.value.copy(
                        loading = _uiState.value.entries.isEmpty(),
                        refreshing = _uiState.value.entries.isNotEmpty(),
                        error = null,
                )
        viewModelScope.launch {
            repository
                    .fetchUnread(offset = 0)
                    .onSuccess { batch ->
                        _uiState.value =
                                _uiState.value.copy(
                                        loading = false,
                                        refreshing = false,
                                        entries = batch.entries,
                                        total = batch.total,
                                )
                    }
                    .onFailure { error ->
                        _uiState.value =
                                _uiState.value.copy(
                                        loading = false,
                                        refreshing = false,
                                        error = error.message,
                                )
                    }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (loadingMore || state.loading || state.refreshing || state.entries.size >= state.total) {
            return
        }
        loadingMore = true
        viewModelScope.launch {
            repository
                    .fetchUnread(offset = state.entries.size)
                    .onSuccess { batch ->
                        val known = _uiState.value.entries.mapTo(mutableSetOf()) { it.id }
                        _uiState.value =
                                _uiState.value.copy(
                                        entries =
                                                _uiState.value.entries +
                                                        batch.entries.filterNot { it.id in known },
                                        total = batch.total,
                                )
                    }
                    .onFailure { error ->
                        _uiState.value = _uiState.value.copy(error = error.message)
                    }
            loadingMore = false
        }
    }

    fun markRead(id: Long) {
        val state = _uiState.value
        val index = state.entries.indexOfFirst { it.id == id }
        if (index < 0) return
        val entry = state.entries[index]
        _uiState.value =
                state.copy(
                        entries = state.entries - entry,
                        total = (state.total - 1).coerceAtLeast(0),
                )
        viewModelScope.launch {
            repository.markRead(listOf(id)).onFailure { error ->
                _uiState.value =
                        _uiState.value.copy(
                                entries =
                                        _uiState.value.entries.toMutableList().apply {
                                            add(index.coerceIn(0, size), entry)
                                        },
                                total = _uiState.value.total + 1,
                                error = error.message,
                        )
            }
        }
    }

    fun markAllRead() {
        if (_uiState.value.markingAll) return
        _uiState.value = _uiState.value.copy(markingAll = true, error = null)
        viewModelScope.launch {
            repository
                    .markAllRead()
                    .onSuccess {
                        _uiState.value =
                                _uiState.value.copy(
                                        entries = emptyList(),
                                        total = 0,
                                        markingAll = false,
                                )
                    }
                    .onFailure { error ->
                        _uiState.value =
                                _uiState.value.copy(markingAll = false, error = error.message)
                    }
        }
    }
}
