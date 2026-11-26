package ua.kpi.energyhousing.pr16

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.core.geo.ComplexObjects
import ua.kpi.energyhousing.core.geo.ObjectType
import ua.kpi.energyhousing.core.geo.SortField
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.Pill
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.map.EnergyMap
import ua.kpi.energyhousing.ui.objects.ObjectCard
import ua.kpi.energyhousing.ui.theme.EcoGreen

private val LOCATION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

/**
 * Запит дозволу на геолокацію. Якщо дозвіл уже є – одразу запускаємо GPS;
 * інакше показуємо банер з поясненням і двома діями: системний запит або тестова позиція.
 */
@Composable
private fun LocationGate(vm: LocationViewModel, state: LocationState, compact: Boolean = false) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) vm.startGps() else vm.onPermissionDenied()
    }
    LaunchedEffect(Unit) { if (state.mode == LocMode.NONE && vm.android.hasPermission()) vm.startGps() }
    if (state.mode == LocMode.NONE) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!compact) Text("Щоб показати вашу позицію і відстань до об'єктів, застосунку потрібен дозвіл на геолокацію.", style = MaterialTheme.typography.bodyMedium)
                state.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { launcher.launch(LOCATION_PERMISSIONS) }) { Text("Надати дозвіл") }
                    OutlinedButton(onClick = { vm.startMock() }) { Text("Тестова позиція") }
                }
            }
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.MyLocation, contentDescription = null, tint = EcoGreen)
            val f = state.fix
            Text(
                if (f == null) state.message ?: "Очікуємо позицію…"
                else "${"%.5f".format(f.point.lat)}, ${"%.5f".format(f.point.lon)} ±${f.accuracyM.toInt()} м",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1,
            )
            Pill("${state.mode.title} · ${state.updates}")
            TextButton(onClick = vm::stop) { Text("Вимкнути") }
        }
    }
}

// ===================== Базовий рівень =====================

/** ПР16, базовий рівень: мапа з маркерами об'єктів і позицією користувача (GPS або тестова). */
@Composable
fun Pr16Basic() {
    val vm: Pr16BasicViewModel = viewModel(key = "pr16-basic")
    val loc by vm.location.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenHeader("Об'єкти поруч зі мною", "OpenStreetMap (osmdroid), без API-ключа")
        LocationGate(vm, loc)
        EnergyMap(
            ComplexObjects.all, Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(12.dp)),
            user = loc.fix?.point, userAccuracyM = loc.fix?.accuracyM ?: 0f,
            focus = loc.fix?.point ?: ComplexObjects.center, zoom = 17.0,
        )
        Text("Маркери: колір – тип об'єкта, червона рамка – аварія, синя точка – ви.", style = MaterialTheme.typography.bodySmall)
    }
}

// ===================== Середній рівень =====================

/** ПР16, середній рівень: InfoWindow на маркері і синхронізація мапи зі списком (відстань від користувача). */
@Composable
fun Pr16Medium() {
    val vm: Pr16MediumViewModel = viewModel(key = "pr16-medium")
    val loc by vm.location.collectAsStateWithLifecycle()
    var selectedId by rememberSaveable { mutableStateOf<Int?>(null) }
    val listState = rememberLazyListState()
    val items = withDistance(ComplexObjects.all, loc.fix?.point).let { l -> if (loc.fix != null) l.sortedBy { it.distanceM } else l }
    val selected = items.firstOrNull { it.o.id == selectedId }
    LaunchedEffect(selectedId) {
        val i = items.indexOfFirst { it.o.id == selectedId }
        if (i >= 0) listState.animateScrollToItem(i)
    }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ScreenHeader("Мапа з інформаційними вікнами", "Натисніть маркер або картку")
        LocationGate(vm, loc, compact = true)
        EnergyMap(
            ComplexObjects.all, Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(12.dp)),
            selectedId = selectedId, showInfoFor = selectedId,
            user = loc.fix?.point, userAccuracyM = loc.fix?.accuracyM ?: 0f,
            focus = selected?.o?.location ?: loc.fix?.point ?: ComplexObjects.center,
            onMarkerClick = { selectedId = it.id },
        )
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
            items(items, key = { it.o.id }) { n ->
                ObjectCard(n.o, selected = n.o.id == selectedId, showDescription = n.o.id == selectedId,
                    onClick = { selectedId = if (selectedId == n.o.id) null else n.o.id }) {
                    if (n.distanceM != null) Text("Від вас: ${n.distanceText}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

// ===================== Високий рівень =====================

/**
 * ПР16, високий рівень: позиція в реальному часі, фільтри (тип, «лише працюючі», радіус),
 * сортування за відстанню і потужністю, найближчий працюючий об'єкт, режим «стежити за мною».
 */
@Composable
fun Pr16Advanced() {
    val vm: Pr16AdvancedViewModel = viewModel(key = "pr16-advanced")
    val loc by vm.location.collectAsStateWithLifecycle()
    val f by vm.filters.collectAsStateWithLifecycle()
    val r by vm.result.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val selected = ComplexObjects.all.firstOrNull { it.id == f.selectedId }
    LaunchedEffect(f.selectedId) {
        val i = r.items.indexOfFirst { it.o.id == f.selectedId }
        if (i >= 0) listState.animateScrollToItem(i)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        val map: @Composable (Modifier) -> Unit = { m ->
            EnergyMap(
                r.items.map { it.o }, m.clip(RoundedCornerShape(12.dp)),
                selectedId = f.selectedId, showInfoFor = f.selectedId,
                user = loc.fix?.point, userAccuracyM = loc.fix?.accuracyM ?: 0f,
                focus = when {
                    selected != null -> selected.location
                    f.follow && loc.fix != null -> loc.fix!!.point
                    else -> ComplexObjects.center
                },
                zoom = 17.0,
                onMarkerClick = { vm.select(it.id) },
            )
        }
        val controls: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = f.follow, onClick = { vm.setFollow(!f.follow) }, label = { Text("Стежити за мною") }, leadingIcon = { Icon(Icons.Default.MyLocation, null) })
                    FilterChip(selected = f.onlyWorking, onClick = { vm.setOnlyWorking(!f.onlyWorking) }, label = { Text("Лише працюючі") })
                    listOf(ObjectType.SOLAR, ObjectType.EV_CHARGER, ObjectType.HEAT_POINT, ObjectType.HEAT_PUMP, ObjectType.LIGHTING, ObjectType.SUBSTATION, ObjectType.BATTERY, ObjectType.WIND).forEach { t ->
                        FilterChip(selected = t in f.types, onClick = { vm.toggleType(t) }, label = { Text(t.short) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (f.radiusM >= Pr16Filters.RADIUS_ANY) "Радіус: усі" else "Радіус: ${f.radiusM.toInt()} м", style = MaterialTheme.typography.labelLarge)
                    Slider(f.radiusM, vm::setRadius, valueRange = 50f..Pr16Filters.RADIUS_ANY, steps = 8, modifier = Modifier.weight(1f))
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Сортувати:", style = MaterialTheme.typography.labelLarge)
                    listOf(SortField.DISTANCE, SortField.POWER, SortField.NAME, SortField.LOAD).forEach { s ->
                        FilterChip(selected = f.primary.key == s, onClick = { vm.setPrimary(s) }, label = { Text(if (f.primary.key == s) f.primary.label else s.title) })
                    }
                    TextButton(onClick = vm::reset) { Text("Скинути") }
                }
                r.nearestWorking?.let { n ->
                    StatusBanner("Найближчий працюючий: ${n.o.name} — ${n.distanceText}", BannerKind.OK)
                }
                Text("Показано ${r.items.size} з ${ComplexObjects.all.size}" + (f.secondary?.let { " · ${f.primary.label} → ${it.label}" } ?: ""), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            }
        }
        val list: @Composable (Modifier) -> Unit = { m ->
            LazyColumn(m, state = listState, verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                items(r.items, key = { it.o.id }) { n ->
                    ObjectCard(n.o, selected = n.o.id == f.selectedId, showDescription = false, onClick = { vm.select(if (f.selectedId == n.o.id) null else n.o.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, null, Modifier.height(14.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(" ${n.distanceText} · завантаження ${n.o.loadPct} %", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ScreenHeader("Навігація територією ЖК", "Позиція оновлюється в реальному часі")
            LocationGate(vm, loc, compact = true)
            if (wide) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(0.45f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        controls()
                        list(Modifier.fillMaxWidth().weight(1f))
                    }
                    map(Modifier.weight(0.55f).fillMaxHeight())
                }
            } else {
                controls()
                map(Modifier.fillMaxWidth().height(250.dp))
                list(Modifier.fillMaxWidth().weight(1f))
            }
        }
    }
}
