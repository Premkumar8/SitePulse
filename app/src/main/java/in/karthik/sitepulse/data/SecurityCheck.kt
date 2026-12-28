package `in`.karthik.sitepulse.data

data class SecurityFinding(val good: Boolean, val serious: Boolean, val title: String, val advice: String = "")

/** Reads one normal answer of a website. It sends no attacks, guesses no addresses and tries no passwords. */
object SecurityCheck {
    private val INSECURE_PART = Regex("""<(?:script|img|iframe|link|video|audio|source)\b[^>]*?(?:src|href)\s*=\s*["']http://(?!localhost)[^"']+""", RegexOption.IGNORE_CASE)
    private val INSECURE_FORM = Regex("""<form\b[^>]*action\s*=\s*["']http://""", RegexOption.IGNORE_CASE)
    private val SECRET = Regex("""gh[pousr]_\w{30,}|sbp_\w{30,}|sk-[A-Za-z0-9-]{32,}|-----BEGIN [A-Z ]*PRIVATE KEY|postgres(?:ql)?://[^\s"']*:[^\s"'@]+@""")
    private val PASSWORD = Regex("""["']?pass(?:word|wd)?["']?\s*[:=]\s*["'][^"'\s]{4,}["']""", RegexOption.IGNORE_CASE)
    private val HARMLESS = Regex("""password|passwort|enter|your|\*{3}|•|placeholder|current|new-""", RegexOption.IGNORE_CASE)

    /** [headers] with lower-case names. [cookies] are the raw Set-Cookie lines. */
    fun judge(headers: Map<String, String>, cookies: List<String>, html: String): List<SecurityFinding> = buildList {
        fun header(name: String, title: String, advice: String, valid: (String) -> Boolean = { it.isNotBlank() }) {
            val ok = headers[name]?.let(valid) == true
            add(SecurityFinding(ok, false, if (ok) title else "Missing: $title", if (ok) "" else advice))
        }
        // The value itself is never shown or stored, because it may be a working secret.
        if (SECRET.containsMatchIn(html)) add(SecurityFinding(false, true, "Something that looks like a secret key is in the page", "Remove it from the page, and replace the key at the provider."))
        if (PASSWORD.findAll(html).any { !HARMLESS.containsMatchIn(it.value.substringAfter(':').substringAfter('=')) })
            add(SecurityFinding(false, true, "Something that looks like a password is in the page", "Everybody can read the source of a page. Move the check to the server, and change the password."))
        if (INSECURE_FORM.containsMatchIn(html)) add(SecurityFinding(false, true, "A form sends data without encryption", "Change the form's address to https."))
        val parts = INSECURE_PART.findAll(html).count()
        if (parts > 0) add(SecurityFinding(false, false, "$parts part${if (parts == 1) " is" else "s are"} loaded without encryption", "Change these addresses to https."))
        header("strict-transport-security", "always use https", "Send Strict-Transport-Security with at least half a year.") { v ->
            (Regex("""max-age\s*=\s*"?(\d+)""", RegexOption.IGNORE_CASE).find(v)?.groupValues?.get(1)?.toLongOrNull() ?: 0) >= 15_552_000
        }
        header("content-security-policy", "rules for allowed scripts", "Add a Content-Security-Policy. Test it first, because a wrong rule can break the page.")
        header("x-content-type-options", "protection against misread files", "Send X-Content-Type-Options: nosniff.") { it.trim().equals("nosniff", true) }
        header("referrer-policy", "limits for data sent to other websites", "Send Referrer-Policy: strict-origin-when-cross-origin.")
        val framing = headers["x-frame-options"] != null || headers["content-security-policy"]?.contains("frame-ancestors") == true
        add(SecurityFinding(framing, false, if (framing) "protection against hidden frames" else "Missing: protection against hidden frames", if (framing) "" else "Send X-Frame-Options: SAMEORIGIN."))
        val version = listOf("server", "x-powered-by").mapNotNull { headers[it] }.firstOrNull { v -> v.any(Char::isDigit) }
        if (version != null) add(SecurityFinding(false, false, "The server shows its version", "Hide the version, so that attackers cannot look up known problems."))
        val weak = cookies.count { c -> val flags = c.lowercase(); "secure" !in flags || "httponly" !in flags }
        if (weak > 0) add(SecurityFinding(false, false, "$weak cookie${if (weak == 1) "" else "s"} without full protection", "Login cookies need the flags Secure and HttpOnly. Others may be fine."))
    }.sortedWith(compareBy({ it.good }, { !it.serious }))
}
