package ua.kpi.energyhousing

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import ua.kpi.energyhousing.core.analytics.AuditSort
import ua.kpi.energyhousing.core.analytics.Device
import ua.kpi.energyhousing.core.analytics.DeviceCategory
import ua.kpi.energyhousing.core.net.ApiClient
import ua.kpi.energyhousing.core.net.mock.Fault
import ua.kpi.energyhousing.core.net.mock.MockEcoDimServer
import ua.kpi.energyhousing.data.db.EcoDimDatabase
import ua.kpi.energyhousing.data.devices.DataOrigin
import ua.kpi.energyhousing.data.devices.DeviceRepository
import ua.kpi.energyhousing.data.devices.EnergyAuditRepository
import ua.kpi.energyhousing.data.devices.LocalDeviceDataSource
import ua.kpi.energyhousing.data.devices.RemoteDeviceDataSource
import ua.kpi.energyhousing.data.devices.SourceMode
import ua.kpi.energyhousing.data.housing.OfflineHousingRepository
import ua.kpi.energyhousing.data.network.NetworkStatus
import ua.kpi.energyhousing.core.net.error.RetryPolicy

/** Тести Repository ПР9–ПР10: Room у пам'яті + сервер-заглушка, мережа керується прапорцем. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class Pr912RepositoryTest {
    private lateinit var db: EcoDimDatabase
    private val server = MockEcoDimServer(latencyMs = 0)
    private val client = ApiClient(server)
    private var online = true
    private val network = object : NetworkStatus { override fun isOnline() = online }

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, EcoDimDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun tearDown() = db.close()

    private fun deviceRepo() = DeviceRepository(LocalDeviceDataSource(db.deviceDao()), RemoteDeviceDataSource(client.create()), network)

    @Test fun remoteModeSyncsToRoomAndAutoFallsBackOffline() = runBlocking {
        val repo = deviceRepo()
        val remote = repo.load(SourceMode.REMOTE, "")
        assertEquals(DataOrigin.REMOTE, remote.origin)
        assertEquals(12, remote.items.size)
        assertEquals(12, db.deviceDao().count())

        online = false
        server.offline = true
        val auto = repo.load(SourceMode.AUTO, "ліфт")
        assertEquals(DataOrigin.FALLBACK, auto.origin)
        assertEquals(3, auto.items.size)
    }

    @Test fun crudGoesToServerWhenOnlineAndStaysLocalWhenOffline() = runBlocking {
        val repo = deviceRepo()
        val synced = repo.add(Device(0, null, "Насос подачі", DeviceCategory.PUMPS, 4.0, 8.0, 2))
        assertTrue(synced.remoteId != null)
        repo.update(synced.copy(hoursPerDay = 10.0))
        assertEquals(10.0, client.create<ua.kpi.energyhousing.core.net.api.DeviceApi>().devices("Насос подачі").single().hoursPerDay, 0.0)

        online = false
        val local = repo.add(Device(0, null, "Датчик руху", DeviceCategory.LIGHTING, 0.1, 24.0, 1))
        assertNull(local.remoteId)
        repo.delete(synced)
        assertEquals(listOf("Датчик руху"), repo.load(SourceMode.LOCAL, "").items.map { it.name })
    }

    @Test fun auditUsesCacheAndAggregates() = runBlocking {
        val repo = EnergyAuditRepository(LocalDeviceDataSource(db.deviceDao()), RemoteDeviceDataSource(client.create()), client.create(), network)
        val first = repo.audit(null, AuditSort.COST)
        assertEquals(DataOrigin.REMOTE, first.origin)
        val requests = server.requestCount
        val filtered = repo.audit(DeviceCategory.LIGHTING, AuditSort.SAVING)
        assertEquals(DataOrigin.CACHE, filtered.origin)
        assertEquals(requests, server.requestCount) // фільтр не робить нових запитів
        assertTrue(filtered.report.usages.all { it.device.category == DeviceCategory.LIGHTING })
        assertEquals(first.report.totalMonthlyKwh, filtered.report.totalMonthlyKwh, 0.01)
    }

    @Test fun dashboardRetriesAndWorksOfflineFromRoomCache() = runBlocking {
        val repo = OfflineHousingRepository(client.create(), db.apiCacheDao(), network, retryPolicy = RetryPolicy(3, 5))
        val retries = mutableListOf<String>()
        repo.onRetry = { retries += it }
        server.enqueueFault(Fault.Http(503), times = 2)
        val online1 = repo.load()
        assertEquals(2, retries.size)
        assertEquals(3, online1.sections.size)
        assertEquals(7, online1.forecast.days.size)

        online = false
        val offline = repo.load()
        assertTrue(offline.offline)
        assertEquals(online1.forecast.totalConsumption, offline.forecast.totalConsumption, 0.01)
    }
}
