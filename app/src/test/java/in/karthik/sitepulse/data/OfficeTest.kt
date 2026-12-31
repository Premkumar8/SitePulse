package `in`.karthik.sitepulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Random

/** All people, companies and numbers here are invented. */
class OfficeTest {
    private class Memory : KeyValueStore { val map = mutableMapOf<String, String>(); override fun get(key: String) = map[key]; override fun put(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value } }
    private var day = LocalDate.parse("2026-12-10")
    private val kv = Memory()
    private val store = OfficeStore(kv, { day.atTime(9, 0).toInstant(ZoneOffset.UTC).toEpochMilli() }, ZoneOffset.UTC)
    private val company = Company("Eagle Innovations", "+91 82204 88716", "office@example.com", "https://example.com", "1 Test Street, Coimbatore", tagline = "Technology of Tomorrow")
    private val gstin = "33ABCDE1234F1Z" + "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ".first { Checks.gstin("33ABCDE1234F1Z$it") }

    private fun refused(work: () -> Unit): String = try { work(); "" } catch (e: OfficeRefused) { e.message!! }
    private fun client(name: String = "Ravi Kumar", business: String = "Ravi Stores") = store.saveClient(Client("", name, business, "+91 90000 00000"))
    private fun invoice(c: Client, amount: Long = 100_000, issue: Boolean = true, currency: Currency = Currency.INR) =
        store.saveDraft(Invoice("", c.id, currency, listOf(Line("Website", 100, amount)))).let { if (issue) store.issue(it.id, company) else it }
    private fun pay(c: Client, amount: Long, i: Invoice?, ref: String = "", again: Boolean = false) = store.recordPayment(c.id, amount, i?.currency ?: Currency.INR, PayMethod.UPI, ref, "", day, i?.id, company, again)

    // --- money -----------------------------------------------------------------------------------------------------
    @Test
    fun gst_isSplitAndRoundedToThePaisa() {
        val lines = listOf(Line("Design", 100, 1_000_050, taxRate = 1800), Line("Hosting", 250, 33_333, discount = 1000, taxRate = 1800), Line("Book", 100, 50_000, taxRate = 500))
        val t = Billing.totals(lines, 0, TaxMode.CGST_SGST, false)
        // 10000.50 + (833.325 rounded to 833.33 less 83.33) + 500.00
        assertEquals(1_133_383, t.gross); assertEquals(1_125_050, t.net); assertEquals(8_333, t.discount)
        assertEquals(listOf("CGST" to 1250L, "SGST" to 1250L, "CGST" to 96_755L, "SGST" to 96_755L), t.taxes.map { it.name to it.amount })
        assertEquals(t.net + t.tax, t.total)
        val whole = Billing.totals(lines, 0, TaxMode.IGST, true)
        assertEquals(0, whole.total % 100); assertEquals(whole.net + whole.tax + whole.rounding, whole.total); assertTrue(whole.rounding in -50..50)
        assertEquals(t.net, Billing.totals(lines, 0, TaxMode.NONE, false).total)
    }

    @Test
    fun aDiscountOnTheWhole_lowersTheTax_andLosesNothing() {
        val t = Billing.totals(listOf(Line("A", 100, 10_000, taxRate = 1800), Line("B", 100, 10_000)), 5_000, TaxMode.IGST, false)
        assertEquals(15_000, t.net); assertEquals(7_500, t.taxes.single().base); assertEquals(1_350, t.tax)
        assertTrue("larger" in refused { Billing.totals(listOf(Line("A", 100, 100)), 101, TaxMode.NONE, false) })
        assertTrue("too large" in refused { Billing.totals(listOf(Line("A", 99_999_900, 99_999_999_999_999), Line("B", 99_999_900, 99_999_999_999_999)), 0, TaxMode.NONE, false) })
    }

    @Test
    fun randomInvoices_alwaysAddUp() {
        val r = Random(7)
        repeat(3000) {
            val lines = List(1 + r.nextInt(6)) { Line("x", 1L + r.nextInt(5000), r.nextInt(5_000_000).toLong(), r.nextInt(10_001), listOf(0, 500, 1200, 1800, 2800, 1).random(kotlin.random.Random(r.nextLong()))) }
            val sum = lines.sumOf { it.net }
            val cut = if (sum == 0L) 0 else (r.nextDouble() * sum).toLong()
            val mode = TaxMode.entries[r.nextInt(4)]
            val t = Billing.totals(lines, cut, mode, r.nextBoolean())
            assertEquals(sum - cut, t.net); assertEquals(t.gross, t.net + t.discount); assertEquals(t.total, t.net + t.tax + t.rounding)
            if (mode != TaxMode.NONE) assertEquals(Billing.spread(cut, lines.map { it.net }).let { parts -> lines.zip(parts).filter { it.first.taxRate > 0 }.sumOf { (l, p) -> l.net - p } }, t.taxes.filter { it.name != "SGST" }.sumOf { it.base })
            assertEquals(cut, Billing.spread(cut, lines.map { it.net }).sum())
        }
    }

    @Test
    fun officialNumbers_areChecked_andEmptyIsAllowed() {
        assertTrue(Checks.gstin("27AAPFU0939F1ZV")); assertFalse(Checks.gstin("27AAPFU0939F1ZW")); assertFalse(Checks.gstin("27AAPFU0939F1Z"))
        assertTrue(Checks.pan("ABCDE1234F")); assertTrue(Checks.ifsc("SBIN0001234")); assertFalse(Checks.ifsc("SBIN1001234")); assertTrue(Checks.upi("eagle.shop@okbank")); assertFalse(Checks.upi("eagle@"))
        assertEquals(emptyList<String>(), Checks.problems(OfficeProfile()))
        assertTrue("PAN is not the one" in refused { store.saveProfile(OfficeProfile(gstin = "27AAPFU0939F1ZV", pan = "ABCDE1234F")) })
        assertEquals(150L, Billing.hundredths("1.5")); assertNull(Billing.hundredths("0")); assertNull(Billing.hundredths("-1")); assertNull(Billing.percent("101")); assertEquals(1800, Billing.percent("18"))
    }

    // --- invoices --------------------------------------------------------------------------------------------------
    @Test
    fun anIssuedInvoice_keepsItsNumberAndPaper_whateverChangesLater() {
        val c = client(); val i = invoice(c)
        assertEquals("INV-2627-001", i.number); assertEquals(LocalDate.parse("2026-12-25"), i.dueOn)
        store.saveClient(store.state().client(c.id)!!.copy(name = "Other", business = "Other shop"))
        val paper = Paper.open(store.state().invoice(i.id)!!.paper, i.seal)
        assertEquals("Ravi Stores", paper.buyer); assertEquals("Total" to "₹1,000", paper.total); assertEquals("1 Test Street, Coimbatore", paper.sellerLines.first())
        assertTrue("cannot be changed" in refused { store.saveDraft(i.copy(lines = listOf(Line("Cheaper", 100, 1)))) })
        assertTrue("stays in the books" in refused { store.deleteDraft(i.id) })
        assertEquals(i, store.issue(i.id, company))
        // Also a mistake in this app's own code cannot change it.
        val s = store.state()
        assertTrue(refused { OfficeStore.guard(s, s.copy(invoices = s.invoices.map { it.copy(paper = "x") })) } != "")
        assertTrue(refused { OfficeStore.guard(s, s.copy(invoices = emptyList())) } != "")
        assertTrue("changed after" in refused { Paper.open(i.paper.replace("1,000", "9,000"), i.seal) })
    }

    @Test
    fun numbers_haveNoGapsAndNeverRepeat() {
        val c = client()
        invoice(c); invoice(c, issue = false).let { store.deleteDraft(it.id) }
        val second = invoice(c); store.cancel(second.id, "Wrong client")
        assertEquals("INV-2627-003", invoice(c).number)
        day = LocalDate.parse("2027-04-01"); assertEquals("INV-2728-001", invoice(c).number)
        store.saveProfile(OfficeProfile(prefix = "EI", yearStart = 1)); assertEquals("EI-2027-001", invoice(c).number)
        assertTrue("Only an issued" in refused { store.cancel(second.id, "again") })
        assertEquals("Cancelled", store.state().label(store.state().invoice(second.id)!!, day)); assertEquals(0, store.state().due(store.state().invoice(second.id)!!))
    }

    @Test
    fun gst_isRefusedWithoutARegistration() {
        val c = client(); val draft = store.saveDraft(Invoice("", c.id, Currency.INR, listOf(Line("Website", 100, 100_000, taxRate = 1800, code = "998314")), taxMode = TaxMode.CGST_SGST))
        assertTrue("needs your GSTIN" in refused { store.issue(draft.id, company) })
        store.saveProfile(OfficeProfile(gstin = gstin, upiId = "eagle@okbank", bankName = "Test Bank", accountNumber = "000111222", ifsc = "TEST0000001"))
        val paper = store.issue(draft.id, company).let { Paper.open(it.paper, it.seal) }
        assertEquals("Tax invoice", paper.title); assertEquals("₹1,180", paper.total.second); assertTrue(paper.sellerLines.any { "GSTIN $gstin" in it }); assertTrue("HSN/SAC 998314" in paper.rows[0][0])
        assertEquals("upi://pay?pa=eagle@okbank&pn=Eagle%20Innovations&am=1180.00&cu=INR&tn=INV-2627-001", paper.upi)
        assertTrue("business name" in refused { store.issue(invoice(c, issue = false).id, Company()) })
        assertEquals("", store.issue(invoice(c, issue = false, currency = Currency.EUR).id, company).let { Paper.open(it.paper, it.seal).upi })
    }

    @Test
    fun anAcceptedQuotation_givesOneClientAndOneInvoice() {
        val lead = Lead("l1", "Meena", "Meena Jewels", need = "A CRM", product = "Jewellery CRM", notes = listOf(LeadNote(5, "Called")))
        val quote = Quote("Q2026-001", "l1", "Meena", QuoteType.CRM, listOf(QuoteItem("CRM", 2, 50_000)), Currency.INR, 1800, false, 30, "Half now", 1)
        val i = store.acceptQuote(quote, lead)
        assertEquals(i, store.acceptQuote(quote, lead)); assertEquals(1, store.state().clients.size); assertEquals(1, store.state().invoices.size)
        assertEquals(quote.total, i.totals.total); assertEquals(TaxMode.OTHER, i.taxMode); assertFalse(i.issued)
        assertEquals(listOf("Enquiry: A CRM", "Called"), store.state().clients.single().notes.map { it.text })
        val steps = Workflow.steps(store.state(), lead, store.state().clients.single(), listOf(quote))
        assertEquals(listOf(true, true, true, false, false, false, false, false), steps.map { it.done }); assertEquals("invoice:${i.id}", steps[3].open)
    }

    // --- payments --------------------------------------------------------------------------------------------------
    @Test
    fun partPayments_advances_andRefunds_addUp() {
        val c = client(); val i = invoice(c, 100_000)
        val first = pay(c, 40_000, i, "UTR1")
        assertEquals("RCP-2627-001", first.number); assertEquals("Partly paid", store.state().label(i, day)); assertEquals(60_000, store.state().due(i))
        val second = pay(c, 100_000, i, "UTR2")
        assertEquals("Paid", store.state().label(i, day)); assertEquals(40_000, store.state().unused(second))
        assertEquals(listOf("Payment for invoice INV-2627-001", "Advance payment"), Paper.open(second.paper, second.seal).rows.map { it[0] })
        val next = invoice(c, 30_000)
        assertEquals(30_000, store.useAdvance(second.id, next.id)); assertEquals(10_000, store.state().unused(second))
        assertTrue("At most ₹100" in refused { store.refund(second.id, null, 10_001, PayMethod.UPI, "", "Too much", day) })
        store.refund(second.id, null, 10_000, PayMethod.UPI, "R1", "Not needed", day)
        store.refund(first.id, i.id, 40_000, PayMethod.CASH, "", "Quality", day)
        assertEquals(40_000, store.state().due(i)); assertEquals("Partly paid", store.state().label(i, day))
        assertTrue("Refund it first" in refused { store.cancel(i.id, "x") })
        assertTrue("has a refund" in refused { store.voidPayment(first.id, "x") })
        val p = OfficeReports.periods(store.state(), LocalDate.parse("2026-12-01"), day, day).single()
        assertEquals(130_000, p.revenue); assertEquals(140_000, p.received); assertEquals(50_000, p.refunded); assertEquals(40_000, p.receivable); assertEquals(0, p.advances)
    }

    @Test
    fun thePossibleSecondEntryOfAPayment_needsAYes() {
        val c = client(); val i = invoice(c)
        pay(c, 10_000, i, "UTR9")
        assertTrue("already recorded" in refused { pay(c, 20_000, i, "utr9") })
        assertTrue("already recorded" in refused { pay(c, 10_000, i) })
        assertEquals(1, store.state().payments.size)
        pay(c, 10_000, i, "", again = true); assertEquals(2, store.state().payments.size)
        assertTrue("future" in refused { store.recordPayment(c.id, 1, Currency.INR, PayMethod.CASH, "", "", day.plusDays(1), null, company) })
        val other = client("Someone", ""); assertTrue("does not belong" in refused { store.recordPayment(other.id, 1, Currency.INR, PayMethod.CASH, "", "", day, i.id, company) })
    }

    @Test
    fun aMistakenPayment_staysVisible_andTheInvoiceIsOpenAgain() {
        val c = client(); val i = invoice(c); val p = pay(c, 100_000, i)
        store.setChecked(p.id, day); assertEquals(day, store.state().payment(p.id)!!.checkedOn)
        store.voidPayment(p.id, "Wrong client")
        assertEquals(100_000, store.state().due(i)); assertEquals(1, store.state().payments.size); assertEquals(0, store.state().unused(store.state().payment(p.id)!!))
        assertTrue(refused { store.voidPayment(p.id, "x") } != "")
        assertTrue("Taken back" in OfficeReports.paymentsCsv(store.state(), day, day))
        assertFalse(store.removeClient(c.id)); assertTrue(store.state().client(c.id)!!.archived)
    }

    @Test
    fun randomBooks_neverBreakTheirRules() {
        val r = Random(3); val clients = List(3) { client("C$it x", "") }
        repeat(400) { n ->
            val c = clients[r.nextInt(3)]; val s = store.state(); val mine = s.invoices.filter { it.clientId == c.id }; val paid = s.payments.filter { it.clientId == c.id }
            try {
                when (r.nextInt(7)) {
                    0 -> invoice(c, 1L + r.nextInt(100_000)); 1, 2 -> pay(c, 1L + r.nextInt(80_000), mine.filter { it.valid }.randomOrNull(kotlin.random.Random(n)), "", true)
                    3 -> paid.randomOrNull(kotlin.random.Random(n))?.let { p -> mine.randomOrNull(kotlin.random.Random(n))?.let { store.useAdvance(p.id, it.id) } }
                    4 -> paid.randomOrNull(kotlin.random.Random(n))?.let { p -> store.refund(p.id, s.allocations.firstOrNull { it.paymentId == p.id }?.invoiceId, 1L + r.nextInt(50_000), PayMethod.CASH, "", "x", day) }
                    5 -> mine.randomOrNull(kotlin.random.Random(n))?.let { store.cancel(it.id, "x") }; else -> paid.randomOrNull(kotlin.random.Random(n))?.let { store.voidPayment(it.id, "x") }
                }
            } catch (e: OfficeRefused) { /* a refusal is a good answer */ }
        }
        val s = store.state()
        s.invoices.forEach { assertTrue(s.paid(it.id) in 0..it.totals.total) }; s.payments.forEach { assertTrue(s.unused(it) >= 0) }
        assertEquals(s, OfficeJson.read(OfficeJson.write(s)))
        assertTrue(s.payments.size > 50 && s.refunds.size > 5)
        // What came in, minus what went back, is either on an invoice or an advance.
        val valid = s.payments.filter { it.valid }
        assertEquals(valid.sumOf { it.amount } - s.refunds.filter { f -> valid.any { it.id == f.paymentId } }.sumOf { it.amount }, s.invoices.sumOf { s.paid(it.id) } + valid.sumOf { s.unused(it) })
    }

    // --- recurring, reminders, projects, tickets -------------------------------------------------------------------
    @Test
    fun recurringBills_areDraftsWithoutDuplicates_alsoAtTheEndOfAMonth() {
        val c = client(); day = LocalDate.parse("2027-01-31")
        store.saveRecurring(Recurring("", c.id, "Maintenance", listOf(Line("Care", 100, 50_000)), Currency.INR, TaxMode.NONE, Every.MONTH, day))
        assertEquals(1, store.runRecurring().size); assertEquals(0, store.runRecurring().size)
        day = LocalDate.parse("2027-04-15")
        val more = store.runRecurring()
        assertEquals(listOf("2027-02-28", "2027-03-31"), more.map { it.origin.substringAfterLast(':') }); assertTrue(more.none { it.issued }); assertEquals(0, store.runRecurring().size)
        store.deleteDraft(more[0].id); assertEquals(0, store.runRecurring().size)
        val r = store.state().recurring.single(); store.saveRecurring(r.copy(every = Every.YEAR)); assertEquals(0, store.runRecurring().size)
        store.saveRecurring(store.state().recurring.single().copy(active = false)); day = day.plusYears(3); assertEquals(0, store.runRecurring().size)
    }

    @Test
    fun reminders_comeOnceForEachStage() {
        val c = client(); invoice(c)
        store.saveRecurring(Recurring("", c.id, "Hosting", listOf(Line("x", 100, 1)), Currency.INR, TaxMode.NONE, Every.YEAR, day.plusYears(1), end = day.plusDays(40)))
        assertEquals(0, store.takeReminders().size)
        day = day.plusDays(16); assertEquals(1, store.takeReminders().count { "1 day overdue" in it.first }); assertEquals(0, store.takeReminders().size)
        day = day.plusDays(2); assertEquals(0, store.takeReminders().count { "overdue" in it.first })
        day = day.plusDays(5); val now = store.takeReminders().map { it.first }; assertTrue(now.any { "8 days overdue" in it })
        day = day.plusDays(17); assertTrue(store.takeReminders().any { "Hosting" in it.first && "Offer a renewal" in it.first })
    }

    @Test
    fun projectsAndTickets_keepTheirHistory() {
        val c = client(); day = LocalDate.parse("2026-12-10")
        val p = store.saveProject(ClientProject("", c.id, "Website", ProjectStatus.ACTIVE, day.plusDays(5), listOf(store.newTask("Design", null).copy(doneAt = 1), store.newTask("Texts", null))))
        assertEquals(50, p.progress); assertTrue(store.takeReminders().any { "Website" in it.first })
        assertTrue(store.saveProject(p.copy(status = ProjectStatus.DELIVERED)).deliveredAt != null)
        val t = store.openTicket(c.id, "Menu is empty", "Since this morning", "https://shop.example/", Priority.URGENT)
        val done = store.updateTicket(t.id, TicketStatus.SOLVED, Priority.URGENT, "Fixed the list")
        assertEquals("T-001", t.number); assertEquals(listOf("Since this morning", "Unsolved → Solved", "Fixed the list"), done.history.map { it.text })
        assertEquals("T-002", store.openTicket(c.id, "Next", "", "", Priority.LOW).number)
    }

    // --- reports, helpers, sentences -------------------------------------------------------------------------------
    @Test
    fun reports_keepCurrenciesApart_andSpreadsheetsSafe() {
        val c = client("=HYPERLINK(\"x\")", ""); invoice(c, 100_000); invoice(c, 5_000, currency = Currency.EUR)
        store.saveExpense(Expense("", day, 30_000, Currency.INR, "Hosting", "@note"))
        val all = OfficeReports.periods(store.state(), day.withDayOfMonth(1), day, day)
        assertEquals(listOf(Currency.INR to 70_000L, Currency.EUR to 5_000L), all.map { it.currency to it.profit })
        val csv = OfficeReports.invoicesCsv(store.state(), day, day, day)
        assertTrue("\"'=HYPERLINK(\"\"x\"\")\"" in csv); assertTrue("\"1000.00\"" in csv); assertTrue("\"'@note\"" in OfficeReports.expensesCsv(store.state(), day, day))
        day = day.plusDays(60); val aged = OfficeReports.periods(store.state(), day.withDayOfMonth(1), day, day).first()
        assertEquals(listOf(0L, 0L, 100_000L, 0L), aged.ages); assertEquals(100_000, aged.overdue); assertEquals(0, aged.revenue)
        assertEquals(100_000, OfficeReports.months(store.state(), Currency.INR, day).sumOf { it.second })
    }

    @Test
    fun helpers_useOnlyRecords() {
        store.saveProfile(OfficeProfile(upiId = "eagle@okbank"))
        val c = client(); val i = invoice(c); pay(c, 25_000, i); day = day.plusDays(35)
        val s = store.state()
        val a = OfficeAssistant.advise(Desk.COLLECTION, s, emptyList(), emptyList(), company, 0, day).single()
        assertTrue("20 days" in a.message && "₹750" in a.message && "eagle@okbank" in a.message && i.number in a.message)
        assertTrue(Desk.entries.filter { it != Desk.COLLECTION && it != Desk.GROWTH }.all { OfficeAssistant.advise(it, s, emptyList(), emptyList(), company, 0, day).isEmpty() })
        assertEquals(emptyList<Hint>(), OfficeAssistant.advise(Desk.GROWTH, s, emptyList(), emptyList(), company, 0, day))
    }

    @Test
    fun aiDrafting_seesNoNamesAmountsOrNumbers_andPutsThemBackExactly() {
        store.saveProfile(OfficeProfile(upiId = "eagle@okbank")); val c = client(); val i = invoice(c, 123_456); day = day.plusDays(40)
        val s = store.state(); val text = OfficeAssistant.advise(Desk.COLLECTION, s, emptyList(), emptyList(), company, 0, day).single().message + " Write to ravi@example.com, +91 90000 00000 or https://shop.example/a?b=1. RAVI knows."
        val safe = OfficeDrafting.prepare(text, s, listOf(Lead("l", "Meena Devi")), company)
        listOf("ravi", "kumar", "eagle", "1,234", i.number, "okbank", "example.com", "shop.example", "2026", "25").forEach { assertFalse(it, it in safe.sent.lowercase()) }
        assertFalse(safe.sent, OfficeDrafting.leaks(safe.sent))
        var seen = ""
        val same = OfficeDrafting({ true }) { _, t -> seen = t; t }.draft(text, safe, Style.CLEARER)
        assertEquals(text, same.text); assertNull(same.note); assertEquals(safe.sent, seen)
        assertEquals(PhoneAi_clean(safe.sent), safe.sent)
        assertEquals(s, store.state()) // a draft never writes to the books
    }
    /** The last filter before the network must find nothing left to remove. */
    private fun PhoneAi_clean(t: String) = Regex("""[\w.+-]+@[\w-]+\.[\w.-]+|\+?\d(?:[\s().-]?\d){7,}|\b[A-Za-z0-9_-]{24,}\b""").replace(t, "[removed]")

    @Test
    fun aiDrafting_isOffByDefault_andFallsBackToTheTextOfThePhone() {
        val c = client(); invoice(c); val s = store.state(); val text = "Hello Ravi, please pay ₹1,000 by 25 December 2026."
        val safe = OfficeDrafting.prepare(text, s, emptyList(), company); assertEquals("Hello [A1], please pay [A3] by [A2].", safe.sent)
        var calls = 0
        fun ai(answer: () -> String) = OfficeDrafting({ true }) { _, _ -> calls++; answer() }.draft(text, safe, Style.FIRMER)
        assertEquals(text, OfficeDrafting({ false }) { _, _ -> calls++; "x" }.draft(text, safe, Style.CLEARER).text); assertEquals(0, calls)
        assertTrue("could not be reached" in ai { throw BackendException("The AI provider could not be reached.") }.also { assertEquals(text, it.text) }.note!!)
        assertEquals("Dear Ravi, kindly send ₹1,000 until 25 December 2026.", ai { "Dear [A1], kindly send [A3] until [A2]." }.text)
        listOf("" to "empty", "Dear [A1], pay by [A2]." to "left out", "Dear [A1] [A1], pay [A3] by [A2]." to "repeated", "Dear [A1], pay [A3] or 500 by [A2]." to "added a number", "Dear [A1], pay [A3] by [A2] or we go to court." to "threat",
            "Dear [A1], pay [A3] by [A2] with a discount." to "promise", ("Dear [A1], pay [A3] by [A2]. " + "word ".repeat(200)) to "too long", "Dear [A9], pay [A3] by [A2]." to "left out").forEach { (answer, why) ->
            val d = ai { answer }; assertEquals(text, d.text); assertTrue("$why: ${d.note}", why in d.note!!)
        }
        // A text that was changed after the preview so that a number stands in it is not sent.
        val before = calls; assertEquals(text, OfficeDrafting({ true }) { _, _ -> calls++; "x" }.draft(text, SafeText("Pay 500", emptyMap()), Style.CLEARER).text); assertEquals(before, calls)
    }

    @Test
    fun sentences_openFilledPages_andSaveNothing() {
        val c = client(); client("Priya", "Priya Textiles"); invoice(c); val s = store.state()
        fun ask(t: String) = OfficeCommands.parse(t, s, day)
        assertEquals("newpayment?client=${c.id}&amount=5000&method=UPI", ask("Payment of 5,000 received from Ravi by UPI")!!.open)
        assertEquals("newinvoice?client=${c.id}&amount=25000.5", ask("Create an invoice for Ravi Stores of ₹25,000.50")!!.open)
        assertTrue("₹1,000" in ask("Who owes me money?")!!.text); assertTrue("Nobody" in ask("Does Priya have unpaid invoices")!!.text)
        assertEquals("newexpense?amount=799&note=hosting", ask("I spent 799 on hosting")!!.open)
        assertTrue(ask("New ticket for Priya: website is slow")!!.open.startsWith("newticket?client=")); assertTrue(ask("New enquiry from Kumar about a website")!!.open.startsWith("newlead?text="))
        assertEquals("client:${c.id}", ask("Show balance of Ravi")!!.open); assertTrue("profit" in ask("What is my profit?")!!.text)
        assertTrue(ask("Ravi கிட்ட பணம் வந்தது 500")!!.open.contains("amount=500"))
        assertNull(ask("Check all my websites")); assertNull(ask("Post about my QR menu on LinkedIn")); assertEquals(s, store.state())
    }

    // --- privacy ---------------------------------------------------------------------------------------------------
    @Test
    fun data_isEncrypted_andAnUnreadableStoreIsNeverOverwritten() {
        val raw = Memory(); var broken = false
        val secret = SecretKeyValueStore(raw, { it.reversed() }, { if (broken) throw IllegalStateException() else it.reversed() })
        val s = OfficeStore(secret); s.saveClient(Client("", "Secret Person"))
        assertFalse("Secret Person" in raw.map.values.single()); assertEquals("Secret Person", s.state().clients.single().name)
        val before = raw.map.toMap(); broken = true
        assertTrue("cannot be opened" in refused { s.saveClient(Client("", "New")) }); assertEquals(before, raw.map.toMap())
    }

    @Test
    fun aDocument_isReadCompletely_andATooLargeOneStopsEarly() {
        val text = ByteArray(100_000) { (it % 251).toByte() }
        // Files from the cloud arrive in small pieces.
        val slow = object : java.io.ByteArrayInputStream(text) { override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(len, 777)) }
        assertTrue(text.contentEquals(OfficeFiles.read(slow))); assertEquals(0, OfficeFiles.read("".byteInputStream()).size)
        val endless = object : java.io.InputStream() { override fun read() = 1; override fun read(b: ByteArray, off: Int, len: Int) = len }
        assertEquals(OfficeFiles.MOST + 1, OfficeFiles.read(endless).size)
    }

    @Test
    fun oldLeads_areEncryptedOnce_andALostKeyDeletesNothing() {
        val raw = Memory().apply { map["leads"] = "[]"; map["quotes"] = "[1]" }
        var key = true; var rounds = 0
        fun open() = SealedStore(raw, { raw.map.toMap() }, { raw.map.clear(); raw.map.putAll(it); rounds++; true }, { "x" + it.reversed() }, { if (!key) throw IllegalStateException(); it.drop(1).reversed() })
        assertEquals("[1]", open().get("quotes")); open().put("leads", "[2]"); assertEquals("[2]", open().get("leads")); assertEquals(1, rounds); assertEquals("x]2[", raw.map["leads"])
        key = false; val s = open(); val before = raw.map.toMap()
        assertNull(s.get("leads")); s.put("leads", "[]"); assertTrue(s.broken); assertEquals(before, raw.map.toMap())
    }

    @Test
    fun aBackup_carriesTheBooks_onlyWithItsPassword_andRefusesForgedInvoices() {
        val c = client(); val i = invoice(c); pay(c, 100_000, i)
        val stores = mapOf(Backup.OFFICE to kv.map.toMap(), Backup.OFFICE_FILES to mapOf("doc-1" to "YWJj"))
        val file = Backup.create(stores, "long password", 1)
        assertFalse("Ravi" in file || "INV-" in file)
        val back = Memory().apply { map.putAll(Backup.read(file, "long password").getValue(Backup.OFFICE)) }
        assertEquals(store.state(), OfficeStore(back).state()); assertEquals("INV-2627-002", OfficeStore(back, { day.atTime(9, 0).toInstant(ZoneOffset.UTC).toEpochMilli() }, ZoneOffset.UTC).let { s -> s.issue(s.saveDraft(Invoice("", c.id, Currency.INR, listOf(Line("x", 100, 5)))).id, company).number })
        fun problem(work: () -> Unit) = try { work(); "" } catch (e: Backup.Unreadable) { e.message!! }
        assertTrue("password is wrong" in problem { Backup.read(file, "other") })
        val forged = stores + (Backup.OFFICE to kv.map.mapValues { it.value.replace("Ravi Stores", "Other Shop") })
        assertTrue("damaged" in problem { Backup.read(Backup.create(forged, "p", 1), "p") })
        assertTrue(problem { Backup.read(Backup.create(mapOf(Backup.OFFICE_FILES to mapOf("../x" to "YQ==")), "", 1), "") } != "")
    }

    @Test
    fun files_areEncryptedLimitedAndRestored() {
        val folder = File(System.getProperty("java.io.tmpdir"), "office-${System.nanoTime()}")
        val files = OfficeFiles(folder, { it.reversed() }, { it.reversed() }); val picture = ByteArray(500) { it.toByte() }
        val name = OfficeFiles.pictureName(picture); files.put(name, picture); files.put("doc-1", "contract".toByteArray())
        assertEquals("contract", String(files.get("doc-1")!!)); assertFalse(folder.listFiles()!!.any { "contract" in it.readText() })
        val dump = files.dump(); files.delete("doc-1"); assertNull(files.get("doc-1")); files.replaceAll(dump); assertEquals("contract", String(files.get("doc-1")!!))
        assertTrue("5 MB" in refused { files.put("doc-2", ByteArray(5_000_001)) }); assertTrue(runCatching { files.put("../x", picture) }.isFailure)
        assertNotEquals(name, OfficeFiles.pictureName(ByteArray(3))); folder.deleteRecursively()
    }
}
