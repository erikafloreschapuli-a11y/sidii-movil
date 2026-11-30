@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package mx.edu.utpuebla.sidii.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mx.edu.utpuebla.sidii.Contenedor
import mx.edu.utpuebla.sidii.core.ApiException
import mx.edu.utpuebla.sidii.core.Catalogo
import mx.edu.utpuebla.sidii.core.Envio
import mx.edu.utpuebla.sidii.core.Periodos
import mx.edu.utpuebla.sidii.core.RegistroDatos
import mx.edu.utpuebla.sidii.core.Semaforo
import mx.edu.utpuebla.sidii.core.Sesion
import mx.edu.utpuebla.sidii.core.SinConexionException

private fun mensajeDe(error: Exception) = when (error) {
    is ApiException -> error.message ?: "Ocurrió un error."
    is SinConexionException -> "Sin conexión y sin datos guardados en este dispositivo."
    else -> "Ocurrió un error inesperado."
}

/** Periodos que se pueden capturar: el vigente más los habilitados por SUPER_ADMIN. */
@Composable
private fun rememberPeriodosHabilitados(contenedor: Contenedor): Set<Int> {
    var habilitados by remember { mutableStateOf(setOf(Periodos.actual())) }
    LaunchedEffect(Unit) {
        habilitados = runCatching { contenedor.repositorio.periodos().datos.activePeriods.toSet() }.getOrDefault(setOf(Periodos.actual()))
    }
    return habilitados
}

@Composable
fun PantallaCaptura(contenedor: Contenedor) {
    val alcance = rememberCoroutineScope()
    val habilitados = rememberPeriodosHabilitados(contenedor)
    var formulario by remember { mutableStateOf(FormularioRegistro()) }
    var mensaje by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var guardando by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp)) {
        Text("Captura", style = MaterialTheme.typography.labelMedium)
        Text("Cargar datos", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        CamposRegistro(formulario, { formulario = it }, habilitados)
        mensaje?.let { (texto, esError) -> Mensaje(texto, esError) }
        Spacer(Modifier.height(12.dp))
        Button(
            enabled = !guardando,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            onClick = {
                val error = formulario.validar()
                if (error != null) { mensaje = error to true; return@Button }
                guardando = true
                alcance.launch {
                    try {
                        val envio = contenedor.repositorio.guardar(formulario.aEntrada())
                        mensaje = when (envio) {
                            Envio.ENVIADO -> "Datos guardados correctamente." to false
                            Envio.EN_COLA -> "Datos guardados en este dispositivo. Se sincronizarán automáticamente al recuperar la conexión." to false
                        }
                        formulario = FormularioRegistro()
                        contenedor.revisarAlertasAhora()
                    } catch (e: Exception) {
                        mensaje = mensajeDe(e) to true
                    } finally {
                        guardando = false
                    }
                }
            },
        ) { Text(if (guardando) "Guardando…" else "Guardar datos") }
    }
}

@Composable
fun PantallaGestion(contenedor: Contenedor, sesion: Sesion) {
    val alcance = rememberCoroutineScope()
    val habilitados = rememberPeriodosHabilitados(contenedor)
    var registros by remember { mutableStateOf<List<RegistroDatos>?>(null) }
    var desdeCache by remember { mutableStateOf(false) }
    var mensaje by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var filtro by rememberSaveable { mutableStateOf<String?>(null) }
    var editando by remember { mutableStateOf<RegistroDatos?>(null) }
    var eliminando by remember { mutableStateOf<RegistroDatos?>(null) }
    var recarga by remember { mutableStateOf(0) }

    LaunchedEffect(recarga) {
        // Igual que la PWA: se refresca solo cada 20 s mientras la pantalla está abierta.
        while (true) {
            try {
                val resultado = contenedor.repositorio.datos()
                registros = resultado.datos
                desdeCache = resultado.desdeCache
            } catch (e: Exception) {
                if (registros == null) mensaje = mensajeDe(e) to true
            }
            delay(20_000)
        }
    }

    val lista = registros
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Text("Registros", style = MaterialTheme.typography.labelMedium)
        Text("Gestión de datos", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (desdeCache) Mensaje("Sin conexión: se muestran los últimos datos guardados.", esError = false)
        mensaje?.let { (texto, esError) -> Mensaje(texto, esError) }
        if (lista == null) {
            Text("Cargando registros…", modifier = Modifier.padding(16.dp))
            return@Column
        }
        val evaluados = lista.map { it to Semaforo.evaluar(it) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = filtro == null, onClick = { filtro = null }, label = { Text("Todos ${lista.size}") })
            (Semaforo.NIVELES + Semaforo.SIN_META).forEach { nivel ->
                val cuenta = evaluados.count { it.second.global.clave == nivel.clave }
                FilterChip(selected = filtro == nivel.clave, onClick = { filtro = nivel.clave }, label = { Text("${nivel.nombre} $cuenta") })
            }
        }
        val visibles = evaluados.filter { filtro == null || it.second.global.clave == filtro }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
            if (visibles.isEmpty()) item { Text("No hay registros.", modifier = Modifier.padding(16.dp)) }
            items(visibles, key = { it.first.id }) { (registro, semaforo) ->
                Tarjeta(colorLateral = Color(semaforo.global.hex)) {
                    Text(
                        listOfNotNull(Catalogo.nombreTipo(registro.tipo), registro.subtipo?.takeIf { it.isNotBlank() }).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(registro.indicador.orEmpty(), fontWeight = FontWeight.SemiBold)
                    Text(registro.resumen.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    registro.periodos.forEachIndexed { i, periodo ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                            Text(
                                "${Periodos.CORTOS.getOrElse(Periodos.indice(periodo.nombre, i)) { periodo.nombre }}: ${numero(periodo.realizado)} / ${numero(periodo.programado)}",
                                modifier = Modifier.width(150.dp), style = MaterialTheme.typography.bodySmall,
                            )
                            InsigniaSemaforo(semaforo.periodos[i])
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        Text("Global: ", style = MaterialTheme.typography.bodySmall)
                        InsigniaSemaforo(semaforo.global)
                    }
                    // USER solo recibe sus propios registros y ADMIN los de todos, así que todos se pueden editar.
                    // El servidor vuelve a validar que sea el dueño o un administrador.
                    Row(Modifier.padding(top = 8.dp)) {
                        OutlinedButton(onClick = { editando = registro }) { Text("Editar") }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { eliminando = registro }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
                    }                }
            }
        }
    }

    editando?.let { registro ->
        var formulario by remember(registro.id) { mutableStateOf(FormularioRegistro.desde(registro)) }
        var errorEdicion by remember(registro.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editando = null },
            title = { Text("Editar registro") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    CamposRegistro(formulario, { formulario = it }, habilitados)
                    Mensaje(errorEdicion)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val error = formulario.validar()
                    if (error != null) { errorEdicion = error; return@Button }
                    alcance.launch {
                        try {
                            val envio = contenedor.repositorio.actualizar(registro.id, formulario.aEntrada())
                            mensaje = (if (envio == Envio.ENVIADO) "Registro actualizado." else "Cambio guardado en el dispositivo; se enviará al recuperar la conexión.") to false
                            editando = null
                            recarga++
                            contenedor.revisarAlertasAhora()
                        } catch (e: Exception) {
                            errorEdicion = mensajeDe(e)
                        }
                    }
                }) { Text("Guardar cambios") }
            },
            dismissButton = { TextButton(onClick = { editando = null }) { Text("Cancelar") } },
        )
    }

    eliminando?.let { registro ->
        AlertDialog(
            onDismissRequest = { eliminando = null },
            title = { Text("¿Eliminar este registro?") },
            text = { Text(registro.indicador.orEmpty()) },
            confirmButton = {
                Button(onClick = {
                    alcance.launch {
                        try {
                            val envio = contenedor.repositorio.eliminar(registro.id, registro.indicador.orEmpty())
                            mensaje = (if (envio == Envio.ENVIADO) "Registro eliminado." else "Eliminación guardada en el dispositivo; se enviará al recuperar la conexión.") to false
                            recarga++
                        } catch (e: Exception) {
                            mensaje = mensajeDe(e) to true
                        } finally {
                            eliminando = null
                        }
                    }
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { eliminando = null }) { Text("Cancelar") } },
        )
    }
}

internal fun numero(valor: Double?): String {
    val v = valor ?: 0.0
    return if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
}
