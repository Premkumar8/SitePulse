package `in`.karthik.sitepulse.data

/**
 * The software of Eagle Innovations. [Product.features] were read in the source code of each application on 28 December 2026.
 * Parts that are only simulated there are left out or listed under [Product.planned], which campaigns never use.
 */
object Catalogue {
    /** From the company's own public website. */
    val COMPANY = Company("Eagle Innovations", "+91 82204 88716", "eaglegroupit@gmail.com", "https://eagleinnovations.in", tagline = "Technology of Tomorrow")

    val PRODUCTS = listOf(
        Product(
            "qr-menu", "Restaurant QR Menu Software", "Restaurant owners", "Reprinting menu cards costs time and money, and guests still order dishes that are sold out.",
            listOf(
                "Opens in the guest's phone browser, with no app to install",
                "Shows breakfast, lunch, evening and dinner dishes at the right time",
                "Menu in English and Tamil, with photos and search",
                "Mark one or many dishes as sold out in seconds",
                "Daily specials, planned by the restaurant itself",
                "QR code in several designs, ready to print",
            ),
            planned = listOf("Prices in the guest menu", "Order from the table to the kitchen", "Order by WhatsApp", "Several branches in one account", "Which dishes guests look at most"),
        ),
        Product(
            "jewellery-crm", "Jewellery CRM", "Jewellery shop owners", "Customer enquiries get lost between WhatsApp, calls and paper notes.",
            listOf(
                "Purchase history of every customer, with gold weight",
                "Finds your best customers by the gold they bought",
                "Shows whose family functions are coming up each month",
                "Opens a WhatsApp chat with one tap",
                "Imports customers from Excel or CSV and finds duplicates",
                "Campaigns show who is waiting, contacted and completed",
                "Purchase report as a file for Excel",
            ),
            planned = listOf("Daily gold rate and old-gold exchange", "Automatic wishes for birthdays and anniversaries", "Gold saving schemes with instalments", "Billing with GST, making charges and wastage", "Stock and goldsmith jobs in the same system"),
        ),
        Product(
            "distribution", "Distribution Management App", "Distributors and wholesalers", "Orders, stock and shop balances live in separate notebooks that never agree.",
            listOf(
                "An order updates stock and the shop's balance at the same time",
                "Credit limit and outstanding amount of every shop",
                "Invoices to print or to share on WhatsApp",
                "Deliveries assigned to drivers and marked as delivered",
                "Low stock warning, damaged goods and returns",
                "Supplier deliveries and payments",
                "Own screens for sales, delivery, accounts and managers",
            ),
            planned = listOf("Own secure login for every employee", "Payment reminders to shops on WhatsApp", "GST invoices and reports", "Profit from real purchase prices", "Route plan and proof of delivery with photo", "Barcode scanning"),
        ),
        Product(
            "marble-showroom", "Marble and Stone Showroom Website", "Marble, granite and tile dealers", "Customers cannot judge a stone from a small photo, so they visit many showrooms.",
            listOf(
                "Slabs in 3D that customers turn and zoom in the browser",
                "Virtual showroom to look around",
                "Quote requests with drawing and room photo",
                "Requests with status in the owner's dashboard",
                "Catalogue the owner edits",
            ),
            planned = listOf("Stone shown in the customer's own room photo", "Price and quantity calculator", "Quotation as PDF"),
        ),
        Product(
            "site-pulse", "Site Pulse Website Monitoring", "Businesses that depend on their website", "Most owners hear from a customer that their website is down.",
            listOf(
                "Checks that the website really works, not only that it opens",
                "Explains the problem in plain words",
                "Alerts on your phone",
                "Reminds you before the domain or certificate expires",
                "Remembers what solved the problem last time",
            ),
            planned = listOf("Monthly report for each customer", "Status page for customers"),
        ),
        Product("erp", "Custom ERP Development", "Small manufacturers and distributors", "Stock, orders and invoices live in separate Excel files that never agree.", emptyList()),
        Product("custom-ai", "Custom AI Software Development", "Business owners with repeated office work", "The same office work is done by hand again every day.", emptyList()),
    )

    /** Public repositories whose commits can be read without a token. */
    val REPOS = mapOf("qr-menu" to GitHubClient.RECOVERY_REPO, "jewellery-crm" to "Premkumar8/LeadAI", "marble-showroom" to "Premkumar8/MB", "site-pulse" to GitHubClient.APP_REPO)

    /** What earlier versions of this app stored, so that own texts of the user are recognised and kept. */
    private val OLD_FEATURES = mapOf(
        "qr-menu" to listOf("Digital menu with items and categories", "Opens in the guest's phone browser, with no app to install"),
        "site-pulse" to listOf("Checks that the website really works, not only that it opens", "Explains the problem in plain words", "Alerts on your phone"),
    )
    private const val OLD_QR_PROBLEM = "Printed menus are out of date the day a price changes."
    private val ADDED = setOf("distribution", "marble-showroom")

    /** Adds the new information to a stored list. Texts the user wrote and removals stay as they are. */
    fun merge(stored: List<Product>): List<Product> {
        val known = PRODUCTS.associateBy { it.id }
        val updated = stored.map { p ->
            val new = known[p.id] ?: return@map p
            p.copy(
                features = if (p.features.isEmpty() || p.features == OLD_FEATURES[p.id]) new.features else p.features,
                problem = if (p.problem == OLD_QR_PROBLEM) new.problem else p.problem,
                planned = p.planned.ifEmpty { new.planned },
            )
        }
        return updated + PRODUCTS.filter { it.id in ADDED && stored.none { s -> s.id == it.id } }
    }

    fun merge(stored: Company) = stored.copy(
        name = stored.name.ifBlank { COMPANY.name }, phone = stored.phone.ifBlank { COMPANY.phone }, email = stored.email.ifBlank { COMPANY.email },
        website = stored.website.ifBlank { COMPANY.website }, tagline = stored.tagline.ifBlank { COMPANY.tagline },
    )
}
