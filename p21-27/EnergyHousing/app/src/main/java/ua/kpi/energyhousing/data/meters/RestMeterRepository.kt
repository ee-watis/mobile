package ua.kpi.energyhousing.data.meters

import ua.kpi.energyhousing.core.net.api.HousingApi
import ua.kpi.energyhousing.core.net.api.ReadingApi
import ua.kpi.energyhousing.core.net.dto.ReadingRequest
import ua.kpi.energyhousing.core.tariff.Apartment
import ua.kpi.energyhousing.core.tariff.MeterReading
import ua.kpi.energyhousing.core.tariff.MeterRepository
import kotlin.math.ceil

/** Робоча реалізація для ПР25: дані йдуть через Retrofit на той самий сервер-заглушку, що й у ПР10–ПР12. */
class RestMeterRepository(private val housing: () -> HousingApi, private val readings: () -> ReadingApi) : MeterRepository {
    override suspend fun apartments(): List<Apartment> = housing().sections().flatMap { s ->
        housing().apartments(s.id).take(3).mapNotNull { a ->
            a.meter?.let { Apartment(a.number, "${s.name}, ${a.areaM2.toInt()} м²", ceil(it.lastReading).toInt()) }
        }
    }

    override suspend fun send(reading: MeterReading) { readings().submit(ReadingRequest(reading.apartment, reading.value.toDouble())) }
}
