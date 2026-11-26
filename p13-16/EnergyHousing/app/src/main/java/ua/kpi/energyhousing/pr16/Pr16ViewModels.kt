package ua.kpi.energyhousing.pr16

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.core.geo.ComplexObjects
import ua.kpi.energyhousing.core.geo.EnergyObject
import ua.kpi.energyhousing.core.geo.Geo
import ua.kpi.energyhousing.core.geo.LatLon
import ua.kpi.energyhousing.core.geo.LocationFix
import ua.kpi.energyhousing.core.geo.ObjectFilter
import ua.kpi.energyhousing.core.geo.ObjectQuery
import ua.kpi.energyhousing.core.geo.ObjectStatus
import ua.kpi.energyhousing.core.geo.ObjectType
import ua.kpi.energyhousing.core.geo.SortField
import ua.kpi.energyhousing.core.geo.SortRule
import ua.kpi.energyhousing.data.location.AndroidLocationSource
import ua.kpi.energyhousing.data.location.LocationSource
import ua.kpi.energyhousing.data.location.MockLocationSource

/** Звідки зараз береться позиція користувача. */
enum class LocMode(val title: String) { NONE("немає"), GPS("GPS / мережа"), MOCK("тестова позиція") }

data class LocationState(
    val mode: LocMode = LocMode.NONE,
    val fix: LocationFix? = null,
    val updates: Int = 0,
    val message: String? = null,
)

/**
 * Спільна логіка геолокації для ПР16: збирає Flow позицій з реального LocationManager
 * або з тестового маршруту. Попередня підписка скасовується, тож активне лише одне джерело.
 */
open class LocationViewModel(app: Application) : AndroidViewModel(app) {
    val android = AndroidLocationSource(app)
    private val _loc = MutableStateFlow(LocationState())
    val location: StateFlow<LocationState> = _loc.asStateFlow()
    private var job: Job? = null

    /** Викликається після надання дозволу (або при відкритті екрана, якщо дозвіл уже є). */
    fun startGps() {
        if (!android.hasPermission()) { _loc.update { it.copy(message = "Дозвіл на геолокацію не надано") }; return }
        val msg = if (android.isEnabled()) "Очікуємо сигнал GPS…" else "Геолокацію вимкнено в налаштуваннях пристрою"
        collect(android, LocMode.GPS, msg)
    }

    fun startMock(intervalMs: Long = 2_000) = collect(MockLocationSource(intervalMs), LocMode.MOCK, null)

    fun onPermissionDenied() = _loc.update { it.copy(message = "Без дозволу показуємо лише об'єкти. Можна увімкнути тестову позицію.") }

    fun stop() { job?.cancel(); _loc.value = LocationState() }

    private fun collect(source: LocationSource, mode: LocMode, msg: String?) {
        job?.cancel()
        _loc.value = LocationState(mode = mode, message = msg)
        job = viewModelScope.launch {
            source.updates()
                .catch { e -> _loc.update { it.copy(message = "Помилка геолокації: ${e.message}") } }
                .collect { fix -> _loc.update { it.copy(fix = fix, updates = it.updates + 1, message = null) } }
        }
    }
}

class Pr16BasicViewModel(app: Application) : LocationViewModel(app)
class Pr16MediumViewModel(app: Application) : LocationViewModel(app)

/** Об'єкт разом з відстанню і напрямком від користувача. */
data class NearObject(val o: EnergyObject, val distanceM: Double?, val direction: String?) {
    val distanceText: String get() = distanceM?.let { "${Geo.formatDistance(it)}, ${direction}" } ?: "—"
}

fun withDistance(items: List<EnergyObject>, from: LatLon?): List<NearObject> = items.map { o ->
    if (from == null) NearObject(o, null, null)
    else NearObject(o, Geo.distanceM(from, o.location), Geo.direction(Geo.bearingDeg(from, o.location)))
}

data class Pr16Filters(
    val types: Set<ObjectType> = emptySet(),
    val onlyWorking: Boolean = false,
    val radiusM: Float = RADIUS_ANY,
    val primary: SortRule = SortRule(SortField.DISTANCE),
    val secondary: SortRule? = SortRule(SortField.POWER, descending = true),
    val selectedId: Int? = null,
    val follow: Boolean = true,
) {
    companion object { const val RADIUS_ANY = 500f }
}

data class Pr16Result(val items: List<NearObject> = emptyList(), val nearestWorking: NearObject? = null)

/**
 * ПР16, високий рівень: позиція в реальному часі + багаторівнева фільтрація (тип, статус, радіус)
 * і сортування (відстань → потужність). Список перераховується з кожною новою позицією.
 */
class Pr16AdvancedViewModel(app: Application) : LocationViewModel(app) {
    private val _filters = MutableStateFlow(Pr16Filters())
    val filters: StateFlow<Pr16Filters> = _filters.asStateFlow()

    val result: StateFlow<Pr16Result> = combine(location, _filters) { loc, f ->
        val from = loc.fix?.point
        val base = ObjectQuery.apply(
            ComplexObjects.all,
            ObjectFilter(types = f.types, statuses = if (f.onlyWorking) setOf(ObjectStatus.WORKING) else emptySet()),
            listOfNotNull(f.primary, f.secondary), from,
        )
        val near = withDistance(base, from).filter { f.radiusM >= Pr16Filters.RADIUS_ANY || it.distanceM == null || it.distanceM <= f.radiusM }
        val nearest = withDistance(ComplexObjects.all.filter { it.status == ObjectStatus.WORKING }, from)
            .filter { it.distanceM != null }.minByOrNull { it.distanceM!! }
        Pr16Result(near, nearest)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Pr16Result(withDistance(ComplexObjects.all, null)))

    fun toggleType(t: ObjectType) = _filters.update { it.copy(types = if (t in it.types) it.types - t else it.types + t) }
    fun setOnlyWorking(v: Boolean) = _filters.update { it.copy(onlyWorking = v) }
    fun setRadius(r: Float) = _filters.update { it.copy(radiusM = r) }
    fun setPrimary(f: SortField) = _filters.update { s ->
        val p = if (s.primary.key == f) s.primary.copy(descending = !s.primary.descending) else SortRule(f, descending = f == SortField.POWER)
        s.copy(primary = p, secondary = s.secondary?.takeIf { it.key != f })
    }
    fun select(id: Int?) = _filters.update { it.copy(selectedId = id, follow = if (id != null) false else it.follow) }
    fun setFollow(v: Boolean) = _filters.update { it.copy(follow = v, selectedId = if (v) null else it.selectedId) }
    fun reset() = _filters.update { Pr16Filters() }
}
