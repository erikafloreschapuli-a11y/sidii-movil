@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package mx.edu.utpuebla.sidii.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mx.edu.utpuebla.sidii.Contenedor
import mx.edu.utpuebla.sidii.alertas.Notificaciones
import mx.edu.utpuebla.sidii.core.AccionAlerta
import mx.edu.utpuebla.sidii.core.Alerta
import mx.edu.utpuebla.sidii.core.ApiException
import mx.edu.utpuebla.sidii.core.Semaforo
import mx.edu.utpuebla.sidii.core.SinConexionException

private val ESTADOS = mapOf(
    "abierta" to "Abierta", "pospuesta" to "Pospuesta", "prorroga" to "En prórroga", "revision" to "En revisión",
    "resuelta" to "Resuelta", "cerrada" to "Atendida", "informativa" to "Aviso",
)
private val ACCIONES_CON_COMENTARIO = setOf("solicitar_prorroga", "solicitar_revision")

private fun colorSeveridad(severidad: String) = when (severidad) {
    "critica" -> Color(0xFFC62828)
    "alta" -> Color(0xFFEF6C00)
    "media" -> Color(0xFF1565C0)
    else -> Color(0xFF71717A)
}

@Composable
fun PantallaAlertas(contenedor: Contenedor, alertaResaltada: String?, alCambiarContador: (Int, Boolean) -> Unit) {
    val contexto = LocalContext.current
    val alcance = rememberCoroutineScope()
    var todas by rememberSaveable { mutableStateOf(false) }
    var alertas by remember { mutableStateOf<List<Alerta>?>(null) }
    var desdeCache by remember { mutableStateOf(false) }
    var mensaje by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var recarga by remember { mutableIntStateOf(0) }
    var conComentario by remember { mutableStateOf<Pair<Alerta, AccionAlerta>?>(null) }
    var notificacionesActivas by remember { mutableStateOf(Notificaciones.permitidas(contexto)) }
    val lista = rememberLazyListState()

    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificacionesActivas = Notificaciones.permitidas(contexto)
        if (notificacionesActivas) contenedor.programarRevisionDeAlertas()
    }

    suspend fun cargar() {
        try {
            val resultado = contenedor.repositorio.alertas(todas)
            alertas = resultado.datos
            desdeCache = resultado.desdeCache
            runCatching { contenedor.repositorio.resumenAlertas() }.onSuccess {
                alCambiarContador(it.total, (it.porSeveridad["critica"] ?: 0) > 0)
            }
        } catch (e: ApiException) {
            mensaje = (e.message ?: "No se pudieron cargar las alertas.") to true
        } catch (e: SinConexionException) {
            mensaje = "Sin conexión y sin alertas guardadas en este dispositivo." to true
        }
    }

    LaunchedEffect(todas, recarga) {
        while (true) { cargar(); delay(60_000) }
    }

    fun ejecutar(alerta: Alerta, accion: AccionAlerta, comentario: String? = null) {
        if (accion.modo != "servidor") {
            alcance.launch { runCatching { contenedor.repositorio.marcarLeida(alerta.id) }; recarga++ }
            return
        }
        alcance.launch {
            try {
                mensaje = contenedor.repositorio.accionAlerta(alerta.id, accion.id, comentario) to false
            } catch (e: ApiException) {
                mensaje = (e.message ?: "No se pudo completar la acción.") to true
            } catch (e: SinConexionException) {
                mensaje = "Sin conexión: intenta de nuevo cuando tengas internet." to true
            }
            recarga++
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Text("Seguimiento", style = MaterialTheme.typography.labelMedium)
        Text("Alertas", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Tarjeta(colorLateral = if (notificacionesActivas) Color(0xFF2E7D32) else Color(0xFFEF6C00)) {
            Text("Notificaciones", fontWeight = FontWeight.SemiBold)
            Text(
                if (notificacionesActivas) "Este dispositivo recibe alertas con botones para responder sin abrir SIDII (se revisan cada 15 minutos)."
                else "Activa las notificaciones para recibir alertas y responderlas desde la propia notificación.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(Modifier.padding(top = 8.dp)) {
                if (!notificacionesActivas) {
                    Button(onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) pedirPermiso.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else mensaje = "Activa las notificaciones de SIDII en los ajustes del teléfono." to true
                    }) { Text("Activar notificaciones") }
                } else {
                    OutlinedButton(onClick = {
                        Notificaciones.mostrarSistema(contexto, "🔔 Notificación de prueba", "Si ves este mensaje, las alertas de SIDII llegan a este dispositivo.")
                    }) { Text("Enviar prueba") }
                    Spacer(Modifier.padding(4.dp))
                    OutlinedButton(onClick = { contenedor.revisarAlertasAhora() }) { Text("Revisar ahora") }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = !todas, onClick = { todas = false }, label = { Text("Pendientes") })
            Spacer(Modifier.padding(3.dp))
            FilterChip(selected = todas, onClick = { todas = true }, label = { Text("Historial") })
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { alcance.launch { runCatching { contenedor.repositorio.marcarTodasLeidas() }; recarga++ } }) { Text("Marcar leídas") }
        }
        if (desdeCache) Mensaje("Sin conexión: se muestran las últimas alertas guardadas.", esError = false)
        mensaje?.let { (texto, esError) -> Mensaje(texto, esError) }

        val datos = alertas
        LaunchedEffect(datos, alertaResaltada) {
            val indice = datos?.indexOfFirst { it.id == alertaResaltada } ?: -1
            if (indice >= 0) lista.animateScrollToItem(indice)
        }
        LazyColumn(state = lista, modifier = Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
            when {
                datos == null -> item { Text("Cargando alertas…", modifier = Modifier.padding(16.dp)) }
                datos.isEmpty() -> item { Text(if (todas) "Aún no hay alertas en tu historial." else "No tienes alertas pendientes. 🎉", modifier = Modifier.padding(16.dp)) }
                else -> items(datos, key = { it.id }) { alerta ->
                    TarjetaAlerta(
                        alerta = alerta,
                        resaltada = alerta.id == alertaResaltada,
                        alAccion = { accion -> if (accion.id in ACCIONES_CON_COMENTARIO) conComentario = alerta to accion else ejecutar(alerta, accion) },
                        alMarcarLeida = { alcance.launch { runCatching { contenedor.repositorio.marcarLeida(alerta.id) }; recarga++ } },
                    )
                }
            }
        }
    }

    conComentario?.let { (alerta, accion) ->
        var comentario by remember(alerta.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { conComentario = null },
            title = { Text(accion.titulo) },
            text = { OutlinedTextField(comentario, { comentario = it.take(500) }, label = { Text("Comentario opcional") }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { Button(onClick = { ejecutar(alerta, accion, comentario); conComentario = null }) { Text("Enviar") } },
            dismissButton = { TextButton(onClick = { conComentario = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun TarjetaAlerta(alerta: Alerta, resaltada: Boolean, alAccion: (AccionAlerta) -> Unit, alMarcarLeida: () -> Unit) {
    // En alertas del semáforo se usa el color del nivel (igual que la PWA).
    val programado = alerta.numero("programado")
    val realizado = alerta.numero("realizado")
    val nivel = if (programado != null && realizado != null) Semaforo.calcular(realizado, programado) else null
    val color = nivel?.takeIf { it.porcentaje != null }?.let { Color(it.hex) } ?: colorSeveridad(alerta.severidad)

    Surface(
        tonalElevation = if (resaltada) 6.dp else 0.dp,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    ) {
        Tarjeta(colorLateral = color) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
                Surface(color = color, contentColor = Color.White, shape = MaterialTheme.shapes.extraLarge) {
                    Text(alerta.etiqueta.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                }
                Text(ESTADOS[alerta.estado] ?: alerta.estado, style = MaterialTheme.typography.labelSmall)
                if (!alerta.leida) Text("● nueva", color = color, style = MaterialTheme.typography.labelSmall)
            }
            Text(alerta.titulo, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
            Text(alerta.mensaje, style = MaterialTheme.typography.bodySmall)
            if (nivel != null && nivel.porcentaje != null) {
                Spacer(Modifier.height(8.dp))
                InsigniaSemaforo(nivel)
                BarraSemaforo(nivel, Modifier.padding(top = 6.dp))
            }
            val extra = listOfNotNull(
                alerta.texto("periodoNombre"),
                alerta.prorrogaHasta?.takeIf { alerta.estado == "prorroga" }?.let { "Prórroga hasta ${it.take(10)}" },
            )
            if (extra.isNotEmpty()) Text(extra.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 4.dp))
            val historial = alerta.historial.filter { it.accion != "creada" }
            if (historial.isNotEmpty()) {
                Text(
                    "Historial: " + historial.takeLast(3).joinToString(" · ") { it.accion + if (it.via == "push") " (notificación)" else "" },
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 4.dp),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                alerta.acciones.forEach { accion ->
                    if (accion.modo == "servidor") Button(onClick = { alAccion(accion) }) { Text(accion.titulo) }
                    else OutlinedButton(onClick = { alAccion(accion) }) { Text(accion.titulo) }
                }
                if (!alerta.leida) TextButton(onClick = alMarcarLeida) { Text("Marcar como leída") }
            }
        }
    }
}
