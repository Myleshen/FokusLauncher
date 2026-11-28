package com.lu4p.fokuslauncher.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lu4p.fokuslauncher.data.local.PreferencesManager
import com.lu4p.fokuslauncher.data.repository.MinifluxRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class FeedSettingsUiState(
        val baseUrl: String = "",
        val token: String = "",
        val testing: Boolean = false,
        val testUsername: String? = null,
        val testError: String? = null,
)

@HiltViewModel
class FeedSettingsViewModel
@Inject
constructor(
        private val repository: MinifluxRepository,
        private val preferences: PreferencesManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedSettingsUiState())
    val uiState: StateFlow<FeedSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                            preferences.minifluxBaseUrlFlow,
                            preferences.minifluxApiTokenFlow,
                    ) { baseUrl, token -> baseUrl to token }
                    .collect { (baseUrl, token) ->
                        _uiState.value = _uiState.value.copy(baseUrl = baseUrl, token = token)
                    }
        }
    }

    fun setBaseUrl(url: String) {
        _uiState.value = _uiState.value.copy(baseUrl = url, testUsername = null, testError = null)
        viewModelScope.launch { preferences.setMinifluxBaseUrl(url) }
    }

    fun setToken(token: String) {
        _uiState.value = _uiState.value.copy(token = token, testUsername = null, testError = null)
        viewModelScope.launch { preferences.setMinifluxApiToken(token) }
    }

    fun resetBaseUrl() = setBaseUrl(PreferencesManager.DEFAULT_MINIFLUX_BASE_URL)

    fun testConnection() {
        if (_uiState.value.testing) return
        _uiState.value = _uiState.value.copy(testing = true, testUsername = null, testError = null)
        viewModelScope.launch {
            repository
                    .testConnection()
                    .onSuccess { username ->
                        _uiState.value =
                                _uiState.value.copy(testing = false, testUsername = username)
                    }
                    .onFailure { error ->
                        _uiState.value = _uiState.value.copy(testing = false, testError = error.message)
                    }
        }
    }
}
