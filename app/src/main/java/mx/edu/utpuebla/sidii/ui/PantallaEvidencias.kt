package mx.edu.utpuebla.sidii.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import mx.edu.utpuebla.sidii.Contenedor
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import mx.edu.utpuebla.sidii.core.Catalogo
import mx.edu.utpuebla.sidii.core.Periodos
import mx.edu.utpuebla.sidii.core.Semaforo
import mx.edu.utpuebla.sidii.core.DatosEvidencia
import mx.edu.utpuebla.sidii.core.GeneradorPdf
import mx.edu.utpuebla.sidii.core.RegistroDatos
import mx.edu.utpuebla.sidii.core.Sesion
import mx.edu.utpuebla.sidii.core.json
import java.io.File
import java.security.MessageDigest

/** Borrador del formulario de evidencias, guardado en el celular para no perderlo al cambiar de pantalla. */
@Serializable
data class BorradorEvidencia(
    val clavePP: String = "",
    val nombrePP: String = "",
    val unidad: String = "",
    val universidad: String = "Universidad Tecnológica de Puebla",
    val titulo: String = "",
    val registroId: String = "",
    val justificacion: String = "",
    val descripcion: String = "",
    val evidencias: String = "",
    val titularNombre: String = "",
    val titularPuesto: String = "",
    val enlaceNombre: String = "",
    val enlacePuesto: String = "",
    val adjuntos: List<String> = emptyList(), // nombres de archivo dentro de la carpeta del borrador
)

/** Carpeta privada del borrador de cada usuario (firmas y PDFs adjuntos copiados). */
private class AlmacenEvidencia(context: Context, usuario: String) {
    private val hash = MessageDigest.getInstance("SHA-256").digest(usuario.trim().lowercase().toByteArray()).joinToString("") { "%02x".format(it) }.take(24)
    val carpeta = File(context.filesDir, "evidencias/$hash").apply { mkdirs() }
    private val archivo = File(carpeta, "borrador.json")
    val firmaTitular = File(carpeta, "firma_titular")
    val firmaEnlace = File(carpeta, "firma_enlace")
    val adjuntos = File(carpeta, "adjuntos").apply { mkdirs() }

    suspend fun leer(): BorradorEvidencia = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString(BorradorEvidencia.serializer(), archivo.readText()) }.getOrDefault(BorradorEvidencia())
    }

    suspend fun guardar(borrador: BorradorEvidencia) = withContext(Dispatchers.IO) {
        archivo.writeText(json.encodeToString(BorradorEvidencia.serializer(), borrador))
    }

    suspend fun copiar(context: Context, origen: Uri, destino: File) = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(origen)?.use { entrada -> destino.outputStream().use { entrada.copyTo(it) } }
            ?: error("No se pudo leer el archivo.")
    }
}

private fun nombreDe(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: "documento.pdf"

@Composable
fun PantallaEvidencias(contenedor: Contenedor, sesion: Sesion) {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val almacen = remember(sesion.correo) { AlmacenEvidencia(context, sesion.correo) }
    var borrador by remember { mutableStateOf<BorradorEvidencia?>(null) }
    var registros by remember { mutableStateOf<List<RegistroDatos>>(emptyList()) }
    var versionFirmas by remember { mutableStateOf(0) }
    var generando by remember { mutableStateOf(false) }
    var mensaje by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var resultado by remember { mutableStateOf<File?>(null) }
    var paginas by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    // Firmas dibujadas: temporales (no se guardan en el borrador), como en el diseño del Producto 1.
    var dibujadaTitular by remember { mutableStateOf<File?>(null) }
    var dibujadaEnlace by remember { mutableStateOf<File?>(null) }
    var dibujando by remember { mutableStateOf<String?>(null) }
    val carpetaTemporal = remember { File(context.cacheDir, "firmas_temporales") }

    LaunchedEffect(sesion.correo) {
        borrador = almacen.leer()
        runCatching { contenedor.repositorio.datos() }.onSuccess { registros = it.datos }
    }
    // Guarda el borrador medio segundo después del último cambio
    LaunchedEffect(borrador) { borrador?.let { delay(500); almacen.guardar(it) } }

    fun cambiar(f: (BorradorEvidencia) -> BorradorEvidencia) { borrador = borrador?.let(f) }

    val elegirFirmaTitular = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) alcance.launch { runCatching { almacen.copiar(context, uri, almacen.firmaTitular) }; versionFirmas++ }
    }
    val elegirFirmaEnlace = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) alcance.launch { runCatching { almacen.copiar(context, uri, almacen.firmaEnlace) }; versionFirmas++ }
    }
    val elegirAdjuntos = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) alcance.launch {
            val nuevos = uris.mapNotNull { uri ->
                val nombre = nombreDe(context, uri).replace(Regex("[^\\w.\\- ]"), "_")
                val destino = File(almacen.adjuntos, "${System.currentTimeMillis()}_$nombre")
                runCatching { almacen.copiar(context, uri, destino); destino.name }.getOrNull()
            }
            cambiar { it.copy(adjuntos = it.adjuntos + nuevos) }
        }
    }

    val actual = borrador ?: run { Text("Cargando…", modifier = Modifier.padding(16.dp)); return }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Documentación", style = MaterialTheme.typography.labelMedium)
        Text("Evidencias en PDF", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Se genera en el celular, sin internet. El borrador se guarda solo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)

        TituloSeccion("Encabezado")
        Campo("Clave del PP", actual.clavePP) { v -> cambiar { it.copy(clavePP = v) } }
        Campo("Nombre del PP", actual.nombrePP) { v -> cambiar { it.copy(nombrePP = v) } }
        Campo("Unidad responsable", actual.unidad) { v -> cambiar { it.copy(unidad = v) } }
        Campo("Universidad", actual.universidad) { v -> cambiar { it.copy(universidad = v) } }

        TituloSeccion("Actividad y metas")
        val opciones = registros.map { r ->
            r.id to listOfNotNull(Catalogo.nombreTipo(r.tipo), r.subtipo?.takeIf { it.isNotBlank() }, r.indicador?.take(40)).joinToString(" · ")
        }
        Selector("Indicador (las metas se toman de aquí)", opciones, actual.registroId, { id ->
            val r = registros.firstOrNull { it.id == id }
            cambiar { it.copy(registroId = id, titulo = it.titulo.ifBlank { r?.resumen?.takeIf { s -> s.isNotBlank() } ?: r?.indicador.orEmpty() }) }
        })
        if (registros.isEmpty()) Text("No hay registros todavía. Captura uno en \"Cargar\".", style = MaterialTheme.typography.bodySmall)
        Campo("Título de la actividad", actual.titulo) { v -> cambiar { it.copy(titulo = v) } }

        TituloSeccion("Contenido")
        Campo("Justificación", actual.justificacion, lineas = 3) { v -> cambiar { it.copy(justificacion = v) } }
        Campo("Descripción del beneficio (una por línea)", actual.descripcion, lineas = 3) { v -> cambiar { it.copy(descripcion = v) } }
        Campo("Evidencias (una por línea)", actual.evidencias, lineas = 3) { v -> cambiar { it.copy(evidencias = v) } }

        TituloSeccion("Firmas")
        BloqueFirma("Titular", actual.titularNombre, actual.titularPuesto, almacen.firmaTitular, dibujadaTitular, versionFirmas,
            { v -> cambiar { it.copy(titularNombre = v) } }, { v -> cambiar { it.copy(titularPuesto = v) } },
            alElegir = { elegirFirmaTitular.launch("image/*") }, alDibujar = { dibujando = "Titular" },
            alQuitar = { if (dibujadaTitular != null) { dibujadaTitular?.delete(); dibujadaTitular = null } else almacen.firmaTitular.delete(); versionFirmas++ })
        BloqueFirma("Enlace", actual.enlaceNombre, actual.enlacePuesto, almacen.firmaEnlace, dibujadaEnlace, versionFirmas,
            { v -> cambiar { it.copy(enlaceNombre = v) } }, { v -> cambiar { it.copy(enlacePuesto = v) } },
            alElegir = { elegirFirmaEnlace.launch("image/*") }, alDibujar = { dibujando = "Enlace" },
            alQuitar = { if (dibujadaEnlace != null) { dibujadaEnlace?.delete(); dibujadaEnlace = null } else almacen.firmaEnlace.delete(); versionFirmas++ })
        dibujando?.let { rol ->
            DialogoFirmaDibujada(rol, File(carpetaTemporal, "firma_${rol.lowercase()}_${System.currentTimeMillis()}.png"), alCerrar = { dibujando = null }) { archivo ->
                if (rol == "Titular") { dibujadaTitular?.delete(); dibujadaTitular = archivo } else { dibujadaEnlace?.delete(); dibujadaEnlace = archivo }
                dibujando = null
                versionFirmas++
            }
        }

        TituloSeccion("PDFs adjuntos (se agregan al final)")
        actual.adjuntos.forEach { nombre ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(nombre.substringAfter('_'), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { File(almacen.adjuntos, nombre).delete(); cambiar { it.copy(adjuntos = it.adjuntos - nombre) } }) { Text("Quitar") }
            }
        }
        OutlinedButton(onClick = { elegirAdjuntos.launch(arrayOf("application/pdf")) }) { Text("Agregar PDF") }

        Spacer(Modifier.height(16.dp))
        mensaje?.let { Mensaje(it.first, esError = it.second) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !generando, onClick = {
                generando = true; mensaje = null
                alcance.launch {
                    try {
                        val datos = DatosEvidencia(
                            clavePP = actual.clavePP, nombrePP = actual.nombrePP, unidad = actual.unidad, universidad = actual.universidad,
                            titulo = actual.titulo, registro = registros.firstOrNull { it.id == actual.registroId },
                            justificacion = actual.justificacion, descripcion = actual.descripcion, evidencias = actual.evidencias,
                            titularNombre = actual.titularNombre, titularPuesto = actual.titularPuesto,
                            titularFirma = (dibujadaTitular ?: almacen.firmaTitular.takeIf { it.exists() })?.let { Uri.fromFile(it) },
                            enlaceNombre = actual.enlaceNombre, enlacePuesto = actual.enlacePuesto,
                            enlaceFirma = (dibujadaEnlace ?: almacen.firmaEnlace.takeIf { it.exists() })?.let { Uri.fromFile(it) },
                            adjuntos = actual.adjuntos.map { Uri.fromFile(File(almacen.adjuntos, it)) },
                        )
                        val archivo = GeneradorPdf.evidencias(context, datos)
                        paginas = GeneradorPdf.vistaPrevia(archivo)
                        resultado = archivo
                        mensaje = "PDF listo: revísalo abajo y compártelo o guárdalo." to false
                    } catch (e: Exception) {
                        mensaje = "No se pudo generar el PDF: ${e.message ?: "error desconocido"}" to true
                    } finally { generando = false }
                }
            }) {
                if (generando) CircularProgressIndicator(Modifier.height(18.dp), strokeWidth = 2.dp) else Text("Generar PDF")
            }
        }
        resultado?.let { archivo ->
            AccionesPdf(archivo, "Evidencia_Unificada.pdf") { texto, esError -> mensaje = texto to esError }
            SeccionPreauditoria(contenedor, archivo) { datosParaIA(actual, registros.firstOrNull { it.id == actual.registroId }) }
            Text("Vista previa (${paginas.size} página${if (paginas.size == 1) "" else "s"})", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
            paginas.forEach { pagina ->
                Image(pagina.asImageBitmap(), contentDescription = "Página del PDF", contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).border(1.dp, MaterialTheme.colorScheme.outline))
            }
        }
        Spacer(Modifier.height(88.dp)) // espacio para el botón "Ayuda"
    }
}

/** Datos capturados que la IA compara con el texto del PDF (sin imágenes ni datos de contacto). */
private fun datosParaIA(b: BorradorEvidencia, registro: RegistroDatos?): JsonObject = buildJsonObject {
    put("titulo", b.titulo)
    put("programaPresupuestario", listOf(b.clavePP, b.nombrePP).filter { it.isNotBlank() }.joinToString(" · "))
    put("unidadResponsable", b.unidad)
    put("universidad", b.universidad)
    if (registro != null) {
        put("tipo", Catalogo.nombreTipo(registro.tipo))
        registro.subtipo?.let { put("subtipo", it) }
        put("indicador", registro.indicador.orEmpty())
        put("resumenNarrativo", registro.resumen.orEmpty())
        val porIndice = registro.periodos.mapIndexed { i, p -> Periodos.indice(p.nombre, i) to p }.toMap()
        var prog = 0.0
        var real = 0.0
        put("metas", buildJsonArray {
            Periodos.NOMBRES.forEachIndexed { i, nombre ->
                val p = porIndice[i]
                val pr = p?.programado ?: 0.0
                val re = p?.realizado ?: 0.0
                prog += pr; real += re
                add(buildJsonObject {
                    put("periodo", nombre); put("programado", pr); put("realizado", re)
                    put("semaforo", Semaforo.calcular(re, pr).let { "${it.nombre} ${Semaforo.formatoPorcentaje(it)}" })
                })
            }
        })
        put("total", buildJsonObject {
            put("programado", prog); put("realizado", real)
            put("semaforo", Semaforo.calcular(real, prog).let { "${it.nombre} ${Semaforo.formatoPorcentaje(it)}" })
        })
    }
    put("justificacion", b.justificacion)
    put("beneficios", buildJsonArray { b.descripcion.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(JsonPrimitive(it)) } })
    put("evidencias", buildJsonArray { b.evidencias.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(JsonPrimitive(it)) } })
    put("titular", buildJsonObject { put("nombre", b.titularNombre); put("puesto", b.titularPuesto) })
    put("enlace", buildJsonObject { put("nombre", b.enlaceNombre); put("puesto", b.enlacePuesto) })
    put("pdfsAdjuntos", b.adjuntos.size)
}

/** Botones Compartir y Guardar para un PDF generado. */
@Composable
fun AccionesPdf(archivo: File, nombreSugerido: String, alInformar: (String, Boolean) -> Unit) {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val guardar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { destino ->
        if (destino != null) alcance.launch {
            runCatching { GeneradorPdf.copiar(context, archivo, destino) }
                .onSuccess { alInformar("PDF guardado.", false) }
                .onFailure { alInformar(it.message ?: "No se pudo guardar.", true) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        Button(onClick = { runCatching { GeneradorPdf.compartir(context, archivo) }.onFailure { alInformar("No hay apps para compartir.", true) } }) { Text("Compartir") }
        OutlinedButton(onClick = { guardar.launch(nombreSugerido) }) { Text("Guardar en el celular") }
    }
}

@Composable
private fun TituloSeccion(texto: String) {
    Text(texto, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
}

@Composable
private fun Campo(etiqueta: String, valor: String, lineas: Int = 1, alCambiar: (String) -> Unit) {
    OutlinedTextField(
        valor, { alCambiar(it.take(if (lineas > 1) 3000 else 200)) }, label = { Text(etiqueta) },
        singleLine = lineas == 1, minLines = lineas, modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun BloqueFirma(
    rol: String, nombre: String, puesto: String, archivoFirma: File, dibujada: File?, version: Int,
    alCambiarNombre: (String) -> Unit, alCambiarPuesto: (String) -> Unit, alElegir: () -> Unit, alDibujar: () -> Unit, alQuitar: () -> Unit,
) {
    Text(rol, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
    Campo("Nombre", nombre, alCambiar = alCambiarNombre)
    Campo("Puesto", puesto, alCambiar = alCambiarPuesto)
    val miniatura = remember(version, archivoFirma.path, dibujada?.path) {
        (dibujada ?: archivoFirma.takeIf { it.exists() })?.let { f ->
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = if (dibujada != null) 1 else 4 })
        }
    }
    if (miniatura != null) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Image(miniatura.asImageBitmap(), contentDescription = "Firma de $rol", modifier = Modifier.height(48.dp).padding(end = 8.dp))
            if (dibujada != null) Text("Dibujada (temporal)  ", style = MaterialTheme.typography.labelSmall)
            TextButton(onClick = alQuitar) { Text("Quitar firma") }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        OutlinedButton(onClick = alElegir) { Text(if (miniatura == null) "Elegir imagen" else "Cambiar imagen") }
        OutlinedButton(onClick = alDibujar) { Text("Dibujar firma") }
    }
}
