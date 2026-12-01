package mx.edu.utpuebla.sidii.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.security.MessageDigest
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Pantalla a la que puede llevar el asistente. */
enum class DestinoAyuda { PERFIL, CAPTURA, GESTION, GRAFICAS, EVIDENCIAS, ALERTAS }

data class RespuestaAyuda(val texto: String, val destino: DestinoAyuda? = null, val etiquetaDestino: String? = null)

/**
 * Asistente de ayuda local (sin IA): reconoce palabras clave y responde con instrucciones de SIDII.
 * El texto se normaliza (minúsculas y sin acentos) antes de comparar.
 */
object Asistente {
    const val SALUDO = "Hola, soy el asistente de SIDII. Pregúntame cómo capturar datos, ver gráficas, generar evidencias en PDF, " +
        "responder alertas, cambiar tu contraseña o qué puede hacer cada rol."

    fun normalizar(texto: String): String =
        Normalizer.normalize(texto.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .replace(Regex("[¿?¡!.,;:]"), " ").replace(Regex("\\s+"), " ").trim()

    private data class Regla(val patron: Regex, val respuesta: (Instant) -> RespuestaAyuda)

    private val reglas = listOf(
        Regla(Regex("contrase|password")) {
            RespuestaAyuda(
                "Para cambiar tu contraseña ve a Perfil → \"Cambiar contraseña\". Escribe la actual y la nueva (mínimo 8 caracteres).",
                DestinoAyuda.PERFIL, "Ir a Perfil",
            )
        },
        Regla(Regex("alerta|notificacion|prorroga|semaforo rojo|aviso")) {
            RespuestaAyuda(
                "En Alertas ves los avisos pendientes (semáforo rojo y naranja, cierre de periodo, cambios en registros, etc.). " +
                    "Puedes responder con los botones, incluso desde la notificación sin abrir la app. Usa \"Enviar prueba\" para comprobar que te llegan.",
                DestinoAyuda.ALERTAS, "Ir a Alertas",
            )
        },
        Regla(Regex("periodo|mes|cuatrimestre")) { ahora ->
            val fecha = LocalDate.ofInstant(ahora, ZoneId.of("America/Mexico_City"))
            val mes = fecha.month.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es-MX"))
            RespuestaAyuda(
                "En $mes, el periodo vigente es ${Periodos.NOMBRES[Periodos.actual(ahora)]}. " +
                    "Los otros periodos solo se habilitan si el SUPER ADMIN los activa desde Perfil.",
                DestinoAyuda.PERFIL, "Ir a Perfil",
            )
        },
        Regla(Regex("evidencia|pdf|firma|documento")) {
            RespuestaAyuda(
                "En Evidencias llenas los datos del programa, eliges el indicador (las metas se llenan solas), escribes la justificación, " +
                    "los beneficios y las evidencias (una por línea), agregas las firmas y, si quieres, PDFs adjuntos. Luego tocas \"Generar PDF\" para verlo, compartirlo o guardarlo.",
                DestinoAyuda.EVIDENCIAS, "Ir a Evidencias",
            )
        },
        Regla(Regex("grafica|grafico|reporte|imprimir|exportar")) {
            RespuestaAyuda(
                "En Gráficas filtras por tipo y periodo. Las barras comparan lo programado con lo realizado y su color es el semáforo. " +
                    "Con \"Exportar PDF\" generas un reporte para compartir o guardar.",
                DestinoAyuda.GRAFICAS, "Ir a Gráficas",
            )
        },
        Regla(Regex("editar|eliminar|modificar|registros existentes")) {
            RespuestaAyuda(
                "En Gestión ves tus registros (o todos, si eres administrador). Toca un registro para editarlo o eliminarlo. " +
                    "Si no hay internet, el cambio se guarda y se envía solo al reconectar.",
                DestinoAyuda.GESTION, "Ir a Gestión",
            )
        },
        Regla(Regex("usuario|admin|rol|permiso|registr")) {
            RespuestaAyuda(
                "USER: captura y edita solo sus registros. ADMIN: ve y edita todos, y registra usuarios. " +
                    "SUPER ADMIN: además cambia roles, elimina usuarios y habilita periodos. Todo se hace desde Perfil.",
                DestinoAyuda.PERFIL, "Ir a Perfil",
            )
        },
        Regla(Regex("captur|carg|guardar|indicador|programado|realizado")) {
            RespuestaAyuda(
                "En Cargar eliges el tipo y subtipo, escribes el resumen y el indicador, y llenas programado y realizado del periodo habilitado. " +
                    "El semáforo se calcula mientras escribes. Toca \"Guardar\".",
                DestinoAyuda.CAPTURA, "Ir a Cargar",
            )
        },
        Regla(Regex("iniciar sesion|login|entrar|acceso|cuenta")) {
            RespuestaAyuda(
                "Entras con tu correo y contraseña. Si ya entraste antes en este celular, también puedes entrar sin internet. " +
                    "Tras 10 intentos fallidos el servidor bloquea el acceso 15 minutos.",
            )
        },
        Regla(Regex("conexion|sin internet|offline|instalar|instalacion")) {
            RespuestaAyuda(
                "Sin internet puedes entrar, consultar los últimos datos guardados y capturar, editar o eliminar registros: " +
                    "se guardan en el celular y se envían una sola vez al volver la conexión. Las alertas se revisan cada 15 minutos.",
            )
        },
    )

    private val PREDETERMINADA = RespuestaAyuda(
        "Puedo orientarte sobre inicio de sesión, usuarios, periodos, captura de datos, evidencias PDF, gráficas, alertas y edición. ¿Cuál de esos temas necesitas?",
    )

    fun responder(pregunta: String, ahora: Instant = Instant.now()): RespuestaAyuda {
        val texto = normalizar(pregunta)
        return reglas.firstOrNull { it.patron.containsMatchIn(texto) }?.respuesta?.invoke(ahora) ?: PREDETERMINADA
    }
}

@Serializable
data class MensajeAyuda(
    val deUsuario: Boolean,
    val texto: String,
    val destino: String? = null,
    val etiqueta: String? = null,
    val origen: String? = null, // "ia" o "basica" en las respuestas del asistente
)

/** Historial del asistente guardado en el celular, separado por usuario (últimos 60 mensajes). */
class HistorialAyuda(context: Context, usuario: String) {
    private val archivo: File = run {
        val hash = MessageDigest.getInstance("SHA-256").digest(usuario.trim().lowercase().toByteArray()).joinToString("") { "%02x".format(it) }
        File(context.filesDir, "ayuda_$hash.json")
    }
    private val serializador = ListSerializer(MensajeAyuda.serializer())

    suspend fun leer(): List<MensajeAyuda> = withContext(Dispatchers.IO) {
        if (!archivo.exists()) emptyList() else runCatching { json.decodeFromString(serializador, archivo.readText()) }.getOrDefault(emptyList())
    }

    suspend fun guardar(mensajes: List<MensajeAyuda>) = withContext(Dispatchers.IO) {
        archivo.writeText(json.encodeToString(serializador, mensajes.takeLast(60)))
    }

    suspend fun borrar() = withContext(Dispatchers.IO) { archivo.delete() }
}
