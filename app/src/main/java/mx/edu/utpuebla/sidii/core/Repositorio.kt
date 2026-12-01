package mx.edu.utpuebla.sidii.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Datos más el aviso de si vienen de la copia guardada (sin conexión). */
data class Resultado<T>(val datos: T, val desdeCache: Boolean = false)

/** Una escritura puede enviarse en ese momento o quedar en la cola sin conexión. */
enum class Envio { ENVIADO, EN_COLA }

/** Acceso a la API de SIDII con caché y cola sin conexión. Mismo contrato que la PWA. */
class Repositorio(
    private val api: ApiClient,
    private val sesion: SesionStore,
    private val cache: CacheLocal,
    val cola: ColaOffline,
    private val programarSincronizacion: () -> Unit,
) {
    private val usuarioActual get() = sesion.actual?.correo?.let(OfflineAuth::normalizarCorreo) ?: ""

    private suspend fun <T> conCache(clave: String, serializer: KSerializer<T>, llamada: suspend () -> JsonElement): Resultado<T> {
        return try {
            val respuesta = llamada()
            cache.guardar(usuarioActual, clave, respuesta)
            Resultado(json.decodeFromJsonElement(serializer, respuesta))
        } catch (sinRed: SinConexionException) {
            val guardado = cache.leer(usuarioActual, clave) ?: throw sinRed
            Resultado(json.decodeFromJsonElement(serializer, guardado), desdeCache = true)
        }
    }

    private fun texto(elemento: JsonElement, campo: String) =
        (elemento as? JsonObject)?.get(campo)?.jsonPrimitive?.contentOrNull

    // ---------------------------------------------------------------- Autenticación

    suspend fun existeSuperAdmin(): Boolean =
        api.llamar("GET", "/auth/super-admin-exists", conSesion = false)
            .jsonObject["exists"]?.jsonPrimitive?.booleanOrNull ?: true

    /** Inicia sesión en línea; si no hay conexión, intenta el inicio de sesión offline. */
    suspend fun iniciarSesion(correo: String, contrasena: String): Sesion {
        val respuesta = try {
            api.llamar("POST", "/auth/login", buildJsonObject {
                put("email", correo.trim())
                put("password", contrasena)
            }, conSesion = false)
        } catch (sinRed: SinConexionException) {
            val offline = withContext(Dispatchers.Default) { sesion.autenticarOffline(correo, contrasena) }
                ?: throw ApiException(0, "Sin conexión. Solo puedes entrar sin internet con la última cuenta que inició sesión en este dispositivo.")
            sesion.guardar(offline)
            return offline
        }
        val datos = json.decodeFromJsonElement(RespuestaSesion.serializer(), respuesta)
        val nueva = Sesion(datos.token, datos.role, datos.nombre ?: datos.name ?: correo, correo.trim())
        // Primero la credencial offline: al guardar la sesión la pantalla de login desaparece y cancela esta corrutina.
        withContext(Dispatchers.Default) { runCatching { sesion.recordarParaOffline(correo, contrasena, nueva) } }
        sesion.guardar(nueva)
        return nueva
    }

    /** Solo cuando la base está vacía: el primer usuario queda como SUPER_ADMIN. */
    suspend fun crearSuperAdmin(nombre: String, correo: String, contrasena: String): Sesion {
        val respuesta = api.llamar("POST", "/auth/register", buildJsonObject {
            put("name", nombre.trim()); put("email", correo.trim()); put("password", contrasena)
        }, conSesion = false)
        val datos = json.decodeFromJsonElement(RespuestaSesion.serializer(), respuesta)
        val nueva = Sesion(datos.token, datos.role, datos.name ?: nombre, correo.trim())
        withContext(Dispatchers.Default) { runCatching { sesion.recordarParaOffline(correo, contrasena, nueva) } }
        sesion.guardar(nueva)
        return nueva
    }

    /** Un administrador registra a otra persona (no cambia la sesión actual). */
    suspend fun registrarUsuario(nombre: String, correo: String, contrasena: String) {
        api.llamar("POST", "/auth/register", buildJsonObject {
            put("name", nombre.trim()); put("email", correo.trim()); put("password", contrasena)
        })
    }

    suspend fun cambiarContrasena(actual: String, nueva: String): String =
        texto(api.llamar("PUT", "/auth/cambiar-contrasena", buildJsonObject {
            put("contrasenaActual", actual); put("nuevaContrasena", nueva)
        }), "msg") ?: "Contraseña actualizada."

    fun cerrarSesion() = sesion.cerrar()

    // ---------------------------------------------------------------- Usuarios (SUPER_ADMIN)

    suspend fun usuarios(): List<Usuario> =
        json.decodeFromJsonElement(ListSerializer(Usuario.serializer()), api.llamar("GET", "/auth/users"))

    suspend fun cambiarRol(id: String, rol: String): String =
        texto(api.llamar("PUT", "/auth/users/$id/role", buildJsonObject { put("role", rol) }), "msg") ?: "Rol actualizado."

    suspend fun eliminarUsuario(id: String): String =
        texto(api.llamar("DELETE", "/auth/users/$id"), "msg") ?: "Usuario eliminado."

    // ---------------------------------------------------------------- Periodos

    suspend fun periodos(): Resultado<PeriodosActivos> = try {
        conCache("periodos", PeriodosActivos.serializer()) { api.llamar("GET", "/periods") }
    } catch (sinRed: SinConexionException) {
        Resultado(PeriodosActivos(), desdeCache = true)
    }

    suspend fun cambiarPeriodo(indice: Int, habilitado: Boolean): PeriodosActivos =
        json.decodeFromJsonElement(PeriodosActivos.serializer(), api.llamar("PUT", "/periods", buildJsonObject {
            put("index", indice); put("habilitado", habilitado)
        }))

    // ---------------------------------------------------------------- Datos

    suspend fun datos(): Resultado<List<RegistroDatos>> =
        conCache("datos", ListSerializer(RegistroDatos.serializer())) { api.llamar("GET", "/data") }

    private suspend fun escribir(metodo: String, ruta: String, cuerpo: JsonElement?, descripcion: String, conId: Boolean): Envio {
        val operacion = OperacionPendiente(
            propietario = usuarioActual, metodo = metodo, ruta = ruta,
            cuerpo = cuerpo?.let { json.encodeToString(JsonElement.serializer(), it) }, descripcion = descripcion,
        )
        return try {
            api.llamar(metodo, ruta, cuerpo, encabezados = if (conId) mapOf("X-SIDII-Operation-Id" to operacion.id) else emptyMap())
            Envio.ENVIADO
        } catch (sinRed: SinConexionException) {
            cola.agregar(operacion)
            programarSincronizacion()
            Envio.EN_COLA
        }
    }

    suspend fun guardar(registro: RegistroEntrada): Envio =
        escribir("POST", "/data/guardar", json.encodeToJsonElement(RegistroEntrada.serializer(), registro),
            "Nueva captura: ${registro.indicador.take(40)}", conId = true)

    suspend fun actualizar(id: String, registro: RegistroEntrada): Envio =
        escribir("PUT", "/data/$id", json.encodeToJsonElement(RegistroEntrada.serializer(), registro),
            "Edición: ${registro.indicador.take(40)}", conId = false)

    suspend fun eliminar(id: String, descripcion: String): Envio =
        escribir("DELETE", "/data/$id", null, "Eliminación: ${descripcion.take(40)}", conId = false)

    /**
     * Envía la cola en orden. Devuelve cuántas operaciones se sincronizaron.
     * - Sin red o error 5xx: se detiene y se reintenta después.
     * - 401: la sesión venció; se detiene hasta que el usuario vuelva a entrar en línea.
     * - Otros 4xx (por ejemplo, el registro ya no existe): se descarta esa operación para no bloquear la cola.
     */
    suspend fun sincronizar(): Int {
        val propietario = usuarioActual.ifBlank { return 0 }
        var enviadas = 0
        for (operacion in cola.de(propietario)) {
            try {
                api.llamar(
                    operacion.metodo, operacion.ruta, operacion.cuerpo?.let { json.parseToJsonElement(it) },
                    encabezados = if (operacion.metodo == "POST") mapOf("X-SIDII-Operation-Id" to operacion.id) else emptyMap(),
                )
                cola.quitar(operacion.id)
                enviadas++
            } catch (error: ApiException) {
                if (error.status == 401 || error.status >= 500 || error.status == 429) throw error
                cola.quitar(operacion.id)
            }
        }
        return enviadas
    }

    // ---------------------------------------------------------------- Alertas

    suspend fun alertas(todas: Boolean): Resultado<List<Alerta>> =
        conCache(if (todas) "alertas_todas" else "alertas_activas", ListSerializer(Alerta.serializer())) {
            api.llamar("GET", "/alertas?filtro=${if (todas) "todas" else "activas"}&limite=100")
        }

    suspend fun resumenAlertas(): ResumenAlertas =
        json.decodeFromJsonElement(ResumenAlertas.serializer(), api.llamar("GET", "/alertas/resumen"))

    suspend fun accionAlerta(id: String, accion: String, comentario: String? = null): String =
        texto(api.llamar("POST", "/alertas/$id/accion", buildJsonObject {
            put("accion", accion)
            if (!comentario.isNullOrBlank()) put("comentario", comentario)
        }), "msg") ?: "Acción registrada."

    suspend fun marcarLeida(id: String) { api.llamar("POST", "/alertas/$id/leida") }

    suspend fun marcarTodasLeidas() { api.llamar("POST", "/alertas/leidas") }

    // ---------------------------------------------------------------- IA (Groq, siempre a través del backend)

    /** Pregunta al asistente con IA. Lanza SinConexionException o ApiException (503 si la IA no está configurada). */
    suspend fun preguntarIA(pregunta: String, historial: List<MensajeAyuda>): String {
        val respuesta = api.llamar("POST", "/ayuda/preguntar", buildJsonObject {
            put("pregunta", pregunta)
            put("historial", kotlinx.serialization.json.buildJsonArray {
                historial.takeLast(6).forEach { m ->
                    add(buildJsonObject { put("rol", if (m.deUsuario) "usuario" else "asistente"); put("texto", m.texto.take(600)) })
                }
            })
        }, lento = true)
        return texto(respuesta, "respuesta")?.trim()?.ifBlank { null } ?: throw ApiException(502, "La IA no respondió.")
    }

    /** Envía el PDF de evidencias y los datos de la actividad para la preauditoría con IA. */
    suspend fun preauditoria(pdf: java.io.File, datosActividad: JsonObject): PreauditoriaIA =
        json.decodeFromJsonElement(
            PreauditoriaIA.serializer(),
            api.subirArchivo("/auditorias/preauditorias", "documento", pdf, "application/pdf", mapOf("datosActividad" to datosActividad.toString())),
        )
}
