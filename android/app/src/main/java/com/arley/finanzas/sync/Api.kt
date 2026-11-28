package com.arley.finanzas.sync

import com.arley.finanzas.Graph
import com.arley.finanzas.data.CategoryEntity
import com.arley.finanzas.data.ConceptEntity
import com.arley.finanzas.data.Prefs
import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.data.TxSource
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import java.io.IOException
import java.util.concurrent.TimeUnit

// ---------------- DTOs (CONTRATO-API.md) ----------------

@Serializable
data class CategoryDto(
    val id: String, val name: String, val icon: String, val color: String, val kind: String,
    val budget: Long? = null, val sort: Int = 0, val archived: Boolean = false,
    val deleted: Boolean = false, val updatedAt: Long
)

@Serializable
data class ConceptDto(
    val id: String, val categoryId: String, val name: String, val sort: Int = 0,
    val deleted: Boolean = false, val updatedAt: Long
)

@Serializable
data class TxDto(
    val id: String, val amount: Long, val type: String, val bank: String,
    val categoryId: String? = null, val conceptId: String? = null,
    val merchant: String? = null, val note: String? = null, val occurredAt: Long,
    val status: String, val source: String, val raw: String? = null,
    val deleted: Boolean = false, val updatedAt: Long
)

@Serializable
data class SyncRequest(
    val since: Long,
    val categories: List<CategoryDto>,
    val concepts: List<ConceptDto>,
    val transactions: List<TxDto>
)

@Serializable
data class SyncResponse(
    val rev: Long = 0,
    val more: Boolean = false,
    val categories: List<CategoryDto> = emptyList(),
    val concepts: List<ConceptDto> = emptyList(),
    val transactions: List<TxDto> = emptyList()
)

@Serializable
data class LoginRequest(val password: String, val deviceName: String)

@Serializable
data class LoginResponse(val token: String)

@Serializable
data class ErrorBody(val error: String? = null, val message: String? = null)

fun CategoryEntity.toDto() = CategoryDto(id, name.take(60), icon, color, kind, budget, sort, archived, deleted, updatedAt)
fun CategoryDto.toEntity() = CategoryEntity(id, name, icon, color, kind, budget, sort, archived, deleted, updatedAt, dirty = false)
fun ConceptEntity.toDto() = ConceptDto(id, categoryId, name.take(60), sort, deleted, updatedAt)
fun ConceptDto.toEntity() = ConceptEntity(id, categoryId, name, sort, deleted, updatedAt, dirty = false)
fun TxEntity.toDto() = TxDto(
    id, amount, type, bank, categoryId, conceptId, merchant?.take(120), note?.take(500), occurredAt,
    status, source, raw?.take(2000), deleted, updatedAt
)
/** Para la nube: el servidor solo acepta NOTIFICATION | SMS | MANUAL | WEB, así que EMAIL viaja como NOTIFICATION. */
fun TxEntity.toSyncDto() = toDto().let { if (it.source == TxSource.EMAIL) it.copy(source = TxSource.NOTIFICATION) else it }
fun TxDto.toEntity() = TxEntity(
    id, amount, type, bank, categoryId, conceptId, merchant, note, occurredAt, status, source, raw,
    deleted, updatedAt, dirty = false
)

interface ApiService {
    @POST("login")
    suspend fun login(@Body body: LoginRequest): Response<LoginResponse>

    @POST("sync")
    suspend fun sync(@Body body: SyncRequest): Response<SyncResponse>
}

class ApiError(val httpCode: Int, val code: String?, override val message: String) : Exception(message) {
    val isAuthFailure get() = httpCode == 401
}

class ApiProvider(private val prefs: Prefs) {
    companion object {
        private val JSON_TYPE = "application/json".toMediaType()

        fun normalizeUrl(raw: String): String {
            var u = raw.trim().trimEnd('/')
            if (u.endsWith("/api/v1")) u = u.removeSuffix("/api/v1")
            if (u.isNotEmpty() && !u.contains("://")) u = "https://$u"
            return u
        }

        fun messageFor(httpCode: Int, code: String?, serverMessage: String?): String = when {
            code == "BAD_CREDENTIALS" -> "Contraseña incorrecta."
            code == "TOO_MANY_ATTEMPTS" || httpCode == 429 -> "Demasiados intentos. Espera unos 15 minutos."
            httpCode == 401 -> "La sesión de la nube se cerró. Vuelve a conectar en Ajustes."
            httpCode == 404 -> "No se encontró el servidor en esa dirección."
            httpCode >= 500 -> "El servidor tuvo un problema (HTTP $httpCode). Se reintentará."
            !serverMessage.isNullOrBlank() -> serverMessage
            else -> "Error inesperado (HTTP $httpCode)."
        }
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val b = req.newBuilder()
                if (!req.url.encodedPath.endsWith("/login")) {
                    runBlocking { prefs.token() }?.let { b.header("Authorization", "Bearer $it") }
                }
                chain.proceed(b.build())
            }
            .build()
    }

    @Volatile private var cached: Pair<String, ApiService>? = null

    fun serviceFor(base: String): ApiService {
        cached?.let { (b, s) -> if (b == base) return s }
        val s = Retrofit.Builder()
            .baseUrl("$base/api/v1/")
            .client(client)
            .addConverterFactory(Graph.json.asConverterFactory(JSON_TYPE))
            .build()
            .create(ApiService::class.java)
        cached = base to s
        return s
    }

    suspend fun <T> call(base: String? = null, block: suspend (ApiService) -> Response<T>): T {
        val resp = try {
            block(serviceFor(base ?: normalizeUrl(prefs.serverUrl())))
        } catch (e: IOException) {
            throw ApiError(0, null, "Sin conexión con el servidor. Se reintentará.")
        } catch (e: IllegalArgumentException) {
            throw ApiError(0, null, "Dirección del servidor inválida.")
        } catch (e: kotlinx.serialization.SerializationException) {
            throw ApiError(0, null, "Respuesta inesperada del servidor.")
        }
        if (resp.isSuccessful) return resp.body() ?: throw ApiError(resp.code(), null, "Respuesta vacía.")
        val raw = runCatching { resp.errorBody()?.string() }.getOrNull()
        val body = raw?.let { runCatching { Graph.json.decodeFromString(ErrorBody.serializer(), it) }.getOrNull() }
        throw ApiError(resp.code(), body?.error, messageFor(resp.code(), body?.error, body?.message))
    }
}
