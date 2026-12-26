package ua.kpi.ecodim.data.remote.demo

import com.google.gson.Gson
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import ua.kpi.ecodim.data.remote.dto.DeviceDto
import ua.kpi.ecodim.data.remote.dto.DeviceStateDto
import ua.kpi.ecodim.data.remote.dto.ErrorDto
import ua.kpi.ecodim.data.remote.dto.ReadingDto
import ua.kpi.ecodim.data.remote.dto.TariffDto
import ua.kpi.ecodim.domain.AppClock
import ua.kpi.ecodim.domain.now
import java.net.UnknownHostException
import java.time.YearMonth

/** Збої, які вмикаються в налаштуваннях, щоб показати реакцію застосунку. */
class DemoFaults {
    @Volatile var offline = false
    @Volatile var voltageDip = false
}

/** Стоїть перед усіма клієнтами: з вимкненим зв'язком запит падає так само, як без інтернету. */
class OfflineInterceptor(private val faults: DemoFaults) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        if (faults.offline) throw UnknownHostException(chain.request().url.host)
        return chain.proceed(chain.request())
    }
}

interface ServerStorage {
    fun load(): String?
    fun save(json: String)
}

private class ServerState(
    val installed: String? = null,
    val devices: Map<Int, DeviceStateDto>? = null,
    val readings: List<ReadingDto>? = null,
)

/**
 * Сервер диспетчерської всередині застосунку. Retrofit і OkHttp працюють із ним як зі справжнім:
 * запит і відповідь проходять увесь шлях HTTP, крім самої мережі. Для реального сервера
 * досить прибрати цей перехоплювач і вказати адресу в [ua.kpi.ecodim.data.remote.Network].
 */
class DemoServer(
    private val clock: AppClock,
    private val faults: DemoFaults,
    private val storage: ServerStorage,
    private val latencyMs: Long = 150,
) : Interceptor {
    private val gson = Gson()
    private val devices: MutableMap<Int, DeviceDto>
    private val submitted: MutableMap<Pair<Int, String>, ReadingDto>
    private val installed: YearMonth

    init {
        val saved = runCatching { gson.fromJson(storage.load(), ServerState::class.java) }.getOrNull()
        installed = saved?.installed?.let(YearMonth::parse) ?: YearMonth.from(clock.now())
        devices = ComplexSimulator.devices.associate { d ->
            val s = saved?.devices?.get(d.id)
            d.id to if (s == null) d else d.copy(isOn = s.isOn, level = s.level)
        }.toMutableMap()
        submitted = saved?.readings.orEmpty().associateBy { it.apartment to it.period }.toMutableMap()
    }

    /** Архів закінчується місяцем перед першим запуском, далі покази подають самі користувачі. */
    private val archive: List<ReadingDto> by lazy {
        ComplexSimulator.apartments.flatMap { a ->
            (13L downTo 1L).map { ComplexSimulator.reading(a, installed.minusMonths(it)) }
        }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        if (latencyMs > 0) Thread.sleep(latencyMs)
        return synchronized(this) { route(chain.request()) }
    }

    private fun route(request: Request): Response {
        val path = request.url.encodedPath.removePrefix("/api/")
        return when ("${request.method} ${path.substringBefore('/')}") {
            "GET telemetry" -> if (path.endsWith("history")) request.ok(history(request)) else request.ok(telemetry(clock.millis()))
            "GET sections" -> request.ok(ComplexSimulator.sections)
            "GET apartments" -> request.ok(ComplexSimulator.apartments)
            "GET readings" -> request.ok(archive + submitted.values)
            "POST readings" -> submit(request)
            "GET devices" -> request.ok(devices.values.toList())
            "PATCH devices" -> updateDevice(request, path.substringAfter('/').toIntOrNull())
            "GET tariff" -> request.ok(TariffDto(4.32, 2.16))
            else -> request.error(404, "Адресу не знайдено")
        }
    }

    private fun telemetry(at: Long) = ComplexSimulator.telemetry(at, devices.values.toList(), faults.voltageDip)

    private fun history(request: Request): List<Any> {
        val hours = request.url.queryParameter("hours")?.toLongOrNull()?.coerceIn(1, 48) ?: 24
        val now = clock.millis() / STEP * STEP
        return (hours * 3_600_000 / STEP downTo 1).map { ComplexSimulator.telemetry(now - it * STEP, devices.values.toList()) }
    }

    private fun submit(request: Request): Response {
        val body = request.json<ReadingDto>() ?: return request.error(400, "Порожній запит")
        val previous = (archive + submitted.values).filter { it.apartment == body.apartment && it.period < body.period }.maxByOrNull { it.period }
            ?: return request.error(404, "Квартиру ${body.apartment} не знайдено")
        if (body.dayKwh < previous.dayKwh || body.nightKwh < previous.nightKwh)
            return request.error(422, "Показ менший за попередній")
        submitted[body.apartment to body.period] = body
        save()
        return request.ok(body, 201)
    }

    private fun updateDevice(request: Request, id: Int?): Response {
        val device = devices[id] ?: return request.error(404, "Обладнання не знайдено")
        val state = request.json<DeviceStateDto>() ?: return request.error(400, "Порожній запит")
        if (device.priority == 1) return request.error(403, "Критичне обладнання керується лише на місці")
        if (state.level !in 0..100) return request.error(422, "Рівень має бути від 0 до 100 %")
        val updated = device.copy(isOn = state.isOn, level = state.level)
        devices[device.id] = updated
        save()
        return request.ok(updated)
    }

    private fun save() = storage.save(gson.toJson(ServerState(
        installed.toString(),
        devices.mapValues { DeviceStateDto(it.value.isOn, it.value.level) },
        submitted.values.toList(),
    )))

    private inline fun <reified T> Request.json(): T? =
        runCatching { gson.fromJson(Buffer().also { body?.writeTo(it) }.readUtf8(), T::class.java) }.getOrNull()

    private fun Request.ok(body: Any, code: Int = 200) = respond(code, gson.toJson(body))
    private fun Request.error(code: Int, message: String) = respond(code, gson.toJson(ErrorDto(message)))

    private fun Request.respond(code: Int, json: String): Response = Response.Builder()
        .request(this)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message(if (code < 400) "OK" else "Error")
        .body(json.toResponseBody("application/json; charset=utf-8".toMediaType()))
        .build()

    private companion object {
        const val STEP = 15 * 60_000L
    }
}
