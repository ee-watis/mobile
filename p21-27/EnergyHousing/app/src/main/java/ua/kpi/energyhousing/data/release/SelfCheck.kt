package ua.kpi.energyhousing.data.release

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import ua.kpi.energyhousing.AppContainer
import ua.kpi.energyhousing.BuildConfig
import ua.kpi.energyhousing.core.files.CsvCodec
import ua.kpi.energyhousing.core.files.JsonCodec
import ua.kpi.energyhousing.core.files.SampleConsumption
import ua.kpi.energyhousing.core.net.dto.LoginRequest
import ua.kpi.energyhousing.core.pdf.ReportBuilder
import ua.kpi.energyhousing.core.tariff.BillingCalculator
import ua.kpi.energyhousing.data.media.MediaRepository
import ua.kpi.energyhousing.data.media.SampleMedia
import java.io.File
import java.security.MessageDigest

data class BuildFacts(
    val appId: String, val version: String, val variant: String, val minified: Boolean, val debuggable: Boolean,
    val certificate: String, val apkBytes: Long, val device: String,
)

data class CheckResult(val name: String, val ok: Boolean, val detail: String, val ms: Long)

/** Відомості про встановлений пакет: читаються із системи, а не з конфігурації збірки. */
object BuildInspector {
    @Suppress("DEPRECATION")
    fun facts(c: Context): BuildFacts {
        val pm = c.packageManager
        val certs = if (Build.VERSION.SDK_INT >= 28) pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
        else pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNATURES).signatures
        val sha = certs?.firstOrNull()?.toByteArray()?.let { b -> MessageDigest.getInstance("SHA-256").digest(b).joinToString(":") { "%02X".format(it) } } ?: "немає підпису"
        return BuildFacts(c.packageName, "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", "${BuildConfig.FLAVOR} / ${BuildConfig.BUILD_TYPE}",
            // Якщо R8 перейменував клас, його ім'я під час виконання відрізняється від імені у вихідному коді
            BuildFacts::class.java.name != "ua.kpi.energyhousing.data.release.BuildFacts", BuildConfig.DEBUG, sha,
            c.applicationInfo.sourceDir?.let { File(it).length() } ?: 0, "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    }
}

/**
 * Самоперевірка на пристрої. Після R8 найчастіше ламається те, що працює через рефлексію або згенерований код
 * (Gson, Retrofit, Room), тому кожна перевірка проходить реальний шлях цієї функції.
 */
class SelfCheck(private val context: Context, private val app: AppContainer) {
    private val data = SampleConsumption.generate(3, 1_766_570_400_000L)

    private val checks: List<Pair<String, suspend () -> String>> = listOf(
        "CSV: запис і читання" to { val r = CsvCodec.decode(CsvCodec.encode(data)); check(r.records.size == data.size && r.errors.isEmpty()); "${r.records.size} записів" },
        "JSON: Gson після обфускації" to { val r = JsonCodec.decode(JsonCodec.encode(data)); check(r.records.toSet() == data.toSet()) { "дані змінилися" }; "${r.records.size} записів" },
        "REST: Retrofit і DTO" to { val s = app.housingApi.sections(); check(s.isNotEmpty() && s.all { it.name.isNotBlank() }); "секцій: ${s.size}" },
        "Вхід: JWT-токен" to { val t = app.authApiAnonymous.login(LoginRequest("olena", "Eco2026!")).token; check(t.split('.').size == 3); "токен отримано" },
        "Room: база даних" to { val n = app.database.deviceDao().count(); "таблиця devices, рядків: $n" },
        "DataStore: тема" to { "режим: ${app.themeStore.settings.first().mode.title.lowercase()}" },
        "Фото, PDF і DOCX" to {
            val repo = MediaRepository(context, "selfcheck") { 0L }
            try {
                val r = repo.import(SampleMedia.photos().take(1) + SampleMedia.documents { data.last().time }, "0")
                check(r.added == 3) { r.rejected.joinToString() }
                val docx = repo.items.value.last()
                check(repo.docxText(docx).size == 5 && repo.thumbnail(repo.items.value.first()) != null) { "перегляд не працює" }
                "імпортовано файлів: ${r.added}"
            } finally { File(context.filesDir, "media/selfcheck").deleteRecursively() }
        },
        "PDF-звіт" to {
            val f = app.reports.create("selfcheck", ReportBuilder.styled(data))
            try { check(app.reports.page(f, 0, 200).width == 200); "сторінок: ${f.pages}" } finally { app.reports.delete(f) }
        },
        "Розрахунок рахунку" to { val b = BillingCalculator.bill(100, 50, false); check(b.amount.toPlainString() == "540.00") { "${b.amount}" }; "${b.amount} грн" },
    )
    val total get() = checks.size

    fun run(): Flow<CheckResult> = flow {
        for ((name, block) in checks) {
            val t = System.nanoTime()
            val (ok, text) = try { true to block() } catch (e: CancellationException) { throw e } catch (e: Throwable) { false to "${e.javaClass.simpleName}: ${e.message}" }
            emit(CheckResult(name, ok, text, (System.nanoTime() - t) / 1_000_000))
        }
    }.flowOn(Dispatchers.Default)
}
