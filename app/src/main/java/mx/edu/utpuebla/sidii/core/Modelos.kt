package mx.edu.utpuebla.sidii.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Configuración JSON tolerante: el backend puede agregar campos sin romper la app. */
val json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
    encodeDefaults = true
}

object Roles {
    const val SUPER_ADMIN = "SUPER_ADMIN"
    const val ADMIN = "ADMIN"
    const val USER = "USER"
    fun esAdmin(rol: String?) = rol == SUPER_ADMIN || rol == ADMIN
}

/** Tipos de dato y subtipos fijos (los mismos que usa la PWA en cargaDeDatos.js). */
object Catalogo {
    val TIPOS = listOf(
        "componente" to "Componente",
        "actividad" to "Actividad",
        "fin" to "Fin",
        "proposito" to "Propósito",
    )
    val SUBTIPOS: Map<String, List<String>> = mapOf(
        "componente" to (1..5).map { "Componente $it" },
        "actividad" to (1..5).flatMap { c -> (1..3).map { a -> "Actividad $c.$a" } },
        "fin" to emptyList(),
        "proposito" to emptyList(),
    )
    fun nombreTipo(tipo: String) = TIPOS.firstOrNull { it.first == tipo }?.second ?: tipo.replaceFirstChar { it.uppercase() }
}

@Serializable
data class Usuario(
    @SerialName("_id") val id: String,
    val name: String = "",
    val email: String = "",
    val role: String = Roles.USER,
)

@Serializable
data class PeriodoDato(
    val nombre: String = "",
    val programado: Double? = 0.0,
    val realizado: Double? = 0.0,
)

@Serializable
data class RegistroDatos(
    @SerialName("_id") val id: String,
    val usuario: String = "",
    val tipo: String = "",
    val subtipo: String? = null,
    val resumen: String? = null,
    val indicador: String? = null,
    val anio: Int? = null,
    val periodos: List<PeriodoDato> = emptyList(),
)

/** Cuerpo que se envía al crear o editar un registro. */
@Serializable
data class RegistroEntrada(
    val tipo: String,
    val subtipo: String,
    val resumen: String,
    val indicador: String,
    val periodos: List<PeriodoDato>,
)

@Serializable
data class PeriodosActivos(
    val currentPeriod: Int = Periodos.actual(),
    val forcedPeriods: List<Int> = emptyList(),
    val activePeriods: List<Int> = listOf(Periodos.actual()),
)

@Serializable
data class AccionAlerta(
    val id: String,
    val titulo: String,
    val modo: String,
    val vista: String? = null,
)

@Serializable
data class EntradaHistorial(
    val accion: String,
    val via: String? = null,
    val fecha: String? = null,
    val comentario: String? = null,
)

@Serializable
data class Alerta(
    val id: String,
    val tipo: String,
    val etiqueta: String = "",
    val severidad: String = "info",
    val titulo: String,
    val mensaje: String,
    val estado: String = "abierta",
    val activa: Boolean = false,
    val periodoIndex: Int? = null,
    val metadata: JsonObject = JsonObject(emptyMap()),
    val prorrogaHasta: String? = null,
    val pospuestaHasta: String? = null,
    val creada: String? = null,
    val actualizada: String? = null,
    val leida: Boolean = false,
    val acciones: List<AccionAlerta> = emptyList(),
    val historial: List<EntradaHistorial> = emptyList(),
) {
    fun numero(campo: String): Double? = metadata[campo]?.jsonPrimitive?.doubleOrNull
    fun texto(campo: String): String? = metadata[campo]?.jsonPrimitive?.contentOrNull
}

@Serializable
data class ResumenAlertas(val total: Int = 0, val porSeveridad: Map<String, Int> = emptyMap())

/** Respuesta de inicio de sesión (/login devuelve `nombre`; /register devuelve `name`). */
@Serializable
data class RespuestaSesion(val token: String, val role: String, val nombre: String? = null, val name: String? = null)

// ---------------------------------------------------------------- Preauditoría con IA

@Serializable
data class HallazgoIA(
    val categoria: String = "",
    val gravedad: String = "Informativa",
    val titulo: String = "",
    val detalle: String = "",
    val fuente: String = "otro",
    val cita: String = "",
)

@Serializable
data class ResultadoIA(
    val nivelRelacion: String = "No determinada",
    val resumen: String = "",
    val hallazgos: List<HallazgoIA> = emptyList(),
    val recomendaciones: List<String> = emptyList(),
    val limitaciones: List<String> = emptyList(),
    val modelo: String = "",
    val aviso: String = "",
)

@Serializable
data class PreauditoriaIA(val id: String, val actividad: String = "", val archivo: String = "", val fecha: String? = null, val resultado: ResultadoIA)
