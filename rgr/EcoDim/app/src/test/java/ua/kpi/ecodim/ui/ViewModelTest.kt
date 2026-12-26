package ua.kpi.ecodim.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ua.kpi.ecodim.MainDispatcherRule
import ua.kpi.ecodim.MemorySettings
import ua.kpi.ecodim.TestClock
import ua.kpi.ecodim.data.remote.AppError
import ua.kpi.ecodim.data.repository.ApartmentRepository
import ua.kpi.ecodim.data.repository.DeviceRepository
import ua.kpi.ecodim.data.repository.Forecast
import ua.kpi.ecodim.data.repository.ForecastSource
import ua.kpi.ecodim.data.repository.MonitoringRepository
import ua.kpi.ecodim.data.repository.SolarRepository
import ua.kpi.ecodim.data.repository.SubmitResult
import ua.kpi.ecodim.domain.Apartment
import ua.kpi.ecodim.domain.Device
import ua.kpi.ecodim.domain.DeviceCategory
import ua.kpi.ecodim.domain.DeviceChange
import ua.kpi.ecodim.domain.EnergyEvent
import ua.kpi.ecodim.domain.EventKind
import ua.kpi.ecodim.domain.KYIV
import ua.kpi.ecodim.domain.MeterReading
import ua.kpi.ecodim.domain.Section
import ua.kpi.ecodim.domain.Tariff
import ua.kpi.ecodim.domain.Telemetry
import ua.kpi.ecodim.domain.WeatherHour
import ua.kpi.ecodim.ui.apartments.ApartmentSort
import ua.kpi.ecodim.ui.apartments.ApartmentViewModel
import ua.kpi.ecodim.ui.apartments.ApartmentsViewModel
import ua.kpi.ecodim.ui.audit.AuditViewModel
import ua.kpi.ecodim.ui.audit.asText
import ua.kpi.ecodim.ui.devices.DevicesViewModel
import ua.kpi.ecodim.ui.overview.OverviewViewModel
import ua.kpi.ecodim.ui.solar.SolarDay
import ua.kpi.ecodim.ui.solar.SolarViewModel
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

private class FakeMonitoring : MonitoringRepository {
    override val latest = MutableStateFlow<Telemetry?>(null)
    var polls = 0
    var result: Result<Unit> = Result.success(Unit)
    override fun live(windowMs: Long) = flowOf(emptyList<Telemetry>())
    override fun lastDay() = flowOf(emptyList<Telemetry>())
    override fun events(limit: Int): Flow<List<EnergyEvent>> = flowOf(emptyList())
    override suspend fun poll(): Result<Unit> { polls++; return result }
    override suspend fun hourlyProfile() = List(24) { 50.0 }
    override suspend fun clearClosedEvents() = Unit
}

private class FakeApartments : ApartmentRepository {
    override val sections = MutableStateFlow(listOf(Section(1, "Секція А", 10, 100.0, 40.0, 9_000.0), Section(2, "Секція Б", 10, 100.0, 30.0, 6_000.0)))
    override val apartments = MutableStateFlow(listOf(Apartment(1, 1, 1, 50.0, 2), Apartment(2, 2, 1, 50.0, 2), Apartment(12, 2, 3, 50.0, 1)))
    override val readings = MutableStateFlow(listOf(
        MeterReading(1, YearMonth.of(2026, 10), 100.0, 50.0), MeterReading(1, YearMonth.of(2026, 11), 200.0, 80.0),
        MeterReading(2, YearMonth.of(2026, 10), 100.0, 50.0), MeterReading(2, YearMonth.of(2026, 11), 400.0, 150.0),
    ))
    var refreshResult: Result<Unit> = Result.success(Unit)
    var submitResult: Result<SubmitResult> = Result.success(SubmitResult.SENT)
    var gate: CompletableDeferred<Unit>? = null
    val submitted = mutableListOf<MeterReading>()
    override fun readings(apartment: Int) = readings.map { l -> l.filter { it.apartment == apartment } }
    override suspend fun refresh() = refreshResult
    override suspend fun submit(reading: MeterReading): Result<SubmitResult> {
        submitted += reading
        gate?.await()
        return submitResult
    }
    override suspend fun tariff() = Tariff(4.32, 2.16)
}

private class FakeDevices : DeviceRepository {
    val charger = Device(1, "Зарядна станція", DeviceCategory.CHARGING, 20.0, true, 100, true, 50, 3)
    override val devices = MutableStateFlow(listOf(charger))
    var fail = false
    override suspend fun refresh() = Result.success(Unit)
    override suspend fun apply(change: DeviceChange) = applyAll(listOf(change))
    override suspend fun applyAll(changes: List<DeviceChange>): Result<Unit> {
        if (fail) return Result.failure(AppError.NoConnection())
        devices.value = devices.value.map { d -> changes.firstOrNull { it.device.id == d.id }?.let { d.copy(isOn = it.isOn, level = it.level) } ?: d }
        return Result.success(Unit)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @get:Rule val main = MainDispatcherRule(dispatcher)

    private val clock = TestClock(LocalDateTime.of(2026, 12, 26, 12, 0))
    private val monitoring = FakeMonitoring()
    private val apartments = FakeApartments()
    private val devices = FakeDevices()
    private val settings = MemorySettings()

    private fun test(block: suspend TestScope.() -> Unit) = runTest(dispatcher) { block() }
    private fun TestScope.watch(flow: StateFlow<*>) { backgroundScope.launch { flow.collect {} }; runCurrent() }

    @Test
    fun `overview reports lost connection and recovers by itself`() = test {
        monitoring.latest.value = Telemetry(clock.now, 200.0, 0.0, 200.0, 50.0, 0.95)
        monitoring.result = Result.failure(AppError.NoConnection())
        val vm = OverviewViewModel(monitoring, settings, pollMs = 1_000)
        watch(vm.state)
        assertEquals("Немає зв'язку з сервером", vm.state.value.error)
        assertEquals(setOf(EventKind.VOLTAGE, EventKind.OVERLOAD), vm.state.value.problems)

        monitoring.result = Result.success(Unit)
        advanceTimeBy(1_001)
        assertNull(vm.state.value.error)
        assertEquals(2, monitoring.polls)
    }

    @Test
    fun `overview stops polling when nobody watches`() = test {
        val vm = OverviewViewModel(monitoring, settings, pollMs = 1_000)
        val job = launch { vm.state.collect {} }
        runCurrent()
        job.cancel()
        advanceTimeBy(5_000)
        val polls = monitoring.polls
        advanceTimeBy(10_000)
        assertEquals(polls, monitoring.polls)
    }

    @Test
    fun `apartment list is filtered and sorted`() = test {
        val vm = ApartmentsViewModel(apartments, clock)
        watch(vm.state)
        fun numbers() = vm.state.value.rows.map { it.apartment.number }
        assertEquals(listOf(1, 2, 12), numbers())
        vm.setFilter { copy(query = "1") }; runCurrent()
        assertEquals(listOf(1, 12), numbers())
        vm.setFilter { copy(query = "", section = 2) }; runCurrent()
        assertEquals(listOf(2, 12), numbers())
        vm.setFilter { copy(section = null, sort = ApartmentSort.USAGE) }; runCurrent()
        assertEquals(listOf(2, 1, 12), numbers())
        apartments.readings.value += MeterReading(1, YearMonth.of(2026, 12), 300.0, 100.0)
        vm.setFilter { copy(onlyMissing = true) }; runCurrent()
        assertEquals(listOf(2, 12), numbers())
        assertEquals(1, vm.state.value.submittedCount)
    }

    @Test
    fun `failed refresh keeps saved apartments`() = test {
        apartments.refreshResult = Result.failure(AppError.Timeout())
        val vm = ApartmentsViewModel(apartments, clock)
        watch(vm.state)
        assertEquals(3, vm.state.value.rows.size)
        assertEquals("Сервер не відповів вчасно", vm.state.value.error)
        assertFalse(vm.state.value.refreshing)
    }

    @Test
    fun `wrong reading never reaches the repository`() = test {
        val vm = ApartmentViewModel(1, apartments, clock)
        watch(vm.state)
        vm.edit(day = "150", night = ""); vm.submit(); runCurrent()
        assertNotNull(vm.state.value.form.dayError)
        assertEquals("Введіть показ", vm.state.value.form.nightError)
        vm.edit(day = "250"); runCurrent()
        assertNull(vm.state.value.form.dayError)
        assertTrue(apartments.submitted.isEmpty())
    }

    @Test
    fun `suspicious reading is sent only after confirmation and only once`() = test {
        val vm = ApartmentViewModel(1, apartments, clock)
        watch(vm.state)
        apartments.gate = CompletableDeferred()
        vm.edit(day = "900", night = "100"); runCurrent()
        vm.submit(); runCurrent()
        assertNotNull(vm.state.value.form.confirm)
        assertTrue(apartments.submitted.isEmpty())

        vm.confirm(); runCurrent()
        vm.submit(); runCurrent()
        assertEquals(1, apartments.submitted.size)
        apartments.gate!!.complete(Unit); runCurrent()
        assertEquals("Покази прийнято", vm.state.value.form.message)
        assertEquals("", vm.state.value.form.day)
    }

    @Test
    fun `rejected reading keeps typed values`() = test {
        apartments.submitResult = Result.failure(AppError.Rejected("Показ менший за попередній"))
        val vm = ApartmentViewModel(1, apartments, clock)
        watch(vm.state)
        vm.edit(day = "260", night = "95"); runCurrent()
        vm.submit(); runCurrent()
        assertEquals("260", vm.state.value.form.day)
        assertEquals("Показ менший за попередній", vm.state.value.form.message)
    }

    @Test
    fun `peak plan is built from current load and applied`() = test {
        monitoring.latest.value = Telemetry(clock.now, 184.0, 0.0, 230.0, 50.0, 0.95)
        val vm = DevicesViewModel(devices, monitoring, settings)
        watch(vm.state)
        vm.makePlan(); runCurrent()
        // (184 − 180 + 3 % від 180) / 20 кВт = 47 %
        assertEquals(53, vm.state.value.plan!!.changes.single().level)
        vm.applyPlan(); runCurrent()
        assertNull(vm.state.value.plan)
        assertEquals(53, vm.state.value.devices.single().level)
    }

    @Test
    fun `device error is shown and level is limited`() = test {
        val vm = DevicesViewModel(devices, monitoring, settings)
        watch(vm.state)
        vm.change(devices.charger, level = 10); runCurrent()
        assertEquals(50, vm.state.value.devices.single().level)
        devices.fail = true
        vm.change(devices.charger, isOn = false); runCurrent()
        assertEquals("Немає зв'язку з сервером", vm.state.value.error)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun `solar plan is built for the chosen day`() = test {
        val asked = mutableListOf<LocalDate>()
        val solar = object : SolarRepository {
            override suspend fun forecast(date: LocalDate): Forecast {
                asked += date
                val start = date.atStartOfDay(KYIV).toInstant().toEpochMilli()
                return Forecast((0..23).map { WeatherHour(start + it * 3_600_000L, 5.0, 0.0, if (it in 10..14) 300.0 else 0.0) }, ForecastSource.ONLINE, start)
            }
        }
        val vm = SolarViewModel(solar, apartments, monitoring, clock)
        runCurrent()
        vm.load(SolarDay.TOMORROW); runCurrent()
        assertEquals(listOf(LocalDate.of(2026, 12, 26), LocalDate.of(2026, 12, 27)), asked)
        assertEquals(70.0, vm.state.value.kwp, 1e-9)
        assertTrue(vm.state.value.plan!!.generatedKwh > 0)
        assertFalse(vm.state.value.loading)
    }

    @Test
    fun `audit report is available as text`() = test {
        val vm = AuditViewModel(apartments, devices)
        watch(vm.state)
        val text = vm.state.value.report!!.asText()
        assertTrue(text.contains("Секція А: клас D"))
        assertTrue(text.contains("Зарядка електромобілів уночі"))
    }
}
