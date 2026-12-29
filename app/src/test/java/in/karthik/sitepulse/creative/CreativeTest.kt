package `in`.karthik.sitepulse.creative

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import `in`.karthik.sitepulse.data.Company
import `in`.karthik.sitepulse.data.Currency
import `in`.karthik.sitepulse.data.Decks
import `in`.karthik.sitepulse.data.MarketingStore
import `in`.karthik.sitepulse.data.Project
import `in`.karthik.sitepulse.data.Quote
import `in`.karthik.sitepulse.data.QuoteItem
import `in`.karthik.sitepulse.data.QuoteType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Draws with Android's own graphics code. The pictures are saved in build/creative for a person to look at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CreativeTest {
    private val folder = File("build/creative").apply { mkdirs() }
    private val product = MarketingStore.DEFAULT_PRODUCTS.first()
    private val company = Company("Example Software", "+39 333 000 1111", "info@example.com", "https://example.com", "Via Example 1\n70100 Bari", "IT000", "Slogan of the company")
    private val link = "https://wa.me/393330001111?text=Hello"
    private val ad = AdContent(company.name, product.name, product.problem, product.features.take(3), "₹14,999", "Book a free demo", company.phone + "  ·  " + company.email)
    private val long = ad.copy(
        headline = "உணவகங்களுக்கான டிஜிட்டல் மெனு மென்பொருள் மற்றும் மேலாண்மை அமைப்பு",
        subline = "அச்சிட்ட மெனுவில் விலை மாறியதும் பழையதாகிவிடும். ".repeat(4), points = List(8) { "Point ${it + 1}: " + product.features[it % 2] }, qrLink = link,
    )

    private fun save(name: String, image: Bitmap) = File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun sheet(name: String, images: List<Bitmap>, columns: Int, cell: Int) {
        val rows = (images.size + columns - 1) / columns
        val out = Bitmap.createBitmap(columns * cell, rows * cell, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out).apply { drawColor(Color.GRAY) }
        images.forEachIndexed { i, image ->
            val scale = (cell - 10f) / maxOf(image.width, image.height)
            val x = (i % columns) * cell + 5f
            val y = (i / columns) * cell + 5f
            canvas.drawBitmap(image, null, RectF(x, y, x + image.width * scale, y + image.height * scale), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        save(name, out)
    }

    @Test
    fun allTemplates_areDrawn_andDifferent() {
        val images = AD_TEMPLATES.map { AdRenderer.render(it, ad, AdSize.SQUARE) }
        assertEquals(15, images.map { image -> IntArray(1080 * 1080).also { image.getPixels(it, 0, 1080, 0, 0, 1080, 1080) }.contentHashCode() }.toSet().size)
        sheet("templates", images, 5, 400)
    }

    @Test
    fun longText_andAllSizes_fit() {
        val images = AdSize.entries.map { AdRenderer.render(AD_TEMPLATES[1], long, it) } + AdSize.entries.map { AdRenderer.render(AD_TEMPLATES[4], ad.copy(qrLink = link), it) }
        AdSize.entries.zip(images).forEach { (size, image) -> assertEquals(size.width to size.height, image.width to image.height) }
        sheet("sizes", images, 5, 400)
    }

    @Test
    fun picturesOfPosts_areDrawnWithoutButtonOrPoints() {
        val images = listOf("Midnight", "Warm paper", "Diagonal blue", "Emerald card", "Charcoal and gold").map { name ->
            AdRenderer.render(AD_TEMPLATES.first { it.name == name }, AdContent("Eagle Innovations", "Sold out? Say it once.", "Mark a dish on your phone, and every guest sees it.", emptyList(), "", "", "+91 82204 88716  ·  eagleinnovations.in"), AdSize.PORTRAIT)
        }
        sheet("posts", images, 5, 480)
    }

    @Test
    fun qrCode_canBeRead_fromTheFinishedAd() {
        listOf(AdSize.SQUARE, AdSize.LINK, AdSize.STORY).forEach { size ->
            val image = AdRenderer.render(AD_TEMPLATES[0], ad.copy(qrLink = link), size)
            val pixels = IntArray(image.width * image.height).also { image.getPixels(it, 0, image.width, 0, 0, image.width, image.height) }
            val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(image.width, image.height, pixels)))
            assertEquals(size.name, link, QRCodeReader().decode(bitmap, mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true)).text)
        }
    }

    @Test
    fun quotation_isDrawn_andContinuesOnMorePages() {
        fun pages(items: Int, terms: Int): List<Bitmap> {
            val quote = Quote("Q2027-001", "l", "Kumar, Example Restaurant", QuoteType.WEBSITE,
                List(items) { QuoteItem("Digital menu setup with items, categories and photos, part ${it + 1}", 1 + it % 3, 1_499_900) },
                Currency.INR, 1800, false, 30, "50% at the start, 50% on delivery.\n".repeat(terms).trim(), 1_800_000_000_000)
            val out = mutableListOf<Bitmap>()
            QuotePdf.draw(quote, company) {
                val page = Bitmap.createBitmap(QuotePdf.WIDTH * 2, QuotePdf.HEIGHT * 2, Bitmap.Config.ARGB_8888).also { out += it }
                Canvas(page).apply { drawColor(Color.WHITE); scale(2f, 2f) }
            }
            return out
        }
        val short = pages(3, 2)
        assertEquals(1, short.size)
        val long = pages(25, 30)
        assertTrue(long.size >= 2)
        sheet("quotation", short + long, 4, 800)
    }

    @Test
    fun invoice_isDrawn_withACodeThatCanBePaid() {
        val memory = object : `in`.karthik.sitepulse.data.KeyValueStore { val map = mutableMapOf<String, String>(); override fun get(key: String) = map[key]; override fun put(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value } }
        val store = `in`.karthik.sitepulse.data.OfficeStore(memory)
        val gstin = "33ABCDE1234F1Z" + "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ".first { `in`.karthik.sitepulse.data.Checks.gstin("33ABCDE1234F1Z$it") }
        store.saveProfile(`in`.karthik.sitepulse.data.OfficeProfile(gstin = gstin, accountName = "Example account", accountNumber = "000111222333", bankName = "Example Bank", ifsc = "TEST0000001", upiId = "example@okbank", terms = "Please pay within 15 days.", logo = "logo", signature = "sign"))
        val c = store.saveClient(`in`.karthik.sitepulse.data.Client("", "Example Person", "Example Restaurant", "+91 90000 00000", address = "2 Example Road\nCoimbatore"))
        val firm = company.copy(address = "1 Example Street, Coimbatore")
        fun invoice(lines: Int) = store.issue(store.saveDraft(`in`.karthik.sitepulse.data.Invoice("", c.id, Currency.INR, List(lines) { `in`.karthik.sitepulse.data.Line("மெனு மென்பொருள் / Digital menu, part ${it + 1}", 150, 1_250_050, if (it == 0) 1000 else 0, 1800, "998314") }, 10_000, `in`.karthik.sitepulse.data.TaxMode.CGST_SGST, true, "Please pay within 15 days.")).id, firm)
        fun picture(name: String): Bitmap = Bitmap.createBitmap(300, 150, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { drawColor(if (name == "logo") Color.parseColor("#11283E") else Color.WHITE); drawText(name, 40f, 90f, Paint().apply { color = if (name == "logo") Color.WHITE else Color.BLACK; textSize = 60f }) } }
        fun pages(p: `in`.karthik.sitepulse.data.Paper, stamp: String = ""): List<Bitmap> {
            val out = mutableListOf<Bitmap>()
            InvoicePdf.draw(p, ::picture, stamp) { val page = Bitmap.createBitmap(QuotePdf.WIDTH * 2, QuotePdf.HEIGHT * 2, Bitmap.Config.ARGB_8888).also { out += it }; Canvas(page).apply { drawColor(Color.WHITE); scale(2f, 2f) } }
            return out
        }
        val one = invoice(2); val paper = `in`.karthik.sitepulse.data.Paper.open(one.paper, one.seal)
        val first = pages(paper); val long = invoice(30).let { pages(`in`.karthik.sitepulse.data.Paper.open(it.paper, it.seal), "CANCELLED") }
        assertTrue(long.size >= 3)
        val found = first.firstNotNullOf { page ->
            val pixels = IntArray(page.width * page.height).also { page.getPixels(it, 0, page.width, 0, 0, page.width, page.height) }
            runCatching { com.google.zxing.qrcode.QRCodeReader().decode(com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(com.google.zxing.RGBLuminanceSource(page.width, page.height, pixels))), mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true)).text }.getOrNull()
        }
        assertEquals(paper.upi, found); assertTrue("am=${java.math.BigDecimal.valueOf(one.totals.total, 2).toPlainString()}&" in found)
        val receipt = store.recordPayment(c.id, 500_000, Currency.INR, `in`.karthik.sitepulse.data.PayMethod.UPI, "UTR123", "", store.today(), one.id, firm).let { pages(`in`.karthik.sitepulse.data.Paper.open(it.paper, it.seal)) }
        assertEquals(1, receipt.size)
        sheet("invoice", first + long.take(1) + receipt, 4, 800)
        assertTrue(String(InvoicePdf.create(paper, { null }).copyOf(4)) == "%PDF")
    }

    private val shop = MarketingStore.DEFAULT_PRODUCTS.first()

    @Test
    fun slides_andPhone_areDrawn() {
        val projects = listOf(Project("1", "Digital menu", "Green Leaf", "A restaurant in Bari", problem = "Printed menus were outdated.", solution = "A menu that opens in the phone browser.", result = "Prices change in a minute."))
        sheet("carousel", Decks.carousel(shop, company).map { SlideRenderer.image(it, company.name, AD_TEMPLATES[3], AdSize.PORTRAIT) }, 6, 400)
        sheet("presentation", Decks.presentation(shop, company, projects).map { SlideRenderer.image(it, company.name, AD_TEMPLATES[0], AdSize.WIDE) }, 3, 700)
        fun screenshot(w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { image ->
            Canvas(image).apply { drawColor(Color.parseColor("#FEF3C7")); drawRect(0f, 0f, w.toFloat(), h / 8f, Paint().apply { color = Color.parseColor("#B45309") }) }
        }
        val phones = listOf(1080 to 2340, 1080 to 1920, 1600 to 900).map { (w, h) -> ad.copy(picture = screenshot(w, h), phone = true) }
        sheet("phones", phones.map { AdRenderer.render(AD_TEMPLATES[8], it, AdSize.PORTRAIT) } + phones.take(1).flatMap { p -> listOf(AdSize.STORY, AdSize.WIDE, AdSize.SQUARE).map { AdRenderer.render(AD_TEMPLATES[2], p, it) } }, 6, 400)
    }

    @Test
    fun portfolio_isDrawn_andRefusesToNameACustomerWithoutPermission() {
        val project = Project("1", "Digital menu", "Green Leaf", "A restaurant in Bari", problem = "Printed menus were outdated and expensive to change. ".repeat(4), solution = "A menu that opens in the phone browser. ".repeat(5), result = "Prices change in a minute.", year = "2026")
        fun pages(projects: List<Project>): List<Bitmap> {
            val out = mutableListOf<Bitmap>()
            PortfolioPdf.draw(projects.map { it to "99.9% of the checks in the last 30 days passed. Measured by Site Pulse." }, company) {
                val page = Bitmap.createBitmap(QuotePdf.WIDTH * 2, QuotePdf.HEIGHT * 2, Bitmap.Config.ARGB_8888).also { out += it }
                Canvas(page).apply { drawColor(Color.WHITE); scale(2f, 2f) }
            }
            return out
        }
        val many = pages(List(5) { project })
        assertTrue(many.size >= 2)
        sheet("portfolio", pages(listOf(project)) + many, 4, 800)
        assertTrue(runCatching { pages(listOf(project.copy(title = "Menu for Green Leaf"))) }.isFailure)
    }
}
