package mx.edu.utpuebla.sidii.ui

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.io.File

/**
 * Firma dibujada con el dedo. Es temporal (como en el diseño del Producto 1):
 * se usa para el PDF que se genere en esta sesión y no se guarda en el borrador.
 */
@Composable
fun DialogoFirmaDibujada(rol: String, destino: File, alCerrar: () -> Unit, alGuardar: (File) -> Unit) {
    val trazos = remember { mutableStateListOf<List<Offset>>() }
    var actual by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var tamano by remember { mutableStateOf(IntSize.Zero) }
    val grosor = with(LocalDensity.current) { 3.dp.toPx() }
    val tinta = Color(0xFF14145A)

    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Firma de $rol") },
        text = {
            Column {
                Text(
                    "Firma con tu dedo en el recuadro. Esta firma es temporal: se usa solo para el PDF que generes ahora y no se guarda en el borrador.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Box(
                    contentAlignment = Alignment.BottomCenter,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .fillMaxWidth()
                        .height(180.dp)
                        .background(Color.White, RoundedCornerShape(8.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
                ) {
                    Canvas(
                        Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .onSizeChanged { tamano = it }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { inicio -> actual = listOf(inicio) },
                                    onDrag = { cambio, _ -> actual = actual + cambio.position },
                                    onDragEnd = { if (actual.size > 1) trazos += actual; actual = emptyList() },
                                    onDragCancel = { actual = emptyList() },
                                )
                            },
                    ) {
                        (trazos + listOf(actual)).forEach { puntos ->
                            if (puntos.size < 2) return@forEach
                            val camino = Path().apply { moveTo(puntos.first().x, puntos.first().y); puntos.drop(1).forEach { lineTo(it.x, it.y) } }
                            drawPath(camino, tinta, style = Stroke(width = grosor, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                    Text("Firma aquí", style = MaterialTheme.typography.labelSmall, color = Color.Gray, modifier = Modifier.padding(bottom = 6.dp))
                }
                TextButton(onClick = { trazos.clear(); actual = emptyList() }) { Text("Borrar trazo") }
            }
        },
        confirmButton = {
            Button(enabled = trazos.isNotEmpty() && tamano.width > 0, onClick = {
                // Se dibuja la firma en una imagen PNG con fondo transparente, recortada a su contenido.
                val todos = trazos.flatten()
                val margen = grosor * 2
                val izq = (todos.minOf { it.x } - margen).coerceAtLeast(0f)
                val arr = (todos.minOf { it.y } - margen).coerceAtLeast(0f)
                val der = (todos.maxOf { it.x } + margen).coerceAtMost(tamano.width.toFloat())
                val aba = (todos.maxOf { it.y } + margen).coerceAtMost(tamano.height.toFloat())
                val ancho = (der - izq).toInt().coerceAtLeast(1)
                val alto = (aba - arr).toInt().coerceAtLeast(1)
                val mapa = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
                val lienzo = android.graphics.Canvas(mapa)
                val pintura = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.rgb(20, 20, 90); style = Paint.Style.STROKE
                    strokeWidth = grosor; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
                }
                trazos.forEach { puntos ->
                    val camino = android.graphics.Path().apply {
                        moveTo(puntos.first().x - izq, puntos.first().y - arr)
                        puntos.drop(1).forEach { lineTo(it.x - izq, it.y - arr) }
                    }
                    lienzo.drawPath(camino, pintura)
                }
                destino.parentFile?.mkdirs()
                destino.outputStream().use { mapa.compress(Bitmap.CompressFormat.PNG, 100, it) }
                mapa.recycle()
                alGuardar(destino)
            }) { Text("Usar firma") }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}
