package ua.kpi.energyhousing

import android.app.Application
import android.util.Log
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import ua.kpi.energyhousing.core.net.ApiClient
import ua.kpi.energyhousing.core.net.api.AuthApi
import ua.kpi.energyhousing.core.net.api.ComplexApi
import ua.kpi.energyhousing.core.net.api.DeviceApi
import ua.kpi.energyhousing.core.net.api.HousingApi
import ua.kpi.energyhousing.core.net.api.ReadingApi
import ua.kpi.energyhousing.core.net.error.ErrorEntry
import ua.kpi.energyhousing.core.net.error.ErrorLogger
import ua.kpi.energyhousing.core.net.error.ErrorLoggingInterceptor
import ua.kpi.energyhousing.core.net.error.FileErrorLogger
import ua.kpi.energyhousing.core.net.error.InMemoryErrorLogger
import ua.kpi.energyhousing.core.net.mock.MockEcoDimServer
import ua.kpi.energyhousing.data.auth.TokenStore
import ua.kpi.energyhousing.data.db.EcoDimDatabase
import ua.kpi.energyhousing.data.devices.BasicDeviceRepository
import ua.kpi.energyhousing.data.devices.DeviceRepository
import ua.kpi.energyhousing.data.devices.EnergyAuditRepository
import ua.kpi.energyhousing.data.devices.LocalDeviceDataSource
import ua.kpi.energyhousing.data.devices.RemoteDeviceDataSource
import ua.kpi.energyhousing.data.housing.HousingRestRepository
import ua.kpi.energyhousing.data.housing.OfflineHousingRepository
import ua.kpi.energyhousing.data.network.AndroidNetworkStatus
import ua.kpi.energyhousing.data.network.SimulatedNetwork
import ua.kpi.energyhousing.data.remote.TariffRemoteSource
import ua.kpi.energyhousing.data.repository.EnergyParameterRepository
import ua.kpi.energyhousing.data.repository.HousingRepository
import ua.kpi.energyhousing.data.repository.ReadingRepository
import ua.kpi.energyhousing.data.repository.TariffRepository
import ua.kpi.energyhousing.core.notify.MockPushServer
import ua.kpi.energyhousing.data.notify.EcoNotifier
import ua.kpi.energyhousing.data.notify.NotificationCenter
import ua.kpi.energyhousing.data.sensors.AndroidPhoneSensors
import ua.kpi.energyhousing.data.sensors.PhoneSensors
import ua.kpi.energyhousing.core.tariff.MeterRepository
import ua.kpi.energyhousing.data.files.RecordFileStore
import ua.kpi.energyhousing.data.media.MediaRepository
import ua.kpi.energyhousing.data.meters.RestMeterRepository
import ua.kpi.energyhousing.data.monitor.AndroidResourceSource
import ua.kpi.energyhousing.data.monitor.ResourceSource
import ua.kpi.energyhousing.data.pdf.ReportStore
import ua.kpi.energyhousing.data.settings.ThemeStore
import java.io.File

/**
 * Журнал, який дублює кожен запис у Logcat (Log.w) – так помилки видно і в UI, і в Android Studio.
 */
class LogcatErrorLogger(private val delegate: ErrorLogger = InMemoryErrorLogger()) : ErrorLogger by delegate {
    override fun log(entry: ErrorEntry) {
        runCatching { Log.w("EcoDimNet", entry.format()) }
        delegate.log(entry)
    }
}

/**
 * Простий контейнер залежностей (ручний DI): усі об'єкти створюються один раз
 * і передаються у ViewModel через фабрики. Порядок шарів:
 * сервер-заглушка → OkHttp/Retrofit → Data Source → Repository → ViewModel → UI.
 */
class AppContainer(private val app: Application) {
    // ---------- ПР8 ----------
    val database: EcoDimDatabase by lazy { EcoDimDatabase.create(app) }
    val tariffRemote = TariffRemoteSource()
    val parameterRepository by lazy { EnergyParameterRepository(database) }
    val tariffRepository by lazy { TariffRepository(database, tariffRemote) }
    val readingRepository by lazy { ReadingRepository(database) }
    val housingRepository by lazy { HousingRepository(database, tariffRepository) }

    // ---------- Мережа (ПР9–ПР12) ----------
    /** Сервер-заглушка, спільний для всіх екранів (один «бекенд» на застосунок). */
    val server = MockEcoDimServer()
    val network = SimulatedNetwork(AndroidNetworkStatus(app), server)

    /** Журнали помилок ПР12: у пам'яті + Logcat (середній) і у файлі (просунутий). */
    val errorJournal: ErrorLogger = LogcatErrorLogger()
    val fileErrorLogger = FileErrorLogger(File(app.filesDir, "logs/errors.log"))

    val apiClient = ApiClient(server, extraInterceptors = listOf(ErrorLoggingInterceptor({ errorJournal })))
    val complexApi: ComplexApi by lazy { apiClient.create() }
    val housingApi: HousingApi by lazy { apiClient.create() }
    val deviceApi: DeviceApi by lazy { apiClient.create() }
    val readingApi: ReadingApi by lazy { apiClient.create() }

    // ---------- ПР9: Repository + Data Source ----------
    val localDevices by lazy { LocalDeviceDataSource(database.deviceDao()) }
    val remoteDevices by lazy { RemoteDeviceDataSource(deviceApi) }
    val basicDeviceRepository by lazy { BasicDeviceRepository(localDevices) }
    val deviceRepository by lazy { DeviceRepository(localDevices, remoteDevices, network) }
    val auditRepository by lazy { EnergyAuditRepository(localDevices, remoteDevices, housingApi, network) }

    // ---------- ПР10: REST ----------
    val housingRestRepository by lazy { HousingRestRepository(housingApi) }
    val offlineHousingRepository by lazy { OfflineHousingRepository(housingApi, database.apiCacheDao(), network, apiClient.gson) }

    // ---------- ПР11: токени в DataStore + клієнти з AuthInterceptor ----------
    private val authDataStore by lazy { PreferenceDataStoreFactory.create { app.preferencesDataStoreFile("ecodim_auth") } }
    val tokenStoreMedium by lazy { TokenStore(authDataStore, "token_pr11_medium") }
    val tokenStoreAdvanced by lazy { TokenStore(authDataStore, "token_pr11_advanced") }
    val authApiMedium: AuthApi by lazy { ApiClient(server, tokenStoreMedium).create() }
    val authApiAdvanced: AuthApi by lazy { ApiClient(server, tokenStoreAdvanced).create() }
    /** Клієнт без токена – для демонстрації запиту до захищеного ресурсу «без авторизації». */
    val authApiAnonymous: AuthApi by lazy { apiClient.create() }

    // ---------- ПР17, ПР20: датчики телефону (з імітацією, якщо датчика немає) ----------
    val phoneSensors: PhoneSensors by lazy { AndroidPhoneSensors(app) }

    // ---------- ПР18: сповіщення ----------
    val notificationCenter = NotificationCenter()
    val notifier by lazy { EcoNotifier(app, notificationCenter) }
    /** Імітація сервера push-повідомлень ОСББ (аналог FCM). */
    val pushServer = MockPushServer()

    // ---------- ПР21–ПР27 ----------
    /** Годинник і джерело ресурсів – var, щоб тести могли підставити сталі значення. */
    var clock: () -> Long = System::currentTimeMillis
    var resourceSource: ResourceSource = AndroidResourceSource(app)
    val basicFiles by lazy { RecordFileStore(File(app.filesDir, "data/basic")) }
    /** Спільні файли середнього і просунутого рівнів ПР22 та звітів ПР24. */
    val recordFiles by lazy { RecordFileStore(File(app.filesDir, "data/main")) }
    private val mediaRepositories = mutableMapOf<String, MediaRepository>()
    fun media(scope: String) = mediaRepositories.getOrPut(scope) { MediaRepository(app, scope) { clock() } }
    val reports by lazy { ReportStore(app) { clock() } }
    var meterRepository: MeterRepository = RestMeterRepository({ housingApi }, { readingApi })
    val themeStore by lazy { ThemeStore(PreferenceDataStoreFactory.create { app.preferencesDataStoreFile("ecodim_ui") }) }
}

/** Клас Application: створюється один раз при запуску й тримає AppContainer. */
class EcoDimApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
