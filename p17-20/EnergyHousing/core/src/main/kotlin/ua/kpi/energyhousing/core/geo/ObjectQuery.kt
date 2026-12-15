package ua.kpi.energyhousing.core.geo

/** Поле сортування списку об'єктів. */
enum class SortField(val title: String) {
    NAME("Назва"), TYPE("Тип"), POWER("Потужність"), LOAD("Завантаження"), UPDATED("Оновлено"), STATUS("Статус"), DISTANCE("Відстань")
}

/** Один рівень сортування: поле і напрямок. */
data class SortRule(val key: SortField, val descending: Boolean = false) {
    val label: String get() = key.title + if (descending) " ↓" else " ↑"
}

/**
 * Набір критеріїв фільтрації (ПР15, ПР16). Порожня множина типів або статусів означає «усі».
 * Порядок застосування: пошук → тип → статус → діапазон потужності → лише вибрані.
 */
data class ObjectFilter(
    val query: String = "",
    val types: Set<ObjectType> = emptySet(),
    val statuses: Set<ObjectStatus> = emptySet(),
    val minPowerKw: Double = 0.0,
    val maxPowerKw: Double = Double.MAX_VALUE,
    val onlySelected: Boolean = false,
    val selectedIds: Set<Int> = emptySet(),
) {
    /** Кількість активних критеріїв – показується на кнопці фільтрів. */
    val activeCount: Int get() = listOf(query.isNotBlank(), types.isNotEmpty(), statuses.isNotEmpty(), minPowerKw > 0.0, maxPowerKw < Double.MAX_VALUE, onlySelected).count { it }
}

/**
 * Чиста функція фільтрації і багаторівневого сортування. Однакова для ViewModel і тестів:
 * спершу filter, потім стабільне сортування за ланцюжком компараторів (thenBy).
 */
object ObjectQuery {
    fun matches(o: EnergyObject, f: ObjectFilter): Boolean {
        val q = f.query.trim()
        return (q.isEmpty() || o.name.contains(q, ignoreCase = true) || o.type.title.contains(q, ignoreCase = true) || o.type.short.equals(q, ignoreCase = true)) &&
            (f.types.isEmpty() || o.type in f.types) &&
            (f.statuses.isEmpty() || o.status in f.statuses) &&
            o.powerKw >= f.minPowerKw && o.powerKw <= f.maxPowerKw &&
            (!f.onlySelected || o.id in f.selectedIds)
    }

    fun comparator(rule: SortRule, from: LatLon?): Comparator<EnergyObject> {
        val base: Comparator<EnergyObject> = when (rule.key) {
            SortField.NAME -> compareBy { it.name }
            SortField.TYPE -> compareBy { it.type.title }
            SortField.POWER -> compareBy { it.powerKw }
            SortField.LOAD -> compareBy { it.loadPct }
            SortField.UPDATED -> compareBy { it.updatedAt }
            SortField.STATUS -> compareBy { it.status.ordinal }
            SortField.DISTANCE -> compareBy { o -> from?.let { Geo.distanceM(it, o.location) } ?: 0.0 }
        }
        return if (rule.descending) base.reversed() else base
    }

    fun apply(items: List<EnergyObject>, filter: ObjectFilter, sorts: List<SortRule>, from: LatLon? = null): List<EnergyObject> {
        val filtered = items.filter { matches(it, filter) }
        if (sorts.isEmpty()) return filtered
        val cmp = sorts.drop(1).fold(comparator(sorts.first(), from)) { acc, r -> acc.then(comparator(r, from)) }
        return filtered.sortedWith(cmp)
    }
}
