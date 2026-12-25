package uz.qarzdaftar.pro.feature.staff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.data.SettingsRepository
import uz.qarzdaftar.pro.database.SalesDao
import uz.qarzdaftar.pro.database.StaffDao
import uz.qarzdaftar.pro.database.StaffEntity
import uz.qarzdaftar.pro.domain.model.Role
import uz.qarzdaftar.pro.domain.usecase.AddStaffUseCase
import uz.qarzdaftar.pro.domain.usecase.UpdateStaffUseCase
import javax.inject.Inject

data class StaffRow(val staff: StaffEntity, val todaySales: Long, val todayChecks: Int, val monthSales: Long)

@HiltViewModel
class StaffViewModel @Inject constructor(
    dao: StaffDao,
    sales: SalesDao,
    private val settings: SettingsRepository,
    private val addUc: AddStaffUseCase,
    private val updateUc: UpdateStaffUseCase,
) : ViewModel() {
    val activeCount: StateFlow<Int> = dao.observeActiveCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val pinEnabled: StateFlow<Boolean> = settings.settings.map { it.pinEnabled }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    /** Savdo statistikasi xodim ismi bo'yicha (sotuv paytidagi ism saqlanadi). */
    val rows: StateFlow<List<StaffRow>> = combine(dao.observe(), sales.observeSales()) { staff, all ->
        val today = Dates.today()
        val monthStart = Dates.startOfDay(today.minusDays(29))
        staff.map { s ->
            val mine = all.filter { it.staffName == s.name }
            val todays = mine.filter { Dates.toLocalDate(it.createdAt) == today }
            StaffRow(s, todays.sumOf { it.total }, todays.size, mine.filter { it.createdAt >= monthStart }.sumOf { it.total })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val events = MutableSharedFlow<String>(extraBufferCapacity = 4)

    fun add(name: String, role: Role, pin: String, onDone: () -> Unit) = viewModelScope.launch {
        if (settings.matchesOwnerPin(pin)) { events.emit("Bu sizning (egasining) PIN-kodingiz — xodimga boshqasini bering"); return@launch }
        addUc(name, role, pin).onSuccess { events.emit("Xodim qo'shildi"); onDone() }.onFailure { events.emit(it.message ?: "Xatolik") }
    }

    fun update(id: Long, name: String, role: Role, active: Boolean, pin: String?, onDone: () -> Unit) = viewModelScope.launch {
        if (pin != null && settings.matchesOwnerPin(pin)) { events.emit("Bu sizning (egasining) PIN-kodingiz — xodimga boshqasini bering"); return@launch }
        updateUc(id, name, role, active, pin).onSuccess { events.emit("Saqlandi"); onDone() }.onFailure { events.emit(it.message ?: "Xatolik") }
    }
}
