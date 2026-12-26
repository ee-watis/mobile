package ua.kpi.ecodim.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ua.kpi.ecodim.data.local.DeviceEntity
import ua.kpi.ecodim.data.local.EcoDimDatabase
import ua.kpi.ecodim.data.local.toModel
import ua.kpi.ecodim.data.remote.ComplexApi
import ua.kpi.ecodim.data.remote.apiCall
import ua.kpi.ecodim.data.remote.dto.DeviceStateDto
import ua.kpi.ecodim.domain.Device
import ua.kpi.ecodim.domain.DeviceCategory
import ua.kpi.ecodim.domain.DeviceChange

interface DeviceRepository {
    val devices: Flow<List<Device>>
    suspend fun refresh(): Result<Unit>
    suspend fun apply(change: DeviceChange): Result<Unit>
    suspend fun applyAll(changes: List<DeviceChange>): Result<Unit>
}

class DefaultDeviceRepository(private val api: ComplexApi, db: EcoDimDatabase) : DeviceRepository {
    private val dao = db.devices()

    override val devices = dao.observeAll().map { l -> l.map { it.toModel() } }

    override suspend fun refresh(): Result<Unit> = apiCall {
        dao.upsertAll(api.devices().mapNotNull { d ->
            val category = DeviceCategory.entries.firstOrNull { it.name == d.category } ?: return@mapNotNull null
            DeviceEntity(d.id, d.name, category, d.ratedKw, d.isOn, d.level, d.adjustable, d.minLevel, d.priority)
        })
    }

    /** Екран реагує одразу, а якщо сервер відмовив – стан повертається до попереднього. */
    override suspend fun apply(change: DeviceChange): Result<Unit> {
        val old = change.device
        dao.setState(old.id, change.isOn, change.level)
        return apiCall { api.setDevice(old.id, DeviceStateDto(change.isOn, change.level)); Unit }
            .onFailure { dao.setState(old.id, old.isOn, old.level) }
    }

    override suspend fun applyAll(changes: List<DeviceChange>): Result<Unit> {
        for (c in changes) apply(c).onFailure { return Result.failure(it) }
        return Result.success(Unit)
    }
}
