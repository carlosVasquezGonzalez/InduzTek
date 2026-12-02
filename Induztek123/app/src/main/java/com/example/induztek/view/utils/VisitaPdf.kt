package com.example.induztek.view.utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import com.example.induztek.repository.models.EquipoDetalle
import com.example.induztek.repository.models.Visita
import com.example.induztek.repository.models.VisitaResumen
import java.io.File
import java.io.FileOutputStream

private const val ANCHO = 595   // hoja A4 en puntos
private const val ALTO = 842
private const val MARGEN = 40f

object VisitaPdf {

    /** Crea el PDF en Descargas y devuelve su Uri (null si algo falla). */
    fun generar(context: Context, visita: VisitaResumen, equipos: List<EquipoDetalle>): Uri? {
        val pdf = PdfDocument()
        return try {
            val hoja = Hoja(pdf)
            dibujar(context, hoja, visita, equipos)
            hoja.cerrar()
            val nombre = "Visita_${visita.id}_${Visita.formatearFecha(visita.fecha).replace("/", "-").replace(":", "").replace(" ", "_")}.pdf"
            guardarEnDescargas(context, pdf, nombre)
        } catch (e: Exception) {
            null
        } finally {
            pdf.close()
        }
    }

    private fun dibujar(context: Context, hoja: Hoja, visita: VisitaResumen, equipos: List<EquipoDetalle>) {
        val titulo = TextPaint().apply { color = Color.WHITE; textSize = 20f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val subtitulo = TextPaint().apply { color = Color.BLACK; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val normal = TextPaint().apply { color = Color.BLACK; textSize = 11f; isAntiAlias = true }

        val barra = Paint().apply { color = Color.rgb(31, 58, 95) }
        hoja.canvas.drawRect(0f, 0f, ANCHO.toFloat(), 70f, barra)
        hoja.canvas.drawText("INFORME DE VISITA TÉCNICA", MARGEN, 43f, titulo)
        hoja.y = 95f

        hoja.texto("Datos de la visita", subtitulo, espacioDespues = 8f)
        hoja.campo("Visita N°", visita.id.toString(), normal)
        hoja.campo("Fecha", Visita.formatearFecha(visita.fecha), normal)
        hoja.campo("Cliente", visita.clienteNombre, normal)
        hoja.campo("Dirección / instalación", visita.direccionTexto, normal)
        hoja.campo("Técnico", visita.tecnicoNombre, normal)
        hoja.campo("Equipos probados", equipos.size.toString(), normal)
        hoja.linea()

        hoja.texto("Equipos probados", subtitulo, espacioDespues = 8f)
        equipos.forEachIndexed { i, equipo ->
            hoja.texto("${i + 1}. ${equipo.codigoEquipo}", subtitulo.copyConTamano(12f), espacioDespues = 4f)
            hoja.campo("Tipo de equipo", equipo.tipoEquipo, normal, sangria = 14f)
            hoja.campo("Tipo de prueba", equipo.tipoPrueba, normal, sangria = 14f)
            hoja.campo("Resultado", equipo.resultado, normal, sangria = 14f)
            if (equipo.observaciones.isNotBlank()) {
                hoja.campo("Observaciones", equipo.observaciones, normal, sangria = 14f)
            }
            equipo.imageUri
                ?.let { Uri.parse(it).path }
                ?.let { File(it) }
                ?.takeIf { it.exists() }
                ?.let { cargarFoto(it) }
                ?.let { hoja.imagen(it, sangria = 14f) }
        }
    }

    private fun TextPaint.copyConTamano(tamano: Float) = TextPaint(this).also { it.textSize = tamano }

    /** Carga la foto reducida (para no llenar la memoria) y la gira según su EXIF. */
    private fun cargarFoto(archivo: File, maxLado: Int = 900): Bitmap? {
        val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(archivo.absolutePath, medidas)
        var reduccion = 1
        while (medidas.outWidth / reduccion > maxLado || medidas.outHeight / reduccion > maxLado) reduccion *= 2
        val bitmap = BitmapFactory.decodeFile(
            archivo.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = reduccion }
        ) ?: return null

        val grados = try {
            when (ExifInterface(archivo.absolutePath)
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } catch (e: Exception) { 0f }
        if (grados == 0f) return bitmap
        val matriz = Matrix().apply { postRotate(grados) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matriz, true)
    }

    private fun guardarEnDescargas(context: Context, pdf: PdfDocument, nombre: String): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val valores = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, nombre)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores)
                ?: return null
            context.contentResolver.openOutputStream(uri)?.use { pdf.writeTo(it) } ?: return null
            uri
        } else {
            val carpeta = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: return null
            val archivo = File(carpeta, nombre)
            FileOutputStream(archivo).use { pdf.writeTo(it) }
            Uri.fromFile(archivo)
        }
    }
}

/** Dibuja de arriba hacia abajo y crea hojas nuevas cuando se acaba el espacio. */
private class Hoja(private val pdf: PdfDocument) {
    private var numero = 0
    private lateinit var pagina: PdfDocument.Page
    lateinit var canvas: Canvas
    var y = MARGEN
    private val anchoUtil = ANCHO - 2 * MARGEN

    init { nuevaPagina() }

    private fun nuevaPagina() {
        if (numero > 0) pdf.finishPage(pagina)
        numero++
        pagina = pdf.startPage(PdfDocument.PageInfo.Builder(ANCHO, ALTO, numero).create())
        canvas = pagina.canvas
        y = MARGEN
    }

    fun cerrar() = pdf.finishPage(pagina)

    private fun asegurarEspacio(alto: Float) {
        if (y + alto > ALTO - MARGEN) nuevaPagina()
    }

    fun texto(texto: CharSequence, paint: TextPaint, sangria: Float = 0f, espacioDespues: Float = 3f) {
        val layout = StaticLayout.Builder
            .obtain(texto, 0, texto.length, paint, (anchoUtil - sangria).toInt())
            .build()
        asegurarEspacio(layout.height.toFloat())
        canvas.save()
        canvas.translate(MARGEN + sangria, y)
        layout.draw(canvas)
        canvas.restore()
        y += layout.height + espacioDespues
    }

    fun campo(etiqueta: String, valor: String, paint: TextPaint, sangria: Float = 0f) {
        val s = SpannableStringBuilder("$etiqueta: $valor")
        s.setSpan(StyleSpan(Typeface.BOLD), 0, etiqueta.length + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        texto(s, paint, sangria)
    }

    fun imagen(bitmap: Bitmap, sangria: Float = 0f, maxAncho: Float = 260f, maxAlto: Float = 200f) {
        val escala = minOf(maxAncho / bitmap.width, maxAlto / bitmap.height, 1f)
        val w = bitmap.width * escala
        val h = bitmap.height * escala
        asegurarEspacio(h + 8f)
        val destino = RectF(MARGEN + sangria, y + 4f, MARGEN + sangria + w, y + 4f + h)
        canvas.drawBitmap(bitmap, null, destino, Paint(Paint.FILTER_BITMAP_FLAG))
        y += h + 8f
    }

    fun linea() {
        asegurarEspacio(16f)
        y += 6f
        canvas.drawLine(MARGEN, y, ANCHO - MARGEN, y, Paint().apply { color = Color.LTGRAY; strokeWidth = 1f })
        y += 10f
    }
}