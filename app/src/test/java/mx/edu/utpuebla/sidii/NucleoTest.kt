package mx.edu.utpuebla.sidii

import mx.edu.utpuebla.sidii.core.OfflineAuth
import mx.edu.utpuebla.sidii.core.PeriodoDato
import mx.edu.utpuebla.sidii.core.Periodos
import mx.edu.utpuebla.sidii.core.RegistroDatos
import mx.edu.utpuebla.sidii.core.Semaforo
import mx.edu.utpuebla.sidii.ui.FormularioRegistro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Mismos casos que backend/tests/semaforo.test.js: la app y el servidor deben coincidir. */
class SemaforoTest {
    @Test fun nivelesPorPorcentaje() {
        val casos = listOf(50.0 to "insuficiente", 75.0 to "moderado", 85.0 to "adecuado", 100.0 to "aceptable", 110.0 to "aceptable", 115.0 to "excedido")
        casos.forEach { (realizado, clave) -> assertEquals("$realizado %", clave, Semaforo.calcular(realizado, 100.0).clave) }
        assertEquals("sin_meta", Semaforo.calcular(5.0, 0.0).clave)
    }

    @Test fun limitesExactos() {
        assertEquals("moderado", Semaforo.calcular(7.0, 10.0).clave)   // 70 %
        assertEquals("adecuado", Semaforo.calcular(8.0, 10.0).clave)   // 80 %
        assertEquals("aceptable", Semaforo.calcular(9.0, 10.0).clave)  // 90 %
        assertEquals("aceptable", Semaforo.calcular(11.0, 10.0).clave) // 110 % exacto (redondeo de 6 decimales)
        assertEquals(110.0, Semaforo.calcular(11.0, 10.0).porcentaje!!, 0.0)
        assertEquals(33.3, Semaforo.calcular(1.0, 3.0).porcentaje!!, 0.0)
    }

    @Test fun evaluacionGlobalSumaPeriodos() {
        val registro = RegistroDatos(id = "1", periodos = listOf(
            PeriodoDato("Enero - Abril", 10.0, 3.0),
            PeriodoDato("Mayo - Agosto", 10.0, 17.0),
            PeriodoDato("Septiembre - Diciembre", 0.0, 0.0),
        ))
        val resultado = Semaforo.evaluar(registro)
        assertEquals(listOf("insuficiente", "excedido", "sin_meta"), resultado.periodos.map { it.clave })
        assertEquals("aceptable", resultado.global.clave) // 20 de 20
        assertTrue(Semaforo.requiereAtencion(resultado.periodos[0]))
        assertFalse(Semaforo.requiereAtencion(resultado.global))
    }
}

class PeriodosTest {
    @Test fun cuatrimestreVigenteEnMexico() {
        assertEquals(2, Periodos.actual(Instant.parse("2026-11-18T18:00:00Z")))
        // 1 de enero a las 05:00 UTC todavía es 31 de diciembre en México
        assertEquals(2, Periodos.actual(Instant.parse("2027-01-01T05:00:00Z")))
        assertEquals(0, Periodos.actual(Instant.parse("2027-01-01T07:00:00Z")))
    }

    @Test fun diasParaCierreEInicio() {
        assertEquals(7, Periodos.diasParaCierre(Instant.parse("2026-12-24T15:00:00Z")))
        assertEquals(0, Periodos.diasParaCierre(Instant.parse("2026-04-30T15:00:00Z")))
        assertTrue(Periodos.esInicioDePeriodo(Instant.parse("2026-05-01T15:00:00Z")))
        assertFalse(Periodos.esInicioDePeriodo(Instant.parse("2026-05-02T15:00:00Z")))
    }
}

class OfflineAuthTest {
    @Test fun verificadorCoincideSoloConLaMismaContrasena() {
        val sal = OfflineAuth.nuevaSal()
        val bueno = OfflineAuth.verificador("abc12345", sal, iteraciones = 1_000)
        assertTrue(OfflineAuth.coincide(bueno, OfflineAuth.verificador("abc12345", sal, iteraciones = 1_000)))
        assertFalse(OfflineAuth.coincide(bueno, OfflineAuth.verificador("abc12346", sal, iteraciones = 1_000)))
        assertEquals(32, bueno.size)
        assertEquals("ana@x.mx", OfflineAuth.normalizarCorreo("  Ana@X.mx "))
    }
}

class FormularioTest {
    @Test fun validaciones() {
        assertNotNull(FormularioRegistro().validar())
        assertEquals("Selecciona un subtipo.", FormularioRegistro(tipo = "actividad", resumen = "r", indicador = "i").validar())
        assertNull(FormularioRegistro(tipo = "fin", resumen = "r", indicador = "i").validar())
        assertNotNull(FormularioRegistro(tipo = "fin", resumen = "r", indicador = "i", programado = listOf("-1", "", "")).validar())
        val entrada = FormularioRegistro(tipo = "fin", resumen = "r", indicador = "i", programado = listOf("10", "", "2,5"), realizado = listOf("3", "", "")).aEntrada()
        assertEquals(listOf(10.0, 0.0, 2.5), entrada.periodos.map { it.programado })
        assertEquals(Periodos.NOMBRES, entrada.periodos.map { it.nombre })
    }
}
