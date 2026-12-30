package `in`.karthik.sitepulse.creative

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import `in`.karthik.sitepulse.data.Company
import `in`.karthik.sitepulse.data.Money
import `in`.karthik.sitepulse.data.Quote
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ImageFormat(val extension: String, val mime: String) { PNG("png", "image/png"), JPG("jpg", "image/jpeg"), PDF("pdf", "application/pdf") }

/** Files leave the app only through Android's share sheet or a place the user picks. */
object Sharing {
    fun encode(image: Bitmap, format: ImageFormat): ByteArray = ByteArrayOutputStream().also { out ->
        when (format) {
            ImageFormat.PNG -> image.compress(Bitmap.CompressFormat.PNG, 100, out)
            ImageFormat.JPG -> image.compress(Bitmap.CompressFormat.JPEG, 92, out)
            ImageFormat.PDF -> {
                val document = PdfDocument()
                // Half the pixel size in points prints at 144 dots per inch.
                val page = document.startPage(PdfDocument.PageInfo.Builder(image.width / 2, image.height / 2, 1).create())
                page.canvas.drawBitmap(image, null, RectF(0f, 0f, image.width / 2f, image.height / 2f), Paint(Paint.FILTER_BITMAP_FLAG))
                document.finishPage(page)
                document.writeTo(out)
                document.close()
            }
        }
    }.toByteArray()

    /** For a file that is already in the share folder. */
    fun existing(context: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val intent = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun file(context: Context, name: String, bytes: ByteArray, mime: String) {
        val folder = File(context.cacheDir, "share").apply { mkdirs() }
        folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000 }?.forEach { it.delete() }
        val file = File(folder, name.replace(Regex("[^A-Za-z0-9._-]"), "_")).apply { writeBytes(bytes) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val intent = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Several pictures at once, for a carousel. */
    fun files(context: Context, files: List<Pair<String, ByteArray>>, mime: String) {
        val folder = File(context.cacheDir, "share").apply { mkdirs() }
        val uris = ArrayList(files.map { (name, bytes) -> FileProvider.getUriForFile(context, context.packageName + ".files", File(folder, name).apply { writeBytes(bytes) }) })
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).setType(mime).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun text(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** A4 quotation. Adds pages when the content needs them. */
object QuotePdf {
    const val WIDTH = 595
    const val HEIGHT = 842
    private const val MARGIN = 48f

    fun create(quote: Quote, company: Company): ByteArray {
        val document = PdfDocument()
        var page: PdfDocument.Page? = null
        var number = 0
        draw(quote, company) {
            page?.let(document::finishPage)
            document.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, ++number).create()).also { page = it }.canvas
        }
        page?.let(document::finishPage)
        return ByteArrayOutputStream().also { document.writeTo(it); document.close() }.toByteArray()
    }

    /** [newPage] ends the current page and returns the canvas of the next one, in points. */
    internal fun draw(quote: Quote, company: Company, newPage: () -> Canvas) {
        val writer = Writer(newPage)
        val date = SimpleDateFormat("d MMMM yyyy", Locale.ENGLISH)
        fun money(minor: Long) = Money(minor, quote.currency).toString()

        writer.text(company.name.ifBlank { " " }, 20f, true)
        if (company.tagline.isNotBlank()) writer.text(company.tagline, 10.5f, color = ACCENT)
        writer.text(listOf(company.address, company.phone, company.email, company.website, company.taxId.let { if (it.isBlank()) "" else "Tax ID: $it" }).filter { it.isNotBlank() }.joinToString("\n"), 9.5f, color = GRAY)
        writer.space(22f)
        writer.text(quote.type.title, 17f, true, ACCENT)
        writer.text("${quote.number}, ${date.format(Date(quote.createdAt))}\nValid until ${date.format(Date(quote.createdAt + quote.validDays * 86_400_000L))}", 10f, color = GRAY)
        writer.space(12f)
        writer.text("For: ${quote.customer}", 12f, true)
        writer.space(14f)
        writer.text("Included", 11f, true)
        writer.text(quote.type.included.joinToString("\n") { "•  $it" }, 10.5f)
        writer.space(14f)
        writer.row("Description", "Qty", "Price", "Total", true)
        quote.items.forEach { writer.row(it.description, it.quantity.toString(), money(it.price), money(it.total), false) }
        writer.space(6f)
        val period = if (quote.monthly) " per month" else ""
        if (quote.taxRate > 0) {
            writer.sum("Net", money(quote.net), false)
            writer.sum("Tax ${(quote.taxRate / 100.0).toString().removeSuffix(".0")}%", money(quote.tax), false)
        }
        writer.sum("Total$period", money(quote.total), true)
        if (quote.terms.isNotBlank()) {
            writer.space(18f)
            writer.text("Terms", 11f, true)
            writer.text(quote.terms, 10f)
        }
    }

    private val GRAY = Color.parseColor("#55606E")
    private val ACCENT = Color.parseColor("#0F766E")

    internal class Writer(private val newPage: () -> Canvas) {
        private var canvas = newPage()
        private var y = MARGIN

        private fun need(height: Float) {
            if (y + height > HEIGHT - MARGIN && y > MARGIN) {
                canvas = newPage()
                y = MARGIN
            }
        }

        private fun layout(text: String, size: Float, bold: Boolean, color: Int, width: Float, right: Boolean = false): StaticLayout {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size; this.color = color
                typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
            }
            return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt())
                .setAlignment(if (right) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1f).build()
        }

        private fun draw(layout: StaticLayout, x: Float, top: Float) {
            canvas.save()
            canvas.translate(x, top)
            layout.draw(canvas)
            canvas.restore()
        }

        fun space(height: Float) { y += height }

        /** Starts a new page when less than [height] is left, so that a heading never stands alone. */
        fun keepTogether(height: Float) = need(height)

        fun text(text: String, size: Float, bold: Boolean = false, color: Int = Color.BLACK, right: Boolean = false) {
            // One paragraph at a time, so that long terms continue on the next page.
            text.split("\n").forEach { line ->
                val l = layout(line.ifEmpty { " " }, size, bold, color, WIDTH - 2 * MARGIN, right)
                need(l.height.toFloat())
                draw(l, MARGIN, y)
                y += l.height + 2
            }
        }

        fun row(a: String, b: String, c: String, d: String, header: Boolean) {
            val cells = listOf(layout(a, 10f, header, Color.BLACK, 245f), layout(b, 10f, header, Color.BLACK, 40f, true), layout(c, 10f, header, Color.BLACK, 100f, true), layout(d, 10f, header, Color.BLACK, 104f, true))
            val height = cells.maxOf { it.height } + 12f
            need(height)
            var x = MARGIN
            cells.zip(listOf(245f, 45f, 104f, 0f)).forEach { (cell, step) -> draw(cell, x, y + 6); x += step }
            y += height
            canvas.drawLine(MARGIN, y, WIDTH - MARGIN, y, Paint().apply { color = if (header) Color.BLACK else Color.LTGRAY; strokeWidth = if (header) 1f else 0.5f })
        }

        /** Draws a picture into a box and keeps its proportions. */
        fun image(picture: Bitmap, most: Float, height: Float, right: Boolean = false, advance: Boolean = true) {
            val scale = minOf(most / picture.width, height / picture.height, 1.5f)
            val w = picture.width * scale; val h = picture.height * scale
            need(h)
            val x = if (right) WIDTH - MARGIN - w else MARGIN
            canvas.drawBitmap(picture, null, RectF(x, y, x + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
            if (advance) y += h + 6
        }

        /** Large pale letters across the page, for a draft or a cancelled document. */
        fun stamp(text: String) {
            canvas.save(); canvas.rotate(-32f, WIDTH / 2f, HEIGHT / 2f)
            canvas.drawText(text, WIDTH / 2f, HEIGHT / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 84f; textAlign = Paint.Align.CENTER; color = Color.argb(36, 180, 30, 30); typeface = Typeface.DEFAULT_BOLD })
            canvas.restore()
        }

        fun sum(label: String, value: String, strong: Boolean) {
            val size = if (strong) 13f else 10f
            val l = layout(label, size, strong, Color.BLACK, 280f, true)
            val v = layout(value, size, strong, Color.BLACK, 120f, true)
            need(l.height + 6f)
            draw(l, 140f, y + 4)
            draw(v, WIDTH - MARGIN - 120f, y + 4)
            y += l.height + 6
        }
    }
}

/** A simple A4 report from plain text. Blank lines separate paragraphs, and the first line of each is a heading. */
object ReportPdf {
    fun create(title: String, subtitle: String, text: String): ByteArray {
        val document = PdfDocument()
        var page: PdfDocument.Page? = null
        var number = 0
        draw(title, subtitle, text) {
            page?.let(document::finishPage)
            document.startPage(PdfDocument.PageInfo.Builder(QuotePdf.WIDTH, QuotePdf.HEIGHT, ++number).create()).also { page = it }.canvas
        }
        page?.let(document::finishPage)
        return ByteArrayOutputStream().also { document.writeTo(it); document.close() }.toByteArray()
    }

    internal fun draw(title: String, subtitle: String, text: String, newPage: () -> Canvas) {
        val writer = QuotePdf.Writer(newPage)
        writer.text(title, 20f, true)
        writer.text(subtitle, 10f, color = Color.parseColor("#55606E"))
        writer.space(14f)
        val blocks = text.split("\n\n")
        blocks.forEach { block ->
            val lines = block.lines()
            if (blocks.size > 1 && lines.size > 1) {
                writer.keepTogether(48f)
                writer.text(lines.first(), 12.5f, true)
                writer.text(lines.drop(1).joinToString("\n"), 10.5f)
            } else writer.text(block, 11f)
            writer.space(12f)
        }
    }
}
