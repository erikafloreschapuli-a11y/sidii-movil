@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package mx.edu.utpuebla.sidii.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mx.edu.utpuebla.sidii.core.Asistente
import mx.edu.utpuebla.sidii.core.DestinoAyuda
import mx.edu.utpuebla.sidii.core.HistorialAyuda
import mx.edu.utpuebla.sidii.core.MensajeAyuda

private val SUGERENCIAS = listOf("¿Cómo capturo datos?", "¿Qué periodo está vigente?", "Generar evidencias PDF", "Exportar gráficas", "¿Qué hace cada rol?")

/** Asistente de ayuda en una hoja inferior. `alIr` lleva a la pantalla sugerida. */
@Composable
fun PantallaAyuda(
    usuario: String,
    preguntarIA: suspend (String, List<MensajeAyuda>) -> String,
    alIr: (DestinoAyuda) -> Unit,
    alCerrar: () -> Unit,
) {
    val context = LocalContext.current
    val historial = remember(usuario) { HistorialAyuda(context, usuario) }
    val mensajes = remember { mutableStateListOf<MensajeAyuda>() }
    var pregunta by remember { mutableStateOf("") }
    var pensando by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()
    val lista = rememberLazyListState()
    val hoja = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(usuario) {
        mensajes.clear()
        mensajes.addAll(historial.leer().ifEmpty { listOf(MensajeAyuda(false, Asistente.SALUDO)) })
    }
    LaunchedEffect(mensajes.size) { if (mensajes.isNotEmpty()) lista.animateScrollToItem(mensajes.lastIndex) }

    // Con internet responde la IA (a través del backend); si falla o no hay red, responden las reglas locales.
    fun preguntar(texto: String) {
        val limpio = texto.trim().take(500)
        if (limpio.isEmpty() || pensando) return
        val previos = mensajes.toList()
        mensajes += MensajeAyuda(true, limpio)
        pregunta = ""
        pensando = true
        alcance.launch {
            val local = Asistente.responder(limpio)
            val respuesta = try {
                MensajeAyuda(false, preguntarIA(limpio, previos), local.destino?.name, local.etiquetaDestino, origen = "ia")
            } catch (e: Exception) {
                MensajeAyuda(false, local.texto, local.destino?.name, local.etiquetaDestino, origen = "basica")
            }
            mensajes += respuesta
            pensando = false
            historial.guardar(mensajes.toList())
        }
    }

    ModalBottomSheet(onDismissRequest = alCerrar, sheetState = hoja) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Asistente de ayuda", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    mensajes.clear(); mensajes += MensajeAyuda(false, Asistente.SALUDO)
                    alcance.launch { historial.borrar() }
                }) { Text("Borrar") }
            }
            Text(
                "Con internet responde con IA (Groq) a través del servidor de SIDII; sin internet da respuestas básicas. No escribas contraseñas ni datos personales.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary,
            )
            LazyColumn(state = lista, modifier = Modifier.fillMaxWidth().height(380.dp).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(mensajes) { mensaje -> Burbuja(mensaje) { destino -> alIr(destino) } }
                if (pensando) item { Text("Pensando…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SUGERENCIAS.forEach { AssistChip(onClick = { preguntar(it) }, label = { Text(it) }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                OutlinedTextField(
                    pregunta, { pregunta = it }, placeholder = { Text("Escribe tu pregunta") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { preguntar(pregunta) }),
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Button(onClick = { preguntar(pregunta) }, enabled = pregunta.isNotBlank() && !pensando) { Text("Enviar") }
            }
        }
    }
}

@Composable
private fun Burbuja(mensaje: MensajeAyuda, alIr: (DestinoAyuda) -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mensaje.deUsuario) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(
            color = if (mensaje.deUsuario) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (mensaje.deUsuario) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(mensaje.texto, style = MaterialTheme.typography.bodyMedium)
                when (mensaje.origen) {
                    "ia" -> Text("Respuesta generada con IA · puede contener errores", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                    "basica" -> Text("Respuesta básica (sin conexión con la IA)", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                }
                val destino = mensaje.destino?.let { nombre -> DestinoAyuda.entries.firstOrNull { it.name == nombre } }
                if (destino != null) {
                    TextButton(onClick = { alIr(destino) }) { Text(mensaje.etiqueta ?: "Abrir") }
                }
            }
        }
    }
}
