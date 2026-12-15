package ua.kpi.energyhousing

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import ua.kpi.energyhousing.data.db.EcoDimDatabase
import ua.kpi.energyhousing.data.remote.TariffRemoteSource
import ua.kpi.energyhousing.data.repository.EnergyParameterRepository
import ua.kpi.energyhousing.data.repository.HousingRepository
import ua.kpi.energyhousing.data.repository.ReadingRepository
import ua.kpi.energyhousing.data.repository.StatsSort
import ua.kpi.energyhousing.data.repository.TariffRepository
import ua.kpi.energyhousing.data.repository.TariffSource

/** Тести бази Room і репозиторіїв на in-memory базі (Robolectric). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomDaoTest {
    private lateinit var db: EcoDimDatabase
    private var now = 1_000_000L
    private val remote = TariffRemoteSource(delayMs = 0)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), EcoDimDatabase::class.java).allowMainThreadQueries().build()
    }
    @After fun tearDown() = db.close()

    private fun housing() = HousingRepository(db, TariffRepository(db, remote) { now })

    @Test fun insertAndObserveParameter() = runTest {
        val repo = EnergyParameterRepository(db) { now }
        repo.add(15230.0); now += 1000; repo.add(15872.5)
        val list = repo.parameters.first()
        assertEquals(2, list.size)
        assertEquals(15872.5, list.first().value, 0.0) // новіші зверху
    }

    @Test fun crudAndSearch() = runTest {
        housing().ensureSeeded()
        val repo = ReadingRepository(db)
        assertNull(repo.save(null, 42, "2026-11", 300.0))
        assertNotNull(repo.save(null, 42, "2026-11", 310.0))      // дублікат (квартира, місяць)
        assertNotNull(repo.save(null, 999, "2026-11", 310.0))     // немає квартири
        val found = repo.search("42").first()
        assertEquals(7, found.size)
        val r = found.first { it.month == "2026-11" }
        assertNull(repo.save(r, 42, "2026-11", 295.0))
        assertEquals(295.0, repo.search("2026-11").first().single().kwh, 0.0)
        repo.delete(r)
        assertTrue(repo.search("2026-11").first().isEmpty())
    }

    @Test fun cascadeDeleteAndRelation() = runTest {
        housing().ensureSeeded()
        val sections = db.housingDao().observeSectionsWithApartments().first()
        assertEquals(listOf(6, 6, 6), sections.map { it.apartments.size })
    }

    @Test fun aggregatedStatsFilterAndSort() = runTest {
        val repo = housing(); repo.ensureSeeded()
        val all = repo.stats(null, StatsSort.TOTAL, 4.32).first()
        assertEquals(18, all.size)
        assertTrue(all.zipWithNext().all { (a, b) -> a.totalKwh >= b.totalKwh })
        val b = repo.stats(2, StatsSort.EFFICIENT, 4.32).first()
        assertTrue(b.all { it.sectionName == "Секція B" })
        assertTrue(b.zipWithNext().all { (x, y) -> x.kwhPerM2 <= y.kwhPerM2 })
        assertEquals(all.first().totalKwh * 4.32, all.first().cost, 1e-6)
    }

    @Test fun tariffCacheAndOffline() = runTest {
        val t = TariffRepository(db, remote) { now }
        assertEquals(TariffSource.REMOTE, t.current().source)
        assertEquals(TariffSource.CACHE, t.current().source)       // свіжий кеш
        assertEquals(1, remote.calls)
        now += 2 * 60 * 60 * 1000L; remote.failNext = true
        assertEquals(TariffSource.CACHE_OFFLINE, t.current().source) // кеш застарів, мережа впала
    }
}
