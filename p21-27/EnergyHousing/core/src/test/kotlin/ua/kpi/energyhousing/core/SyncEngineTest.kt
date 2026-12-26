package ua.kpi.energyhousing.core

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.energyhousing.core.tariff.Apartment
import ua.kpi.energyhousing.core.tariff.MeterReading
import ua.kpi.energyhousing.core.tariff.MeterRepository
import ua.kpi.energyhousing.core.tariff.SyncEngine
import ua.kpi.energyhousing.core.tariff.SyncState
import java.io.IOException

/** ПР25: асинхронна логіка. runTest працює з віртуальним часом, тому паузи між спробами не сповільнюють тест. */
@OptIn(ExperimentalCoroutinesApi::class)
class SyncEngineTest {
    /** Фейк: для кожної квартири задано, скільки перших спроб завершаться помилкою. */
    private class FlakyRepo(val failures: Map<Int, Int>) : MeterRepository {
        val calls = mutableListOf<Int>()
        override suspend fun apartments() = emptyList<Apartment>()
        override suspend fun send(reading: MeterReading) {
            calls += reading.apartment
            if (calls.count { it == reading.apartment } <= (failures[reading.apartment] ?: 0)) throw IOException("немає зв'язку")
        }
    }
    private val queue = listOf(MeterReading(1, 10), MeterReading(2, 20))

    @Test fun `успіх з першої спроби без пауз`() = runTest {
        val last = SyncEngine(FlakyRepo(emptyMap())).sync(queue).toList().last()
        assertEquals(SyncState.Finished(queue, emptyList()), last)
        assertEquals(0, currentTime)
    }

    @Test fun `тимчасова помилка виправляється повтором з паузами 500 і 1000 мс`() = runTest {
        val repo = FlakyRepo(mapOf(1 to 2))
        val last = SyncEngine(repo).sync(queue).toList().last()
        assertEquals(SyncState.Finished(queue, emptyList()), last)
        assertEquals(listOf(1, 1, 1, 2), repo.calls)
        assertEquals(1_500, currentTime)
    }

    @Test fun `після трьох невдач запис лишається у черзі, інші надсилаються`() = runTest {
        val last = SyncEngine(FlakyRepo(mapOf(1 to 99))).sync(queue).toList().last() as SyncState.Finished
        assertEquals(listOf(queue[1]), last.sent); assertEquals(listOf(queue[0]), last.failed)
    }

    @Test fun `остаточна помилка не повторюється`() = runTest {
        val repo = FlakyRepo(mapOf(1 to 99))
        SyncEngine(repo, retryable = { false }).sync(queue).toList()
        assertEquals(listOf(1, 2), repo.calls)
    }

    @Test fun `порожня черга завершується одразу`() = runTest {
        assertEquals(listOf(SyncState.Finished(emptyList(), emptyList())), SyncEngine(FlakyRepo(emptyMap())).sync(emptyList()).toList())
    }

    @Test fun `скасування не вважається помилкою надсилання`() = runTest {
        val states = mutableListOf<SyncState>()
        val repo = object : MeterRepository {
            override suspend fun apartments() = emptyList<Apartment>()
            override suspend fun send(reading: MeterReading) = awaitCancellation()
        }
        val job = launch { SyncEngine(repo).sync(queue).collect { states += it } }
        runCurrent(); job.cancel(); runCurrent()
        assertTrue(states.none { it is SyncState.Finished }); assertEquals(1, states.size)
    }
}
