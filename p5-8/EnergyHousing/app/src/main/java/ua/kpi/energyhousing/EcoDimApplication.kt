package ua.kpi.energyhousing

import android.app.Application
import ua.kpi.energyhousing.data.db.EcoDimDatabase
import ua.kpi.energyhousing.data.remote.TariffRemoteSource
import ua.kpi.energyhousing.data.repository.EnergyParameterRepository
import ua.kpi.energyhousing.data.repository.HousingRepository
import ua.kpi.energyhousing.data.repository.ReadingRepository
import ua.kpi.energyhousing.data.repository.TariffRepository

/** Простий контейнер залежностей: одна база і репозиторії на весь застосунок. */
class AppContainer(app: Application) {
    val database: EcoDimDatabase by lazy { EcoDimDatabase.create(app) }
    val tariffRemote = TariffRemoteSource()
    val parameterRepository by lazy { EnergyParameterRepository(database) }
    val tariffRepository by lazy { TariffRepository(database, tariffRemote) }
    val readingRepository by lazy { ReadingRepository(database) }
    val housingRepository by lazy { HousingRepository(database, tariffRepository) }
}

/** Клас Application: створюється один раз при запуску й тримає AppContainer. */
class EcoDimApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
