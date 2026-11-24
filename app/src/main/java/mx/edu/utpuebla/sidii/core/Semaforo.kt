package mx.edu.utpuebla.sidii.core

import kotlin.math.roundToLong

/**
 * Semáforo inteligente de SIDII.
 * Debe dar exactamente el mismo resultado que backend/utils/semaforo.js y frontend/js/semaforo.js.
 */
data class NivelSemaforo(
    val clave: String,
    val nombre: String,
    val color: String,
    val hex: Long,
    val tinta: Long,
    val texto: String,
    val porcentaje: Double? = null,
)

data class SemaforoRegistro(val periodos: List<NivelSemaforo>, val global: NivelSemaforo)

object Semaforo {
    val INSUFICIENTE = NivelSemaforo("insuficiente", "Insuficiente", "rojo", 0xFFC62828, 0xFFFFFFFF, "Muy por debajo de la meta; es lo primero que hay que revisar.")
    val MODERADO = NivelSemaforo("moderado", "Moderado", "naranja", 0xFFEF6C00, 0xFFFFFFFF, "Por debajo del mínimo aceptable; hay que acelerar el avance.")
    val ADECUADO = NivelSemaforo("adecuado", "Adecuado", "amarillo", 0xFFF9A825, 0xFF18181B, "Cerca de la meta, pero todavía le falta un poco.")
    val ACEPTABLE = NivelSemaforo("aceptable", "Aceptable", "verde", 0xFF2E7D32, 0xFFFFFFFF, "Cumple con lo que se programó.")
    val EXCEDIDO = NivelSemaforo("excedido", "Excedido", "azul", 0xFF1565C0, 0xFFFFFFFF, "Superó la meta; conviene revisar si se programó muy baja.")
    val SIN_META = NivelSemaforo("sin_meta", "Sin meta", "gris", 0xFF71717A, 0xFFFFFFFF, "No hay meta programada, no se puede calcular.")

    /** Niveles en orden de menor a mayor cumplimiento. */
    val NIVELES = listOf(INSUFICIENTE, MODERADO, ADECUADO, ACEPTABLE, EXCEDIDO)

    private fun redondear(valor: Double, decimales: Int): Double {
        var factor = 1.0
        repeat(decimales) { factor *= 10 }
        return (valor * factor).roundToLong() / factor
    }

    fun calcular(realizado: Double?, programado: Double?): NivelSemaforo {
        val real = realizado ?: 0.0
        val prog = programado ?: 0.0
        if (prog <= 0.0) return SIN_META
        // Se redondea a 6 decimales para que 11 ÷ 10 sea exactamente 110 % (igual que en JavaScript).
        val porcentaje = redondear(real / prog * 100, 6)
        val nivel = when {
            porcentaje < 70 -> INSUFICIENTE
            porcentaje < 80 -> MODERADO
            porcentaje < 90 -> ADECUADO
            porcentaje <= 110 -> ACEPTABLE
            else -> EXCEDIDO
        }
        return nivel.copy(porcentaje = redondear(porcentaje, 1))
    }

    /** Un nivel por periodo y uno global con la suma de los periodos. */
    fun evaluar(registro: RegistroDatos): SemaforoRegistro {
        var programado = 0.0
        var realizado = 0.0
        val porPeriodo = registro.periodos.map {
            programado += it.programado ?: 0.0
            realizado += it.realizado ?: 0.0
            calcular(it.realizado, it.programado)
        }
        return SemaforoRegistro(porPeriodo, calcular(realizado, programado))
    }

    fun requiereAtencion(nivel: NivelSemaforo) = nivel.clave == INSUFICIENTE.clave || nivel.clave == MODERADO.clave

    fun formatoPorcentaje(nivel: NivelSemaforo): String =
        nivel.porcentaje?.let { if (it % 1.0 == 0.0) "${it.toLong()} %" else "$it %" } ?: "—"
}
