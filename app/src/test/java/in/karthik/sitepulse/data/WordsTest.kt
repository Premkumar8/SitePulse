package `in`.karthik.sitepulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WordsTest {
    @Test
    fun everyTranslation_belongsToATextThatTheAppStillShows() {
        val folder = listOf("src/main/java", "app/src/main/java").map(::File).first { it.isDirectory }
        val code = folder.walk().filter { it.extension == "kt" && it.name !in setOf("Words.kt", "MoreWords.kt") }.joinToString("\n") { it.readText() }
        val unused = Words.keys.filter { "\"" + it.replace("\"", "\\\"") + "\"" !in code }
        assertEquals(emptyList<String>(), unused)
        assertEquals(Words.keys.size, Words.keys.toSet().size)
    }

    @Test
    fun missingTranslations_stayEnglish() {
        assertEquals("Something new", Words.translate("Something new", AppLanguage.TAMIL))
        assertEquals("சேமி", Words.translate("Save", AppLanguage.TAMIL))
        assertEquals("Salva", Words.translate("Save", AppLanguage.ITALIAN))
        assertEquals(emptyList<String>(), Words.keys.filter { Words.translate(it, AppLanguage.TAMIL).none { c -> c.code in 0x0B80..0x0BFF } })
    }

    @Test
    fun alerts_keepTheWebsitesName() {
        assertEquals("Amutha Surabi மீண்டும் இயங்குகிறது", Words.alert("Amutha Surabi is working again", AppLanguage.TAMIL))
        assertEquals("Eagle: sito non disponibile", Words.alert("Eagle: Website unavailable", AppLanguage.ITALIAN))
        assertEquals("Eagle: HTTP 500", Words.alert("Eagle: HTTP 500", AppLanguage.TAMIL))
        assertEquals("Eagle: Website unavailable", Words.alert("Eagle: Website unavailable", AppLanguage.ENGLISH))
    }
}
