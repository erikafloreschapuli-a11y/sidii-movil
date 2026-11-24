package mx.edu.utpuebla.sidii.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mx.edu.utpuebla.sidii.core.Catalogo
import mx.edu.utpuebla.sidii.core.NivelSemaforo
import mx.edu.utpuebla.sidii.core.PeriodoDato
import mx.edu.utpuebla.sidii.core.Periodos
import mx.edu.utpuebla.sidii.core.RegistroDatos
import mx.edu.utpuebla.sidii.core.RegistroEntrada
import mx.edu.utpuebla.sidii.core.Semaforo

/** Insignia del semáforo (mismos colores que `.sem-badge` en la PWA). */
@Composable
fun InsigniaSemaforo(nivel: NivelSemaforo, modifier: Modifier = Modifier) {
    val texto = if (nivel.porcentaje == null) nivel.nombre else "${nivel.nombre} · ${Semaforo.formatoPorcentaje(nivel)}"
    Surface(color = Color(nivel.hex), contentColor = Color(nivel.tinta), shape = RoundedCornerShape(50), modifier = modifier) {
        Text(texto, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
    }
}

/** Barra de avance del semáforo (como `.sem-barra`). */
@Composable
fun BarraSemaforo(nivel: NivelSemaforo, modifier: Modifier = Modifier) {
    val relleno = ((nivel.porcentaje ?: 0.0) / 100.0).coerceIn(0.0, 1.0).toFloat()
    Box(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Box(Modifier.fillMaxWidth(relleno).height(8.dp).clip(RoundedCornerShape(50)).background(Color(nivel.hex)))
    }
}

@Composable
fun Selector(etiqueta: String, opciones: List<Pair<String, String>>, valor: String, alCambiar: (String) -> Unit, modifier: Modifier = Modifier) {
    var abierto by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(etiqueta, style = MaterialTheme.typography.labelMedium)
        Box {
            OutlinedButton(onClick = { abierto = true }, modifier = Modifier.fillMaxWidth()) {
                Text(opciones.firstOrNull { it.first == valor }?.second ?: "Selecciona", modifier = Modifier.weight(1f))
                Text("▾")
            }
            DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
                opciones.forEach { (clave, texto) ->
                    DropdownMenuItem(text = { Text(texto) }, onClick = { alCambiar(clave); abierto = false })
                }
            }
        }
    }
}

@Composable
fun Mensaje(texto: String?, esError: Boolean = true) {
    if (texto.isNullOrBlank()) return
    Surface(
        color = if (esError) MaterialTheme.colorScheme.errorContainer else Color(0xFFE3F1E5),
        contentColor = if (esError) MaterialTheme.colorScheme.onErrorContainer else Color(0xFF1B5E20),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    ) { Text(texto, modifier = Modifier.padding(12.dp)) }
}

@Composable
fun Tarjeta(colorLateral: Color? = null, contenido: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            if (colorLateral != null) Box(Modifier.width(5.dp).fillMaxHeight().background(colorLateral))
            Column(Modifier.padding(14.dp)) { contenido() }
        }
    }
}

/** Estado editable del formulario de un registro (captura y edición). */
data class FormularioRegistro(
    val tipo: String = "",
    val subtipo: String = "",
    val resumen: String = "",
    val indicador: String = "",
    val programado: List<String> = List(3) { "" },
    val realizado: List<String> = List(3) { "" },
) {
    fun numero(texto: String): Double? = texto.replace(",", ".").trim().ifBlank { "0" }.toDoubleOrNull()

    /** Devuelve el mensaje de error o null si es válido (mismas reglas que la PWA y el backend). */
    fun validar(): String? = when {
        tipo.isBlank() -> "Selecciona el tipo de dato."
        Catalogo.SUBTIPOS[tipo].orEmpty().isNotEmpty() && subtipo.isBlank() -> "Selecciona un subtipo."
        resumen.isBlank() || indicador.isBlank() -> "Escribe el resumen narrativo y el indicador."
        (programado + realizado).any { numero(it) == null } -> "Programado y realizado deben ser números."
        (programado + realizado).any { (numero(it) ?: 0.0) < 0 } -> "Programado y realizado no pueden ser negativos."
        else -> null
    }

    fun aEntrada() = RegistroEntrada(
        tipo = tipo,
        subtipo = subtipo,
        resumen = resumen.trim(),
        indicador = indicador.trim(),
        periodos = Periodos.NOMBRES.mapIndexed { i, nombre -> PeriodoDato(nombre, numero(programado[i]) ?: 0.0, numero(realizado[i]) ?: 0.0) },
    )

    companion object {
        private fun aTexto(valor: Double?) = when {
            valor == null || valor == 0.0 -> ""
            valor % 1.0 == 0.0 -> valor.toLong().toString()
            else -> valor.toString()
        }

        fun desde(registro: RegistroDatos): FormularioRegistro {
            val porIndice = registro.periodos.mapIndexed { i, p -> Periodos.indice(p.nombre, i) to p }.toMap()
            return FormularioRegistro(
                tipo = registro.tipo,
                subtipo = registro.subtipo.orEmpty(),
                resumen = registro.resumen.orEmpty(),
                indicador = registro.indicador.orEmpty(),
                programado = List(3) { aTexto(porIndice[it]?.programado) },
                realizado = List(3) { aTexto(porIndice[it]?.realizado) },
            )
        }
    }
}

/** Campos del registro con el semáforo en vivo por periodo. */
@Composable
fun CamposRegistro(formulario: FormularioRegistro, alCambiar: (FormularioRegistro) -> Unit, periodosHabilitados: Set<Int>) {
    Column {
        Selector("Tipo de dato", Catalogo.TIPOS, formulario.tipo, { alCambiar(formulario.copy(tipo = it, subtipo = "")) })
        val subtipos = Catalogo.SUBTIPOS[formulario.tipo].orEmpty()
        if (subtipos.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Selector("Subtipo", subtipos.map { it to it }, formulario.subtipo, { alCambiar(formulario.copy(subtipo = it)) })
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(formulario.resumen, { alCambiar(formulario.copy(resumen = it.take(500))) }, label = { Text("Resumen narrativo") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(formulario.indicador, { alCambiar(formulario.copy(indicador = it.take(500))) }, label = { Text("Indicador") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Periodos.NOMBRES.forEachIndexed { i, nombre ->
            val habilitado = i in periodosHabilitados
            Text(nombre + if (habilitado) "" else " (no habilitado)", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    formulario.programado[i],
                    { valor -> alCambiar(formulario.copy(programado = formulario.programado.toMutableList().also { it[i] = valor })) },
                    label = { Text("Programado") }, enabled = habilitado, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                )
                OutlinedTextField(
                    formulario.realizado[i],
                    { valor -> alCambiar(formulario.copy(realizado = formulario.realizado.toMutableList().also { it[i] = valor })) },
                    label = { Text("Realizado") }, enabled = habilitado, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            val nivel = Semaforo.calcular(formulario.numero(formulario.realizado[i]), formulario.numero(formulario.programado[i]))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                InsigniaSemaforo(nivel)
                val prog = formulario.numero(formulario.programado[i]) ?: 0.0
                val real = formulario.numero(formulario.realizado[i]) ?: 0.0
                if (prog > 0 && real < prog) {
                    val falta = prog - real
                    Text("  Faltan ${if (falta % 1.0 == 0.0) falta.toLong() else falta}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
