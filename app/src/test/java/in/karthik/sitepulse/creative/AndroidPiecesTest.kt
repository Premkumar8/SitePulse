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
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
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
    fun backup_survivesDeletingTheData() {
        val sales = PrefsKeyValueStore(context, "sales")
        sales.put("leads", "[{\"name\":\"முருகன்\"}]")
        val file = Backup.create(Backup.STORES.associateWith { PrefsKeyValueStore(context, it).dump() }, "secret", 1)
        sales.put("leads", null)
        sales.put("later", "x")
        Backup.read(file, "secret").forEach { (name, values) -> assertTrue(PrefsKeyValueStore(context, name).replaceAll(values)) }
        assertEquals("[{\"name\":\"முருகன்\"}]", PrefsKeyValueStore(context, "sales").get("leads"))
        assertNull(PrefsKeyValueStore(context, "sales").get("later"))
    }
}
