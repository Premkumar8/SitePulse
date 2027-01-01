package `in`.karthik.sitepulse.data

/** Campaign texts in one language. Facts about the product come only from its name and its confirmed feature. */
class CampaignTexts private constructor(val contact: String, val posts: List<String>, val pitch: String, val followUps: List<String>, val hook: String, val end: String) {
    companion object {
        /** Null for English and Tamil, which CampaignWriter writes itself. */
        fun of(language: Language, name: String, place: String, feature: String?): CampaignTexts? = when (language) {
            Language.ITALIAN -> italian(name, if (place.isBlank()) "" else " ($place)", feature)
            Language.HINDI -> hindi(name, if (place.isBlank()) "" else " ($place)", feature)
            Language.TANGLISH -> tanglish(name, if (place.isBlank()) "" else " ($place)", feature)
            else -> null
        }

        private fun italian(n: String, here: String, feature: String?) = CampaignTexts(
            contact = "Scriveteci un messaggio per saperne di più.",
            posts = listOf(
                "C'è un lavoro che ogni giorno vi fa perdere tempo?\n\n$n serve proprio a semplificarlo.",
                "Una domanda per chi ha un'attività$here: quante ore alla settimana vi costa fare tutto a mano?\n\nScrivetelo nei commenti.",
                if (feature == null) "Ogni attività lavora a modo suo. Adattiamo $n al vostro modo di lavorare." else "Una cosa che fa $n:\n\n$feature",
                "Prima guardate, poi decidete. In 10 minuti vi mostriamo $n, usando come esempio la vostra attività.",
                "Come funziona:\n1. Guardiamo come lavorate oggi\n2. Vi mostriamo $n\n3. Ricevete un preventivo scritto\n4. Installiamo tutto e formiamo il personale",
                "\"Non sono pratico di computer.\" Lo sentiamo spesso. Se usate WhatsApp, possiamo mostrarvi $n.",
                "Prima di comprare un software, fate tre domande:\n• Chi mi aiuta se si blocca?\n• Posso riavere i miei dati?\n• Quanto costa ogni anno?\n\nFatele anche a noi.",
                if (feature == null) "Usate ancora carta e penna? Partiamo da un solo lavoro da rendere più semplice." else "Un dettaglio utile ogni giorno:\n\n$feature",
                "Parlate direttamente con chi scrive il software. Nessun call center.",
                "Questa settimana abbiamo tempo per nuove demo di $n$here. Scriveteci il nome della vostra attività.",
            ),
            pitch = "Buongiorno, sviluppo $n.\nVorrei mostrarvelo in 10 minuti, usando come esempio la vostra attività. Quale giorno di questa settimana vi va bene?",
            followUps = listOf(
                "Buongiorno, ci avevate chiesto informazioni su $n. Avreste 10 minuti per una demo questa settimana?",
                "Buongiorno, avete domande dopo la demo? Se vi è utile, vi mando un preventivo scritto.",
                "Buongiorno, questo è il mio ultimo messaggio, per non disturbarvi. Se in futuro vi servisse, scrivetemi pure. Grazie.",
            ),
            hook = "\"Questo lavoro vi porta via tempo ogni giorno?\"", end = "\"Scriveteci per una demo.\"",
        )

        private fun hindi(n: String, here: String, feature: String?) = CampaignTexts(
            contact = "जानकारी के लिए हमें मैसेज भेजिए।",
            posts = listOf(
                "क्या कोई काम रोज़ आपका समय बर्बाद करता है?\n\n$n उसी काम को आसान बनाता है।",
                "एक सवाल$here: हाथ से काम करने में हर हफ़्ते कितना समय जाता है?\n\nकमेंट में बताइए।",
                if (feature == null) "हर बिज़नेस अलग होता है। हम $n को आपके काम के तरीके के हिसाब से तैयार करते हैं।" else "$n क्या करता है?\n\n$feature",
                "पहले देखिए, फिर फ़ैसला कीजिए। हम 10 मिनट में $n का डेमो दिखाते हैं।",
                "शुरुआत कैसे होती है?\n1. हम आपकी ज़रूरत समझते हैं\n2. डेमो दिखाते हैं\n3. कीमत लिखकर देते हैं\n4. सेटअप और ट्रेनिंग देते हैं",
                "\"मुझे कंप्यूटर नहीं आता।\" अगर आप WhatsApp चला लेते हैं, तो हम आपको $n दिखा सकते हैं।",
                "सॉफ़्टवेयर ख़रीदने से पहले तीन सवाल पूछिए:\n• दिक्कत आने पर मदद कौन करेगा?\n• क्या मुझे मेरा डेटा वापस मिलेगा?\n• हर साल कितना ख़र्च होगा?\n\nहमसे भी पूछिए।",
                if (feature == null) "क्या अब भी कॉपी में लिखते हैं? चलिए, एक काम को आसान बनाते हैं।" else "रोज़ काम आने वाली एक सुविधा:\n\n$feature",
                "सीधे उन लोगों से बात कीजिए जो सॉफ़्टवेयर बनाते हैं।",
                "इस हफ़्ते $n के डेमो के लिए समय है$here। अपने बिज़नेस के नाम के साथ मैसेज भेजिए।",
            ),
            pitch = "नमस्ते, मैं $n बनाता हूँ।\nमैं इसे आपको 10 मिनट में, आपके ही बिज़नेस के उदाहरण के साथ दिखाना चाहता हूँ। इस हफ़्ते कौन सा समय ठीक रहेगा?",
            followUps = listOf(
                "नमस्ते, आपने $n के बारे में पूछा था। क्या इस हफ़्ते 10 मिनट के डेमो के लिए समय है?",
                "नमस्ते, डेमो के बाद कोई सवाल है? चाहें तो मैं कीमत लिखकर भेज दूँ।",
                "नमस्ते, यह मेरा आख़िरी मैसेज है। आगे कभी ज़रूरत हो तो ज़रूर लिखिए। धन्यवाद।",
            ),
            hook = "\"क्या यह काम रोज़ आपका समय लेता है?\"", end = "\"डेमो के लिए मैसेज भेजिए।\"",
        )

        private fun tanglish(n: String, here: String, feature: String?) = CampaignTexts(
            contact = "Details venumna message pannunga.",
            posts = listOf(
                "Unga business-la daily oru velai romba time edukkudha?\n\nAndha velaiya easy aakka dhaan $n.",
                "Oru kelvi$here: indha velaikku vaaram evlo neram selavaagudhu?\n\nComment-la sollunga.",
                if (feature == null) "Ovvoru business-um vera maadhiri. Unga style-ku yetha maadhiri $n set panni tharom." else "$n enna pannum?\n\n$feature",
                "Mudhalla paarunga, apparam mudivu pannunga. 10 nimishathula $n demo kaatrom.",
                "Eppadi start panradhu?\n1. Unga thevaiya kekkurom\n2. Demo kaatrom\n3. Vilaiya ezhuthula tharom\n4. Setup panni training tharom",
                "\"Enakku computer theriyaadhu\"-nu nenaikkireengala? WhatsApp use panna therinja podhum, naanga kaatrom.",
                "Software vaangurathukku munnaadi moonu kelvi kelunga:\n• Problem vandha yaaru help pannuvaanga?\n• En data enakku kidaikkuma?\n• Varushathukku evlo selavu?\n\nEngalayum kelunga.",
                if (feature == null) "Innum note-la ezhudhureengala? Oru velaiya mattum easy aakkalaam, vaanga." else "Daily use aagura oru vasadhi:\n\n$feature",
                "Software ezhudhuravanga kittaye direct-ah pesunga.",
                "Indha vaaram $n demo-ku time irukku$here. Unga business peroda message pannunga.",
            ),
            pitch = "Vanakkam, naan $n develop panren.\nUnga business-aye example-ah vechu 10 nimishathula kaatta virumbaren. Indha vaaram endha neram vasadhi?",
            followUps = listOf(
                "Vanakkam, $n pathi kettirundheenga. Indha vaaram 10 nimisha demo-ku endha neram vasadhi?",
                "Vanakkam, demo-ku apparam edhaavadhu kelvi irukka? Vilai vivaram venumna anuppuren.",
                "Vanakkam, idhu en kadaisi message. Apparam thevaipatta eppo venumnaalum message pannunga. Nandri.",
            ),
            hook = "\"Indha velai daily unga time-a edukkudha?\"", end = "\"Demo paakka message pannunga.\"",
        )
    }
}
