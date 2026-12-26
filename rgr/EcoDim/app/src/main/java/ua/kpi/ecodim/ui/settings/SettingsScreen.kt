package ua.kpi.ecodim.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.kpi.ecodim.data.remote.demo.DemoFaults
import ua.kpi.ecodim.data.settings.Settings
import ua.kpi.ecodim.data.settings.SettingsRepository
import ua.kpi.ecodim.data.settings.ThemeMode
import ua.kpi.ecodim.ui.components.Hint
import ua.kpi.ecodim.ui.components.MaxContentWidth
import ua.kpi.ecodim.ui.components.Panel
import ua.kpi.ecodim.ui.components.ScreenPadding
import kotlin.math.roundToInt

class SettingsViewModel(private val repository: SettingsRepository, val faults: DemoFaults) : ViewModel() {
    val settings = repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), Settings())

    fun setLimit(kw: Double) { viewModelScope.launch { repository.setLimit(kw) } }
    fun setTheme(mode: ThemeMode) { viewModelScope.launch { repository.setTheme(mode) } }
}

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    var limit by remember(s.limitKw) { mutableFloatStateOf(s.limitKw.toFloat()) }
    Column(MaxContentWidth.verticalScroll(rememberScrollState()).padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Panel(title = "Ліміт потужності комплексу") {
            Text("${limit.roundToInt()} кВт", style = MaterialTheme.typography.titleLarge)
            Slider(limit, { limit = it }, Modifier.semantics { contentDescription = "Ліміт потужності" }, valueRange = 100f..300f, steps = 39,
                onValueChangeFinished = { viewModel.setLimit(limit.roundToInt().toDouble()) })
            Hint("Коли навантаження перевищує ліміт, у журналі з'являється подія, а вкладка «Техніка» пропонує план зниження.")
        }
        Panel(title = "Тема") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { m -> FilterChip(s.theme == m, { viewModel.setTheme(m) }, { Text(m.title) }) }
            }
        }
        Panel(title = "Демонстрація збоїв") {
            Hint("Дані комплексу надходять від демонстраційного сервера всередині застосунку. Тут можна перевірити, як він поводиться у разі збоїв.")
            FaultSwitch("Без зв'язку", viewModel.faults.offline) { viewModel.faults.offline = it }
            FaultSwitch("Просідання напруги", viewModel.faults.voltageDip) { viewModel.faults.voltageDip = it }
        }
    }
}

@Composable
private fun FaultSwitch(title: String, initial: Boolean, onChange: (Boolean) -> Unit) {
    var checked by remember { mutableStateOf(initial) }
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch) { checked = it; onChange(it) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f))
        Switch(checked, null)
    }
}
