package mx.edu.utpuebla.sidii.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import mx.edu.utpuebla.sidii.Contenedor
import mx.edu.utpuebla.sidii.core.ApiException
import mx.edu.utpuebla.sidii.core.HallazgoIA
import mx.edu.utpuebla.sidii.core.PreauditoriaIA
import mx.edu.utpuebla.sidii.core.SinConexionException
import java.io.File

private fun colorGravedad(gravedad: String) = when (gravedad) {
    "Alta" -> Color(0xFFC62828)
    "Media" -> Color(0xFFEF6C00)
    "Baja" -> Color(0xFFF9A825)
    else -> Color(0xFF71717A)
}

private fun colorNivel(nivel: String) = when (nivel) {
    "Alta" -> Color(0xFF2E7D32)
    "Media" -> Color(0xFFF9A825)
    "Baja" -> Color(0xFFC62828)
    else -> Color(0xFF71717A)
}

/** Botón, aviso de privacidad y resultado de la preauditoría con IA del PDF generado. */
@Composable
fun SeccionPreauditoria(contenedor: Contenedor, archivo: File, datosActividad: () -> JsonObject) {
    val alcance = rememberCoroutineScope()
    var aviso by remember { mutableStateOf(false) }
    var analizando by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var resultado by remember(archivo.lastModified()) { mutableStateOf<PreauditoriaIA?>(null) }

    TituloPreauditoria("Preauditoría con IA")
    Text(
        "Revisa si el PDF respalda los datos capturados y señala hallazgos y recomendaciones. Necesita internet.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary,
    )
    Button(enabled = !analizando, onClick = { error = null; aviso = true }, modifier = Modifier.padding(top = 8.dp)) {
        if (analizando) {
            CircularProgressIndicator(Modifier.height(18.dp), strokeWidth = 2.dp)
            Text("  Analizando… (hasta 1 minuto)")
        } else Text(if (resultado == null) "Hacer preauditoría con IA" else "Volver a analizar")
    }
    Mensaje(error)

    if (aviso) {
        AlertDialog(
            onDismissRequest = { aviso = false },
            title = { Text("Aviso de privacidad") },
            text = {
                Text(
                    "Se enviarán el texto de este PDF y los datos de la actividad a tu servidor de SIDII, que los manda a un servicio externo de IA (Groq) para revisarlos.\n\n" +
                        "Las imágenes (firmas y páginas escaneadas) no se envían a la IA. El resultado es preliminar: no valida firmas ni la autenticidad del documento.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    aviso = false
                    analizando = true
                    alcance.launch {
                        try {
                            resultado = contenedor.repositorio.preauditoria(archivo, datosActividad())
                        } catch (e: ApiException) {
                            error = e.message
                        } catch (e: SinConexionException) {
                            error = "Sin conexión con el servidor. La preauditoría necesita internet."
                        } catch (e: Exception) {
                            error = "No se pudo completar la preauditoría."
                        } finally {
                            analizando = false
                        }
                    }
                }) { Text("Enviar y analizar") }
            },
            dismissButton = { TextButton(onClick = { aviso = false }) { Text("Cancelar") } },
        )
    }

    resultado?.let { ResultadoPreauditoria(it) }
}

@Composable
private fun TituloPreauditoria(texto: String) {
    Text(texto, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
}

@Composable
private fun Etiqueta(texto: String, color: Color) {
    Surface(color = color, contentColor = Color.White, shape = RoundedCornerShape(50)) {
        Text(texto, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
    }
}

@Composable
private fun ResultadoPreauditoria(p: PreauditoriaIA) {
    val r = p.resultado
    Tarjeta(colorLateral = colorNivel(r.nivelRelacion)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Relación del PDF con los datos: ", fontWeight = FontWeight.SemiBold)
            Etiqueta(r.nivelRelacion, colorNivel(r.nivelRelacion))
        }
        Spacer(Modifier.height(6.dp))
        Text(r.resumen)
    }
    if (r.hallazgos.isNotEmpty()) {
        TituloPreauditoria("Hallazgos (${r.hallazgos.size})")
        r.hallazgos.forEach { TarjetaHallazgo(it) }
    }
    ListaTextos("Recomendaciones", r.recomendaciones)
    ListaTextos("Limitaciones del análisis", r.limitaciones)
    Text(
        r.aviso + if (r.modelo.isNotBlank()) " Modelo: ${r.modelo}." else "",
        style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(top = 10.dp),
    )
}

@Composable
private fun TarjetaHallazgo(h: HallazgoIA) {
    Tarjeta(colorLateral = colorGravedad(h.gravedad)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Etiqueta(h.gravedad, colorGravedad(h.gravedad))
            Text("  ${h.categoria}", style = MaterialTheme.typography.labelMedium)
        }
        Text(h.titulo, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
        if (h.detalle.isNotBlank()) Text(h.detalle, style = MaterialTheme.typography.bodyMedium)
        if (h.cita.isNotBlank()) {
            Text("“${h.cita}”", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, modifier = Modifier.padding(top = 4.dp))
        }
        val fuente = when (h.fuente) {
            "documento" -> "Fuente: texto del PDF (cita verificada)"
            "datos_actividad" -> "Fuente: datos capturados"
            "calculo" -> "Fuente: cálculo"
            "no_verificada" -> "Fuente: no verificada en el PDF — revísalo a mano"
            else -> null
        }
        fuente?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 4.dp)) }
    }
}

@Composable
private fun ListaTextos(titulo: String, elementos: List<String>) {
    if (elementos.isEmpty()) return
    TituloPreauditoria(titulo)
    Column { elementos.forEach { Text("•  $it", modifier = Modifier.padding(vertical = 2.dp)) } }
}
