package `in`.karthik.sitepulse.creative

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import `in`.karthik.sitepulse.R
import `in`.karthik.sitepulse.data.Backup
import `in`.karthik.sitepulse.data.Lead
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.SalesStore
import `in`.karthik.sitepulse.data.SiteStore
import `in`.karthik.sitepulse.work.DemoRecording
import `in`.karthik.sitepulse.work.RecordingState
import `in`.karthik.sitepulse.work.StatusWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Uses Android's real storage and widget classes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AndroidPiecesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun widget_isDrawn_andDoesNotClaimResultsItDoesNotHave() {
        val view = StatusWidget.views(context).apply(context, FrameLayout(context))
        assertEquals("No current results", view.findViewById<TextView>(R.id.widget_title).text.toString())
        assertEquals("Not checked yet", view.findViewById<TextView>(R.id.widget_detail).text.toString())
        view.measure(View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, 540, 300)
        val image = Bitmap.createBitmap(540, 300, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(image))
        File("build/creative").apply { mkdirs() }.resolve("widget.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun reports_continueOnMorePages() {
        var pages = 0
        val text = (1..60).joinToString("\n\n") { "Day $it\n12 websites are working.\nஎல்லா தளங்களும் இயங்குகின்றன" }
        ReportPdf.draw("Report", "Site Pulse", text) { pages++; Canvas(Bitmap.createBitmap(QuotePdf.WIDTH, QuotePdf.HEIGHT, Bitmap.Config.ARGB_8888)) }
        assertTrue("$pages", pages in 3..12)
    }

    @Test
    fun demoRecording_hasAnEvenSize_andNeedsConsent() {
        assertEquals(886 to 1920, DemoRecording.size(1080, 2340))
        assertEquals(720 to 1280, DemoRecording.size(720, 1280))
        DemoRecording.start(context, android.app.Activity.RESULT_CANCELED, null)
        assertEquals(RecordingState.Off, DemoRecording.state.value)
        assertNull(org.robolectric.Shadows.shadowOf(context as android.app.Application).nextStartedService)
    }

    @Test
    fun backup_survivesDeletingTheData() {
        fun store(name: String) = PrefsKeyValueStore(context, name)
        SalesStore(store("sales")).saveLead(Lead("1", "முருகன்", phone = "+91 98"), 5)
        SiteStore(context).intervalMinutes = 30
        val leads = SalesStore(store("sales")).leads()
        val file = Backup.create(Backup.STORES.associateWith { store(it).dump() }, "secret", 1)
        SalesStore(store("sales")).deleteLead("1")
        store("sales").put("later", "x")
        SiteStore(context).intervalMinutes = 60
        Backup.read(file, "secret").forEach { (name, values) -> assertTrue(store(name).replaceAll(values)) }
        assertEquals(leads, SalesStore(store("sales")).leads())
        assertEquals("முருகன்", leads.single().name)
        assertEquals(30, SiteStore(context).intervalMinutes)
        assertNull(store("sales").get("later"))
    }
}
