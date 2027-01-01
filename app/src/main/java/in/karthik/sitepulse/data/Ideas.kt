package `in`.karthik.sitepulse.data

/** A possible product. Written from general experience: the efforts and prices are estimates to check with customers. */
data class Idea(
    val name: String, val industry: String, val problem: String, val solution: String,
    /** Parts of the user's existing software that could be used again. */
    val reuse: String, val effort: String, val earning: String, val firstSteps: List<String>,
    /** Estimated working days. */
    val days: IntRange,
    /** Products in the catalogue that it can build on. */
    val products: List<String> = emptyList(),
    /** Name of a trade in [MarketResearch], if its buyers can be counted. */
    val trade: String? = null,
    /** Lower-case words that show the same wish in a lead. */
    val words: List<String> = emptyList(),
)

object Ideas {
    const val NOTE = "These are estimates and not market research. Ask five possible customers before you build anything."

    val ALL = listOf(
        Idea("Website care plan", "Everyone you already built a website for", "Websites are left alone after launch until something breaks.",
            "Monitoring with Site Pulse, small changes and a short monthly report.", "Site Pulse as it is today", "A few days", "A monthly fee per website",
            listOf("List your existing customers", "Send each a free check of their website", "Offer the plan with the quotation type Monthly maintenance"), 2..5, listOf("site-pulse"), null, listOf("maintenance", "website", "monitoring")),
        Idea("QR menu for more restaurants", "Restaurants, cafés, bakeries", "Printed menus are out of date the day a price changes.",
            "The same menu software for many restaurants, each with its own data.", "The restaurant menu", "2 to 4 weeks for separate accounts per restaurant", "Setup fee and a monthly or yearly fee",
            listOf("Separate the data of each restaurant", "Win three pilot restaurants nearby", "Write down how long one setup takes"), 10..20, listOf("qr-menu"), "Restaurants", listOf("restaurant", "menu", "café", "cafe", "hotel")),
        Idea("Shop CRM for jewellers", "Jewellery shops", "Enquiries get lost between WhatsApp, calls and paper.",
            "One list of customers, wishes and follow-ups.", "The jewellery CRM and the lead list in Site Pulse", "2 to 4 weeks to make it general", "Setup fee and a monthly fee per shop",
            listOf("Ask your current user which three features matter most", "Remove everything specific to one shop", "Show it to two other jewellers"), 10..20, listOf("jewellery-crm"), "Jewellery shops", listOf("jewel", "gold", "crm")),
        Idea("Appointments for clinics", "Doctors, dentists, physiotherapists", "The phone rings all day for appointments, and patients forget them.",
            "Online booking with reminders.", "Login, calendar and list screens from your ERP work", "6 to 10 weeks", "A monthly fee per practitioner",
            listOf("Check the health data rules in the country first", "Watch one reception desk for a morning", "Build booking before anything else"), 30..50, emptyList(), "Clinics and doctors", listOf("clinic", "doctor", "appointment", "dentist")),
        Idea("Stock and orders for small distributors", "Wholesale and distribution", "Stock, orders and invoices live in Excel files that never agree.",
            "One place for stock, orders and deliveries.", "The ERP and the distribution dashboard", "4 to 8 weeks", "Setup fee and a yearly fee",
            listOf("Take one customer's Excel files as the specification", "Start with stock only", "Add orders after a month of real use"), 20..40, listOf("distribution"), null, listOf("stock", "distribut", "wholesale", "erp", "inventory")),
        Idea("Room booking without commission", "Small hotels and homestays", "Booking portals take a share of every stay.",
            "A booking page for returning guests, next to the portals.", "The restaurant website and its admin screens", "6 to 10 weeks", "A yearly fee per property",
            listOf("Ask how many guests come back", "Begin with booking requests and no online payment", "Avoid double bookings before adding features"), 30..50, emptyList(), "Hotels", listOf("hotel", "room", "homestay", "booking")),
        Idea("Answers for repeated questions", "Shops and service companies", "Staff answer the same ten questions every day.",
            "An assistant that answers from the company's own texts and hands over to a person.", "The assistant structure of Site Pulse", "3 to 6 weeks", "Setup fee and a monthly fee that covers the AI costs",
            listOf("Collect 100 real questions", "Check how many have a fixed answer", "Always offer a person as the way out"), 15..30, listOf("custom-ai"), null, listOf("chatbot", "customer service", " ai ", "questions")),
        Idea("Fees and messages for small schools", "Tuition centres and private schools", "Fees and messages to parents are tracked by hand.",
            "Fee status and announcements in one place.", "Lists, reminders and PDF quotations from Site Pulse", "6 to 8 weeks", "A yearly fee per school",
            listOf("Start with one tuition centre", "Children's data needs special care: store little", "Build the fee list first"), 30..40, emptyList(), "Schools", listOf("school", "tuition", "fees")),
        Idea("Listings for estate agents", "Small estate agents and brokers", "Offers are sent one by one on WhatsApp, and sold houses are still advertised.",
            "One list of houses with photos, status and enquiries, and a page to share.", "Catalogue, photos and enquiries from the marble showroom", "4 to 7 weeks", "Setup fee and a monthly fee per office",
            listOf("Ask two agents to show you their WhatsApp messages of one day", "Build the list and the shared page first", "Add enquiries when the list is really used"), 20..35, listOf("marble-showroom"), "Estate agents", listOf("real estate", "property", "house", "broker")),
        Idea("One repeated office task", "Any office with daily copy and paste", "The same data is typed into two or three systems every day.",
            "One small program for one task, with a person who checks the result.", "The import and report code of your CRM and ERP", "1 to 3 weeks per task", "A fixed price per task and a yearly fee for support",
            listOf("Watch the task once from start to end", "Agree on what happens when the program is unsure", "Measure the time before and after"), 5..15, listOf("custom-ai", "erp"), null, listOf("automation", "automate", "excel", "report")),
        Idea("Monitoring as a service", "Agencies and shops that depend on their website", "Owners hear from customers that their website is down.",
            "Site Pulse for other companies, with their own login and a monthly report.", "Site Pulse and its cloud backend", "8 to 12 weeks for separate customers, payment and support", "A monthly fee per website",
            listOf("Sell it by hand to three customers first", "Separate the data of each customer", "Write down what support costs you"), 40..60, listOf("site-pulse"), null, listOf("monitoring", "uptime", "website is down")),
    )

    fun product(idea: Idea) = Product("idea-" + idea.name.lowercase().filter { it.isLetterOrDigit() }, idea.name, idea.industry, idea.problem, emptyList())
}
