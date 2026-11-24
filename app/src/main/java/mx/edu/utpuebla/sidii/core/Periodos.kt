package mx.edu.utpuebla.sidii.core

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Cuatrimestres de SIDII, siempre calculados en la zona horaria de México. */
object Periodos {
    val NOMBRES = listOf("Enero - Abril", "Mayo - Agosto", "Septiembre - Diciembre")
    val CORTOS = listOf("Ene-Abr", "May-Ago", "Sep-Dic")
    private val ZONA: ZoneId = ZoneId.of("America/Mexico_City")

    private fun hoy(ahora: Instant) = LocalDate.ofInstant(ahora, ZONA)

    /** 0 = Enero-Abril, 1 = Mayo-Agosto, 2 = Septiembre-Diciembre. */
    fun actual(ahora: Instant = Instant.now()): Int = (hoy(ahora).monthValue - 1) / 4

    fun anioActual(ahora: Instant = Instant.now()): Int = hoy(ahora).year

    /** Días naturales que faltan para que termine el cuatrimestre vigente (0 = hoy es el último día). */
    fun diasParaCierre(ahora: Instant = Instant.now()): Int {
        val fecha = hoy(ahora)
        val mesFinal = ((fecha.monthValue - 1) / 4 + 1) * 4
        val cierre = YearMonth.of(fecha.year, mesFinal).atEndOfMonth()
        return ChronoUnit.DAYS.between(fecha, cierre).toInt()
    }

    fun esInicioDePeriodo(ahora: Instant = Instant.now()): Boolean =
        hoy(ahora).let { it.dayOfMonth == 1 && it.monthValue in setOf(1, 5, 9) }

    /** Índice del periodo a partir de su nombre; si no coincide, se usa la posición. */
    fun indice(nombre: String, posicion: Int): Int = NOMBRES.indexOf(nombre.trim()).takeIf { it >= 0 } ?: posicion
}
