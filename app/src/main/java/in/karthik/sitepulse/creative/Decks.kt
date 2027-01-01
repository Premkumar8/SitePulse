package `in`.karthik.sitepulse.creative

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import `in`.karthik.sitepulse.data.Company
import `in`.karthik.sitepulse.data.Project
import `in`.karthik.sitepulse.data.Slide
import java.io.ByteArrayOutputStream

object SlideRenderer {
    fun content(slide: Slide, brand: String) = AdContent(brand, slide.headline, slide.text, slide.points, "", slide.button, slide.contact)

    fun image(slide: Slide, brand: String, template: AdTemplate, size: AdSize): Bitmap = AdRenderer.render(template, content(slide, brand), size)

    /** One page per slide. The text stays sharp and can be searched, because it is not a picture. */
    fun pdf(slides: List<Slide>, brand: String, template: AdTemplate): ByteArray {
        val document = PdfDocument()
        slides.forEachIndexed { i, slide ->
            val page = document.startPage(PdfDocument.PageInfo.Builder(960, 540, i + 1).create())
            AdRenderer.draw(page.canvas, template, content(slide, brand), 960f, 540f)
            document.finishPage(page)
        }
        return ByteArrayOutputStream().also { document.writeTo(it); document.close() }.toByteArray()
    }
}

/** A4 document with finished projects. With a single project it is a case study. */
object PortfolioPdf {
    private val GRAY = Color.parseColor("#55606E")
    private val ACCENT = Color.parseColor("#0F766E")

    fun create(projects: List<Pair<Project, String?>>, company: Company): ByteArray {
        val document = PdfDocument()
        var page: PdfDocument.Page? = null
        var number = 0
        draw(projects, company) {
            page?.let(document::finishPage)
            document.startPage(PdfDocument.PageInfo.Builder(QuotePdf.WIDTH, QuotePdf.HEIGHT, ++number).create()).also { page = it }.canvas
        }
        page?.let(document::finishPage)
        return ByteArrayOutputStream().also { document.writeTo(it); document.close() }.toByteArray()
    }

    /** Each project comes with its measured numbers, or null. */
    internal fun draw(projects: List<Pair<Project, String?>>, company: Company, newPage: () -> Canvas) {
        require(projects.all { it.first.leaks().isEmpty() }) { "A customer who did not agree would be named" }
        val writer = QuotePdf.Writer(newPage)
        writer.text(company.name.ifBlank { " " }, 20f, true)
        if (company.tagline.isNotBlank()) writer.text(company.tagline, 10.5f, color = ACCENT)
        writer.text(listOf(company.phone, company.email, company.website).filter { it.isNotBlank() }.joinToString("  ·  "), 9.5f, color = GRAY)
        writer.space(20f)
        writer.text(if (projects.size == 1) "Case study" else "Our work", 17f, true, ACCENT)
        projects.forEach { (p, measured) ->
            writer.space(16f)
            writer.keepTogether(90f)
            writer.text(p.title, 14f, true)
            writer.text(listOf(p.shownCustomer, p.year).filter { it.isNotBlank() }.joinToString(", "), 10f, color = GRAY)
            listOf("The problem" to p.problem, "What we did" to p.solution, "The result" to p.result, "Measured" to measured.orEmpty()).filter { it.second.isNotBlank() }.forEach { (title, text) ->
                writer.space(8f)
                writer.keepTogether(36f)
                writer.text(title, 11f, true)
                writer.text(text, 10.5f)
            }
        }
    }
}
