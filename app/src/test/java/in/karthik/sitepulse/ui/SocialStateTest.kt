package `in`.karthik.sitepulse.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialStateTest {
    @Test
    fun waitingAtAService_isNeverCalledSentOrFailed() {
        for (state in listOf("QUEUED", "SCHEDULED")) assertTrue("not published yet" in statusLabel(state))
        assertEquals("Sent", statusLabel("SENT"))
        assertEquals("Could not be sent", statusLabel("FAILED"))
        // An unknown state must not invite the owner to post a second time.
        assertFalse("Could not" in statusLabel("NEW_STATE"))
        assertTrue("before you post it again" in statusLabel("NEW_STATE"))
    }
}
