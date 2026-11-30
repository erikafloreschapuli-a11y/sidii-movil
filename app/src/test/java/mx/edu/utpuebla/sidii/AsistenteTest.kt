package mx.edu.utpuebla.sidii

import mx.edu.utpuebla.sidii.core.Asistente
import mx.edu.utpuebla.sidii.core.DestinoAyuda
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class AsistenteTest {
    @Test fun normalizaAcentosYMayusculas() {
        assertEquals("como cambio mi contrasena", Asistente.normalizar("  ¿Cómo cambio mi CONTRASEÑA"))
    }

    @Test fun llevaALaPantallaCorrecta() {
        val casos = mapOf(
            "¿Cómo cambio mi contraseña?" to DestinoAyuda.PERFIL,
            "Quiero generar el PDF de evidencias" to DestinoAyuda.EVIDENCIAS,
            "¿Cómo exporto una gráfica?" to DestinoAyuda.GRAFICAS,
            "Necesito editar un registro" to DestinoAyuda.GESTION,
            "¿Cómo capturo datos?" to DestinoAyuda.CAPTURA,
            "¿Qué hace cada rol?" to DestinoAyuda.PERFIL,
            "No me llegan las alertas" to DestinoAyuda.ALERTAS,
        )
        casos.forEach { (pregunta, destino) -> assertEquals(pregunta, destino, Asistente.responder(pregunta).destino) }
    }

    @Test fun periodoVigenteSegunLaFecha() {
        val respuesta = Asistente.responder("¿qué periodo está activo?", Instant.parse("2026-11-30T18:00:00Z"))
        assertTrue(respuesta.texto, respuesta.texto.contains("noviembre") && respuesta.texto.contains("Septiembre - Diciembre"))
    }

    @Test fun sinCoincidenciaDaLaRespuestaGeneral() {
        val respuesta = Asistente.responder("hola")
        assertNull(respuesta.destino)
        assertTrue(respuesta.texto.startsWith("Puedo orientarte"))
    }
}
