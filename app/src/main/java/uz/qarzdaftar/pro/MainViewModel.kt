package uz.qarzdaftar.pro

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.data.AppSettings
import uz.qarzdaftar.pro.data.SettingsRepository
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(private val settingsRepo: SettingsRepository) : ViewModel() {

    val settings: StateFlow<AppSettings?> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _locked = MutableStateFlow(true)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private var backgroundAt: Long = 0

    init {
        viewModelScope.launch {
            val s = settingsRepo.settings.first()
            _locked.value = s.pinEnabled
            _ready.value = true
        }
        // "Chiqish" (xodim almashishi) – darhol qulflash
        viewModelScope.launch {
            uz.qarzdaftar.pro.domain.Session.lockRequests.collect { if (settings.value?.pinEnabled == true) _locked.value = true }
        }
    }

    fun unlock() { _locked.value = false }

    fun onBackground() { backgroundAt = System.currentTimeMillis() }

    fun onForeground() {
        val s = settings.value ?: return
        if (!s.pinEnabled || backgroundAt == 0L) return
        val elapsed = System.currentTimeMillis() - backgroundAt
        if (elapsed >= s.autoLockMinutes * 60_000L) _locked.value = true
    }
}
