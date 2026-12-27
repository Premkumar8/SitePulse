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
import `in`.karthik.sitepulse.data.MarketingStore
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
    private val company = Company("Example Software", "+39 333 000 1111", "info@example.com", "https://example.com", "Via Example 1\n70100 Bari", "IT000")
    private val link = "https://wa.me/393330001111?text=Hello"
    private val ad = AdContent(company.name, product.name, product.problem, product.features, "₹14,999", "Book a free demo", company.phone + "  ·  " + company.email)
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
}
