package mx.edu.utpuebla.sidii.core

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mx.edu.utpuebla.sidii.R
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Escritor de PDF tamaño A4 (595 × 842 pt) con márgenes de 48 pt.
 * Lleva un cursor vertical y abre una página nueva cuando el contenido ya no cabe.
 */
class EscritorPdf(private val encabezado: ((Canvas) -> Float)? = null) {
    val documento = PdfDocument()
    private var pagina: PdfDocument.Page? = null
    private var numero = 0
    var y = 0f
        private set

    val canvas: Canvas get() = (pagina ?: nuevaPagina().let { pagina!! }).canvas
    val ancho get() = ANCHO - 2 * MARGEN

    fun nuevaPagina(conEncabezado: Boolean = true) {
        pagina?.let { documento.finishPage(it) }
        numero++
        pagina = documento.startPage(PdfDocument.PageInfo.Builder(ANCHO.toInt(), ALTO.toInt(), numero).create())
        y = MARGEN
        if (conEncabezado) encabezado?.let { y = it(pagina!!.canvas) }
    }

    /** Página para insertar un PDF adjunto tal cual, sin membrete. */
    fun nuevaPaginaSinEncabezado() = nuevaPagina(conEncabezado = false)

    /** Garantiza que quepan `alto` puntos; si no, salta a la página siguiente. */
    fun asegurar(alto: Float) {
        if (pagina == null || y + alto > ALTO - MARGEN) nuevaPagina()
    }

    fun espacio(alto: Float) { y += alto }

    /** Texto con ajuste de línea; si no cabe completo, continúa en la página siguiente línea por línea. */
    fun texto(contenido: String, tamano: Float = 10.5f, negrita: Boolean = false, color: Int = Color.rgb(24, 24, 27), sangria: Float = 0f) {
        if (contenido.isBlank()) return
        val pintura = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = tamano
            this.color = color
            typeface = if (negrita) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        val disenio = StaticLayout.Builder.obtain(contenido, 0, contenido.length, pintura, (ancho - sangria).toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(1.5f, 1f).build()
        for (i in 0 until disenio.lineCount) {
            val arriba = disenio.getLineTop(i).toFloat()
            val alto = disenio.getLineBottom(i) - arriba
            asegurar(alto)
            canvas.save()
            canvas.translate(MARGEN + sangria, y - arriba)
            canvas.clipRect(0f, arriba, ancho - sangria, arriba + alto)
            disenio.draw(canvas)
            canvas.restore()
            y += alto
        }
    }

    fun titulo(contenido: String) { espacio(8f); texto(contenido, 13f, negrita = true, color = GUINDA) ; espacio(4f) }

    fun linea(color: Int = Color.rgb(212, 212, 216)) {
        asegurar(6f)
        canvas.drawLine(MARGEN, y + 3f, ANCHO - MARGEN, y + 3f, Paint().apply { this.color = color; strokeWidth = 0.8f })
        y += 6f
    }

    /** Tabla simple: la primera fila es el encabezado. */
    fun tabla(filas: List<List<String>>, anchos: List<Float>) {
        val pintura = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9.5f }
        val borde = Paint().apply { color = Color.rgb(212, 212, 216); style = Paint.Style.STROKE; strokeWidth = 0.7f }
        val fondo = Paint().apply { color = Color.rgb(244, 244, 245) }
        val total = anchos.sum()
        val columnas = anchos.map { it / total * ancho }
        filas.forEachIndexed { indice, fila ->
            val alto = 20f
            asegurar(alto)
            var x = MARGEN
            if (indice == 0 || indice == filas.lastIndex) canvas.drawRect(MARGEN, y, MARGEN + ancho, y + alto, fondo)
            fila.forEachIndexed { c, celda ->
                pintura.typeface = if (indice == 0 || indice == filas.lastIndex) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                canvas.drawRect(x, y, x + columnas[c], y + alto, borde)
                val recorte = TextUtilsCorto.cortar(celda, pintura, columnas[c] - 8f)
                canvas.drawText(recorte, x + 4f, y + 13.5f, pintura)
                x += columnas[c]
            }
            y += alto
        }
    }

    fun imagen(mapa: Bitmap, x: Float, arriba: Float, maxAncho: Float, maxAlto: Float) {
        val escala = minOf(maxAncho / mapa.width, maxAlto / mapa.height, 1f)
        val w = mapa.width * escala
        val h = mapa.height * escala
        canvas.drawBitmap(mapa, null, RectF(x, arriba, x + w, arriba + h), Paint(Paint.FILTER_BITMAP_FLAG))
    }

    fun terminar(destino: File): File {
        pagina?.let { documento.finishPage(it) }
        pagina = null
        destino.parentFile?.mkdirs()
        destino.outputStream().use { documento.writeTo(it) }
        documento.close()
        return destino
    }

    companion object {
        const val ANCHO = 595f
        const val ALTO = 842f
        const val MARGEN = 48f
        val GUINDA = Color.rgb(107, 29, 52)
    }
}

private object TextUtilsCorto {
    fun cortar(texto: String, pintura: Paint, ancho: Float): String {
        if (pintura.measureText(texto) <= ancho) return texto
        var fin = texto.length
        while (fin > 0 && pintura.measureText(texto.substring(0, fin) + "…") > ancho) fin--
        return texto.substring(0, fin) + "…"
    }
}

/** Datos del formulario de evidencias (mismos campos que la PWA). */
data class DatosEvidencia(
    val clavePP: String,
    val nombrePP: String,
    val unidad: String,
    val universidad: String,
    val titulo: String,
    val registro: RegistroDatos?,
    val justificacion: String,
    val descripcion: String,
    val evidencias: String,
    val titularNombre: String,
    val titularPuesto: String,
    val titularFirma: Uri?,
    val enlaceNombre: String,
    val enlacePuesto: String,
    val enlaceFirma: Uri?,
    val adjuntos: List<Uri>,
)

object GeneradorPdf {
    private fun carpeta(context: Context) = File(context.cacheDir, "pdf").apply { mkdirs() }

    private fun numero(valor: Double): String =
        if (valor % 1.0 == 0.0) valor.toLong().toString() else String.format(Locale.US, "%.2f", valor)

    /** Lee una imagen reduciéndola para no agotar la memoria (las firmas no necesitan más de ~800 px). */
    private fun leerImagen(resolver: ContentResolver, uri: Uri): Bitmap? = runCatching {
        val opciones = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opciones) }
        var muestra = 1
        while (opciones.outWidth / muestra > 800 || opciones.outHeight / muestra > 800) muestra *= 2
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = muestra }) }
    }.getOrNull()

    /** PDF de evidencias: encabezado con membrete, metas, textos, firmas y, al final, las páginas de los PDFs adjuntos. */
    suspend fun evidencias(context: Context, datos: DatosEvidencia): File = withContext(Dispatchers.IO) {
        val membrete = BitmapFactory.decodeResource(context.resources, R.drawable.membrete_utp)
        val chico = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; color = Color.rgb(63, 63, 70) }
        val escritor = EscritorPdf { canvas ->
            val m = EscritorPdf.MARGEN
            val escala = minOf(260f / membrete.width, 40f / membrete.height)
            canvas.drawBitmap(membrete, null, RectF(m, m, m + membrete.width * escala, m + membrete.height * escala), Paint(Paint.FILTER_BITMAP_FLAG))
            val derecha = EscritorPdf.ANCHO - m
            val x = m + 270f
            val ancho = derecha - x
            val pp = listOf(datos.clavePP, datos.nombrePP).filter { it.isNotBlank() }.joinToString(" · ")
            canvas.drawText(TextUtilsCorto.cortar("Clave y nombre del PP: $pp", chico, ancho), x, m + 12f, chico)
            canvas.drawText(TextUtilsCorto.cortar("Unidad responsable: ${datos.unidad}", chico, ancho), x, m + 24f, chico)
            canvas.drawText(TextUtilsCorto.cortar(datos.universidad, chico, ancho), x, m + 36f, chico)
            canvas.drawLine(m, m + 48f, derecha, m + 48f, Paint().apply { color = EscritorPdf.GUINDA; strokeWidth = 1.2f })
            m + 60f
        }

        escritor.asegurar(0f)
        escritor.texto(datos.titulo.ifBlank { "Evidencia de actividad" }, 15f, negrita = true)
        escritor.espacio(6f)

        escritor.titulo("Metas programadas y alcanzadas")
        val registro = datos.registro
        if (registro == null) {
            escritor.texto("No se seleccionó un indicador.", color = Color.GRAY)
        } else {
            escritor.texto("${Catalogo.nombreTipo(registro.tipo)}${registro.subtipo?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""} — ${registro.indicador.orEmpty()}", 9.5f, color = Color.rgb(63, 63, 70))
            escritor.espacio(4f)
            val porIndice = registro.periodos.mapIndexed { i, p -> Periodos.indice(p.nombre, i) to p }.toMap()
            val filas = mutableListOf(listOf("Periodo", "Programada", "Alcanzada", "%"))
            var prog = 0.0
            var real = 0.0
            Periodos.NOMBRES.forEachIndexed { i, nombre ->
                val p = porIndice[i]
                val pr = p?.programado ?: 0.0
                val re = p?.realizado ?: 0.0
                prog += pr; real += re
                filas += listOf(nombre, numero(pr), numero(re), Semaforo.formatoPorcentaje(Semaforo.calcular(re, pr)))
            }
            val global = Semaforo.calcular(real, prog)
            filas += listOf("Total", numero(prog), numero(real), "${Semaforo.formatoPorcentaje(global)} (${global.nombre})")
            escritor.tabla(filas, listOf(2.2f, 1.2f, 1.2f, 1.6f))
        }

        if (datos.justificacion.isNotBlank()) { escritor.titulo("Justificación"); escritor.texto(datos.justificacion) }
        val beneficios = datos.descripcion.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (beneficios.isNotEmpty()) {
            escritor.titulo("Descripción del beneficio")
            beneficios.forEach { escritor.texto("•  $it", sangria = 8f) }
        }
        val evidencias = datos.evidencias.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (evidencias.isNotEmpty()) {
            escritor.titulo("Evidencias")
            evidencias.forEachIndexed { i, e -> escritor.texto("${i + 1}.  $e", sangria = 8f) }
        }

        // Bloque de firmas: titular a la izquierda y enlace a la derecha
        escritor.espacio(24f)
        escritor.asegurar(130f)
        val arriba = escritor.y
        val mitad = escritor.ancho / 2
        val texto = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9.5f; color = Color.rgb(24, 24, 27) }
        val negrita = TextPaint(texto).apply { typeface = Typeface.DEFAULT_BOLD }
        listOf(
            Triple("Titular", datos.titularNombre to datos.titularPuesto, datos.titularFirma),
            Triple("Enlace", datos.enlaceNombre to datos.enlacePuesto, datos.enlaceFirma),
        ).forEachIndexed { i, (rol, persona, firma) ->
            val x = EscritorPdf.MARGEN + i * mitad + 12f
            val anchoCol = mitad - 24f
            firma?.let { leerImagen(context.contentResolver, it) }?.let { escritor.imagen(it, x + 10f, arriba, anchoCol - 20f, 60f); it.recycle() }
            val base = arriba + 68f
            escritor.canvas.drawLine(x, base, x + anchoCol, base, Paint().apply { color = Color.rgb(113, 113, 122); strokeWidth = 0.8f })
            escritor.canvas.drawText(TextUtilsCorto.cortar(persona.first.ifBlank { "Nombre" }, negrita, anchoCol), x, base + 14f, negrita)
            escritor.canvas.drawText(TextUtilsCorto.cortar(persona.second.ifBlank { "Puesto" }, texto, anchoCol), x, base + 27f, texto)
            escritor.canvas.drawText(rol, x, base + 40f, chico)
        }
        escritor.espacio(130f)

        // Páginas de los PDFs adjuntos (se dibujan como imagen en páginas A4 nuevas)
        datos.adjuntos.forEach { uri ->
            runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                    PdfRenderer(descriptor).use { lector ->
                        for (n in 0 until lector.pageCount) {
                            lector.openPage(n).use { pag ->
                                val escala = minOf(EscritorPdf.ANCHO / pag.width, EscritorPdf.ALTO / pag.height) * 2f
                                val mapa = Bitmap.createBitmap((pag.width * escala).toInt(), (pag.height * escala).toInt(), Bitmap.Config.ARGB_8888)
                                mapa.eraseColor(Color.WHITE)
                                pag.render(mapa, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                escritor.nuevaPaginaSinEncabezado()
                                val c = escritor.canvas
                                val w = mapa.width / 2f
                                val h = mapa.height / 2f
                                val x = (EscritorPdf.ANCHO - w) / 2
                                val y = (EscritorPdf.ALTO - h) / 2
                                c.drawBitmap(mapa, null, RectF(x, y, x + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
                                mapa.recycle()
                            }
                        }
                    }
                }
            }
        }
        membrete.recycle()
        escritor.terminar(File(carpeta(context), "Evidencia_Unificada.pdf"))
    }

    data class BarraReporte(val nombre: String, val programado: Double, val realizado: Double)

    /** Reporte de gráficas: resumen del semáforo, indicadores en atención y barras programado/realizado. */
    suspend fun reporteGraficas(
        context: Context,
        filtro: String,
        conteo: List<Pair<NivelSemaforo, Int>>,
        atencion: List<Pair<String, NivelSemaforo>>,
        barras: List<BarraReporte>,
    ): File = withContext(Dispatchers.IO) {
        val escritor = EscritorPdf()
        escritor.asegurar(0f)
        escritor.texto("SIDII · Reporte de gráficas", 16f, negrita = true, color = EscritorPdf.GUINDA)
        escritor.texto("$filtro · Generado el ${LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}", 9.5f, color = Color.rgb(113, 113, 122))
        escritor.linea()

        escritor.titulo("Cumplimiento de indicadores")
        escritor.asegurar(24f)
        var x = EscritorPdf.MARGEN
        val etiqueta = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; typeface = Typeface.DEFAULT_BOLD }
        conteo.forEach { (nivel, cantidad) ->
            val texto = "${nivel.nombre}: $cantidad"
            val w = etiqueta.measureText(texto) + 16f
            if (x + w > EscritorPdf.ANCHO - EscritorPdf.MARGEN) { x = EscritorPdf.MARGEN; escritor.espacio(22f); escritor.asegurar(24f) }
            escritor.canvas.drawRoundRect(RectF(x, escritor.y, x + w, escritor.y + 18f), 9f, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = nivel.hex.toInt() })
            etiqueta.color = nivel.tinta.toInt()
            escritor.canvas.drawText(texto, x + 8f, escritor.y + 12.5f, etiqueta)
            x += w + 6f
        }
        escritor.espacio(26f)

        if (atencion.isNotEmpty()) {
            escritor.titulo("Requieren atención (rojo y naranja)")
            atencion.forEach { (nombre, nivel) -> escritor.texto("•  $nombre — ${nivel.nombre} ${Semaforo.formatoPorcentaje(nivel)}", 10f, sangria = 8f) }
        }

        escritor.titulo("Programado contra realizado")
        if (barras.isEmpty()) escritor.texto("No hay datos para los filtros seleccionados.", color = Color.GRAY)
        val maximo = barras.maxOfOrNull { maxOf(it.programado, it.realizado) }?.takeIf { it > 0 } ?: 1.0
        val anchoBarras = escritor.ancho - 120f
        val chico = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; color = Color.rgb(63, 63, 70) }
        barras.forEach { barra ->
            val nivel = Semaforo.calcular(barra.realizado, barra.programado)
            escritor.texto(barra.nombre, 9.5f, negrita = true)
            escritor.asegurar(26f)
            listOf(
                Triple(barra.programado, Color.rgb(161, 161, 170), numero(barra.programado)),
                Triple(barra.realizado, nivel.hex.toInt(), "${numero(barra.realizado)} · ${Semaforo.formatoPorcentaje(nivel)}"),
            ).forEach { (valor, color, texto) ->
                val w = (valor / maximo).coerceIn(0.01, 1.0).toFloat() * anchoBarras
                escritor.canvas.drawRect(EscritorPdf.MARGEN, escritor.y + 2f, EscritorPdf.MARGEN + w, escritor.y + 10f, Paint().apply { this.color = color })
                escritor.canvas.drawText(texto, EscritorPdf.MARGEN + w + 6f, escritor.y + 9.5f, chico)
                escritor.espacio(12f)
            }
            escritor.espacio(4f)
        }
        escritor.terminar(File(carpeta(context), "Reporte_Graficas_SIDII.pdf"))
    }

    /** Abre el menú de Android para compartir el PDF (WhatsApp, correo, Drive…). */
    fun compartir(context: Context, archivo: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.archivos", archivo)
        val intento = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intento, "Compartir PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Copia el PDF al destino que eligió el usuario (selector "Guardar como" del sistema). */
    suspend fun copiar(context: Context, archivo: File, destino: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(destino)?.use { salida -> archivo.inputStream().use { it.copyTo(salida) } }
            ?: error("No se pudo guardar el archivo.")
    }

    /** Miniaturas de las páginas para la vista previa. */
    suspend fun vistaPrevia(archivo: File, ancho: Int = 1100, maximo: Int = 12): List<Bitmap> = withContext(Dispatchers.IO) {
        android.os.ParcelFileDescriptor.open(archivo, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { lector ->
                (0 until minOf(lector.pageCount, maximo)).map { n ->
                    lector.openPage(n).use { pag ->
                        val alto = (ancho.toFloat() / pag.width * pag.height).toInt()
                        Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888).also {
                            it.eraseColor(Color.WHITE)
                            pag.render(it, Rect(0, 0, ancho, alto), null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                }
            }
        }
    }
}
