package com.pocketbuddy.android.services

import android.os.Build
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.pocketbuddy.android.BuildConfig
import com.pocketbuddy.android.domain.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

data class AuthUserProfile(
    val id: String,
    val email: String,
    val displayName: String,
    val baseCurrency: String,
    val cycleStartDay: Int
)

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val accessTokenExpiresAtMillis: Long,
    val refreshTokenExpiresAtMillis: Long,
    val user: AuthUserProfile
) {
    fun isAccessTokenExpired(nowMillis: Long = System.currentTimeMillis(), leewayMillis: Long = 120_000L): Boolean {
        return accessTokenExpiresAtMillis <= (nowMillis + leewayMillis)
    }

    fun isRefreshTokenExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return refreshTokenExpiresAtMillis <= nowMillis
    }
}

class AuthApiException(
    val statusCode: Int,
    override val message: String
) : Exception(message)

/**
 * Lightweight zero-dependency-bloat HTTP client for PocketBuddy.Api (/api/auth).
 * Uses standard HttpURLConnection + Gson with Render free-tier cold-start resilient timeouts.
 */
object AuthApiService {

    private val gson = Gson()
    private const val CONNECT_TIMEOUT_MS = 25_000
    private const val READ_TIMEOUT_MS = 25_000

    private val baseUrl: String
        get() = BuildConfig.API_BASE_URL.trimEnd('/')

    fun currentDeviceName(): String {
        val manufacturer = runCatching { Build.MANUFACTURER }.getOrNull().orEmpty().trim()
        val model = runCatching { Build.MODEL }.getOrNull().orEmpty().trim()
        val combined = when {
            manufacturer.isNotEmpty() && model.startsWith(manufacturer, ignoreCase = true) -> model
            manufacturer.isNotEmpty() && model.isNotEmpty() -> "$manufacturer $model"
            model.isNotEmpty() -> model
            else -> "Android Device"
        }
        return combined.take(120)
    }

    suspend fun register(
        email: String,
        password: String,
        displayName: String?,
        baseCurrency: String = "VND",
        cycleStartDay: Int = 1,
        deviceName: String = currentDeviceName()
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = mapOf(
                "email" to email.trim(),
                "password" to password,
                "displayName" to displayName?.trim()?.takeIf { it.isNotEmpty() },
                "baseCurrency" to baseCurrency.uppercase(),
                "cycleStartDay" to cycleStartDay.coerceIn(1, 28),
                "deviceName" to deviceName
            )
            val (code, body) = sendJsonRequest("POST", "$baseUrl/api/auth/register", payload)
            if (code !in 200..299) {
                throw AuthApiException(code, extractProblemErrorMessage(code, body))
            }
            parseAuthResponseJson(body) ?: throw AuthApiException(code, "Unexpected empty auth response")
        }
    }

    suspend fun login(
        email: String,
        password: String,
        deviceName: String = currentDeviceName()
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = mapOf(
                "email" to email.trim(),
                "password" to password,
                "deviceName" to deviceName
            )
            val (code, body) = sendJsonRequest("POST", "$baseUrl/api/auth/login", payload)
            if (code !in 200..299) {
                throw AuthApiException(code, extractProblemErrorMessage(code, body))
            }
            parseAuthResponseJson(body) ?: throw AuthApiException(code, "Unexpected empty auth response")
        }
    }

    suspend fun loginWithGoogle(
        idToken: String,
        deviceName: String = currentDeviceName()
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = mapOf(
                "idToken" to idToken,
                "deviceName" to deviceName
            )
            val (code, body) = sendJsonRequest("POST", "$baseUrl/api/auth/google", payload)
            if (code !in 200..299) {
                throw AuthApiException(code, extractProblemErrorMessage(code, body))
            }
            parseAuthResponseJson(body) ?: throw AuthApiException(code, "Unexpected empty auth response")
        }
    }

    suspend fun loginWithFacebook(
        accessToken: String,
        deviceName: String = currentDeviceName()
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = mapOf(
                "accessToken" to accessToken,
                "deviceName" to deviceName
            )
            val (code, body) = sendJsonRequest("POST", "$baseUrl/api/auth/facebook", payload)
            if (code !in 200..299) {
                throw AuthApiException(code, extractProblemErrorMessage(code, body))
            }
            parseAuthResponseJson(body) ?: throw AuthApiException(code, "Unexpected empty auth response")
        }
    }

    suspend fun refresh(
        refreshToken: String,
        deviceName: String = currentDeviceName()
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = mapOf(
                "refreshToken" to refreshToken,
                "deviceName" to deviceName
            )
            val (code, body) = sendJsonRequest("POST", "$baseUrl/api/auth/refresh", payload)
            if (code !in 200..299) {
                throw AuthApiException(code, extractProblemErrorMessage(code, body))
            }
            parseAuthResponseJson(body) ?: throw AuthApiException(code, "Unexpected empty auth response")
        }
    }

    suspend fun logout(
        accessToken: String,
        refreshToken: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = mapOf("refreshToken" to refreshToken)
            val (code, body) = sendJsonRequest(
                method = "POST",
                urlString = "$baseUrl/api/auth/logout",
                payload = payload,
                bearerToken = accessToken
            )
            if (code !in 200..299 && code != 401) {
                throw AuthApiException(code, extractProblemErrorMessage(code, body))
            }
        }
    }

    suspend fun fetchMe(accessToken: String): Result<AuthUserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val (code, body) = sendJsonRequest(
                method = "GET",
                urlString = "$baseUrl/api/auth/me",
                payload = null,
                bearerToken = accessToken
            )
            if (code !in 200..299) {
                throw AuthApiException(code, extractProblemErrorMessage(code, body))
            }
            parseUserProfileJson(body) ?: throw AuthApiException(code, "Unexpected empty profile response")
        }
    }

    fun localizeError(throwable: Throwable, lang: AppLanguage): String {
        return when (throwable) {
            is AuthApiException -> {
                val raw = throwable.message
                when (throwable.statusCode) {
                    409 -> lang.tr(
                        "Email này đã được đăng ký. Hãy chuyển sang Đăng nhập.",
                        "An account with this email already exists. Try signing in."
                    )
                    401 -> {
                        if (raw.contains("external", ignoreCase = true) || raw.contains("token", ignoreCase = true)) {
                            lang.tr(
                                "Xác thực đăng nhập thất bại (token không hợp lệ hoặc sai cấu hình App ID/Secret).",
                                "External sign-in failed (invalid token or App ID/Secret mismatch)."
                            )
                        } else {
                            lang.tr(
                                "Email hoặc mật khẩu không chính xác.",
                                "Invalid email or password."
                            )
                        }
                    }
                    423 -> lang.tr(
                        "Tài khoản tạm khóa 15 phút do nhập sai nhiều lần. Vui lòng thử lại sau.",
                        "Account is temporarily locked for 15 minutes. Please try again later."
                    )
                    400 -> {
                        if (raw.contains("Password", ignoreCase = true) || raw.contains("digit", ignoreCase = true) || raw.contains("uppercase", ignoreCase = true)) {
                            lang.tr(
                                "Mật khẩu cần tối thiểu 8 ký tự, gồm chữ hoa, chữ thường và chữ số.",
                                "Password must be at least 8 characters with uppercase, lowercase, and a digit."
                            )
                        } else {
                            raw.ifBlank {
                                lang.tr("Thông tin chưa hợp lệ. Vui lòng kiểm tra lại.", "Please check your details and try again.")
                            }
                        }
                    }
                    in 500..599 -> lang.tr(
                        "Máy chủ đang bận hoặc khởi động lại. Vui lòng thử lại sau vài giây.",
                        "Server is temporarily unavailable. Please try again in a moment."
                    )
                    else -> raw.ifBlank {
                        lang.tr("Không thể hoàn tất yêu cầu (mã ${throwable.statusCode}).", "Request failed (HTTP ${throwable.statusCode}).")
                    }
                }
            }
            is SocketTimeoutException -> lang.tr(
                "Máy chủ đang khởi động hơi lâu. Vui lòng bấm thử lại sau vài giây.",
                "Server is waking up — please tap try again in a few seconds."
            )
            is IOException -> lang.tr(
                "Không có kết nối mạng hoặc không thể kết nối máy chủ.",
                "No internet connection or unable to reach the server."
            )
            else -> lang.tr(
                "Đã có lỗi xảy ra. Vui lòng thử lại.",
                "Something went wrong. Please try again."
            )
        }
    }

    internal fun parseAuthResponseJson(json: String): AuthSession? {
        return runCatching {
            val root = JsonParser.parseString(json).asJsonObject
            val accessToken = root.get("accessToken")?.asString?.takeIf { it.isNotBlank() } ?: return null
            val refreshToken = root.get("refreshToken")?.asString?.takeIf { it.isNotBlank() } ?: return null
            val accessExpires = root.get("accessTokenExpiresAtMillis")?.asLong ?: return null
            val refreshExpires = root.get("refreshTokenExpiresAtMillis")?.asLong ?: return null
            val userObj = root.getAsJsonObject("user") ?: return null
            val user = parseUserProfileObject(userObj) ?: return null
            AuthSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                accessTokenExpiresAtMillis = accessExpires,
                refreshTokenExpiresAtMillis = refreshExpires,
                user = user
            )
        }.getOrNull()
    }

    internal fun parseUserProfileJson(json: String): AuthUserProfile? {
        return runCatching {
            parseUserProfileObject(JsonParser.parseString(json).asJsonObject)
        }.getOrNull()
    }

    private fun parseUserProfileObject(obj: com.google.gson.JsonObject): AuthUserProfile? {
        val id = obj.get("id")?.asString?.takeIf { it.isNotBlank() } ?: return null
        val email = obj.get("email")?.asString.orEmpty()
        val displayName = obj.get("displayName")?.asString.orEmpty()
        val baseCurrency = obj.get("baseCurrency")?.asString?.takeIf { it.isNotBlank() } ?: "VND"
        val cycleStartDay = (obj.get("cycleStartDay")?.asInt ?: 1).coerceIn(1, 28)
        return AuthUserProfile(
            id = id,
            email = email,
            displayName = displayName,
            baseCurrency = baseCurrency,
            cycleStartDay = cycleStartDay
        )
    }

    internal fun extractProblemErrorMessage(statusCode: Int, rawBody: String): String {
        if (rawBody.isBlank()) return "HTTP $statusCode"
        return runCatching {
            val root = JsonParser.parseString(rawBody).asJsonObject
            // ASP.NET Core ModelState ValidationProblemDetails includes an "errors" object
            if (root.has("errors") && root.get("errors").isJsonObject) {
                val errObj = root.getAsJsonObject("errors")
                val messages = errObj.entrySet().flatMap { (_, v) ->
                    if (v.isJsonArray) v.asJsonArray.mapNotNull { el -> runCatching { el.asString }.getOrNull() }
                    else emptyList()
                }
                if (messages.isNotEmpty()) return messages.joinToString(" ")
            }
            val detail = root.get("detail")?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
            val title = root.get("title")?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
            detail ?: title ?: "HTTP $statusCode"
        }.getOrDefault("HTTP $statusCode")
    }

    private fun sendJsonRequest(
        method: String,
        urlString: String,
        payload: Map<String, Any?>?,
        bearerToken: String? = null
    ): Pair<Int, String> {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "PocketBuddy-Android/1.0")
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            if (payload != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        return try {
            if (payload != null) {
                val bodyJson = gson.toJson(payload)
                conn.outputStream.use { it.write(bodyJson.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val responseBody = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to responseBody
        } finally {
            conn.disconnect()
        }
    }
}
