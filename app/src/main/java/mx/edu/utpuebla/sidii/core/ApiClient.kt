package mx.edu.utpuebla.sidii.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Error de la API: `mensaje` es el texto `msg` que envía el servidor, listo para mostrarse. */
class ApiException(val status: Int, mensaje: String) : Exception(mensaje)

/** No se pudo conectar con el servidor (sin internet, servidor dormido, etc.). */
class SinConexionException : IOException("Sin conexión con el servidor.")

class ApiClient(
    private val baseUrl: String,
    private val token: () -> String?,
    private val alVencerSesion: () -> Unit,
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS) // Render puede tardar en "despertar" el backend
        .build()
    private val tipoJson = "application/json; charset=utf-8".toMediaType()

    suspend fun llamar(
        metodo: String,
        ruta: String,
        cuerpo: JsonElement? = null,
        conSesion: Boolean = true,
        encabezados: Map<String, String> = emptyMap(),
    ): JsonElement = withContext(Dispatchers.IO) {
        val body = when {
            cuerpo != null -> json.encodeToString(JsonElement.serializer(), cuerpo).toRequestBody(tipoJson)
            metodo == "POST" || metodo == "PUT" -> "{}".toRequestBody(tipoJson)
            else -> null
        }
        val peticion = Request.Builder()
            .url(baseUrl.trimEnd('/') + ruta)
            .method(metodo, body)
            .apply {
                if (conSesion) token()?.let { header("Authorization", "Bearer $it") }
                encabezados.forEach { (clave, valor) -> header(clave, valor) }
            }
            .build()

        val respuesta = try {
            http.newCall(peticion).execute()
        } catch (error: IOException) {
            throw SinConexionException()
        }
        respuesta.use { r ->
            val texto = r.body?.string().orEmpty()
            val contenido = if (texto.isBlank()) JsonNull else runCatching { json.parseToJsonElement(texto) }.getOrElse { JsonNull }
            if (!r.isSuccessful) {
                val obj = contenido as? JsonObject
                val mensaje = obj?.get("msg")?.jsonPrimitive?.contentOrNull
                    ?: obj?.get("message")?.jsonPrimitive?.contentOrNull
                    ?: "Ocurrió un error (${r.code})."
                if (r.code == 401 && conSesion) alVencerSesion()
                throw ApiException(r.code, mensaje)
            }
            contenido
        }
    }
}
