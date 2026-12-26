package ua.kpi.energyhousing.data.devices

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ua.kpi.energyhousing.core.analytics.AuditReport
import ua.kpi.energyhousing.core.analytics.AuditSort
import ua.kpi.energyhousing.core.analytics.Device
import ua.kpi.energyhousing.core.analytics.DeviceAudit
import ua.kpi.energyhousing.core.analytics.DeviceCategory
import ua.kpi.energyhousing.core.analytics.HousingAnalytics
import ua.kpi.energyhousing.core.net.api.HousingApi
import ua.kpi.energyhousing.core.net.error.AppError
import ua.kpi.energyhousing.core.net.error.ErrorMapper
import ua.kpi.energyhousing.data.network.NetworkStatus

/**
 * ПР9, базовий рівень: Repository над одним локальним джерелом.
 * ViewModel не знає про Room – лише про методи add() і observeAll().
 */
class BasicDeviceRepository(private val local: LocalDeviceDataSource) {
    fun observeAll(): Flow<List<Device>> = local.observe()
    suspend fun add(device: Device): Device = local.insert(device)
}

/** Звідки отримувати дані (перемикач на екрані середнього рівня). */
enum class SourceMode(val title: String) { AUTO("Авто"), LOCAL("Локально"), REMOTE("Сервер") }

/** Звідки фактично прийшли дані – показуємо користувачу. */
enum class DataOrigin(val title: String) { LOCAL("Room"), REMOTE("REST API"), CACHE("кеш у пам'яті"), FALLBACK("Room (сервер недоступний)") }

data class SourcedDevices(val items: List<Device>, val origin: DataOrigin, val warning: String? = null)

/**
 * ПР9, середній рівень: Repository об'єднує локальне і віддалене джерела.
 *  - REMOTE: завжди з сервера, результат кешується в Room;
 *  - LOCAL: лише Room (працює без мережі);
 *  - AUTO: «оптимальне» джерело – сервер, якщо є мережа, інакше Room.
 * Запис (додавання/оновлення/видалення) іде на сервер, якщо він доступний, і завжди в Room,
 * тому локальна копія лишається актуальною і після втрати зв'язку.
 */
class DeviceRepository(
    private val local: LocalDeviceDataSource,
    private val remote: RemoteDeviceDataSource,
    private val network: NetworkStatus,
) {
    fun observeLocal(query: String = ""): Flow<List<Device>> = local.observe(query)

    suspend fun load(mode: SourceMode, query: String): SourcedDevices = when (mode) {
        SourceMode.LOCAL -> SourcedDevices(local.getAll(query), DataOrigin.LOCAL)
        SourceMode.REMOTE -> fromRemote(query)
        SourceMode.AUTO -> if (!network.isOnline()) {
            SourcedDevices(local.getAll(query), DataOrigin.FALLBACK, AppError.NoInternet.userMessage)
        } else try {
            fromRemote(query)
        } catch (e: Exception) {
            SourcedDevices(local.getAll(query), DataOrigin.FALLBACK, ErrorMapper.map(e).userMessage)
        }
    }

    private suspend fun fromRemote(query: String): SourcedDevices {
        val items = remote.getAll(query)
        local.cacheRemote(items)
        // Повертаємо записи з Room, щоб у них були локальні id (потрібні для редагування)
        return SourcedDevices(local.getAll(query).filter { d -> items.any { it.remoteId == d.remoteId } }, DataOrigin.REMOTE)
    }

    suspend fun add(device: Device): Device {
        val synced = if (network.isOnline()) runCatching { remote.insert(device) }.getOrNull() else null
        return local.insert(synced ?: device)
    }

    suspend fun update(device: Device): Device {
        val synced = if (network.isOnline() && device.remoteId != null) runCatching { remote.update(device) }.getOrNull() else null
        return local.update(synced ?: device)
    }

    suspend fun delete(device: Device) {
        if (network.isOnline()) runCatching { remote.delete(device) }
        local.delete(device)
    }
}

/** Результат аудиту з інформацією про джерело і стан кешу. */
data class AuditResult(val report: AuditReport, val origin: DataOrigin, val tariff: Double, val warning: String?)

/**
 * ПР9, просунутий рівень: Repository-агрегатор.
 *  1) паралельно (async) запитує обладнання і тариф з сервера;
 *  2) тримає кеш у пам'яті з TTL, щоб не смикати мережу при кожній зміні фільтра;
 *  3) при помилці мережі відступає до Room і повідомляє про це, а не «падає»;
 *  4) виконує бізнес-логіку (DeviceAudit): вартість, економія, агрегація по категоріях.
 * Mutex гарантує, що два одночасні виклики не запустять два мережеві запити.
 */
class EnergyAuditRepository(
    private val local: LocalDeviceDataSource,
    private val remote: RemoteDeviceDataSource,
    private val housingApi: HousingApi,
    private val network: NetworkStatus,
    private val ttlMs: Long = 5 * 60_000,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private data class Snapshot(val devices: List<Device>, val tariff: Double, val origin: DataOrigin, val warning: String?, val at: Long)

    private val mutex = Mutex()
    private var cache: Snapshot? = null

    suspend fun audit(filter: DeviceCategory?, sort: AuditSort, forceRefresh: Boolean = false): AuditResult {
        val (snap, fromCache) = snapshot(forceRefresh)
        val origin = if (fromCache) DataOrigin.CACHE else snap.origin
        return AuditResult(DeviceAudit.report(snap.devices, snap.tariff, filter, sort), origin, snap.tariff, snap.warning)
    }

    /** Скидає кеш (наприклад, після редагування даних). */
    suspend fun invalidate() = mutex.withLock { cache = null }

    private suspend fun snapshot(force: Boolean): Pair<Snapshot, Boolean> = mutex.withLock {
        cache?.takeIf { !force && clock() - it.at < ttlMs }?.let { return it to true }
        val fresh = if (!network.isOnline()) {
            Snapshot(local.getAll(), DEFAULT_TARIFF, DataOrigin.FALLBACK, AppError.NoInternet.userMessage, clock())
        } else try {
            coroutineScope {
                val devices = async { remote.getAll() }
                val tariff = async { HousingAnalytics.blendedRate(housingApi.tariff()) }
                val list = devices.await()
                local.cacheRemote(list)
                Snapshot(local.getAll().filter { it.remoteId != null }, tariff.await(), DataOrigin.REMOTE, null, clock())
            }
        } catch (e: Exception) {
            Snapshot(local.getAll(), DEFAULT_TARIFF, DataOrigin.FALLBACK, ErrorMapper.map(e).userMessage, clock())
        }
        // Відповідь «з запасного джерела» не кешуємо надовго – наступний виклик знову спробує сервер
        if (fresh.origin == DataOrigin.REMOTE) cache = fresh
        fresh to false
    }

    companion object { const val DEFAULT_TARIFF = 4.32 }
}
