package com.example.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.UserSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
  private val settingsRepository: SettingsRepository,
) : ViewModel() {

  init {
    viewModelScope.launch {
      settingsRepository.ensureInitialized()
    }
  }

  val settingsState: StateFlow<UserSettings> =
    settingsRepository.observeSettings().stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = UserSettings(),
    )

  fun setPreviewTvMode(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setPreviewTvMode(enabled) }
  }

  fun setShowSampleBadges(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setShowSampleBadges(enabled) }
  }

  fun setHighContrastFocusRing(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setHighContrastFocusRing(enabled) }
  }

  fun setMedia3PlaceholderQuality(quality: String) {
    viewModelScope.launch { settingsRepository.setMedia3PlaceholderQuality(quality) }
  }
}
