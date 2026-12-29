package `in`.karthik.sitepulse.data

enum class AppLanguage(val label: String) { ENGLISH("English"), TAMIL("தமிழ்"), ITALIAN("Italiano") }

/** Translations of the everyday screens. A text without a translation stays English, so nothing is ever missing. */
object Words {
    /** English, Tamil, Italian. */
    private val LINES = listOf(
        Triple("Home", "முகப்பு", "Home"),
        Triple("Websites", "தளங்கள்", "Siti"),
        Triple("AI Agents", "AI உதவி", "Agenti AI"),
        Triple("Marketing", "விளம்பரம்", "Marketing"),
        Triple("More", "மேலும்", "Altro"),
        Triple("Back", "பின்செல்", "Indietro"),
        Triple("Save", "சேமி", "Salva"),
        Triple("Cancel", "ரத்து", "Annulla"),
        Triple("Close", "மூடு", "Chiudi"),
        Triple("Delete", "நீக்கு", "Elimina"),
        Triple("Edit", "திருத்து", "Modifica"),
        Triple("Add", "சேர்", "Aggiungi"),
        Triple("Remove", "அகற்று", "Rimuovi"),
        Triple("Refresh", "புதுப்பி", "Aggiorna"),
        Triple("Hide", "மறை", "Nascondi"),
        Triple("Reveal", "காட்டு", "Mostra"),
        Triple("Understood", "புரிந்தது", "Ho capito"),
        Triple("Open settings", "அமைப்புகளைத் திற", "Apri impostazioni"),
        // Home and websites
        Triple("Check everything", "அனைத்தையும் சரிபார்", "Controlla tutto"),
        Triple("Check now", "இப்போது சரிபார்", "Controlla ora"),
        Triple("Checking…", "சரிபார்க்கிறது…", "Controllo in corso…"),
        Triple("All sites", "எல்லா தளங்களும்", "Tutti i siti"),
        Triple("All sites are working", "எல்லா தளங்களும் இயங்குகின்றன", "Tutti i siti funzionano"),
        Triple("No current results", "தற்போதைய முடிவுகள் இல்லை", "Nessun risultato attuale"),
        Triple("Incidents: none open", "சிக்கல்கள்: எதுவும் இல்லை", "Problemi aperti: nessuno"),
        Triple("Business health", "வணிக நிலை", "Stato dell'attività"),
        Triple("Visual inspection", "பக்கத் தோற்றச் சோதனை", "Controllo visivo"),
        Triple("Not checked yet.", "இன்னும் சரிபார்க்கவில்லை.", "Non ancora controllato."),
        Triple("Diagnosis", "காரணம்", "Diagnosi"),
        Triple("Page speed", "பக்க வேகம்", "Velocità della pagina"),
        Triple("Not measured yet", "இன்னும் அளவிடவில்லை", "Non ancora misurata"),
        Triple("Security check", "பாதுகாப்புச் சோதனை", "Controllo sicurezza"),
        Triple("Visitor tests", "பார்வையாளர் சோதனைகள்", "Test del visitatore"),
        Triple("Maintenance", "பராமரிப்பு", "Manutenzione"),
        Triple("Pause alerts while you work on this site.", "இந்தத் தளத்தில் வேலை செய்யும்போது அறிவிப்புகளை நிறுத்தி வை.", "Sospendi gli avvisi mentre lavori su questo sito."),
        Triple("End maintenance", "பராமரிப்பை முடி", "Termina manutenzione"),
        Triple("Open site", "தளத்தைத் திற", "Apri il sito"),
        Triple("Edit checks", "சோதனைகளைத் திருத்து", "Modifica controlli"),
        Triple("Add site", "தளம் சேர்", "Aggiungi sito"),
        Triple("Add website", "இணையதளம் சேர்", "Aggiungi sito web"),
        Triple("Login vault", "உள்நுழைவு பெட்டகம்", "Archivio accessi"),
        Triple("No login saved for this site.", "இந்தத் தளத்திற்கு உள்நுழைவு எதுவும் சேமிக்கப்படவில்லை.", "Nessun accesso salvato per questo sito."),
        Triple("Add login", "உள்நுழைவைச் சேர்", "Aggiungi accesso"),
        // Alerts
        Triple("Notifications", "அறிவிப்புகள்", "Notifiche"),
        Triple("Quiet hours", "அமைதி நேரம்", "Ore di silenzio"),
        Triple("A website that is completely down still makes a sound at night.", "ஒரு தளம் முழுவதும் நின்றுவிட்டால் இரவிலும் ஒலி வரும்.", "Un sito completamente fermo suona anche di notte."),
        Triple("Alerts per website", "ஒவ்வொரு தளத்திற்கும் அறிவிப்புகள்", "Avvisi per sito"),
        Triple("Tap to close", "மூட தட்டவும்", "Tocca per chiudere"),
        Triple("Tap to change them", "மாற்ற தட்டவும்", "Tocca per modificarli"),
        Triple("No alerts yet", "இன்னும் அறிவிப்புகள் இல்லை", "Ancora nessun avviso"),
        Triple("Clear list", "பட்டியலை அழி", "Svuota elenco"),
        Triple("Alerts with the app closed", "செயலி மூடியிருக்கும்போது அறிவிப்புகள்", "Avvisi con l'app chiusa"),
        Triple("Test them, and see whether Android delays them.", "சோதித்துப் பாருங்கள்; Android தாமதப்படுத்துகிறதா என்று தெரியும்.", "Provali e vedi se Android li ritarda."),
        Triple("Automatic requests", "தானியங்கிக் கோரிக்கைகள்", "Richieste automatiche"),
        Triple("Closed-app test", "மூடிய செயலிச் சோதனை", "Test con l'app chiusa"),
        Triple("Tap the button, close Site Pulse, and lock the phone. The test should arrive after about two minutes.", "பொத்தானைத் தட்டி, Site Pulse-ஐ மூடி, தொலைபேசியைப் பூட்டவும். சுமார் இரண்டு நிமிடங்களில் சோதனை அறிவிப்பு வர வேண்டும்.", "Tocca il pulsante, chiudi Site Pulse e blocca il telefono. Il test dovrebbe arrivare dopo circa due minuti."),
        Triple("Start the test", "சோதனையைத் தொடங்கு", "Avvia il test"),
        Triple("Phone settings", "தொலைபேசி அமைப்புகள்", "Impostazioni del telefono"),
        Triple("Notifications are allowed", "அறிவிப்புகளுக்கு அனுமதி உள்ளது", "Le notifiche sono consentite"),
        Triple("Notifications are off", "அறிவிப்புகள் அணைக்கப்பட்டுள்ளன", "Le notifiche sono disattivate"),
        Triple("Background use is allowed", "பின்னணி இயக்கத்திற்கு அனுமதி உள்ளது", "L'uso in background è consentito"),
        Triple("Background use is restricted", "பின்னணி இயக்கம் கட்டுப்படுத்தப்பட்டுள்ளது", "L'uso in background è limitato"),
        Triple("Battery optimisation is off for Site Pulse", "Site Pulse-க்கு பேட்டரி சேமிப்பு அணைக்கப்பட்டுள்ளது", "L'ottimizzazione batteria è disattivata per Site Pulse"),
        Triple("Battery optimisation is on. The phone may delay alerts", "பேட்டரி சேமிப்பு இயங்குகிறது. அறிவிப்புகள் தாமதமாகலாம்", "L'ottimizzazione batteria è attiva. Il telefono può ritardare gli avvisi"),
        Triple("Exact timers are allowed", "துல்லிய அலாரங்களுக்கு அனுமதி உள்ளது", "I timer esatti sono consentiti"),
        Triple("Exact timers are off. Alerts can come later", "துல்லிய அலாரங்கள் அணைக்கப்பட்டுள்ளன. அறிவிப்புகள் தாமதமாக வரலாம்", "I timer esatti sono disattivati. Gli avvisi possono arrivare più tardi"),
        Triple("Live watch", "நேரடிக் கண்காணிப்பு", "Sorveglianza attiva"),
        Triple("What no app can do", "எந்தச் செயலியாலும் முடியாதவை", "Cosa nessuna app può fare"),
        Triple("After \"Force stop\", Android delivers nothing until you open Site Pulse again. The same is true while the phone is off, has no internet, or has not been unlocked after a restart. Missed alerts are shown when the app can run again.",
            "\"Force stop\" செய்த பிறகு, Site Pulse-ஐ மீண்டும் திறக்கும் வரை Android எதையும் வழங்காது. தொலைபேசி அணைந்திருந்தாலும், இணையம் இல்லாவிட்டாலும், மறுதொடக்கத்திற்குப் பிறகு பூட்டு திறக்கப்படாவிட்டாலும் இதே நிலைதான். செயலி மீண்டும் இயங்கும்போது தவறிய அறிவிப்புகள் காட்டப்படும்.",
            "Dopo \"Termina forzatamente\", Android non consegna nulla finché non riapri Site Pulse. Lo stesso vale se il telefono è spento, senza internet, o non ancora sbloccato dopo un riavvio. Gli avvisi persi compaiono quando l'app può di nuovo funzionare."),
        // More
        Triple("Cloud backend", "மேகச் சேவையகம்", "Backend cloud"),
        Triple("Monitoring while this phone is off, visual inspections, recovery approvals and the emergency stop.", "தொலைபேசி அணைந்திருக்கும்போதும் கண்காணிப்பு, தோற்றச் சோதனைகள், மீட்பு அனுமதிகள், அவசர நிறுத்தம்.", "Monitoraggio a telefono spento, controlli visivi, approvazione dei ripristini e arresto di emergenza."),
        Triple("Alert history, quiet hours and settings per website.", "அறிவிப்பு வரலாறு, அமைதி நேரம், தளவாரி அமைப்புகள்.", "Cronologia avvisi, ore di silenzio e impostazioni per sito."),
        Triple("Backup", "காப்புப்பிரதி", "Backup"),
        Triple("Save your websites, leads and campaigns in a file, or restore them.", "தளங்கள், வாடிக்கையாளர் விசாரணைகள், பிரச்சாரங்களைக் கோப்பில் சேமி அல்லது மீட்டெடு.", "Salva siti, contatti e campagne in un file, oppure ripristinali."),
        Triple("Demo for customers", "வாடிக்கையாளர்களுக்கான விளக்கம்", "Demo per i clienti"),
        Triple("Shows the app with invented websites. Your own data stays hidden.", "கற்பனைத் தளங்களுடன் செயலியைக் காட்டும். உங்கள் தரவு மறைந்தே இருக்கும்.", "Mostra l'app con siti inventati. I tuoi dati restano nascosti."),
        Triple("GitHub and app updates", "GitHub மற்றும் செயலிப் புதுப்பிப்புகள்", "GitHub e aggiornamenti dell'app"),
        Triple("Cloud accounts", "மேகக் கணக்குகள்", "Account cloud"),
        Triple("AI developer", "AI நிரலாளர்", "Sviluppatore AI"),
        Triple("Free plan limits", "இலவசத் திட்ட வரம்புகள்", "Limiti dei piani gratuiti"),
        Triple("Warns before a free service stops.", "இலவசச் சேவை நிற்கும் முன் எச்சரிக்கும்.", "Avvisa prima che un servizio gratuito si fermi."),
        Triple("AI provider", "AI சேவை", "Fornitore AI"),
        Triple("Optional, with your own account.", "விருப்பம்; உங்கள் சொந்தக் கணக்குடன்.", "Facoltativo, con il tuo account."),
        Triple("Background checks", "பின்னணிச் சோதனைகள்", "Controlli in background"),
        Triple("How often this phone checks all websites. Android may delay checks to save battery.", "இந்தத் தொலைபேசி எவ்வளவு அடிக்கடி தளங்களைச் சரிபார்க்கும். பேட்டரிக்காக Android தாமதப்படுத்தலாம்.", "Ogni quanto questo telefono controlla i siti. Android può ritardare i controlli per risparmiare batteria."),
        Triple("Run a background check", "பின்னணிச் சோதனையை இயக்கு", "Esegui un controllo in background"),
        Triple("Notifications on this phone", "இந்தத் தொலைபேசியில் அறிவிப்புகள்", "Notifiche su questo telefono"),
        Triple("Send a test notification", "சோதனை அறிவிப்பை அனுப்பு", "Invia una notifica di prova"),
        Triple("Appearance", "தோற்றம்", "Aspetto"),
        Triple("Dark", "இருள்", "Scuro"),
        Triple("Light", "ஒளி", "Chiaro"),
        Triple("Language", "மொழி", "Lingua"),
        Triple("Menus, buttons and alerts are translated. Results with numbers and technical details stay in English.", "மெனுக்கள், பொத்தான்கள், அறிவிப்புகள் மொழிபெயர்க்கப்பட்டுள்ளன. எண்கள் கொண்ட முடிவுகளும் தொழில்நுட்ப விவரங்களும் ஆங்கிலத்திலேயே இருக்கும்.", "Menù, pulsanti e avvisi sono tradotti. I risultati con numeri e i dettagli tecnici restano in inglese."),
        Triple("Login vault lock", "பெட்டகப் பூட்டு", "Blocco archivio accessi"),
        Triple("Fingerprint", "கைரேகை", "Impronta digitale"),
        Triple("Phone PIN", "தொலைபேசி PIN", "PIN del telefono"),
        Triple("Off", "அணைக்கப்பட்டது", "Disattivato"),
        // Marketing
        Triple("Leads and quotations", "விசாரணைகளும் விலைப்புள்ளிகளும்", "Contatti e preventivi"),
        Triple("Advertisement designer", "விளம்பர வடிவமைப்பு", "Creazione annunci"),
        Triple("Portfolio and case studies", "செய்த வேலைகள்", "Portfolio e casi di studio"),
        Triple("Show finished work to new customers.", "முடித்த வேலையைப் புதிய வாடிக்கையாளர்களுக்குக் காட்டு.", "Mostra i lavori finiti ai nuovi clienti."),
        Triple("Before and after", "முன்பும் பின்பும்", "Prima e dopo"),
        Triple("Show a customer what you improved.", "நீங்கள் மேம்படுத்தியதை வாடிக்கையாளருக்குக் காட்டு.", "Mostra al cliente che cosa hai migliorato."),
        Triple("Sales numbers", "விற்பனை எண்கள்", "Dati di vendita"),
        Triple("Totals and trends from a CSV export.", "CSV கோப்பிலிருந்து மொத்தங்களும் போக்குகளும்.", "Totali e andamento da un file CSV."),
        Triple("Market research", "சந்தை ஆய்வு", "Ricerca di mercato"),
        Triple("How many businesses in a city have no website yet?", "ஒரு நகரத்தில் எத்தனை வணிகங்களுக்கு இன்னும் இணையதளம் இல்லை?", "Quante attività di una città non hanno ancora un sito?"),
        Triple("Software you sell", "நீங்கள் விற்கும் மென்பொருள்", "Software che vendi"),
        Triple("Add software", "மென்பொருளைச் சேர்", "Aggiungi software"),
        Triple("Market this software", "இதை விளம்பரப்படுத்து", "Promuovi questo software"),
        Triple("Slides and carousel", "ஸ்லைடுகள்", "Slide e carosello"),
        Triple("Share as video", "வீடியோவாகப் பகிர்", "Condividi come video"),
        Triple("What is new", "புதியவை", "Novità"),
        Triple("Business ideas", "வணிக யோசனைகள்", "Idee di business"),
        Triple("My business details", "என் வணிக விவரங்கள்", "Dati della mia attività"),
    )

    private val ALL = LINES + MoreWords.lines
    val keys: List<String> = ALL.map { it.first }
    private val tamil = ALL.associate { it.first to it.second }
    private val italian = ALL.associate { it.first to it.third }

    fun translate(text: String, language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> text
        AppLanguage.TAMIL -> tamil[text] ?: text
        AppLanguage.ITALIAN -> italian[text] ?: text
    }

    /** For titles such as "Shop: Website unavailable". Stored alerts stay English, because duplicates are found by their title. */
    fun alert(text: String, language: AppLanguage): String {
        if (language == AppLanguage.ENGLISH) return text
        val hit = MoreWords.alerts.firstOrNull { text.endsWith(it.first) } ?: return text
        return text.removeSuffix(hit.first) + if (language == AppLanguage.TAMIL) hit.second else hit.third
    }
}
