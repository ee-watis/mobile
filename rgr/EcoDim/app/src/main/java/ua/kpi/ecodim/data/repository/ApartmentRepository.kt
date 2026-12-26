package ua.kpi.ecodim.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ua.kpi.ecodim.data.local.ApartmentEntity
import ua.kpi.ecodim.data.local.EcoDimDatabase
import ua.kpi.ecodim.data.local.MeterReadingEntity
import ua.kpi.ecodim.data.local.SectionEntity
import ua.kpi.ecodim.data.local.toEntity
import ua.kpi.ecodim.data.local.toModel
import ua.kpi.ecodim.data.remote.AppError
import ua.kpi.ecodim.data.remote.ComplexApi
import ua.kpi.ecodim.data.remote.apiCall
import ua.kpi.ecodim.data.remote.dto.ReadingDto
import ua.kpi.ecodim.domain.Apartment
import ua.kpi.ecodim.domain.MeterReading
import ua.kpi.ecodim.domain.Section
import ua.kpi.ecodim.domain.Tariff

enum class SubmitResult { SENT, SAVED_OFFLINE }

interface ApartmentRepository {
    val sections: Flow<List<Section>>
    val apartments: Flow<List<Apartment>>
    val readings: Flow<List<MeterReading>>
    fun readings(apartment: Int): Flow<List<MeterReading>>
    suspend fun refresh(): Result<Unit>
    suspend fun submit(reading: MeterReading): Result<SubmitResult>
    suspend fun tariff(): Tariff
}

class DefaultApartmentRepository(private val api: ComplexApi, db: EcoDimDatabase) : ApartmentRepository {
    private val dao = db.housing()
    @Volatile private var cachedTariff = Tariff(4.32, 2.16)

    override val sections = dao.observeSections().map { l -> l.map { it.toModel() } }
    override val apartments = dao.observeApartments().map { l -> l.map { it.toModel() } }
    override val readings = dao.observeReadings().map { l -> l.map { it.toModel() } }
    override fun readings(apartment: Int) = dao.observeReadings(apartment).map { l -> l.map { it.toModel() } }

    override suspend fun refresh(): Result<Unit> = apiCall {
        sendPending()
        val sections = api.sections().map { SectionEntity(it.id, it.name, it.floors, it.areaM2, it.solarKwp, it.heatKwhYear) }
        val apartments = api.apartments().map { ApartmentEntity(it.number, it.sectionId, it.floor, it.areaM2, it.residents) }
        val readings = api.readings().map { MeterReadingEntity(it.apartment, it.period, it.dayKwh, it.nightKwh, synced = true) }
        dao.replaceFromServer(sections, apartments, readings)
    }

    /** Покази, подані без зв'язку, йдуть на сервер першими, інакше оновлення затерло б їх. */
    private suspend fun sendPending() = dao.pendingReadings().forEach { r ->
        try {
            send(r)
        } catch (e: retrofit2.HttpException) {
            // сервер відхилив сам показ, повторна відправка нічого не змінить
            if (e.code() in 400..499) dao.deletePending(r.apartment, r.period) else throw e
        }
    }

    private suspend fun send(r: MeterReadingEntity) {
        api.submitReading(ReadingDto(r.apartment, r.period, r.dayKwh, r.nightKwh))
        dao.upsertReading(r.copy(synced = true))
    }

    override suspend fun submit(reading: MeterReading): Result<SubmitResult> {
        val entity = reading.toEntity().copy(synced = false)
        return apiCall { send(entity) }.fold(
            onSuccess = { Result.success(SubmitResult.SENT) },
            onFailure = { e ->
                if (e is AppError.Rejected) Result.failure(e)
                else {
                    dao.upsertReading(entity)
                    Result.success(SubmitResult.SAVED_OFFLINE)
                }
            },
        )
    }

    override suspend fun tariff(): Tariff {
        apiCall { api.tariff() }.onSuccess { cachedTariff = Tariff(it.day, it.night) }
        return cachedTariff
    }
}
