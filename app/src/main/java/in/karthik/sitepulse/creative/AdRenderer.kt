package `in`.karthik.sitepulse.creative

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

enum class AdSize(val label: String, val width: Int, val height: Int) {
    SQUARE("Post 1:1", 1080, 1080), PORTRAIT("Post 4:5", 1080, 1350), STORY("Story, status, reel cover", 1080, 1920),
    LINK("Link banner", 1200, 630), WIDE("Wide banner", 1920, 1080),
}

enum class Backdrop { SOLID, GRADIENT, DIAGONAL, CIRCLES, CARD, STRIPE, FRAME, DOTS }

data class AdTemplate(val name: String, val backdrop: Backdrop, val centered: Boolean, val background: Int, val second: Int, val accent: Int, val dark: Boolean)

enum class AdFont(val label: String, val family: String) { SANS("Modern", "sans-serif"), CONDENSED("Narrow", "sans-serif-condensed"), SERIF("Classic", "serif") }

data class AdContent(
    val brand: String, val headline: String, val subline: String, val points: List<String>, val price: String, val button: String, val contact: String,
    val qrLink: String = "", val picture: Bitmap? = null, val logo: Bitmap? = null, val accent: Int? = null, val font: AdFont = AdFont.SANS,
    /** Shows the picture on the screen of a drawn phone. */
    val phone: Boolean = false,
)

private fun c(hex: String) = Color.parseColor(hex)

val AD_TEMPLATES = listOf(
    AdTemplate("Midnight", Backdrop.SOLID, false, c("#0E2236"), c("#1A3450"), c("#34D399"), true),
    AdTemplate("Sunrise", Backdrop.GRADIENT, false, c("#B83280"), c("#ED8936"), c("#FFF3C4"), true),
    AdTemplate("Clean white", Backdrop.FRAME, true, c("#FFFFFF"), c("#E2E8F0"), c("#0F766E"), false),
    AdTemplate("Diagonal blue", Backdrop.DIAGONAL, false, c("#1D4ED8"), c("#0B2A7A"), c("#FDE047"), true),
    AdTemplate("Emerald card", Backdrop.CARD, false, c("#047857"), c("#FFFFFF"), c("#047857"), false),
    AdTemplate("Violet glow", Backdrop.CIRCLES, true, c("#3B1D82"), c("#6D45C9"), c("#F9A8D4"), true),
    AdTemplate("Warm paper", Backdrop.DOTS, false, c("#FBF3E4"), c("#E8D5B0"), c("#9A3412"), false),
    AdTemplate("Side stripe", Backdrop.STRIPE, false, c("#F8FAFC"), c("#DC2626"), c("#DC2626"), false),
    AdTemplate("Ocean", Backdrop.GRADIENT, true, c("#0C4A6E"), c("#0D9488"), c("#A7F3D0"), true),
    AdTemplate("Charcoal and gold", Backdrop.FRAME, true, c("#1C1917"), c("#A16207"), c("#FACC15"), true),
    AdTemplate("Rose card", Backdrop.CARD, true, c("#BE185D"), c("#FFFFFF"), c("#BE185D"), false),
    AdTemplate("Forest", Backdrop.DIAGONAL, false, c("#14532D"), c("#0A2E19"), c("#BEF264"), true),
    AdTemplate("Sky", Backdrop.CIRCLES, false, c("#E0F2FE"), c("#BAE6FD"), c("#0369A1"), false),
    AdTemplate("Tangerine", Backdrop.STRIPE, false, c("#FFF7ED"), c("#EA580C"), c("#C2410C"), false),
    AdTemplate("Graph paper", Backdrop.DOTS, true, c("#111827"), c("#374151"), c("#60A5FA"), true),
)

/** Draws advertisements on the phone. Text shrinks until everything fits, so nothing is ever cut off. */
object AdRenderer {

    fun render(template: AdTemplate, content: AdContent, size: AdSize): Bitmap {
        val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap), template, content, size.width.toFloat(), size.height.toFloat())
        return bitmap
    }

    /** Draws on any canvas, also on the page of a PDF. */
    fun draw(canvas: Canvas, template: AdTemplate, content: AdContent, w: Float, h: Float) {
        val unit = minOf(w, h) / 100f
        backdrop(canvas, template, w, h, unit)

        val margin = unit * if (template.backdrop == Backdrop.CARD || template.backdrop == Backdrop.FRAME) 13 else 8
        val left = margin + if (template.backdrop == Backdrop.STRIPE) unit * 4 else 0f
        val area = RectF(left, margin, w - margin, h - margin)
        val inPhone = content.phone && content.picture != null
        val media = listOfNotNull(content.picture?.let { if (inPhone) phone(it) else it }, qr(content.qrLink))
        val share = if (inPhone) 0.52f else 0.36f
        val text = RectF(area)
        if (media.isNotEmpty()) {
            val space = if (w > h * 1.2f) {
                RectF(area.right - area.width() * if (inPhone) 0.4f else share, area.top, area.right, area.bottom).also { text.right = it.left - unit * 4 }
            } else {
                RectF(area.left, area.bottom - area.height() * share, area.right, area.bottom).also { text.bottom = it.top - unit * 3 }
            }
            drawMedia(canvas, media, space, unit, frameless = if (inPhone) media.first() else null)
        }
        drawText(canvas, template, content, text, unit)
    }

    /** A drawn, brandless phone. The screenshot is never stretched: what does not fit at the bottom is left out. */
    fun phone(screenshot: Bitmap): Bitmap {
        val width = 540
        val height = 1130
        val edge = 22f
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), 74f, 74f, fill(c("#94A3B8")))
        canvas.drawRoundRect(RectF(5f, 5f, width - 5f, height - 5f), 70f, 70f, fill(c("#0B1220")))
        val screen = RectF(edge, edge, width - edge, height - edge)
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(screen, 54f, 54f, Path.Direction.CW) })
        canvas.drawColor(Color.WHITE)
        // Portrait screenshots fill the screen. Wide ones are shown whole in the middle.
        val fillScale = maxOf(screen.width() / screenshot.width, screen.height() / screenshot.height)
        val widthScale = screen.width() / screenshot.width
        val scale = if (fillScale <= widthScale * 1.15f) fillScale else widthScale
        val w = screenshot.width * scale
        val h = screenshot.height * scale
        val left = screen.centerX() - w / 2
        val top = if (h >= screen.height()) screen.top else screen.centerY() - h / 2
        canvas.drawBitmap(screenshot, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
        canvas.drawCircle(width / 2f, edge + 24f, 11f, fill(c("#0B1220")))
        return image
    }

    fun qr(link: String): Bitmap? {
        if (link.isBlank()) return null
        val matrix = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 2, EncodeHintType.CHARACTER_SET to "UTF-8"))
        val scale = 12
        val image = Bitmap.createBitmap(matrix.width * scale, matrix.height * scale, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image).apply { drawColor(Color.WHITE) }
        val black = Paint().apply { color = Color.BLACK }
        for (x in 0 until matrix.width) for (y in 0 until matrix.height) if (matrix[x, y]) {
            canvas.drawRect((x * scale).toFloat(), (y * scale).toFloat(), ((x + 1) * scale).toFloat(), ((y + 1) * scale).toFloat(), black)
        }
        return image
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun backdrop(canvas: Canvas, t: AdTemplate, w: Float, h: Float, unit: Float) {
        canvas.drawColor(t.background)
        when (t.backdrop) {
            Backdrop.SOLID -> canvas.drawRect(0f, h - unit * 2, w, h, fill(t.accent))
            Backdrop.GRADIENT -> canvas.drawRect(0f, 0f, w, h, Paint().apply { shader = LinearGradient(0f, 0f, w, h, t.background, t.second, Shader.TileMode.CLAMP) })
            Backdrop.DIAGONAL -> canvas.drawPath(Path().apply { moveTo(0f, h); lineTo(w, h * 0.45f); lineTo(w, h); close() }, fill(t.second))
            Backdrop.CIRCLES -> {
                canvas.drawCircle(w, 0f, unit * 38, fill(t.second))
                canvas.drawCircle(0f, h, unit * 30, fill(t.second))
            }
            Backdrop.CARD -> canvas.drawRoundRect(RectF(unit * 6, unit * 6, w - unit * 6, h - unit * 6), unit * 4, unit * 4, fill(t.second))
            Backdrop.STRIPE -> canvas.drawRect(0f, 0f, unit * 6, h, fill(t.second))
            Backdrop.FRAME -> canvas.drawRect(RectF(unit * 5, unit * 5, w - unit * 5, h - unit * 5), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = t.second; style = Paint.Style.STROKE; strokeWidth = unit * 0.8f
            })
            Backdrop.DOTS -> {
                val dot = fill(t.second)
                var y = unit * 4
                while (y < h) { var x = unit * 4; while (x < w) { canvas.drawCircle(x, y, unit * 0.35f, dot); x += unit * 6 }; y += unit * 6 }
            }
        }
    }

    private data class Block(val text: String, val size: Float, val bold: Boolean, val color: Int, val gapAfter: Float, val pill: Int? = null)

    private fun drawText(canvas: Canvas, t: AdTemplate, content: AdContent, area: RectF, unit: Float) {
        val main = if (t.dark) Color.WHITE else c("#0F172A")
        val soft = if (t.dark) c("#E2E8F0") else c("#334155")
        val accent = content.accent ?: t.accent
        val onAccent = if (luminance(accent) > 0.45) c("#0F172A") else Color.WHITE
        val blocks = listOf(
            Block(content.brand, 4f, true, accent, 3f),
            Block(content.headline, 10f, true, main, 3f),
            Block(content.subline, 4.6f, false, soft, 3f),
            Block(content.points.joinToString("\n") { "✓  $it" }, 4.2f, false, main, 3f),
            Block(content.price, 7f, true, accent, 3f),
            Block(content.button, 4.4f, true, onAccent, 3f, accent),
            Block(content.contact, 3.6f, false, soft, 0f),
        ).filter { it.text.isNotBlank() }

        val logoHeight = if (content.logo == null) 0f else unit * 12
        var scale = 1.5f
        var laid: List<Pair<Block, StaticLayout>>
        var total: Float
        do {
            scale *= 0.94f
            laid = blocks.map { block ->
                val one = layout(block, area.width().toInt(), unit * scale, t.centered, content.font)
                // A phone number or address must not break in the middle, so each contact gets its own line instead.
                block to if (block.text === content.contact && one.lineCount > 1) layout(block.copy(text = block.text.replace("  ·  ", "\n")), area.width().toInt(), unit * scale, t.centered, content.font) else one
            }
            total = logoHeight + laid.sumOf { (b, l) -> (l.height + (b.gapAfter + if (b.pill != null) 4f else 0f) * unit * scale).toDouble() }.toFloat()
        } while (total > area.height() && scale > 0.2f)

        var y = area.top + (area.height() - total).coerceAtLeast(0f) / 2
        content.logo?.let { logo ->
            val height = unit * 10
            val width = (height * logo.width / logo.height).coerceAtMost(area.width())
            val x = if (t.centered) area.centerX() - width / 2 else area.left
            canvas.drawBitmap(logo, null, RectF(x, y, x + width, y + width * logo.height / logo.width), Paint(Paint.FILTER_BITMAP_FLAG))
            y += logoHeight
        }
        laid.forEach { (block, text) ->
            val pad = if (block.pill != null) 2 * unit * scale else 0f
            canvas.save()
            if (block.pill != null) {
                val width = (0 until text.lineCount).maxOf { text.getLineWidth(it) }
                val x = if (t.centered) area.centerX() - width / 2 else area.left + pad * 1.6f
                val box = RectF(x - pad * 1.6f, y, x + width + pad * 1.6f, y + text.height + 2 * pad)
                canvas.drawRoundRect(box, box.height() / 2, box.height() / 2, fill(block.pill))
                canvas.translate(if (t.centered) area.left else x, y + pad)
            } else canvas.translate(area.left, y)
            text.draw(canvas)
            canvas.restore()
            y += text.height + 2 * pad + block.gapAfter * unit * scale
        }
    }

    private fun layout(block: Block, width: Int, unit: Float, centered: Boolean, font: AdFont): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = block.color
            textSize = block.size * unit
            typeface = Typeface.create(font.family, if (block.bold) Typeface.BOLD else Typeface.NORMAL)
        }
        return StaticLayout.Builder.obtain(block.text, 0, block.text.length, paint, width)
            .setAlignment(if (centered) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, if (block.bold) 1.05f else 1.2f)
            .setBreakStrategy(if (block.bold) Layout.BREAK_STRATEGY_BALANCED else Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .build()
    }

    private fun drawMedia(canvas: Canvas, media: List<Bitmap>, area: RectF, unit: Float, frameless: Bitmap?) {
        val across = area.width() > area.height()
        val gap = unit * 3
        val n = media.size
        media.forEachIndexed { i, image ->
            val cell = if (across) ((area.width() - gap * (n - 1)) / n).let { RectF(area.left + i * (it + gap), area.top, area.left + i * (it + gap) + it, area.bottom) }
            else ((area.height() - gap * (n - 1)) / n).let { RectF(area.left, area.top + i * (it + gap), area.right, area.top + i * (it + gap) + it) }
            val border = unit * 1.2f
            val scale = minOf((cell.width() - 2 * border) / image.width, (cell.height() - 2 * border) / image.height)
            val halfW = image.width * scale / 2
            val halfH = image.height * scale / 2
            val box = RectF(cell.centerX() - halfW, cell.centerY() - halfH, cell.centerX() + halfW, cell.centerY() + halfH)
            val frame = RectF(box).apply { inset(-border, -border) }
            if (image !== frameless) canvas.drawRoundRect(frame, unit * 2, unit * 2, fill(if (image.width == image.height) Color.WHITE else c("#0B1220")))
            canvas.drawBitmap(image, null, box, Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }

    private fun luminance(color: Int): Double = (0.2126 * Color.red(color) + 0.7152 * Color.green(color) + 0.0722 * Color.blue(color)) / 255
}
