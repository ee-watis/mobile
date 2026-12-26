package ua.kpi.energyhousing.core.net.mock

import com.google.gson.Gson
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import ua.kpi.energyhousing.core.housing.SampleData
import ua.kpi.energyhousing.core.net.DemoClock
import ua.kpi.energyhousing.core.net.auth.Jwt
import ua.kpi.energyhousing.core.net.auth.JwtClaims
import ua.kpi.energyhousing.core.net.auth.Role
import ua.kpi.energyhousing.core.net.dto.AdminReportDto
import ua.kpi.energyhousing.core.net.dto.ApartmentDto
import ua.kpi.energyhousing.core.net.dto.ApartmentShortDto
import ua.kpi.energyhousing.core.net.dto.ComplexInfoDto
import ua.kpi.energyhousing.core.net.dto.DeviceDto
import ua.kpi.energyhousing.core.net.dto.DeviceRequest
import ua.kpi.energyhousing.core.net.dto.ErrorBodyDto
import ua.kpi.energyhousing.core.net.dto.LoginRequest
import ua.kpi.energyhousing.core.net.dto.LoginResponse
import ua.kpi.energyhousing.core.net.dto.MeterDto
import ua.kpi.energyhousing.core.net.dto.MonthlyDto
import ua.kpi.energyhousing.core.net.dto.ProfileDto
import ua.kpi.energyhousing.core.net.dto.ReadingAck
import ua.kpi.energyhousing.core.net.dto.ReadingRequest
import ua.kpi.energyhousing.core.net.dto.SectionDto
import ua.kpi.energyhousing.core.net.dto.TariffDto
import ua.kpi.energyhousing.core.net.dto.WeatherDayDto
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt
import kotlin.random.Random

/** Тестовий користувач сервера-заглушки (mocked user). */
data class MockUser(val username: String, val password: String, val name: String, val role: Role, val apartment: Int?)

/** Тестові облікові записи (mocked users) з різними ролями – спільні для сервера і базового рівня ПР11. */
object MockUsers {
    val all = listOf(
        MockUser("olena", "Eco2026!", "Олена Коваль", Role.RESIDENT, 42),
        MockUser("taras", "Tech2026!", "Тарас Бондар", Role.ENGINEER, null),
        MockUser("admin", "Admin2026!", "Ірина Мельник", Role.MANAGER, null),
    )

    fun find(username: String, password: String) =
        all.firstOrNull { it.username.equals(username.trim(), ignoreCase = true) && it.password == password }
}

/** Запис журналу запитів сервера: що прийшло і з яким кодом відповіли. */
data class ServerLogEntry(val method: String, val path: String, val code: Int, val withToken: Boolean)

/** Збої, які можна «замовити» серверу, щоб перевірити обробку помилок у клієнті (ПР10, ПР12). */
sealed class Fault {
    data class Http(val code: Int, val message: String = "") : Fault()
    data object Timeout : Fault()
    data object Disconnect : Fault()
    data object MalformedJson : Fault()
}

/**
 * Сервер-заглушка REST API житлового комплексу «ЕкоДім».
 *
 * Чому так: реального бекенду немає, а методичка пропонує локальний сервер на 10.0.2.2.
 * Щоб застосунок і тести працювали без зовнішніх сервісів, сервер реалізовано як
 * останній Interceptor у ланцюжку OkHttp: Retrofit формує справжній HTTP-запит,
 * OkHttp проводить його через усі перехоплювачі (авторизація, журнал), а цей клас
 * повертає справжню HTTP-відповідь з JSON-тілом і кодом статусу. Для Retrofit і Gson
 * немає різниці, чи відповідь прийшла з мережі, чи звідси, тож перейти на справжній
 * сервер можна, просто прибравши цей Interceptor і змінивши BASE_URL.
 */
class MockEcoDimServer(
    @Volatile var latencyMs: Long = 350,
    private val tokenTtlSec: Long = 15 * 60,
) : Interceptor {

    private val gson = Gson()
    private val json = "application/json; charset=utf-8".toMediaType()

    /** Імітація відсутності мережі: запит падає з UnknownHostException, як у реальному житті. */
    @Volatile var offline = false

    private val faults = ArrayDeque<Fault>()
    val log = CopyOnWriteArrayList<ServerLogEntry>()
    val requestCount: Int get() = log.size

    /** Ставить у чергу збої: наступні [times] запитів завершаться [fault]. */
    fun enqueueFault(fault: Fault, times: Int = 1) = synchronized(faults) { repeat(times) { faults.addLast(fault) } }
    fun clearFaults() = synchronized(faults) { faults.clear() }

    // ----------------- «База даних» сервера -----------------

    val users = MockUsers.all

    private val nextDeviceId = AtomicLong(100)
    private val devices = CopyOnWriteArrayList(
        listOf(
            DeviceDto(1, "Ліфт пасажирський A-1", "Ліфти", 7.5, 6.0, 1),
            DeviceDto(2, "Освітлення під'їзду A", "Освітлення", 1.2, 12.0, 1),
            DeviceDto(3, "Насос ГВП A", "Насоси", 2.2, 18.0, 1),
            DeviceDto(4, "ІТП секції A", "ІТП", 3.0, 24.0, 1),
            DeviceDto(5, "Ліфт вантажний B-2", "Ліфти", 11.0, 5.0, 2),
            DeviceDto(6, "Освітлення паркінгу", "Освітлення", 4.8, 14.0, 2),
            DeviceDto(7, "Вентиляція паркінгу", "Вентиляція", 5.5, 10.0, 2),
            DeviceDto(8, "Насос холодної води B", "Насоси", 3.0, 16.0, 2),
            DeviceDto(9, "Ліфт пасажирський C-1", "Ліфти", 7.5, 6.0, 3),
            DeviceDto(10, "Освітлення прибудинкової території", "Освітлення", 2.4, 11.0, 3),
            DeviceDto(11, "Рекуператор секції C", "Вентиляція", 1.8, 24.0, 3),
            DeviceDto(12, "ІТП секції C", "ІТП", 2.6, 24.0, 3),
        )
    )

    /** Квартири з вкладеними лічильниками і місячним споживанням (дані з SampleData). */
    private val apartments: Map<Int, ApartmentDto> by lazy {
        SampleData.apartments.associate { a ->
            val monthly = SampleData.readings.filter { it.apartment == a.number }.map { MonthlyDto(it.month, it.kwh) }
            val total = 8_000 + (a.number * 137) % 2_000 + monthly.sumOf { it.kwh }
            a.number to ApartmentDto(
                number = a.number,
                sectionId = a.sectionId,
                areaM2 = a.areaM2,
                residents = a.residents,
                meter = MeterDto("NIK-2303-%05d".format(a.number * 311), if (a.number % 2 == 0) "двозонний" else "однозонний", round1(total)),
                monthly = monthly,
            )
        }
    }
    private val lastReadings = HashMap<Int, Double>()
    private val submittedThisMonth = HashSet<Int>()

    // ----------------- Обробка запиту -----------------

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (offline) throw UnknownHostException("Unable to resolve host \"${request.url.host}\"")
        if (latencyMs > 0) Thread.sleep(latencyMs)

        val path = request.url.encodedPath
        val withToken = request.header("Authorization") != null
        val response = when (val fault = synchronized(faults) { faults.removeFirstOrNull() }) {
            is Fault.Timeout -> { log += ServerLogEntry(request.method, path, 0, withToken); throw SocketTimeoutException("timeout") }
            is Fault.Disconnect -> { log += ServerLogEntry(request.method, path, 0, withToken); throw IOException("Connection reset by peer") }
            is Fault.MalformedJson -> respond(request, 200, """{"name": "ЕкоДім", "sections": """")
            is Fault.Http -> error(request, fault.code, fault.message.ifBlank { defaultMessage(fault.code) })
            null -> route(request, path)
        }
        log += ServerLogEntry(request.method, path, response.code, withToken)
        return response
    }

    private fun route(req: Request, path: String): Response {
        val seg = path.trim('/').split('/')
        return when {
            req.method == "GET" && path == "/api/complex" -> ok(req, complexInfo())
            req.method == "GET" && path == "/api/sections" ->
                ok(req, SampleData.sections.map { SectionDto(it.id, it.name, it.floors, it.solarKwp) })
            req.method == "GET" && seg.size == 4 && seg[1] == "sections" && seg[3] == "apartments" -> {
                val id = seg[2].toIntOrNull()
                if (SampleData.sections.none { it.id == id }) error(req, 404, "Секцію $id не знайдено")
                else ok(req, apartments.values.filter { it.sectionId == id }.sortedBy { it.number })
            }
            req.method == "GET" && path == "/api/tariff" -> ok(req, TariffDto(4.32, 2.16, 0.3, "2026-06-01"))
            req.method == "GET" && path == "/api/forecast" -> {
                val days = req.url.queryParameter("days")?.toIntOrNull() ?: 7
                if (days !in 1..14) error(req, 400, "Параметр days має бути від 1 до 14") else ok(req, forecast(days))
            }
            path.startsWith("/api/devices") -> devicesRoute(req, seg)
            req.method == "POST" && path == "/api/auth/login" -> login(req)
            path.startsWith("/api/secure") || path.startsWith("/api/admin") -> secured(req, path)
            req.method == "POST" && path == "/api/readings" -> submitReading(req)
            else -> error(req, 404, "Ресурс $path не знайдено")
        }
    }

    private fun devicesRoute(req: Request, seg: List<String>): Response {
        val id = seg.getOrNull(2)?.toLongOrNull()
        return when (req.method) {
            "GET" -> {
                val q = req.url.queryParameter("q")?.trim().orEmpty()
                ok(req, devices.filter { q.isEmpty() || it.name.contains(q, true) || it.category.contains(q, true) })
            }
            "POST" -> {
                val body = bodyAs<DeviceRequest>(req) ?: return error(req, 400, "Порожнє тіло запиту")
                validateDevice(body)?.let { return error(req, 400, it) }
                val dto = DeviceDto(nextDeviceId.incrementAndGet(), body.name, body.category, body.powerKw, body.hoursPerDay, body.sectionId)
                devices += dto
                respond(req, 201, gson.toJson(dto))
            }
            "PUT" -> {
                val body = bodyAs<DeviceRequest>(req) ?: return error(req, 400, "Порожнє тіло запиту")
                val index = devices.indexOfFirst { it.id == id }
                if (index < 0) return error(req, 404, "Обладнання #$id не знайдено")
                validateDevice(body)?.let { return error(req, 400, it) }
                val dto = DeviceDto(id!!, body.name, body.category, body.powerKw, body.hoursPerDay, body.sectionId)
                devices[index] = dto
                ok(req, dto)
            }
            "DELETE" -> if (devices.removeIf { it.id == id }) respond(req, 204, "") else error(req, 404, "Обладнання #$id не знайдено")
            else -> error(req, 405, "Метод не підтримується")
        }
    }

    private fun validateDevice(b: DeviceRequest): String? = when {
        b.name.isBlank() -> "Назва обов'язкова"
        b.powerKw <= 0 || b.powerKw > 500 -> "Потужність має бути 0–500 кВт"
        b.hoursPerDay < 0 || b.hoursPerDay > 24 -> "Години роботи: 0–24"
        else -> null
    }

    private fun login(req: Request): Response {
        val body = bodyAs<LoginRequest>(req)
        if (body == null || body.username.isBlank() || body.password.isBlank()) return error(req, 400, "Логін і пароль обов'язкові")
        val user = MockUsers.find(body.username, body.password)
            ?: return error(req, 401, "Невірний логін або пароль")
        val now = DemoClock.nowSec()
        val token = Jwt.sign(JwtClaims(user.username, user.name, user.role, user.apartment, now, now + tokenTtlSec), SECRET)
        return ok(req, LoginResponse(token, tokenTtlSec, user.role.name, user.name))
    }

    /**
     * Захищені ресурси: сервер перевіряє заголовок Authorization, підпис і термін дії токена,
     * а для /api/admin – ще й роль. 401 означає «хто ти?», 403 – «знаю, але не можна».
     */
    private fun secured(req: Request, path: String): Response {
        val header = req.header("Authorization") ?: return error(req, 401, "Потрібна авторизація: токен відсутній")
        val token = header.removePrefix("Bearer ").trim()
        if (!Jwt.verify(token, SECRET)) return error(req, 401, "Недійсний токен: підпис не збігається")
        val claims = Jwt.decode(token) ?: return error(req, 401, "Недійсний токен")
        if (claims.isExpired(DemoClock.nowSec())) return error(req, 401, "Термін дії токена минув")
        val role = claims.role ?: return error(req, 403, "Роль не визначена")
        return when (path) {
            "/api/secure/profile" -> ok(req, ProfileDto(claims.subject, claims.name, role.name, claims.apartment))
            "/api/secure/my-apartment" -> {
                val apt = claims.apartment?.let { apartments[it] } ?: return error(req, 404, "За обліковим записом не закріплено квартиру")
                ok(req, apt)
            }
            "/api/secure/devices" ->
                if (role == Role.RESIDENT) error(req, 403, "Доступ до обладнання мають інженер і керуючий") else ok(req, devices.toList())
            "/api/admin/report" -> if (role != Role.MANAGER) error(req, 403, "Звіт доступний лише керуючому ОСББ") else ok(req, adminReport())
            else -> error(req, 404, "Ресурс $path не знайдено")
        }
    }

    private fun submitReading(req: Request): Response {
        val body = bodyAs<ReadingRequest>(req) ?: return error(req, 400, "Порожнє тіло запиту")
        val apt = apartments[body.apartment] ?: return error(req, 404, "Квартиру №${body.apartment} не знайдено")
        val previous = lastReadings[body.apartment] ?: apt.meter!!.lastReading
        return when {
            body.apartment in submittedThisMonth -> error(req, 409, "Показання за листопад для кв. ${body.apartment} вже подано")
            body.value <= previous -> error(req, 422, "Показання ${body.value} менше за попереднє ($previous)")
            body.value - previous > 5_000 -> error(req, 422, "Завелика різниця: ${round1(body.value - previous)} кВт·год за місяць")
            else -> {
                lastReadings[body.apartment] = body.value
                submittedThisMonth += body.apartment
                ok(req, ReadingAck(body.apartment, previous, body.value, round1(body.value - previous), "2026-11-26T10:00"))
            }
        }
    }

    // ----------------- Дані -----------------

    private fun complexInfo() = ComplexInfoDto(
        name = "ЖК «ЕкоДім»",
        address = "м. Київ, вул. Сонячна, 11",
        sections = SampleData.sections.size,
        apartments = SampleData.apartments.size,
        energyClass = "B",
        solarKwp = SampleData.sections.sumOf { it.solarKwp },
        updatedAt = "2026-11-26T09:00",
    )

    /** Детермінований прогноз погоди (фіксований seed), щоб скріншоти й тести були стабільні. */
    private fun forecast(days: Int): List<WeatherDayDto> {
        val rnd = Random(1127)
        val dates = listOf("27.11", "28.11", "29.11", "30.11", "01.12", "02.12", "03.12", "04.12", "05.12", "06.12", "07.12", "08.12", "09.12", "10.12")
        return (0 until days).map { i -> WeatherDayDto(dates[i], round1(4.0 - i * 0.6 + rnd.nextDouble(-2.5, 2.5)), rnd.nextInt(10, 95)) }
    }

    private fun adminReport(): AdminReportDto {
        val totals = apartments.values.map { ApartmentShortDto(it.number, round1(it.monthly.orEmpty().sumOf { m -> m.kwh })) }
        return AdminReportDto(
            totalKwh = round1(totals.sumOf { it.kwh }),
            apartments = totals.size,
            avgKwh = round1(totals.sumOf { it.kwh } / totals.size),
            topConsumers = totals.sortedByDescending { it.kwh }.take(3),
        )
    }

    // ----------------- Допоміжне -----------------

    private inline fun <reified T> bodyAs(req: Request): T? = runCatching {
        val buffer = Buffer().also { req.body?.writeTo(it) }
        gson.fromJson(buffer.readUtf8(), T::class.java)
    }.getOrNull()

    private fun ok(req: Request, body: Any) = respond(req, 200, gson.toJson(body))

    private fun error(req: Request, code: Int, message: String) =
        respond(req, code, gson.toJson(ErrorBodyDto(codeName(code), message)))

    private fun respond(req: Request, code: Int, body: String): Response = Response.Builder()
        .request(req)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message(codeName(code))
        .header("Content-Type", "application/json")
        .body(body.toResponseBody(json))
        .build()

    companion object {
        /** Секрет підпису JWT. Відомий тільки серверу; клієнт його не використовує. */
        private const val SECRET = "ecodim-demo-secret-2026"

        fun round1(v: Double) = (v * 10).roundToInt() / 10.0

        fun codeName(code: Int) = when (code) {
            200 -> "OK"; 201 -> "Created"; 204 -> "No Content"
            400 -> "Bad Request"; 401 -> "Unauthorized"; 403 -> "Forbidden"; 404 -> "Not Found"
            405 -> "Method Not Allowed"; 409 -> "Conflict"; 422 -> "Unprocessable Entity"; 429 -> "Too Many Requests"
            500 -> "Internal Server Error"; 502 -> "Bad Gateway"; 503 -> "Service Unavailable"; 504 -> "Gateway Timeout"
            else -> "HTTP $code"
        }

        fun defaultMessage(code: Int) = when (code) {
            429 -> "Забагато запитів, спробуйте пізніше"
            500 -> "Внутрішня помилка сервера"
            502 -> "Шлюз отримав некоректну відповідь"
            503 -> "Сервіс тимчасово недоступний"
            504 -> "Шлюз не дочекався відповіді"
            else -> codeName(code)
        }
    }
}
