package mx.edu.utpuebla.sidii.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/** Última copia de cada respuesta de la API, separada por usuario (consulta sin conexión). */
class CacheLocal(context: Context) {
    private val carpeta = File(context.filesDir, "cache").apply { mkdirs() }

    private fun archivo(usuario: String, clave: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest("$usuario|$clave".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(carpeta, "$hash.json")
    }

    suspend fun guardar(usuario: String, clave: String, valor: JsonElement) = withContext(Dispatchers.IO) {
        archivo(usuario, clave).writeText(json.encodeToString(JsonElement.serializer(), valor))
    }

    suspend fun leer(usuario: String, clave: String): JsonElement? = withContext(Dispatchers.IO) {
        archivo(usuario, clave).takeIf { it.exists() }?.let { runCatching { json.parseToJsonElement(it.readText()) }.getOrNull() }
    }
}

/** Operación de escritura pendiente de enviar al servidor. */
@Serializable
data class OperacionPendiente(
    val id: String = UUID.randomUUID().toString(), // se envía como X-SIDII-Operation-Id en las capturas nuevas
    val propietario: String,
    val metodo: String,     // POST | PUT | DELETE
    val ruta: String,       // /data/guardar · /data/{id}
    val cuerpo: String? = null,
    val descripcion: String,
    val creada: Long = System.currentTimeMillis(),
)

/** Cola persistente de capturas, ediciones y eliminaciones hechas sin conexión. */
class ColaOffline(context: Context) {
    private val archivo = File(context.filesDir, "cola_offline.json")
    private val candado = Mutex()
    private val _pendientes = MutableStateFlow(leerSinCandado())
    val pendientes: StateFlow<List<OperacionPendiente>> = _pendientes

    private fun leerSinCandado(): List<OperacionPendiente> =
        if (!archivo.exists()) emptyList()
        else runCatching { json.decodeFromString(ListSerializer(OperacionPendiente.serializer()), archivo.readText()) }.getOrDefault(emptyList())

    private fun escribir(lista: List<OperacionPendiente>) {
        archivo.writeText(json.encodeToString(ListSerializer(OperacionPendiente.serializer()), lista))
        _pendientes.value = lista
    }

    suspend fun agregar(operacion: OperacionPendiente) = withContext(Dispatchers.IO) {
        candado.withLock { escribir(leerSinCandado() + operacion) }
    }

    suspend fun quitar(id: String) = withContext(Dispatchers.IO) {
        candado.withLock { escribir(leerSinCandado().filterNot { it.id == id }) }
    }

    suspend fun de(propietario: String): List<OperacionPendiente> = withContext(Dispatchers.IO) {
        candado.withLock { leerSinCandado().filter { it.propietario == propietario } }
    }
}
