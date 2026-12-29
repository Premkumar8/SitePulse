package `in`.karthik.sitepulse.creative

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import `in`.karthik.sitepulse.data.Paper
import java.io.ByteArrayOutputStream

/** Prints what was frozen at the moment of issue. It calculates nothing. */
object InvoicePdf {
    /** [picture] returns a saved logo or signature by name. [stamp] is written across the page. */
    fun create(paper: Paper, picture: (String) -> ByteArray?, stamp: String = ""): ByteArray {
        val document = PdfDocument()
        var page: PdfDocument.Page? = null
        var number = 0
        draw(paper, { name -> picture(name)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }, stamp) {
            page?.let(document::finishPage)
            document.startPage(PdfDocument.PageInfo.Builder(QuotePdf.WIDTH, QuotePdf.HEIGHT, ++number).create()).also { page = it }.canvas
        }
        page?.let(document::finishPage)
        return ByteArrayOutputStream().also { document.writeTo(it); document.close() }.toByteArray()
    }

    internal fun draw(p: Paper, picture: (String) -> Bitmap?, stamp: String, newPage: () -> Canvas) {
        val gray = Color.parseColor("#55606E"); val accent = Color.parseColor("#0F766E")
        val w = QuotePdf.Writer(newPage)
        if (stamp.isNotEmpty()) w.stamp(stamp)
        if (p.logo.isNotEmpty()) picture(p.logo)?.let { w.image(it, 150f, 58f, right = true, advance = false) }
        w.text(p.seller, 19f, true)
        if (p.slogan.isNotBlank()) w.text(p.slogan, 10.5f, color = accent)
        w.text(p.sellerLines.joinToString("\n"), 9.5f, color = gray)
        w.space(20f)
        w.text(p.title, 18f, true, accent)
        w.text((listOf("Number" to p.number, "Date" to p.date) + p.facts).joinToString("\n") { "${it.first}: ${it.second}" }, 10f, color = gray)
        w.space(12f)
        w.text((if (p.title == "Receipt") "From" else "To") + ": ${p.buyer}", 12f, true)
        if (p.buyerLines.isNotEmpty()) w.text(p.buyerLines.joinToString("\n"), 10f, color = gray)
        w.space(14f)
        w.row("Description", "Qty", "Price", "Amount", true)
        p.rows.forEach { w.row(it[0], it[1], it[2], it[3], false) }
        w.space(6f)
        p.sums.forEach { w.sum(it.first, it.second, false) }
        w.sum(p.total.first, p.total.second, true)
        if (p.upi.isNotEmpty()) AdRenderer.qr(p.upi)?.let {
            w.space(10f); w.keepTogether(130f)
            w.text("Pay by UPI", 11f, true)
            w.image(it, 100f, 100f)
        }
        p.blocks.forEach { (title, text) ->
            w.space(12f); w.keepTogether(40f)
            w.text(title, 11f, true); w.text(text, 10f)
        }
        if (p.signature.isNotEmpty()) picture(p.signature)?.let {
            w.space(16f); w.keepTogether(74f)
            w.image(it, 150f, 50f, right = true); w.text("For ${p.seller}", 9.5f, color = gray, right = true)
        }
    }
}
