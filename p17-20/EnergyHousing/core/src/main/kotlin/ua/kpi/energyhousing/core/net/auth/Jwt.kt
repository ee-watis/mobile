package ua.kpi.energyhousing.core.net.auth

import com.google.gson.Gson
import com.google.gson.JsonObject
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Ролі користувачів ЖК, які кодуються в полі "role" токена (ПР11, просунутий рівень). */
enum class Role(val title: String) {
    RESIDENT("Мешканець"),
    ENGINEER("Інженер"),
    MANAGER("Керуючий ОСББ");

    companion object {
        fun parse(value: String?): Role? = entries.firstOrNull { it.name == value }
    }
}

/** Розібраний вміст (payload) JWT. */
data class JwtClaims(
    val subject: String,
    val name: String,
    val role: Role?,
    val apartment: Int?,
    val issuedAt: Long,
    val expiresAt: Long,
) {
    fun isExpired(nowSec: Long) = nowSec >= expiresAt
    fun secondsLeft(nowSec: Long) = (expiresAt - nowSec).coerceAtLeast(0)
}

/**
 * Мінімальна реалізація JWT (header.payload.signature) з підписом HMAC-SHA256.
 * Сервер-заглушка підписує токен секретом, а клієнт лише декодує payload, щоб
 * дізнатися роль і термін дії. Перевірку підпису робить тільки сервер.
 */
object Jwt {
    private val gson = Gson()

    fun sign(claims: JwtClaims, secret: String): String {
        val header = """{"alg":"HS256","typ":"JWT"}"""
        val payload = JsonObject().apply {
            addProperty("sub", claims.subject)
            addProperty("name", claims.name)
            addProperty("role", claims.role?.name)
            claims.apartment?.let { addProperty("apt", it) }
            addProperty("iat", claims.issuedAt)
            addProperty("exp", claims.expiresAt)
        }.toString()
        val unsigned = Base64Url.encode(header.toByteArray()) + "." + Base64Url.encode(payload.toByteArray())
        return unsigned + "." + Base64Url.encode(hmac(unsigned, secret))
    }

    /** Декодує payload без перевірки підпису (так робить клієнт). null – якщо формат зламаний. */
    fun decode(token: String): JwtClaims? = runCatching {
        val parts = token.split(".")
        require(parts.size == 3)
        val json = gson.fromJson(String(Base64Url.decode(parts[1])), JsonObject::class.java)
        JwtClaims(
            subject = json["sub"].asString,
            name = json["name"].asString,
            role = Role.parse(json["role"]?.takeIf { !it.isJsonNull }?.asString),
            apartment = json["apt"]?.takeIf { !it.isJsonNull }?.asInt,
            issuedAt = json["iat"].asLong,
            expiresAt = json["exp"].asLong,
        )
    }.getOrNull()

    /** Перевірка підпису (виконує сервер): чи токен не змінювали після видачі. */
    fun verify(token: String, secret: String): Boolean {
        val parts = token.split(".")
        if (parts.size != 3) return false
        val expected = Base64Url.encode(hmac(parts[0] + "." + parts[1], secret))
        return expected == parts[2]
    }

    /** Повертає три частини токена у читабельному вигляді (для екрана ПР11). */
    fun readableParts(token: String): Triple<String, String, String>? = runCatching {
        val p = token.split(".")
        Triple(String(Base64Url.decode(p[0])), String(Base64Url.decode(p[1])), p[2])
    }.getOrNull()

    /**
     * Демонстрація атаки: змінюємо роль у payload, не маючи секрету.
     * Підпис стає недійсним, і сервер має відхилити такий токен з кодом 401.
     */
    fun tamperRole(token: String, newRole: Role): String {
        val p = token.split(".")
        val json = gson.fromJson(String(Base64Url.decode(p[1])), JsonObject::class.java)
        json.addProperty("role", newRole.name)
        return p[0] + "." + Base64Url.encode(json.toString().toByteArray()) + "." + p[2]
    }

    private fun hmac(data: String, secret: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(), "HmacSHA256"))
        return mac.doFinal(data.toByteArray())
    }
}

/**
 * Base64URL без доповнення "=" (формат JWT). Власна реалізація, бо java.util.Base64
 * доступний на Android лише з API 26, а minSdk застосунку – 24.
 */
object Base64Url {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun encode(bytes: ByteArray): String {
        val sb = StringBuilder()
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else -1
            val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xFF else -1
            sb.append(ALPHABET[b0 shr 2])
            sb.append(ALPHABET[((b0 and 0x03) shl 4) or (if (b1 >= 0) b1 shr 4 else 0)])
            if (b1 >= 0) sb.append(ALPHABET[((b1 and 0x0F) shl 2) or (if (b2 >= 0) b2 shr 6 else 0)])
            if (b2 >= 0) sb.append(ALPHABET[b2 and 0x3F])
            i += 3
        }
        return sb.toString()
    }

    fun decode(text: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (c in text) {
            val v = ALPHABET.indexOf(c)
            require(v >= 0) { "Недопустимий символ Base64URL: $c" }
            buffer = (buffer shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }
}
