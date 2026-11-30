@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package mx.edu.utpuebla.sidii.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import mx.edu.utpuebla.sidii.Contenedor
import mx.edu.utpuebla.sidii.core.Catalogo
import mx.edu.utpuebla.sidii.core.GeneradorPdf
import mx.edu.utpuebla.sidii.core.Periodos
import mx.edu.utpuebla.sidii.core.RegistroDatos
import mx.edu.utpuebla.sidii.core.Semaforo

private data class Barra(val nombre: String, val programado: Double, val realizado: Double)

@Composable
fun PantallaGraficas(contenedor: Contenedor) {
    var registros by remember { mutableStateOf<List<RegistroDatos>?>(null) }
    var desdeCache by remember { mutableStateOf(false) }
    var tipo by rememberSaveable { mutableStateOf("actividad") }
    var periodo by rememberSaveable { mutableStateOf(-1) } // -1 = todos
    var reporte by remember { mutableStateOf<File?>(null) }
    var aviso by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var exportando by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        while (true) {
            runCatching { contenedor.repositorio.datos() }.onSuccess { registros = it.datos; desdeCache = it.desdeCache }
            delay(20_000)
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Seguimiento", style = MaterialTheme.typography.labelMedium)
        Text("Visualizador de gráficas", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (desdeCache) Mensaje("Sin conexión: datos guardados en el dispositivo.", esError = false)
        val lista = registros ?: run { Text("Cargando…", modifier = Modifier.padding(16.dp)); return@Column }

        // Resumen del semáforo (mismo cálculo que /data/semaforo/resumen)
        val evaluados = lista.map { it to Semaforo.evaluar(it).global }
        Spacer(Modifier.height(12.dp))
        Text("Cumplimiento de indicadores", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            (Semaforo.NIVELES + Semaforo.SIN_META).forEach { nivel ->
                InsigniaSemaforo(nivel.copy(porcentaje = null, nombre = "${nivel.nombre}: ${evaluados.count { it.second.clave == nivel.clave }}"))
            }
        }
        val atencion = evaluados.filter { Semaforo.requiereAtencion(it.second) }.sortedBy { it.second.porcentaje ?: 0.0 }
        if (atencion.isNotEmpty()) {
            Text("Requieren atención (rojo y naranja)", style = MaterialTheme.typography.labelLarge)
            atencion.take(10).forEach { (registro, nivel) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                    InsigniaSemaforo(nivel)
                    Text("  ${registro.indicador.orEmpty()}", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Catalogo.TIPOS.forEach { (clave, nombre) -> FilterChip(selected = tipo == clave, onClick = { tipo = clave }, label = { Text(nombre) }) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = periodo == -1, onClick = { periodo = -1 }, label = { Text("Todos") })
            Periodos.CORTOS.forEachIndexed { i, nombre -> FilterChip(selected = periodo == i, onClick = { periodo = i }, label = { Text(nombre) }) }
        }

        // Barras de programado contra realizado, agrupadas por subtipo (o por indicador en fin y propósito)
        val barras = lista.filter { it.tipo == tipo }
            .groupBy { it.subtipo?.takeIf { s -> s.isNotBlank() } ?: it.indicador.orEmpty().ifBlank { "Sin nombre" } }
            .map { (nombre, grupo) ->
                val periodosElegidos = grupo.flatMap { r -> r.periodos.filterIndexed { i, p -> periodo == -1 || Periodos.indice(p.nombre, i) == periodo } }
                Barra(nombre, periodosElegidos.sumOf { it.programado ?: 0.0 }, periodosElegidos.sumOf { it.realizado ?: 0.0 })
            }
            .sortedBy { it.nombre }
        val maximo = barras.maxOfOrNull { maxOf(it.programado, it.realizado) }?.takeIf { it > 0 } ?: 1.0

        Spacer(Modifier.height(8.dp))
        Button(enabled = !exportando, onClick = {
            exportando = true; aviso = null; reporte = null
            alcance.launch {
                runCatching {
                    val filtro = "${Catalogo.nombreTipo(tipo)} · ${if (periodo == -1) "Todos los periodos" else Periodos.NOMBRES[periodo]}"
                    GeneradorPdf.reporteGraficas(
                        context, filtro,
                        conteo = (Semaforo.NIVELES + Semaforo.SIN_META).map { n -> n to evaluados.count { it.second.clave == n.clave } },
                        atencion = atencion.map { (r, n) -> r.indicador.orEmpty().ifBlank { "Sin nombre" } to n },
                        barras = barras.map { GeneradorPdf.BarraReporte(it.nombre, it.programado, it.realizado) },
                    )
                }.onSuccess { reporte = it; aviso = "Reporte listo." to false }
                    .onFailure { aviso = "No se pudo generar el reporte: ${it.message}" to true }
                exportando = false
            }
        }) { Text(if (exportando) "Generando…" else "Exportar PDF") }
        aviso?.let { Mensaje(it.first, esError = it.second) }
        reporte?.let { AccionesPdf(it, "Reporte_Graficas_SIDII.pdf") { t, e -> aviso = t to e } }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(12.dp).height(8.dp).background(Color(0xFFA1A1AA)))
            Text(" Programado   ", style = MaterialTheme.typography.labelSmall)
            Box(Modifier.width(12.dp).height(8.dp).background(Color(0xFF2E7D32)))
            Text(" Realizado (el color es el semáforo)", style = MaterialTheme.typography.labelSmall)
        }
        if (barras.isEmpty()) Text("No hay datos para los filtros seleccionados.", modifier = Modifier.padding(vertical = 12.dp))
        barras.forEach { barra ->
            val nivel = Semaforo.calcular(barra.realizado, barra.programado)
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(barra.nombre, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BarraHorizontal(barra.programado / maximo, Color(0xFFA1A1AA), numero(barra.programado))
                BarraHorizontal(barra.realizado / maximo, Color(nivel.hex), "${numero(barra.realizado)} · ${Semaforo.formatoPorcentaje(nivel)}")
            }
        }
        Spacer(Modifier.height(88.dp)) // espacio para el botón "Ayuda"
    }
}

@Composable
private fun BarraHorizontal(fraccion: Double, color: Color, etiqueta: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
        Box(Modifier.weight(1f)) {
            Box(
                Modifier
                    .fillMaxWidth(fraccion.coerceIn(0.01, 1.0).toFloat())
                    .height(10.dp)
                    .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                    .background(color)
            )
        }
        Text("  $etiqueta", style = MaterialTheme.typography.labelSmall)
    }
}
