package ua.kpi.energyhousing.data.devices

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ua.kpi.energyhousing.core.analytics.Device
import ua.kpi.energyhousing.core.analytics.DeviceCategory
import ua.kpi.energyhousing.core.net.api.DeviceApi
import ua.kpi.energyhousing.core.net.dto.DeviceDto
import ua.kpi.energyhousing.core.net.dto.DeviceRequest
import ua.kpi.energyhousing.core.net.error.AppError
import ua.kpi.energyhousing.core.net.error.AppErrorException
import ua.kpi.energyhousing.data.db.DeviceDao
import ua.kpi.energyhousing.data.db.DeviceEntity

/*
 * ПР9. Data Source – клас, що знає, ЯК працювати з конкретним сховищем (Room або REST),
 * але нічого не знає про UI і бізнес-правила. Repository вирішує, КОЛИ і ЯКЕ джерело використати.
 * Спільний інтерфейс дозволяє підмінити джерело (наприклад, фейком у тестах) без змін у Repository.
 */
interface DeviceDataSource {
    suspend fun getAll(query: String = ""): List<Device>
    suspend fun insert(device: Device): Device
    suspend fun update(device: Device): Device
    suspend fun delete(device: Device)
}

// ---------- Мапери між шарами: Entity (Room) ↔ Device (домен) ↔ DTO (JSON) ----------

fun DeviceEntity.toDomain() = Device(id, remoteId, name, DeviceCategory.byTitle(category), powerKw, hoursPerDay, sectionId)
fun Device.toEntity() = DeviceEntity(id, remoteId, name, category.title, powerKw, hoursPerDay, sectionId)
fun DeviceDto.toDomain() = Device(0, id, name, DeviceCategory.byTitle(category), powerKw, hoursPerDay, sectionId)
fun Device.toRequest() = DeviceRequest(name, category.title, powerKw, hoursPerDay, sectionId)

/** Локальне джерело: таблиця devices у Room. Дає ще й Flow для «реактивного» UI. */
class LocalDeviceDataSource(private val dao: DeviceDao) : DeviceDataSource {
    fun observe(query: String = ""): Flow<List<Device>> = dao.observe(query).map { list -> list.map { it.toDomain() } }

    override suspend fun getAll(query: String) = dao.search(query).map { it.toDomain() }
    override suspend fun insert(device: Device) = device.copy(id = dao.insert(device.toEntity().copy(id = 0)))
    override suspend fun update(device: Device) = device.also { dao.update(it.toEntity()) }
    override suspend fun delete(device: Device) = dao.delete(device.toEntity())

    /** Зберігає дані, отримані з сервера (кешування віддаленого джерела в локальному). */
    suspend fun cacheRemote(items: List<Device>) = dao.upsertRemote(items.map { it.toEntity() })
    suspend fun count() = dao.count()
}

/** Віддалене джерело: REST API /api/devices через Retrofit. */
class RemoteDeviceDataSource(private val api: DeviceApi) : DeviceDataSource {
    override suspend fun getAll(query: String) = api.devices(query.ifBlank { null }).map { it.toDomain() }

    override suspend fun insert(device: Device) = api.create(device.toRequest()).toDomain().copy(id = device.id)

    override suspend fun update(device: Device): Device {
        val remoteId = device.remoteId ?: throw AppErrorException(AppError.NotFound("запис ще не синхронізовано з сервером"))
        return api.update(remoteId, device.toRequest()).toDomain().copy(id = device.id)
    }

    override suspend fun delete(device: Device) {
        val remoteId = device.remoteId ?: return
        val response = api.delete(remoteId)
        if (!response.isSuccessful && response.code() != 404) throw retrofit2.HttpException(response)
    }
}
