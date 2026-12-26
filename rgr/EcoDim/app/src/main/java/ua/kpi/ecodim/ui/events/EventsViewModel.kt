package ua.kpi.ecodim.ui.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.kpi.ecodim.data.repository.MonitoringRepository

class EventsViewModel(private val repository: MonitoringRepository) : ViewModel() {
    val events = repository.events(200).stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), emptyList())

    fun clear() { viewModelScope.launch { repository.clearClosedEvents() } }
}
