package ua.kpi.energyhousing.pr25

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import ua.kpi.energyhousing.core.tariff.MeterRules
import ua.kpi.energyhousing.core.tariff.SyncState
import ua.kpi.energyhousing.ui.common.AirplaneToggle
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.Field
import ua.kpi.energyhousing.ui.common.Hint
import ua.kpi.energyhousing.ui.common.Panel
import ua.kpi.energyhousing.ui.common.ScreenColumn
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.common.vmFactory
import java.math.BigDecimal

@Composable
private fun Line(name: String, value: String, tag: String? = null) = Row(Modifier.fillMaxWidth()) {
    Text(name, Modifier.weight(1f)); Text(value, if (tag != null) Modifier.testTag(tag) else Modifier, fontWeight = FontWeight.Bold)
}

private fun BigDecimal.uah() = toPlainString().replace('.', ',')

/** ПР25, базовий рівень: рахунок за двозонним лічильником (розрахунок покрито юніт-тестами). */
@Composable
fun Pr25Basic() {
    val vm: Pr25BasicViewModel = viewModel(key = "pr25-basic")
    val s by vm.state.collectAsStateWithLifecycle()
    ScreenColumn {
        ScreenHeader("Рахунок за електроенергію", "Двозонний лічильник: вночі половина тарифу")
        Panel("Споживання за місяць") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("День, кВт·год", s.day, { v -> vm.edit { it.copy(day = v) } }, Modifier.weight(1f), number = true)
                Field("Ніч, кВт·год", s.night, { v -> vm.edit { it.copy(night = v) } }, Modifier.weight(1f), number = true)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Електроопалення", Modifier.weight(1f)); Switch(s.heating, { v -> vm.edit { it.copy(heating = v) } }, Modifier.testTag("heating"))
            }
            Button(vm::calculate, Modifier.fillMaxWidth()) { Text("Розрахувати") }
        }
        s.error?.let { StatusBanner(it, BannerKind.ERROR) }
        s.bill?.let { b ->
            Panel("Рахунок") {
                Line("Усього", "${b.dayKwh + b.nightKwh} кВт·год")
                if (b.cheapKwh > 0) Line("За пільговим тарифом", "${b.cheapKwh} кВт·год")
                Line("До сплати", "${b.amount.uah()} грн", "amount")
                Line("Економія завдяки ночі", "${b.savedByNight.uah()} грн", "saved")
            }
        }
    }
}

/** ПР25, середній рівень: список → введення → квитанція; маршрути перевіряє UI-тест. */
@Composable
fun Pr25Medium() {
    val vm: Pr25MediumViewModel = viewModel(key = "pr25-medium", factory = vmFactory { Pr25MediumViewModel(it.meterRepository) })
    val s by vm.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    NavHost(nav, startDestination = "list") {
        composable("list") {
            ScreenColumn {
                ScreenHeader("Показання лічильників", "Оберіть квартиру")
                if (s.loading) CircularProgressIndicator()
                s.loadError?.let { StatusBanner(it, BannerKind.ERROR); OutlinedButton({ vm.load() }) { Text("Повторити") } }
                s.apartments.forEach { a ->
                    Panel(modifier = Modifier.clickable { vm.start(); nav.navigate("input/${a.number}") { launchSingleTop = true } }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text("Квартира ${a.number}", style = MaterialTheme.typography.titleMedium); Hint(a.place) }
                            Text("${a.previous} кВт·год")
                        }
                    }
                }
            }
        }
        composable("input/{n}") { entry ->
            val a = s.apartments.find { "${it.number}" == entry.arguments?.getString("n") } ?: return@composable
            LaunchedEffect(s.sent) { if (s.sent != null) nav.navigate("done") { popUpTo("list") } }
            ScreenColumn {
                ScreenHeader("Квартира ${a.number}", "Попереднє показання: ${a.previous}")
                Field("Нове показання", s.input, vm::type, Modifier.fillMaxWidth(), number = true, error = s.inputError)
                Button({ vm.submit(a) }, Modifier.fillMaxWidth(), enabled = !s.sending) { Text(if (s.sending) "Надсилаю…" else "Надіслати") }
                TextButton({ nav.popBackStack() }) { Text("Назад до списку") }
            }
        }
        composable("done") {
            // Квитанцію рахуємо від показання, яке було до надсилання
            s.sent?.let { (a, v) ->
                ScreenColumn {
                    ScreenHeader("Показання прийнято")
                    Panel("Квартира ${a.number}") {
                        Line("Було", "${a.previous}"); Line("Стало", "$v"); Line("Спожито", "${MeterRules.consumption(a.previous, v)} кВт·год", "used")
                    }
                    Button({ nav.popBackStack("list", false) }, Modifier.fillMaxWidth()) { Text("До списку") }
                }
            }
        }
    }
}

/** ПР25, просунутий рівень: асинхронне надсилання черги з повторами. */
@Composable
fun Pr25Advanced() {
    val vm: Pr25AdvancedViewModel = viewModel(key = "pr25-advanced", factory = vmFactory { Pr25AdvancedViewModel(it.meterRepository) })
    val s by vm.state.collectAsStateWithLifecycle()
    ScreenColumn {
        ScreenHeader("Черга показань", "Після тимчасової помилки – до трьох спроб із паузою 0,5 і 1 с")
        AirplaneToggle()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ vm.fill() }) { Text("Зібрати показання") }
            Button(vm::sync, enabled = s.queue.isNotEmpty() && s.sync !is SyncState.Sending) { Text("Надіслати всі") }
        }
        s.error?.let { StatusBanner(it, BannerKind.ERROR) }
        when (val y = s.sync) {
            SyncState.Idle -> Unit
            is SyncState.Sending -> { LinearProgressIndicator({ y.done.toFloat() / y.total }, Modifier.fillMaxWidth()); Text("Надіслано ${y.done} з ${y.total}, спроба ${y.attempt}") }
            is SyncState.Finished -> StatusBanner("Прийнято: ${y.sent.size}, не надіслано: ${y.failed.size}", if (y.failed.isEmpty()) BannerKind.OK else BannerKind.WARN)
        }
        Panel("У черзі: ${s.queue.size}") {
            if (s.queue.isEmpty()) Hint("Натисніть «Зібрати показання»")
            s.queue.forEach { HorizontalDivider(); Line("Квартира ${it.apartment}", "${it.value} кВт·год") }
        }
    }
}
