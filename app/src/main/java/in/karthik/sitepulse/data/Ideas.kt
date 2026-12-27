package `in`.karthik.sitepulse.data

/** A possible product. Written from general experience: the efforts and prices are estimates to check with customers. */
data class Idea(
    val name: String, val industry: String, val problem: String, val solution: String,
    /** Parts of the user's existing software that could be used again. */
    val reuse: String, val effort: String, val earning: String, val firstSteps: List<String>,
)

object Ideas {
    const val NOTE = "These are estimates and not market research. Ask five possible customers before you build anything."

    val ALL = listOf(
        Idea("Website care plan", "Everyone you already built a website for", "Websites are left alone after launch until something breaks.",
            "Monitoring with Site Pulse, small changes and a short monthly report.", "Site Pulse as it is today", "A few days", "A monthly fee per website",
            listOf("List your existing customers", "Send each a free check of their website", "Offer the plan with the quotation type Monthly maintenance")),
        Idea("QR menu for more restaurants", "Restaurants, cafés, bakeries", "Printed menus are out of date the day a price changes.",
            "The same menu software for many restaurants, each with its own data.", "The restaurant menu", "2 to 4 weeks for separate accounts per restaurant", "Setup fee and a monthly or yearly fee",
            listOf("Separate the data of each restaurant", "Win three pilot restaurants nearby", "Write down how long one setup takes")),
        Idea("Shop CRM for jewellers", "Jewellery shops", "Enquiries get lost between WhatsApp, calls and paper.",
            "One list of customers, wishes and follow-ups.", "The jewellery CRM and the lead list in Site Pulse", "2 to 4 weeks to make it general", "Setup fee and a monthly fee per shop",
            listOf("Ask your current user which three features matter most", "Remove everything specific to one shop", "Show it to two other jewellers")),
        Idea("Appointments for clinics", "Doctors, dentists, physiotherapists", "The phone rings all day for appointments, and patients forget them.",
            "Online booking with reminders.", "Login, calendar and list screens from your ERP work", "6 to 10 weeks", "A monthly fee per practitioner",
            listOf("Check the health data rules in the country first", "Watch one reception desk for a morning", "Build booking before anything else")),
        Idea("Stock and orders for small distributors", "Wholesale and distribution", "Stock, orders and invoices live in Excel files that never agree.",
            "One place for stock, orders and deliveries.", "The ERP and the distribution dashboard", "4 to 8 weeks", "Setup fee and a yearly fee",
            listOf("Take one customer's Excel files as the specification", "Start with stock only", "Add orders after a month of real use")),
        Idea("Room booking without commission", "Small hotels and homestays", "Booking portals take a share of every stay.",
            "A booking page for returning guests, next to the portals.", "The restaurant website and its admin screens", "6 to 10 weeks", "A yearly fee per property",
            listOf("Ask how many guests come back", "Begin with booking requests and no online payment", "Avoid double bookings before adding features")),
        Idea("Answers for repeated questions", "Shops and service companies", "Staff answer the same ten questions every day.",
            "An assistant that answers from the company's own texts and hands over to a person.", "The assistant structure of Site Pulse", "3 to 6 weeks", "Setup fee and a monthly fee that covers the AI costs",
            listOf("Collect 100 real questions", "Check how many have a fixed answer", "Always offer a person as the way out")),
        Idea("Fees and messages for small schools", "Tuition centres and private schools", "Fees and messages to parents are tracked by hand.",
            "Fee status and announcements in one place.", "Lists, reminders and PDF quotations from Site Pulse", "6 to 8 weeks", "A yearly fee per school",
            listOf("Start with one tuition centre", "Children's data needs special care: store little", "Build the fee list first")),
    )

    fun product(idea: Idea) = Product("idea-" + idea.name.lowercase().filter { it.isLetterOrDigit() }, idea.name, idea.industry, idea.problem, emptyList())
}
