package ua.kpi.energyhousing.pr14

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.core.geo.ComplexObjects
import ua.kpi.energyhousing.core.geo.EnergyObject
import ua.kpi.energyhousing.core.geo.LatLon
import ua.kpi.energyhousing.core.geo.ObjectFilter
import ua.kpi.energyhousing.core.geo.ObjectQuery
import ua.kpi.energyhousing.core.geo.ObjectStatus
import ua.kpi.energyhousing.core.geo.ObjectType
import ua.kpi.energyhousing.core.geo.SortField
import ua.kpi.energyhousing.core.geo.SortRule
import ua.kpi.energyhousing.ui.common.Pill
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.map.EnergyMap
import ua.kpi.energyhousing.ui.objects.ObjectCard
import ua.kpi.energyhousing.ui.objects.StatusLabel
import ua.kpi.energyhousing.ui.objects.TypeBadge

// ===================== Базовий рівень =====================

/** Об'єкти, які можна «підключити» кнопкою – демонструють оновлення LazyColumn при зміні даних. */
private val newObjects = listOf(
    EnergyObject(101, "СЕС навісу паркінгу", ObjectType.SOLAR, ObjectStatus.WORKING, 30.0, 35, "Двір", LatLon(50.44195, 30.44925), "Нова станція на навісі над гостьовими місцями.", "2026-11-26 10:00"),
    EnergyObject(102, "Зарядна станція EV-3", ObjectType.EV_CHARGER, ObjectStatus.STANDBY, 22.0, 0, "Двір", LatLon(50.44130, 30.44990), "Додаткова станція Type 2 біля секції C.", "2026-11-26 10:01"),
    EnergyObject(103, "Накопичувач BESS-2", ObjectType.BATTERY, ObjectStatus.STANDBY, 50.0, 0, "C", LatLon(50.44145, 30.45090), "Резервний накопичувач для ліфтів секції C.", "2026-11-26 10:02"),
)

/** ПР14, базовий рівень: LazyColumn з назвою, типом і статусом об'єктів, додавання і видалення. */
@Composable
fun Pr14Basic() {
    val items = remember { mutableStateListOf<EnergyObject>().apply { addAll(ComplexObjects.all.take(8)) } }
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pending = newObjects.filter { n -> items.none { it.id == n.id } }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenHeader("Енергетичні об'єкти ЖК", "LazyColumn створює лише видимі рядки")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = pending.isNotEmpty(), onClick = {
                items.add(0, pending.first())
                scope.launch { state.animateScrollToItem(0) }
            }) { Text("Додати об'єкт") }
            Text("У списку: ${items.size}", style = MaterialTheme.typography.bodyMedium)
        }
        LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
            // key = id: Compose зберігає стан рядка при вставці/видаленні, а не перебудовує весь список
            items(items, key = { it.id }) { o ->
                ListItem(
                    modifier = Modifier.animateItem(),
                    leadingContent = { TypeBadge(o.type) },
                    headlineContent = { Text(o.name) },
                    supportingContent = { Text(o.type.title) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusLabel(o.status)
                            IconButton(onClick = { items.remove(o) }) { Icon(Icons.Default.Delete, contentDescription = "Видалити ${o.name}") }
                        }
                    },
                )
                HorizontalDivider()
            }
        }
    }
}

// ===================== Середній рівень =====================

/** ПР14, середній рівень: картки з описом, перехід до деталей (Navigation), сортування і фільтр за типом. */
@Composable
fun Pr14Medium() {
    val nav = rememberNavController()
    var sort by rememberSaveable { mutableStateOf(SortField.NAME) }
    var type by rememberSaveable { mutableStateOf<ObjectType?>(null) }
    var onlyFaults by rememberSaveable { mutableStateOf(false) }
    NavHost(nav, startDestination = "list", modifier = Modifier.fillMaxSize()) {
        composable("list") {
            ObjectListScreen(sort, { sort = it }, type, { type = it }, onlyFaults, { onlyFaults = it }) { nav.navigate("details/${it.id}") }
        }
        composable("details/{id}", arguments = listOf(navArgument("id") { this.type = NavType.IntType })) { entry ->
            val id = entry.arguments?.getInt("id") ?: 1
            ObjectDetailsScreen(ComplexObjects.byId(id)) { nav.popBackStack() }
        }
    }
}

@Composable
private fun ObjectListScreen(
    sort: SortField, onSort: (SortField) -> Unit,
    type: ObjectType?, onType: (ObjectType?) -> Unit,
    onlyFaults: Boolean, onFaults: (Boolean) -> Unit,
    onOpen: (EnergyObject) -> Unit,
) {
    val rule = SortRule(sort, descending = sort == SortField.POWER)
    val list = ObjectQuery.apply(ComplexObjects.all, ObjectFilter(types = setOfNotNull(type), statuses = if (onlyFaults) setOf(ObjectStatus.FAULT) else emptySet()), listOf(rule, SortRule(SortField.NAME)))
    val listState = rememberLazyListState()
    // Після зміни сортування чи фільтра показуємо список з початку
    LaunchedEffect(sort, type, onlyFaults) { listState.scrollToItem(0) }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ScreenHeader("Каталог об'єктів", "Натисніть картку, щоб відкрити подробиці")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Сортувати:", style = MaterialTheme.typography.labelLarge)
            listOf(SortField.NAME, SortField.POWER, SortField.STATUS).forEach { f ->
                FilterChip(selected = sort == f, onClick = { onSort(f) }, label = { Text(f.title) })
            }
            FilterChip(selected = onlyFaults, onClick = { onFaults(!onlyFaults) }, label = { Text("Лише аварії") })
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Тип:", style = MaterialTheme.typography.labelLarge)
            FilterChip(selected = type == null, onClick = { onType(null) }, label = { Text("Усі") })
            listOf(ObjectType.SOLAR, ObjectType.HEAT_POINT, ObjectType.EV_CHARGER, ObjectType.BATTERY, ObjectType.WIND, ObjectType.HEAT_PUMP).forEach { t ->
                FilterChip(selected = type == t, onClick = { onType(if (type == t) null else t) }, label = { Text(t.short) })
            }
        }
        Text("Показано ${list.size} з ${ComplexObjects.all.size}", style = MaterialTheme.typography.bodySmall)
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Немає об'єктів за вибраними умовами", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(list, key = { it.id }) { o ->
                    ObjectCard(o, Modifier.animateItem(), onClick = { onOpen(o) })
                }
            }
        }
    }
}

@Composable
private fun ObjectDetailsScreen(o: EnergyObject, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад") }
            Text("Подробиці об'єкта", style = MaterialTheme.typography.titleLarge)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TypeBadge(o.type, 56)
            Column {
                Text(o.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                StatusLabel(o.status)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DetailRow("Тип", o.type.title)
                DetailRow("Секція", o.section)
                DetailRow("Встановлена потужність", "${o.powerKw.fmt(0)} кВт")
                DetailRow("Завантаження", "${o.loadPct} %")
                DetailRow("Поточна потужність", "${o.currentKw.fmt()} кВт")
                DetailRow("Координати", "${"%.5f".format(o.location.lat)}, ${"%.5f".format(o.location.lon)}")
                DetailRow("Оновлено", o.updatedAt)
            }
        }
        Text("Опис", style = MaterialTheme.typography.titleSmall)
        Text(o.description, style = MaterialTheme.typography.bodyMedium)
        EnergyMap(listOf(o), Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(12.dp)), selectedId = o.id, focus = o.location, zoom = 18.0)
        OutlinedButton(onClick = onBack) { Text("До списку") }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

// ===================== Високий рівень =====================

/**
 * ПР14, високий рівень: список і мапа з двосторонньою синхронізацією через один стан selectedId.
 * Вибір у списку переміщує мапу до маркера; натискання маркера прокручує список до картки.
 * На широкому екрані (≥ 700 dp) список і мапа стоять поруч.
 */
@Composable
fun Pr14Advanced() {
    val objects = ComplexObjects.all
    var selectedId by rememberSaveable { mutableStateOf<Int?>(null) }
    val listState = rememberLazyListState()
    val selected = selectedId?.let { id -> objects.firstOrNull { it.id == id } }
    var scrollRequest by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(scrollRequest) {
        val id = scrollRequest ?: return@LaunchedEffect
        val index = objects.indexOfFirst { it.id == id }
        if (index >= 0) listState.animateScrollToItem(index)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        val map: @Composable (Modifier) -> Unit = { m ->
            EnergyMap(
                objects, m.clip(RoundedCornerShape(12.dp)),
                selectedId = selectedId,
                focus = selected?.location ?: ComplexObjects.center,
                onMarkerClick = { o -> selectedId = o.id; scrollRequest = o.id },
            )
        }
        val list: @Composable (Modifier) -> Unit = { m ->
            LazyColumn(m, state = listState, verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                itemsIndexed(objects, key = { _, o -> o.id }) { _, o ->
                    ObjectCard(o, selected = o.id == selectedId, showDescription = o.id == selectedId, onClick = { selectedId = if (selectedId == o.id) null else o.id })
                }
            }
        }
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ScreenHeader("Мапа енергетичних об'єктів", "Список і мапа синхронізовані")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("об'єктів: ${objects.size}")
                Pill("аварій: ${objects.count { it.status == ObjectStatus.FAULT }}", ua.kpi.energyhousing.ui.theme.ErrorRed)
                Text(selected?.let { "Вибрано: ${it.name}" } ?: "Нічого не вибрано", style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            if (wide) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    list(Modifier.weight(0.42f).fillMaxHeight())
                    map(Modifier.weight(0.58f).fillMaxHeight())
                }
            } else {
                map(Modifier.fillMaxWidth().height(300.dp))
                list(Modifier.fillMaxWidth().weight(1f))
            }
        }
    }
}
