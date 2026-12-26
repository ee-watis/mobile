package ua.kpi.energyhousing

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import ua.kpi.energyhousing.core.monitor.CpuScope
import ua.kpi.energyhousing.core.monitor.ResourceSnapshot
import ua.kpi.energyhousing.core.tariff.Apartment
import ua.kpi.energyhousing.core.tariff.MeterReading
import ua.kpi.energyhousing.core.tariff.MeterRepository
import ua.kpi.energyhousing.data.monitor.ResourceSource
import java.io.IOException
import kotlin.math.sin

/** Фейк замість сервера: відповіді задає тест, а надіслані показання можна перевірити. */
class FakeMeterRepository(var offline: Boolean = false) : MeterRepository {
    val sent = mutableListOf<MeterReading>()
    override suspend fun apartments(): List<Apartment> {
        if (offline) throw IOException("тест: немає зв'язку")
        return listOf(Apartment(12, "Секція A, 54 м²", 8_240), Apartment(42, "Секція B, 71 м²", 9_115))
    }
    override suspend fun send(reading: MeterReading) { if (offline) throw IOException("тест: немає зв'язку"); sent += reading }
}

/** Сталі показники для тестів ПР26: реальні ресурси комп'ютера, де йде тест, дали б щоразу інший знімок. */
val fakeResources = ResourceSource { period ->
    flow {
        var i = 0
        while (true) {
            val gb = 1L shl 30
            emit(ResourceSnapshot(0, (38 + 26 * sin(i / 3.0) + if (i in 14..19) 24 else 0).toFloat(), CpuScope.PROCESS, 8, (5.1 * gb).toLong(), 8 * gb, 64, false, 31.5f,
                (240_000 + 200_000 * sin(i / 2.0)).toLong(), 38_000, 71 * gb, 128 * gb))
            i++; delay(period)
        }
    }
}
