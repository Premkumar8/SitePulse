package `in`.karthik.sitepulse.officina

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.ByteArrayOutputStream

/** Draws the papers of the workshop on A4 pages. Every paper says that it is not an electronic invoice. */
class Papers(private val g: Garage, private val brand: Int, private val logo: ByteArray?, private val picture: (String) -> ByteArray? = { null }) {
    private val s = g.settings
    private fun paint(size: Float, bold: Boolean = false, color: Int = INK) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL) }

    /** Goes down the page and takes a new one when there is no room left. */
    private inner class Sheet(val pages: (Int) -> Canvas) {
        var number = 1; var canvas = pages(1); var y = TOP
        fun room(h: Float) { if (y + h > BOTTOM) { number++; canvas = pages(number); y = TOP } }
        fun layout(text: String, p: TextPaint, w: Float, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout = StaticLayout.Builder.obtain(text, 0, text.length, p, w.toInt()).setAlignment(align).build()
        fun at(l: StaticLayout, x: Float, y: Float) { canvas.save(); canvas.translate(x, y); l.draw(canvas); canvas.restore() }
        fun text(text: String, p: TextPaint, gap: Float = 4f) { if (text.isEmpty()) return; val l = layout(text, p, WIDTH); room(l.height.toFloat()); at(l, LEFT, y); y += l.height + gap }
        fun rule(color: Int = LINE) { canvas.drawRect(LEFT, y, LEFT + WIDTH, y + 0.8f, Paint().apply { this.color = color }); y += 8 }
        fun title(t: String) { room(34f); y += 8; text(t, paint(12f, true, brand), 2f); rule() }
        fun cells(cells: List<Triple<String, Float, Boolean>>, p: TextPaint) {
            val ls = cells.map { (t, w, right) -> layout(t, p, WIDTH * w - 6, if (right) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL) }; val h = ls.maxOf { it.height }.toFloat()
            room(h + 6); var x = LEFT; ls.forEachIndexed { i, l -> at(l, x, y); x += WIDTH * cells[i].second }; y += h + 6
        }
        fun images(list: List<ByteArray>, h: Float) {
            var x = LEFT; room(h)
            list.mapNotNull { BitmapFactory.decodeByteArray(it, 0, it.size) }.forEach { b -> val w = h * b.width / b.height; if (x + w > LEFT + WIDTH) { x = LEFT; y += h + 6; room(h) }; canvas.drawBitmap(b, null, RectF(x, y, x + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG)); x += w + 6 }
            y += h + 8
        }
    }

    private fun head(sh: Sheet, title: String, number: String, lines: List<String>, company: String) {
        sh.canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 6f, Paint().apply { color = brand })
        var x = LEFT
        logo?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.let { b -> val k = minOf(64f / b.height, 130f / b.width); sh.canvas.drawBitmap(b, null, RectF(LEFT, TOP, LEFT + b.width * k, TOP + b.height * k), Paint(Paint.FILTER_BITMAP_FLAG)); x += b.width * k + 12 }
        val name = company.lineSequence().firstOrNull().orEmpty(); val half = LEFT + WIDTH * 0.58f - x
        val a = sh.layout(name, paint(15f, true), half); sh.at(a, x, TOP); val rest = sh.layout(company.lineSequence().drop(1).joinToString("\n"), paint(9f, color = SOFT), half); sh.at(rest, x, TOP + a.height + 2)
        val right = WIDTH * 0.4f; val rx = LEFT + WIDTH * 0.6f
        val t = sh.layout(title.uppercase(), paint(13f, true, brand), right, Layout.Alignment.ALIGN_OPPOSITE); sh.at(t, rx, TOP)
        val n = sh.layout((listOf(number) + lines).filter { it.isNotEmpty() }.joinToString("\n"), paint(10f), right, Layout.Alignment.ALIGN_OPPOSITE); sh.at(n, rx, TOP + t.height + 2)
        sh.y = TOP + maxOf(72f, a.height + rest.height + 10f, t.height + n.height + 10f); sh.rule(brand)
    }

    private fun lines(sh: Sheet, lines: List<Line>, discount: Int) {
        val w = listOf(0.46f, 0.1f, 0.17f, 0.1f, 0.17f); val h = paint(9f, true, SOFT); val p = paint(10f)
        listOf(false to "Manodopera", true to "Ricambi").forEach { (part, name) ->
            val ls = lines.filter { it.part == part }; if (ls.isEmpty()) return@forEach
            sh.title(name); sh.cells(listOf("Descrizione", "Q.tà", "Prezzo", "IVA", "Importo").mapIndexed { i, t -> Triple(t, w[i], i > 0) }, h)
            ls.forEach { l -> sh.cells(listOf(l.text, Texts.amount(l.qty), Texts.unit(l.price), Texts.rate(l.vat), Texts.euro(Money.net(l, 0))).mapIndexed { i, t -> Triple(t, w[i], i > 0) }, p) }
        }
        sh.room(90f); sh.y += 6; sh.rule()
        val t = Money.totals(lines, discount)
        fun sum(a: String, b: String, bold: Boolean = false) = sh.cells(listOf(Triple(a, 0.72f, true), Triple(b, 0.28f, true)), paint(if (bold) 13f else 10f, bold))
        if (discount > 0) { val full = Money.totals(lines).net; sum("Totale righe", Texts.euro(full)); sum("Sconto ${Texts.rate(discount)}", Texts.euro(t.net - full)) }
        sum("Imponibile", Texts.euro(t.net)); t.rates.forEach { (r, v) -> if (r >= 0) sum(if (r == 0) "IVA 0% su ${Texts.euro(v.first)}" else "IVA ${Texts.rate(r)} su ${Texts.euro(v.first)}", Texts.euro(v.second)) }
        sum("Totale", Texts.euro(t.gross), true)
        if (s.flatTax) sh.text("Operazione in regime forfettario: IVA non applicata (art. 1, commi 54-89, L. 190/2014).", paint(9f, color = SOFT))
    }

    private fun foot(sh: Sheet, legal: String) { sh.room(40f); sh.y += 8; sh.rule(); sh.text(legal, paint(9f, true, SOFT)); sh.text("Creato con Officina • Powered by Eagle Innovations", paint(8f, color = SOFT)) }
    private fun demo(c: Canvas) { if (s.demo) { c.save(); c.rotate(-35f, PAGE_W / 2f, PAGE_H / 2f); c.drawText("DEMO", PAGE_W / 2f, PAGE_H / 2f, paint(150f, true, 0x22808080).apply { textAlign = Paint.Align.CENTER }); c.restore() } }

    fun doc(d: Doc, pages: (Int) -> Canvas) {
        val sh = Sheet { n -> pages(n).also(::demo) }; val invoice = g.docs.firstOrNull { it.id == d.ref }
        head(sh, d.kind.it, d.number, listOf("Data ${Texts.day(d.on)}", when (d.kind) { DocKind.QUOTE -> "Valido fino al ${Texts.day(d.until)}"; DocKind.INVOICE -> "Scadenza ${Texts.day(d.until)}"; else -> invoice?.let { "Rif. ${it.number}" }.orEmpty() }), d.company)
        sh.text("Cliente", paint(9f, true, SOFT), 0f); sh.text(d.customer, paint(11f)); sh.text("Veicolo: ${d.car}", paint(10f)); lines(sh, d.lines, d.discount)
        if (d.kind == DocKind.INVOICE) {
            val paid = g.paidSum(d.jobId); val credits = g.creditsOf(d.id).sumOf { g.total(it).gross }
            if (credits > 0) sh.cells(listOf(Triple("Note di credito", 0.72f, true), Triple(Texts.euro(-credits), 0.28f, true)), paint(10f)); if (paid > 0) sh.cells(listOf(Triple("Già pagato (acconti e saldi)", 0.72f, true), Triple(Texts.euro(-paid), 0.28f, true)), paint(10f))
            sh.cells(listOf(Triple("Da pagare", 0.72f, true), Triple(Texts.euro(maxOf(0, g.left(d) - paid)), 0.28f, true)), paint(13f, true, brand)); if (s.iban.isNotEmpty()) sh.text("Bonifico: ${s.iban.chunked(4).joinToString(" ")} • Causale: ${d.number}", paint(10f))
        }
        if (d.note.isNotEmpty()) { sh.title("Note"); sh.text(d.note, paint(10f)) }
        if (d.official.isNotEmpty()) sh.text("Fattura elettronica: ${d.official}", paint(10f, true))
        if (d.kind == DocKind.QUOTE) { sh.room(50f); sh.y += 20; sh.cells(listOf(Triple("Data ____________________", 0.5f, false), Triple("Firma per accettazione ____________________", 0.5f, true)), paint(10f)) }
        foot(sh, if (d.kind == DocKind.QUOTE) "Preventivo. Non è un documento fiscale." else "Documento interno, non valido ai fini fiscali. Non è una fattura elettronica: quella viene emessa separatamente tramite il Sistema di Interscambio (SdI).")
    }

    fun receipt(p: Payment, pages: (Int) -> Canvas) {
        val j = g.job(p.jobId); val a = g.car(j.carId); val sh = Sheet { n -> pages(n).also(::demo) }
        head(sh, if (p.cents < 0) "Rimborso" else "Ricevuta interna", p.number, listOf("Data ${Texts.day(p.on)}"), g.company()); sh.text("Cliente: ${g.owner(a).name}", paint(11f)); sh.text("Veicolo: ${a.title}", paint(11f)); sh.text("Lavoro: ${j.work.it}", paint(11f)); sh.text("Metodo: ${p.method.it}", paint(11f))
        sh.y += 10; sh.text(Texts.euro(p.cents), paint(26f, true, brand)); if (p.note.isNotEmpty()) sh.text(p.note, paint(10f)); foot(sh, "Ricevuta interna, non valida ai fini fiscali. Non sostituisce lo scontrino o la fattura elettronica.")
    }

    fun jobCard(j: Job, pages: (Int) -> Canvas) {
        val a = g.car(j.carId); val c = g.owner(a); val sh = Sheet { n -> pages(n).also(::demo) }
        head(sh, "Scheda lavoro", j.work.it, listOf("Ingresso ${Texts.moment(j.starts)}", if (j.readyOn.isEmpty()) "Previsto ${Texts.moment(j.expected)}" else "Pronto ${Texts.day(j.readyOn)}"), g.company())
        sh.text("${c.name}${if (c.phone.isEmpty()) "" else " • ${c.phone}"}", paint(12f, true)); sh.text(a.title + (if (a.vin.isEmpty()) "" else " • VIN ${a.vin}") + if (j.km > 0) " • ${j.km} km" else "", paint(11f)); if (j.mechanic.isNotEmpty()) sh.text("Meccanico: ${g.mechanic(j.mechanic)}", paint(10f))
        listOf("Problema segnalato" to j.issue, "Diagnosi" to j.diagnosis, "Note del meccanico" to j.mechanicNote).forEach { (t, v) -> if (v.isNotEmpty()) { sh.title(t); sh.text(v, paint(10f)) } }
        if (j.lines.isNotEmpty()) lines(sh, j.lines, j.discount)
        j.approval?.let { sh.title("Approvazione del cliente"); sh.text("${it.by} • ${Texts.moment(it.at)} • ${Texts.euro(it.cents)}${if (it.how.isEmpty()) "" else " • ${it.how}"}", paint(10f)) }
        listOf("Foto prima" to j.before, "Foto dopo" to j.after).forEach { (t, l) -> val b = l.take(6).mapNotNull(picture); if (b.isNotEmpty()) { sh.title(t); sh.images(b, 110f) } }
        picture(j.signature)?.let { sh.title("Firma del cliente"); sh.images(listOf(it), 60f) }
        foot(sh, "Scheda interna dell'officina. Non è un documento fiscale.")
    }

    fun order(o: Order, pages: (Int) -> Canvas) {
        val sh = Sheet { n -> pages(n).also(::demo) }; val sup = g.suppliers.first { it.id == o.supplierId }; head(sh, "Ordine ricambi", o.number, listOf("Data ${Texts.day(o.on)}"), g.company()); sh.text("Fornitore: ${sup.name}", paint(12f, true)); sh.title("Ricambi"); val w = listOf(0.2f, 0.5f, 0.12f, 0.18f)
        sh.cells(listOf("Codice", "Descrizione", "Q.tà", "Prezzo").mapIndexed { i, t -> Triple(t, w[i], i > 1) }, paint(9f, true, SOFT)); o.lines.forEach { l -> val p = g.part(l.partId); sh.cells(listOf(p.code, p.name, Texts.amount(l.qty), if (l.cost == 0L) "–" else Texts.unit(l.cost)).mapIndexed { i, t -> Triple(t, w[i], i > 1) }, paint(10f)) }; foot(sh, "Ordine interno al fornitore.")
    }

    fun report(period: String, title: String, pages: (Int) -> Canvas) {
        val sh = Sheet { n -> pages(n).also(::demo) }; head(sh, "Rendiconto", title, emptyList(), g.company()); val r = g.result(period)
        fun row(a: String, b: Long, bold: Boolean = false) = sh.cells(listOf(Triple(a, 0.7f, false), Triple(Texts.euro(b), 0.3f, true)), paint(if (bold) 12f else 10.5f, bold))
        sh.title("Cassa (importi con IVA)"); row("Incassi", g.income(period)); Method.entries.forEach { m -> val x = g.payments.filter { it.on.startsWith(period) && it.method == m }.sumOf { it.cents }; if (x != 0L) row("   ${m.it}", x) }; row("Spese pagate", -g.spent(period)); row("Saldo", g.income(period) - g.spent(period), true)
        sh.title("Risultato dei lavori finiti (senza IVA)"); row("Ricavi", r.revenue); row("Ricambi usati", -r.parts); row("Margine", r.margin, true); row("Altri costi", -r.costs); row("Risultato", r.profit, true)
        sh.title("Servizi per margine"); g.services(period).forEach { (w, n, m) -> row("${w.it} ($n)", m) }; sh.title("Aperti oggi"); row("Da incassare", g.unpaid().sumOf(g::due)); row("Da pagare ai fornitori", g.toPay())
        foot(sh, "Rendiconto interno basato sui dati inseriti. Non sostituisce la contabilità fiscale.")
    }

    companion object {
        const val PAGE_W = 595; const val PAGE_H = 842
        private const val LEFT = 40f; private const val TOP = 36f; private const val WIDTH = 515f; private const val BOTTOM = 806f
        private const val INK = 0xFF1B2126.toInt(); private const val SOFT = 0xFF5F6B76.toInt(); private const val LINE = 0xFFD5DBE1.toInt()
        fun pdf(draw: ((Int) -> Canvas) -> Unit): ByteArray {
            val doc = PdfDocument(); var page: PdfDocument.Page? = null
            draw { n -> page?.let(doc::finishPage); doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, n).create()).also { page = it }.canvas }
            page?.let(doc::finishPage); return ByteArrayOutputStream().also(doc::writeTo).toByteArray().also { doc.close() }
        }
        /** The same drawing as pictures, for a look inside the app. */
        fun images(scale: Float = 2f, draw: ((Int) -> Canvas) -> Unit): List<Bitmap> { val out = mutableListOf<Bitmap>(); draw { val b = Bitmap.createBitmap((PAGE_W * scale).toInt(), (PAGE_H * scale).toInt(), Bitmap.Config.ARGB_8888); b.eraseColor(Color.WHITE); out += b; Canvas(b).apply { scale(scale, scale) } }; return out }
    }
}
