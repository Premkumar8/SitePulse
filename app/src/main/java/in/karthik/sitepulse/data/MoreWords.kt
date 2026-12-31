package `in`.karthik.sitepulse.data

/** English ¦ Tamil ¦ Italian, one text per line. */
internal object MoreWords {
    private const val CLOUD = """
Reads your providers through the backend. It cannot change, buy or delete anything there. ¦ சேவையகம் வழியாக உங்கள் சேவைகளைப் படிக்கும். அங்கே எதையும் மாற்றவோ, வாங்கவோ, நீக்கவோ முடியாது. ¦ Legge i tuoi fornitori tramite il backend. Non può modificare, comprare o eliminare nulla.
Connect the backend ¦ சேவையகத்தை இணை ¦ Collega il backend
Checks after an update ¦ புதுப்பிப்புக்குப் பின் சோதனைகள் ¦ Controlli dopo un aggiornamento
Choose the Vercel project of a website, or its GitHub repository as owner/name. After each new version the backend checks the website, and warns you if it became broken or much slower. It never goes back to an older version by itself. ¦ தளத்தின் Vercel திட்டத்தையோ, owner/name வடிவில் GitHub repository-யையோ தேர்ந்தெடுக்கவும். ஒவ்வொரு புதிய பதிப்புக்குப் பிறகும் சேவையகம் தளத்தைச் சரிபார்த்து, பழுதானாலோ மிக மெதுவானாலோ எச்சரிக்கும். தானாகப் பழைய பதிப்புக்குத் திரும்பாது. ¦ Scegli il progetto Vercel di un sito, oppure il suo repository GitHub come owner/name. Dopo ogni nuova versione il backend controlla il sito e ti avvisa se si è rotto o è molto più lento. Non torna mai da solo a una versione precedente.
Vercel project or GitHub repository (empty turns it off) ¦ Vercel திட்டம் அல்லது GitHub repository (காலியாக இருந்தால் அணைந்திருக்கும்) ¦ Progetto Vercel o repository GitHub (vuoto = disattivato)
Describe a small change. The AI suggests it, you read it, and only your approval opens a draft pull request on GitHub. It cannot merge or publish. ¦ ஒரு சிறிய மாற்றத்தை விவரிக்கவும். AI பரிந்துரைக்கும், நீங்கள் படிக்கலாம்; உங்கள் அனுமதிக்குப் பிறகே GitHub-இல் வரைவு திறக்கப்படும். அதனால் இணைக்கவோ வெளியிடவோ முடியாது. ¦ Descrivi una piccola modifica. L'AI la propone, tu la leggi, e solo la tua approvazione apre una bozza su GitHub. Non può unirla né pubblicarla.
What should change? ¦ எது மாற வேண்டும்? ¦ Che cosa deve cambiare?
Files the AI may read and change, one per line ¦ AI படித்து மாற்றக்கூடிய கோப்புகள், வரிக்கு ஒன்று ¦ File che l'AI può leggere e modificare, uno per riga
These files are sent to your AI provider. Files with keys or settings are refused. ¦ இந்தக் கோப்புகள் உங்கள் AI சேவைக்கு அனுப்பப்படும். சாவிகள் அல்லது அமைப்புகள் உள்ள கோப்புகள் மறுக்கப்படும். ¦ Questi file vengono inviati al tuo fornitore AI. I file con chiavi o impostazioni sono rifiutati.
Suggest a change ¦ மாற்றத்தைப் பரிந்துரை ¦ Proponi una modifica
Open draft on GitHub ¦ GitHub-இல் வரைவைத் திற ¦ Apri bozza su GitHub
Reject ¦ நிராகரி ¦ Rifiuta
See it on GitHub ¦ GitHub-இல் பார் ¦ Vedi su GitHub
Approve ¦ அனுமதி ¦ Approva
This starts the website's existing GitHub recovery workflow. It resumes the database only if it is really paused. ¦ இது தளத்தின் ஏற்கெனவே உள்ள GitHub மீட்புப் பணியைத் தொடங்கும். தரவுத்தளம் உண்மையில் நின்றிருந்தால் மட்டுமே அதை மீண்டும் இயக்கும். ¦ Avvia il flusso di ripristino GitHub già esistente del sito. Riattiva il database solo se è davvero in pausa.
Recovery history ¦ மீட்பு வரலாறு ¦ Cronologia ripristini
No recoveries yet ¦ இன்னும் மீட்புகள் இல்லை ¦ Ancora nessun ripristino
Audit log ¦ செயல் பதிவு ¦ Registro attività
Nothing recorded yet ¦ இன்னும் எதுவும் பதிவாகவில்லை ¦ Ancora nulla di registrato
Disconnect this phone ¦ இந்தத் தொலைபேசியைத் துண்டி ¦ Scollega questo telefono
Disconnect this phone? ¦ இந்தத் தொலைபேசியைத் துண்டிக்கவா? ¦ Scollegare questo telefono?
The backend keeps monitoring. You need a new pairing code to connect again. ¦ சேவையகம் தொடர்ந்து கண்காணிக்கும். மீண்டும் இணைக்கப் புதிய இணைப்புக் குறியீடு தேவை. ¦ Il backend continua a monitorare. Per ricollegarti serve un nuovo codice.
Disconnect ¦ துண்டி ¦ Scollega
Not connected ¦ இணைக்கப்படவில்லை ¦ Non collegato
Backend address ¦ சேவையக முகவரி ¦ Indirizzo del backend
Pairing code ¦ இணைப்புக் குறியீடு ¦ Codice di abbinamento
Connect ¦ இணை ¦ Collega
Connected ¦ இணைக்கப்பட்டது ¦ Collegato
Send websites ¦ தளங்களை அனுப்பு ¦ Invia i siti
Emergency stop ¦ அவசர நிறுத்தம் ¦ Arresto di emergenza
No recovery can start. Monitoring continues. ¦ எந்த மீட்பும் தொடங்காது. கண்காணிப்பு தொடரும். ¦ Nessun ripristino può partire. Il monitoraggio continua.
Remove from the backend ¦ சேவையகத்திலிருந்து அகற்று ¦ Rimuovi dal backend
Contains websites, checks, results, incidents, leads, quotations, clients, invoices, documents, campaigns and settings. ¦ தளங்கள், சோதனைகள், முடிவுகள், சிக்கல்கள், விசாரணைகள், விலைப்புள்ளிகள், வாடிக்கையாளர்கள், பில்கள், ஆவணங்கள், பிரச்சாரங்கள், அமைப்புகள் இதில் உள்ளன. ¦ Contiene siti, controlli, risultati, problemi, contatti, preventivi, clienti, fatture, documenti, campagne e impostazioni.
Saved logins and the backend connection are not included. They are locked to this phone. After a restore on a new phone, enter the logins again and pair the backend again. ¦ சேமித்த உள்நுழைவுகளும் சேவையக இணைப்பும் இதில் இல்லை; அவை இந்தத் தொலைபேசியுடன் பூட்டப்பட்டவை. புதிய தொலைபேசியில் மீட்டெடுத்த பின் அவற்றை மீண்டும் உள்ளிடவும். ¦ Accessi salvati e collegamento al backend non sono inclusi: sono legati a questo telefono. Dopo un ripristino su un nuovo telefono, inseriscili di nuovo.
Save a backup ¦ காப்புப்பிரதி எடு ¦ Salva un backup
Password (recommended) ¦ கடவுச்சொல் (பரிந்துரைக்கப்படுகிறது) ¦ Password (consigliata)
Without a password, everybody who gets the file can read your leads. ¦ கடவுச்சொல் இல்லாவிட்டால், கோப்பு கிடைக்கும் எவரும் உங்கள் விசாரணைகளைப் படிக்கலாம். ¦ Senza password, chiunque riceva il file può leggere i tuoi contatti.
Nobody can open the file without this password. It cannot be recovered. ¦ இந்தக் கடவுச்சொல் இல்லாமல் யாராலும் கோப்பைத் திறக்க முடியாது. அதை மீட்கவும் முடியாது. ¦ Nessuno può aprire il file senza questa password. Non è recuperabile.
Restore a backup ¦ காப்புப்பிரதியை மீட்டெடு ¦ Ripristina un backup
Replaces the data in this app with the data in the file. ¦ இந்தச் செயலியின் தரவைக் கோப்பின் தரவால் மாற்றும். ¦ Sostituisce i dati dell'app con quelli del file.
Choose file ¦ கோப்பைத் தேர்ந்தெடு ¦ Scegli file
Replace the data in this app? ¦ இந்தச் செயலியின் தரவை மாற்றவா? ¦ Sostituire i dati dell'app?
Everything listed above is replaced by the backup. This cannot be undone, so save a backup of the current data first if you need it. ¦ மேலே உள்ள அனைத்தும் காப்புப்பிரதியால் மாற்றப்படும். இதைத் திரும்பப் பெற முடியாது; தேவைப்பட்டால் முதலில் தற்போதைய தரவைச் சேமிக்கவும். ¦ Tutto quanto elencato sopra viene sostituito dal backup. Non si può annullare: se serve, salva prima i dati attuali.
Password of this backup ¦ இந்தக் காப்புப்பிரதியின் கடவுச்சொல் ¦ Password di questo backup
Replace ¦ மாற்று ¦ Sostituisci
Working… ¦ நடக்கிறது… ¦ In corso…
Measuring… ¦ அளவிடுகிறது… ¦ Misurazione…
Counting… ¦ எண்ணுகிறது… ¦ Conteggio…
Checking in the background… ¦ பின்னணியில் சரிபார்க்கிறது… ¦ Controllo in background…
"""
    private const val SITES = """
Ask about your websites ¦ உங்கள் தளங்களைப் பற்றிக் கேளுங்கள் ¦ Chiedi dei tuoi siti
Answers come from checks that run now or from stored results. The assistant cannot change a website. ¦ பதில்கள் இப்போதைய சோதனைகளிலிருந்தோ சேமித்த முடிவுகளிலிருந்தோ வரும். உதவியாளரால் தளத்தை மாற்ற முடியாது. ¦ Le risposte vengono da controlli eseguiti ora o da risultati salvati. L'assistente non può modificare un sito.
Open website page ¦ தளப் பக்கத்தைத் திற ¦ Apri la pagina del sito
Ask something ¦ ஏதாவது கேளுங்கள் ¦ Chiedi qualcosa
Pause all agents ¦ எல்லா உதவியாளர்களையும் நிறுத்து ¦ Sospendi tutti gli agenti
Calculated from the data on this phone. ¦ இந்தத் தொலைபேசியில் உள்ள தரவிலிருந்து கணக்கிடப்பட்டது. ¦ Calcolato dai dati su questo telefono.
DEMO. Invented sample data ¦ விளக்கம். கற்பனைத் தரவு ¦ DEMO. Dati inventati
Try it ¦ முயன்று பார் ¦ Provalo
Break the menu ¦ மெனுவைப் பழுதாக்கு ¦ Simula un guasto del menù
Take it offline ¦ இணைப்பைத் துண்டி ¦ Mettilo offline
Repair it ¦ சரிசெய் ¦ Riparalo
Connect the cloud backend first. Without it, alerts depend on this phone's background checks, which Android can delay for hours. ¦ முதலில் மேகச் சேவையகத்தை இணைக்கவும். இல்லாவிட்டால் அறிவிப்புகள் இந்தத் தொலைபேசியின் பின்னணிச் சோதனைகளைச் சார்ந்திருக்கும்; அவற்றை Android பல மணி நேரம் தாமதப்படுத்தலாம். ¦ Collega prima il backend cloud. Senza, gli avvisi dipendono dai controlli in background di questo telefono, che Android può ritardare di ore.
Android had stopped Site Pulse ¦ Android Site Pulse-ஐ நிறுத்தியிருந்தது ¦ Android aveva fermato Site Pulse
No cloud alert has arrived since this version was installed. ¦ இந்தப் பதிப்பை நிறுவியதிலிருந்து மேக அறிவிப்பு எதுவும் வரவில்லை. ¦ Nessun avviso cloud è arrivato da quando hai installato questa versione.
On a OnePlus: Settings, Battery, Battery optimization, Site Pulse, Don't optimize. Then open the recent apps, tap the menu above Site Pulse, and choose Lock. ¦ OnePlus-இல்: Settings, Battery, Battery optimization, Site Pulse, Don't optimize. பிறகு சமீபத்திய செயலிகளைத் திறந்து, Site Pulse மேலுள்ள மெனுவில் Lock-ஐத் தேர்ந்தெடுக்கவும். ¦ Su OnePlus: Impostazioni, Batteria, Ottimizzazione batteria, Site Pulse, Non ottimizzare. Poi apri le app recenti, tocca il menù sopra Site Pulse e scegli Blocca.
Keeps Site Pulse running with a small permanent notification. Use it if the longest gap is often above 45 minutes. ¦ சிறிய நிரந்தர அறிவிப்புடன் Site Pulse-ஐ இயங்க வைக்கும். நீண்ட இடைவெளி அடிக்கடி 45 நிமிடங்களைத் தாண்டினால் பயன்படுத்தவும். ¦ Mantiene attivo Site Pulse con una piccola notifica permanente. Usala se l'intervallo più lungo supera spesso i 45 minuti.
The backend checks every 15 minutes, so an alert can come up to about 20 minutes after an outage begins. ¦ சேவையகம் 15 நிமிடங்களுக்கு ஒருமுறை சரிபார்க்கிறது; எனவே தளம் நின்ற பிறகு சுமார் 20 நிமிடங்கள் வரை அறிவிப்பு தாமதமாகலாம். ¦ Il backend controlla ogni 15 minuti, quindi un avviso può arrivare fino a circa 20 minuti dopo l'inizio di un guasto.
Date entered by you ¦ நீங்கள் உள்ளிட்ட தேதி ¦ Data inserita da te
Looking up the renewal date… ¦ புதுப்பிக்கும் தேதியைத் தேடுகிறது… ¦ Cerco la data di rinnovo…
You get a reminder 30, 14, 7, 3 and 1 day before. ¦ 30, 14, 7, 3, 1 நாட்களுக்கு முன் நினைவூட்டல் வரும். ¦ Ricevi un promemoria 30, 14, 7, 3 e 1 giorno prima.
Ask the registry ¦ பதிவகத்தில் கேள் ¦ Chiedi al registro
Enter the date ¦ தேதியை உள்ளிடு ¦ Inserisci la data
Site Pulse app ¦ Site Pulse செயலி ¦ App Site Pulse
Download the update ¦ புதுப்பிப்பைப் பதிவிறக்கு ¦ Scarica l'aggiornamento
Latest commits ¦ சமீபத்திய மாற்றங்கள் ¦ Ultime modifiche
Why the score is not 100 ¦ மதிப்பெண் ஏன் 100 இல்லை ¦ Perché il punteggio non è 100
Confirmed ¦ உறுதியானது ¦ Confermato
Possible cause, not confirmed ¦ சாத்தியமான காரணம், உறுதியில்லை ¦ Causa possibile, non confermata
Uptime ¦ இயங்கும் நேரம் ¦ Disponibilità
Not enough checks yet to show uptime ¦ இயங்கும் நேரத்தைக் காட்டப் போதுமான சோதனைகள் இல்லை ¦ Ancora troppo pochi controlli per la disponibilità
Incidents ¦ சிக்கல்கள் ¦ Problemi
No incidents yet. One opens when a failure is confirmed by two checks. ¦ இன்னும் சிக்கல்கள் இல்லை. இரண்டு சோதனைகளில் பழுது உறுதியானால் பதிவாகும். ¦ Ancora nessun problema. Se ne apre uno quando due controlli confermano un guasto.
Seen before ¦ முன்பும் நடந்தது ¦ Già successo
What solved it ¦ எது தீர்த்தது ¦ Che cosa ha risolto
Write down what solved it ¦ எது தீர்த்தது என்று எழுது ¦ Annota che cosa ha risolto
What solved it? ¦ எது தீர்த்தது? ¦ Che cosa ha risolto?
Shown when it happens again ¦ மீண்டும் நடந்தால் காட்டப்படும் ¦ Mostrato quando succede di nuovo
You get one alert when an incident opens and one when it is resolved. ¦ சிக்கல் தொடங்கும்போது ஒன்றும், தீரும்போது ஒன்றும் அறிவிப்பு வரும். ¦ Ricevi un avviso quando si apre un problema e uno quando è risolto.
Homepage ¦ முகப்புப் பக்கம் ¦ Pagina iniziale
Text that must be on the page (optional) ¦ பக்கத்தில் இருக்க வேண்டிய உரை (விருப்பம்) ¦ Testo che deve esserci nella pagina (facoltativo)
Slow after (ms) ¦ இதற்கு மேல் மெதுவானது (ms) ¦ Lento oltre (ms)
This app opens on a login page ¦ இந்தச் செயலி உள்நுழைவுப் பக்கத்தில் திறக்கும் ¦ Questa app si apre su una pagina di accesso
Products that must be visible in screenshots (optional) ¦ படத்தில் தெரிய வேண்டிய பொருட்கள் (விருப்பம்) ¦ Prodotti che devono vedersi negli screenshot (facoltativo)
Path ¦ பாதை ¦ Percorso
Message when it fails (optional) ¦ பழுதானால் செய்தி (விருப்பம்) ¦ Messaggio in caso di errore (facoltativo)
Returns a list of records ¦ பதிவுகளின் பட்டியலைத் தரும் ¦ Restituisce un elenco di record
Required fields, separated by commas ¦ தேவையான புலங்கள், காற்புள்ளியால் பிரிக்கவும் ¦ Campi richiesti, separati da virgole
Score points lost when it fails (0–100) ¦ பழுதானால் குறையும் மதிப்பெண் (0–100) ¦ Punti persi in caso di errore (0–100)
Remove this check ¦ இந்தச் சோதனையை அகற்று ¦ Rimuovi questo controllo
Add API check ¦ API சோதனை சேர் ¦ Aggiungi controllo API
Use restaurant checks ¦ உணவகச் சோதனைகளைப் பயன்படுத்து ¦ Usa controlli per ristorante
Keep history for ¦ வரலாற்றை வைத்திரு ¦ Conserva cronologia per
Applies to resolved incidents, alerts and agent activity. Leads, quotations and campaigns are never deleted. ¦ தீர்ந்த சிக்கல்கள், அறிவிப்புகள், உதவியாளர் செயல்களுக்குப் பொருந்தும். விசாரணைகள், விலைப்புள்ளிகள், பிரச்சாரங்கள் ஒருபோதும் நீக்கப்படாது. ¦ Vale per problemi risolti, avvisi e attività degli agenti. Contatti, preventivi e campagne non vengono mai eliminati.
Loads the page once without cache in this phone's browser, on the connection you have now. Results from Wi-Fi and mobile data differ. ¦ தற்போதைய இணைப்பில், இந்தத் தொலைபேசியின் உலாவியில் பக்கத்தை ஒருமுறை புதிதாக ஏற்றும். Wi-Fi மற்றும் மொபைல் தரவு முடிவுகள் வேறுபடும். ¦ Carica la pagina una volta senza cache nel browser del telefono, con la connessione attuale. Wi-Fi e rete mobile danno risultati diversi.
This phone's browser did not report when the main content was visible. ¦ முக்கிய உள்ளடக்கம் எப்போது தெரிந்தது என்று உலாவி தெரிவிக்கவில்லை. ¦ Il browser del telefono non ha indicato quando il contenuto principale era visibile.
What would help ¦ எது உதவும் ¦ Che cosa aiuterebbe
Earlier tests ¦ முந்தைய சோதனைகள் ¦ Test precedenti
Opens the page once, like a visitor, and reads the answer. It attacks nothing and tries no passwords. ¦ பார்வையாளரைப் போல் பக்கத்தை ஒருமுறை திறந்து படிக்கும். எதையும் தாக்காது, கடவுச்சொற்களை முயலாது. ¦ Apre la pagina una volta, come un visitatore, e legge la risposta. Non attacca nulla e non prova password.
In order ¦ சரியாக உள்ளவை ¦ A posto
This is a first look at one public page. It does not replace a security audit. ¦ இது ஒரு பொதுப் பக்கத்தின் முதல் பார்வை. முழுப் பாதுகாப்புத் தணிக்கைக்கு மாற்று அல்ல. ¦ È un primo sguardo a una pagina pubblica. Non sostituisce una verifica di sicurezza.
Follows a visitor's path in this phone's browser. It can look and tap, but it cannot send forms, orders or payments. ¦ பார்வையாளரின் பாதையை இந்தத் தொலைபேசியில் பின்பற்றும். பார்க்கவும் தட்டவும் முடியும்; படிவம், ஆர்டர், பணம் அனுப்ப முடியாது. ¦ Segue il percorso di un visitatore nel browser del telefono. Può guardare e toccare, ma non inviare moduli, ordini o pagamenti.
Not tested yet ¦ இன்னும் சோதிக்கவில்லை ¦ Non ancora testato
Run test ¦ சோதனையை இயக்கு ¦ Esegui test
Add a test ¦ சோதனை சேர் ¦ Aggiungi un test
Name, such as Dinner menu opens ¦ பெயர், எ.கா. இரவு மெனு திறக்கிறது ¦ Nome, ad esempio Si apre il menù della cena
Page, such as /menu ¦ பக்கம், எ.கா. /menu ¦ Pagina, ad esempio /menu
Remove step ¦ படியை அகற்று ¦ Rimuovi passo
Add step ¦ படி சேர் ¦ Aggiungi passo
Delete test ¦ சோதனையை நீக்கு ¦ Elimina test
Screen size ¦ திரை அளவு ¦ Dimensione schermo
No problems found. ¦ சிக்கல்கள் இல்லை. ¦ Nessun problema trovato.
Screenshot ¦ திரைப்பிடிப்பு ¦ Screenshot
Changes ¦ மாற்றங்கள் ¦ Differenze
Approve as the correct look ¦ சரியான தோற்றமாக ஏற்றுக்கொள் ¦ Approva come aspetto corretto
Left: approved. Right: this inspection. ¦ இடது: ஏற்றது. வலது: இந்தச் சோதனை. ¦ Sinistra: approvato. Destra: questo controllo.
Encryption, safety settings, and secrets published by mistake. ¦ குறியாக்கம், பாதுகாப்பு அமைப்புகள், தவறுதலாக வெளியான ரகசியங்கள். ¦ Crittografia, impostazioni di sicurezza e segreti pubblicati per errore.
Checks that a visitor can reach what they came for. ¦ பார்வையாளர் தேடி வந்ததை அடைய முடிகிறதா என்று பார்க்கும். ¦ Controlla che un visitatore trovi ciò che cerca.
Site Pulse stops checking it. The website itself is not affected. ¦ Site Pulse இதைச் சரிபார்ப்பதை நிறுத்தும். தளத்திற்கு எந்தப் பாதிப்பும் இல்லை. ¦ Site Pulse smette di controllarlo. Il sito non viene toccato.
HTTPS address ¦ HTTPS முகவரி ¦ Indirizzo HTTPS
Login for this site ¦ இந்தத் தளத்தின் உள்நுழைவு ¦ Accesso per questo sito
Username or email ¦ பயனர் பெயர் அல்லது மின்னஞ்சல் ¦ Nome utente o email
Password ¦ கடவுச்சொல் ¦ Password
Note (optional) ¦ குறிப்பு (விருப்பம்) ¦ Nota (facoltativa)
Workflow runs, commits, and new versions of Site Pulse. ¦ பணி ஓட்டங்கள், மாற்றங்கள், Site Pulse புதிய பதிப்புகள். ¦ Esecuzioni, modifiche e nuove versioni di Site Pulse.
Ask before showing or editing a saved password. ¦ சேமித்த கடவுச்சொல்லைக் காட்டும் அல்லது திருத்தும் முன் கேள். ¦ Chiedi prima di mostrare o modificare una password salvata.
Vercel, Supabase and GitHub, and checks after each update. ¦ Vercel, Supabase, GitHub, மற்றும் ஒவ்வொரு புதுப்பிப்புக்குப் பின் சோதனைகள். ¦ Vercel, Supabase e GitHub, e controlli dopo ogni aggiornamento.
Suggests code changes that you approve. ¦ நீங்கள் அனுமதிக்கும் நிரல் மாற்றங்களைப் பரிந்துரைக்கும். ¦ Propone modifiche al codice che approvi tu.
"""
    private const val BUSINESS = """
What to do next ¦ அடுத்து என்ன செய்யலாம் ¦ Che cosa fare adesso
Template ¦ வார்ப்புரு ¦ Modello
Size ¦ அளவு ¦ Formato
Highlight colour ¦ சிறப்பு நிறம் ¦ Colore di risalto
Font ¦ எழுத்துரு ¦ Carattere
Business name ¦ வணிகப் பெயர் ¦ Nome dell'attività
Headline ¦ தலைப்பு ¦ Titolo
Text ¦ உரை ¦ Testo
Points, one per line ¦ புள்ளிகள், வரிக்கு ஒன்று ¦ Punti, uno per riga
Price (optional) ¦ விலை (விருப்பம்) ¦ Prezzo (facoltativo)
Button text ¦ பொத்தான் உரை ¦ Testo del pulsante
Contact line ¦ தொடர்பு வரி ¦ Riga dei contatti
Show the picture on a phone ¦ படத்தைத் தொலைபேசிக்குள் காட்டு ¦ Mostra l'immagine in un telefono
Use only screenshots you may show in public, without customer data. ¦ பொதுவில் காட்டக்கூடிய, வாடிக்கையாளர் தரவு இல்லாத படங்களை மட்டும் பயன்படுத்தவும். ¦ Usa solo screenshot che puoi mostrare in pubblico, senza dati dei clienti.
Choose what matters to customers, then say it in their words. ¦ வாடிக்கையாளருக்கு முக்கியமானதைத் தேர்ந்து, அவர்கள் மொழியில் சொல்லுங்கள். ¦ Scegli ciò che conta per i clienti e dillo con le loro parole.
News, one per line ¦ செய்திகள், வரிக்கு ஒன்று ¦ Novità, una per riga
Write announcement ¦ அறிவிப்பை எழுது ¦ Scrivi annuncio
Share ¦ பகிர் ¦ Condividi
Leads ¦ விசாரணைகள் ¦ Contatti
Add lead ¦ விசாரணை சேர் ¦ Aggiungi contatto
No leads here yet. Add everyone who asks about your software. ¦ இன்னும் விசாரணைகள் இல்லை. உங்கள் மென்பொருளைப் பற்றிக் கேட்பவர் அனைவரையும் சேர்க்கவும். ¦ Ancora nessun contatto. Aggiungi chiunque chieda del tuo software.
Quotations ¦ விலைப்புள்ளிகள் ¦ Preventivi
Share PDF ¦ PDF பகிர் ¦ Condividi PDF
New lead ¦ புதிய விசாரணை ¦ Nuovo contatto
Name ¦ பெயர் ¦ Nome
Business ¦ வணிகம் ¦ Attività
Phone with country code ¦ நாட்டுக் குறியீட்டுடன் தொலைபேசி ¦ Telefono con prefisso internazionale
Email ¦ மின்னஞ்சல் ¦ Email
Interested in ¦ ஆர்வம் ¦ Interessato a
What does the customer need? ¦ வாடிக்கையாளருக்கு என்ன தேவை? ¦ Di che cosa ha bisogno il cliente?
Stage ¦ நிலை ¦ Fase
Expected value ¦ எதிர்பார்க்கும் மதிப்பு ¦ Valore previsto
Remind me to follow up ¦ தொடர்புகொள்ள நினைவூட்டு ¦ Ricordami di ricontattare
No reminder ¦ நினைவூட்டல் இல்லை ¦ Nessun promemoria
Add a note ¦ குறிப்பு சேர் ¦ Aggiungi una nota
Write quotation ¦ விலைப்புள்ளி எழுது ¦ Scrivi preventivo
Call ¦ அழை ¦ Chiama
Plan demo ¦ டெமோவைத் திட்டமிடு ¦ Pianifica demo
History ¦ வரலாறு ¦ Cronologia
Delete lead ¦ விசாரணையை நீக்கு ¦ Elimina contatto
Leads are stored only on this phone. ¦ விசாரணைகள் இந்தத் தொலைபேசியில் மட்டுமே உள்ளன. ¦ I contatti sono salvati solo su questo telefono.
The lead, its notes and its quotations are removed. This cannot be undone. ¦ விசாரணையும் அதன் குறிப்புகளும் விலைப்புள்ளிகளும் அகற்றப்படும். திரும்பப் பெற முடியாது. ¦ Il contatto, le note e i preventivi vengono rimossi. Non si può annullare.
Description ¦ விவரம் ¦ Descrizione
Quantity ¦ எண்ணிக்கை ¦ Quantità
Price each ¦ ஒன்றின் விலை ¦ Prezzo unitario
Add line ¦ வரி சேர் ¦ Aggiungi riga
Tax in % ¦ வரி % ¦ Imposta in %
Price per month ¦ மாத விலை ¦ Prezzo al mese
Valid for days ¦ செல்லுபடியாகும் நாட்கள் ¦ Valido per giorni
Terms ¦ நிபந்தனைகள் ¦ Condizioni
Save and share PDF ¦ சேமித்து PDF பகிர் ¦ Salva e condividi PDF
You are responsible for prices, tax and terms. This is not a tax invoice. ¦ விலை, வரி, நிபந்தனைகளுக்கு நீங்களே பொறுப்பு. இது வரி விலைச்சீட்டு அல்ல. ¦ Prezzi, imposte e condizioni sono sotto la tua responsabilità. Non è una fattura.
Add your business name and phone number first. They appear on posts, ads and quotations. ¦ முதலில் வணிகப் பெயரையும் தொலைபேசி எண்ணையும் சேர்க்கவும். அவை பதிவுகள், விளம்பரங்கள், விலைப்புள்ளிகளில் வரும். ¦ Aggiungi prima nome e telefono dell'attività. Compaiono su post, annunci e preventivi.
Posters, stories and banners from 15 templates. Works offline and is free. ¦ 15 வார்ப்புருக்களில் சுவரொட்டிகள், ஸ்டோரிகள், பேனர்கள். இணையம் இல்லாமலும் இலவசமாகவும் இயங்கும். ¦ Locandine, storie e banner da 15 modelli. Funziona offline ed è gratis.
In your software list ¦ உங்கள் மென்பொருள் பட்டியலில் உள்ளது ¦ Nel tuo elenco software
Add to my software ¦ என் மென்பொருளில் சேர் ¦ Aggiungi al mio software
Who buys it ¦ யார் வாங்குவார்கள் ¦ Chi lo compra
Which problem does it solve? ¦ எந்தச் சிக்கலைத் தீர்க்கிறது? ¦ Quale problema risolve?
Features that work today, one per line ¦ இன்று இயங்கும் அம்சங்கள், வரிக்கு ஒன்று ¦ Funzioni già disponibili, una per riga
Campaigns repeat these as facts. Do not name a client or show a client's brand without permission. ¦ பிரச்சாரங்கள் இவற்றை உண்மைகளாகச் சொல்லும். அனுமதியின்றி வாடிக்கையாளர் பெயரையோ சின்னத்தையோ குறிப்பிட வேண்டாம். ¦ Le campagne le ripetono come fatti. Non nominare un cliente o mostrarne il marchio senza permesso.
Planned features, one per line ¦ திட்டமிட்ட அம்சங்கள், வரிக்கு ஒன்று ¦ Funzioni previste, una per riga
Only a list for you. Move a line up when it works. ¦ உங்களுக்கான பட்டியல் மட்டும். இயங்கத் தொடங்கியதும் வரியை மேலே நகர்த்தவும். ¦ Solo un elenco per te. Sposta su una riga quando funziona.
Web page for customers (optional) ¦ வாடிக்கையாளருக்கான பக்கம் (விருப்பம்) ¦ Pagina web per i clienti (facoltativa)
Remove from the catalogue ¦ பட்டியலிலிருந்து அகற்று ¦ Rimuovi dal catalogo
My business ¦ என் வணிகம் ¦ La mia attività
Slogan ¦ முழக்கம் ¦ Slogan
Website ¦ இணையதளம் ¦ Sito web
Address ¦ முகவரி ¦ Indirizzo
Tax number on quotations (optional) ¦ விலைப்புள்ளியில் வரி எண் (விருப்பம்) ¦ Partita IVA sui preventivi (facoltativa)
Who should see it ¦ யார் பார்க்க வேண்டும் ¦ Chi dovrebbe vederla
City or region (optional) ¦ நகரம் அல்லது பகுதி (விருப்பம்) ¦ Città o regione (facoltativa)
Languages ¦ மொழிகள் ¦ Lingue
Let somebody who speaks the language read the texts before you post them. Features appear exactly as you entered them. ¦ பதிவிடும் முன் மொழி தெரிந்தவர் உரைகளைப் படிக்கட்டும். அம்சங்கள் நீங்கள் எழுதியபடியே வரும். ¦ Fai leggere i testi a chi parla la lingua prima di pubblicarli. Le funzioni compaiono come le hai scritte.
Duration ¦ காலம் ¦ Durata
Budget: 0. The campaign uses only your own accounts and contacts. ¦ செலவு: 0. பிரச்சாரம் உங்கள் சொந்தக் கணக்குகளையும் தொடர்புகளையும் மட்டுமே பயன்படுத்தும். ¦ Budget: 0. La campagna usa solo i tuoi account e contatti.
Prepare campaign ¦ பிரச்சாரத்தைத் தயார் செய் ¦ Prepara campagna
Site Pulse never posts by itself. Approve a text, share it to the app you want, then mark it as posted. ¦ Site Pulse தானாக எதையும் பதிவிடாது. உரையை ஏற்று, விரும்பும் செயலியில் பகிர்ந்து, பதிவிட்டதாகக் குறிக்கவும். ¦ Site Pulse non pubblica mai da solo. Approva un testo, condividilo nell'app che vuoi, poi segnalo come pubblicato.
All ¦ அனைத்தும் ¦ Tutti
Design a poster for this ¦ இதற்குச் சுவரொட்டி வடிவமை ¦ Crea una locandina
Results ¦ முடிவுகள் ¦ Risultati
Mark as posted ¦ பதிவிட்டதாகக் குறி ¦ Segna come pubblicato
Another version ¦ வேறு பதிப்பு ¦ Un'altra versione
Improve with AI ¦ AI-ஆல் மேம்படுத்து ¦ Migliora con l'AI
Delete campaign ¦ பிரச்சாரத்தை நீக்கு ¦ Elimina campagna
Delete this campaign? ¦ இந்தப் பிரச்சாரத்தை நீக்கவா? ¦ Eliminare questa campagna?
Its texts are removed from this phone. This cannot be undone. ¦ அதன் உரைகள் இந்தத் தொலைபேசியிலிருந்து அகற்றப்படும். திரும்பப் பெற முடியாது. ¦ I suoi testi vengono rimossi da questo telefono. Non si può annullare.
Posts ¦ பதிவுகள் ¦ Post
Views ¦ பார்வைகள் ¦ Visualizzazioni
Clicks or messages ¦ கிளிக்குகள் அல்லது செய்திகள் ¦ Clic o messaggi
Enquiries ¦ விசாரணைகள் ¦ Richieste
Choose two pictures of the same page. Use only pictures that the customer allows you to show. ¦ ஒரே பக்கத்தின் இரண்டு படங்களைத் தேர்ந்தெடுக்கவும். வாடிக்கையாளர் அனுமதித்த படங்களை மட்டும் பயன்படுத்தவும். ¦ Scegli due immagini della stessa pagina. Usa solo immagini che il cliente ti permette di mostrare.
Choose before ¦ முந்தைய படம் ¦ Scegli l'immagine iniziale
Choose after ¦ பிந்தைய படம் ¦ Scegli l'immagine finale
Share both as one picture ¦ இரண்டையும் ஒரே படமாகப் பகிர் ¦ Condividi come unica immagine
Portfolio ¦ செய்த வேலைகள் ¦ Portfolio
Finished work, as a PDF for new customers. A customer's name is printed only if you confirm that they allowed it. ¦ முடித்த வேலை, புதிய வாடிக்கையாளர்களுக்கான PDF-ஆக. வாடிக்கையாளர் அனுமதித்ததாக நீங்கள் உறுதிசெய்தால் மட்டுமே பெயர் அச்சிடப்படும். ¦ Lavori finiti, in PDF per nuovi clienti. Il nome di un cliente viene stampato solo se confermi che lo ha permesso.
Add a project ¦ வேலையைச் சேர் ¦ Aggiungi un progetto
Share all as PDF ¦ அனைத்தையும் PDF-ஆகப் பகிர் ¦ Condividi tutto in PDF
Share case study ¦ வேலை விவரத்தைப் பகிர் ¦ Condividi caso di studio
No projects yet. ¦ இன்னும் வேலைகள் இல்லை. ¦ Ancora nessun progetto.
What was the problem? ¦ சிக்கல் என்ன? ¦ Qual era il problema?
What did you do? ¦ நீங்கள் என்ன செய்தீர்கள்? ¦ Che cosa hai fatto?
What is better now? Only facts you can prove ¦ இப்போது எது மேம்பட்டது? நிரூபிக்கக்கூடிய உண்மைகள் மட்டும் ¦ Che cosa è migliorato? Solo fatti dimostrabili
Year ¦ ஆண்டு ¦ Anno
None ¦ எதுவுமில்லை ¦ Nessuno
Delete project ¦ வேலையை நீக்கு ¦ Elimina progetto
Carousel for Instagram ¦ Instagram ஸ்லைடுகள் ¦ Carosello per Instagram
Presentation ¦ விளக்கக்காட்சி ¦ Presentazione
Not entered yet ¦ இன்னும் உள்ளிடவில்லை ¦ Non ancora inserito
Entered more than a week ago ¦ ஒரு வாரத்திற்கு முன் உள்ளிட்டது ¦ Inserito più di una settimana fa
Open the provider ¦ சேவையின் பக்கத்தைத் திற ¦ Apri il fornitore
Choose a CSV file ¦ CSV கோப்பைத் தேர்ந்தெடு ¦ Scegli un file CSV
Per month ¦ மாதவாரி ¦ Per mese
Best products ¦ சிறந்த பொருட்கள் ¦ Prodotti migliori
Per weekday ¦ வார நாள் வாரி ¦ Per giorno della settimana
City, in its local spelling ¦ நகரம், உள்ளூர் எழுத்தில் ¦ Città, come si scrive sul posto
Address, starting with https:// ¦ https:// எனத் தொடங்கும் முகவரி ¦ Indirizzo, che inizia con https://
Model ¦ மாதிரி ¦ Modello AI
Test and save ¦ சோதித்துச் சேமி ¦ Prova e salva
Get the numbers from the backend ¦ சேவையகத்திலிருந்து எண்களைப் பெறு ¦ Recupera i numeri dal backend
Connect your system ¦ உங்கள் அமைப்பை இணை ¦ Collega il tuo sistema
Key (optional) ¦ சாவி (விருப்பம்) ¦ Chiave (facoltativa)
Get sales now ¦ விற்பனையை இப்போது பெறு ¦ Recupera ora le vendite
Remove the connection ¦ இணைப்பை அகற்று ¦ Rimuovi il collegamento
"""

    private const val OFFICE = """
Clients, invoices, payments, projects and support in one place. ¦ வாடிக்கையாளர்கள், பில்கள், பணம், திட்டங்கள், உதவி அனைத்தும் ஒரே இடத்தில். ¦ Clienti, fatture, pagamenti, progetti e assistenza in un solo posto.
What do you want to do? ¦ என்ன செய்ய வேண்டும்? ¦ Che cosa vuoi fare?
Prepare ¦ தயார் செய் ¦ Prepara
Speak English ¦ ஆங்கிலத்தில் பேசு ¦ Parla inglese
Speak Tamil ¦ தமிழில் பேசு ¦ Parla tamil
Needs attention ¦ கவனம் தேவை ¦ Da seguire
From enquiry to support ¦ விசாரணை முதல் உதவி வரை ¦ Dalla richiesta all'assistenza
Clients ¦ வாடிக்கையாளர்கள் ¦ Clienti
Client ¦ வாடிக்கையாளர் ¦ Cliente
Add client ¦ வாடிக்கையாளரைச் சேர் ¦ Aggiungi cliente
Invoices ¦ பில்கள் ¦ Fatture
Invoice ¦ பில் ¦ Fattura
New invoice ¦ புதிய பில் ¦ Nuova fattura
Issue invoice ¦ பில்லை வெளியிடு ¦ Emetti fattura
Issue this invoice? ¦ இந்தப் பில்லை வெளியிடவா? ¦ Emettere questa fattura?
Issue ¦ வெளியிடு ¦ Emetti
Preview PDF ¦ PDF முன்னோட்டம் ¦ Anteprima PDF
Cancel invoice ¦ பில்லை ரத்து செய் ¦ Annulla fattura
Payments ¦ பணம் பெற்றவை ¦ Pagamenti
Payment ¦ பணம் ¦ Pagamento
Record payment ¦ பணம் பெற்றதைப் பதிவு செய் ¦ Registra pagamento
Check and confirm ¦ சரிபார்த்து உறுதி செய் ¦ Controlla e conferma
Did you receive this money? ¦ இந்தப் பணம் வந்ததா? ¦ Hai ricevuto questi soldi?
Yes, received ¦ ஆம், வந்தது ¦ Sì, ricevuti
Share receipt ¦ ரசீதைப் பகிர் ¦ Condividi ricevuta
Refund ¦ பணத்தைத் திரும்பக் கொடு ¦ Rimborso
Record only money that you have seen in your bank, your UPI app or your cash box. ¦ உங்கள் வங்கி, UPI செயலி அல்லது பணப்பெட்டியில் பார்த்த பணத்தை மட்டும் பதிவு செய்யவும். ¦ Registra solo soldi che hai visto in banca, nell'app UPI o in cassa.
Expenses ¦ செலவுகள் ¦ Spese
Add expense ¦ செலவைச் சேர் ¦ Aggiungi spesa
Recurring bills and renewals ¦ தொடர் பில்களும் புதுப்பித்தலும் ¦ Fatture ricorrenti e rinnovi
Projects ¦ திட்டங்கள் ¦ Progetti
Project ¦ திட்டம் ¦ Progetto
New project ¦ புதிய திட்டம் ¦ Nuovo progetto
Support ¦ உதவி ¦ Assistenza
New ticket ¦ புதிய புகார் ¦ Nuova segnalazione
Helpers ¦ உதவியாளர்கள் ¦ Aiutanti
Reports and exports ¦ அறிக்கைகளும் ஏற்றுமதியும் ¦ Rapporti ed esportazioni
My company ¦ என் நிறுவனம் ¦ La mia azienda
Amount ¦ தொகை ¦ Importo
New enquiry ¦ புதிய விசாரணை ¦ Nuova richiesta
The customer accepted ¦ வாடிக்கையாளர் ஏற்றுக்கொண்டார் ¦ Il cliente ha accettato
Did the customer accept? ¦ வாடிக்கையாளர் ஏற்றுக்கொண்டாரா? ¦ Il cliente ha accettato?
Yes, accepted ¦ ஆம், ஏற்றார் ¦ Sì, accettato
Enquiry ¦ விசாரணை ¦ Richiesta
Quotation ¦ விலைப்புள்ளி ¦ Preventivo
Delivery ¦ ஒப்படைப்பு ¦ Consegna
Next ¦ அடுத்து ¦ Prossimo passo
Your leads cannot be opened on this phone. Nothing was deleted. Restore a backup under More > Backup. ¦ உங்கள் விசாரணைகளை இந்தத் தொலைபேசியில் திறக்க முடியவில்லை. எதுவும் நீக்கப்படவில்லை. மேலும் > காப்புப்பிரதி பகுதியில் காப்புப்பிரதியை மீட்டெடுங்கள். ¦ I tuoi contatti non si possono aprire su questo telefono. Non è stato eliminato nulla. Ripristina un backup in Altro > Backup.
Choose a password with at least 8 characters. The backup contains clients, invoices and bank details. ¦ குறைந்தது 8 எழுத்துகள் கொண்ட கடவுச்சொல்லைத் தேர்ந்தெடுங்கள். காப்புப்பிரதியில் வாடிக்கையாளர்கள், பில்கள், வங்கி விவரங்கள் உள்ளன. ¦ Scegli una password di almeno 8 caratteri. Il backup contiene clienti, fatture e dati bancari.
No invoices here. ¦ இங்கே பில்கள் இல்லை. ¦ Qui non ci sono fatture.
Discount in % (optional) ¦ தள்ளுபடி % (விருப்பம்) ¦ Sconto in % (facoltativo)
HSN or SAC code (optional) ¦ HSN அல்லது SAC குறியீடு (விருப்பம்) ¦ Codice HSN o SAC (facoltativo)
Edit draft ¦ வரைவைத் திருத்து ¦ Modifica bozza
Tax ¦ வரி ¦ Imposta
GST needs your GSTIN under My company. Without a registration you may not charge GST. ¦ GST-க்கு என் நிறுவனம் பகுதியில் உங்கள் GSTIN தேவை. பதிவு இல்லாமல் GST வசூலிக்கக் கூடாது. ¦ Per la GST serve il tuo GSTIN in La mia azienda. Senza registrazione non puoi addebitare la GST.
Same state: CGST and SGST. Other state: IGST. Ask your accountant if you are not sure. ¦ ஒரே மாநிலம்: CGST, SGST. வேறு மாநிலம்: IGST. உறுதியாகத் தெரியாவிட்டால் உங்கள் கணக்காளரிடம் கேளுங்கள். ¦ Stesso Stato: CGST e SGST. Altro Stato: IGST. Se non sei sicuro, chiedi al commercialista.
Discount on everything, as an amount (optional) ¦ மொத்தத்தில் தள்ளுபடித் தொகை (விருப்பம்) ¦ Sconto sul totale, come importo (facoltativo)
Round to whole units ¦ முழுத் தொகையாக மாற்று ¦ Arrotonda all'unità
Days to pay ¦ பணம் செலுத்த நாட்கள் ¦ Giorni per pagare
Note on the invoice (optional) ¦ பில்லில் குறிப்பு (விருப்பம்) ¦ Nota sulla fattura (facoltativa)
Payment terms ¦ பணம் செலுத்தும் விதிமுறைகள் ¦ Condizioni di pagamento
A draft has no number. You see the finished page before you issue it. ¦ வரைவுக்கு எண் கிடையாது. வெளியிடும் முன் முழுப் பக்கத்தையும் பார்க்கலாம். ¦ Una bozza non ha numero. Vedi la pagina finita prima di emetterla.
This invoice does not exist. ¦ இந்தப் பில் இல்லை. ¦ Questa fattura non esiste.
This document was changed after it was issued, or cannot be shown. Restore it from a backup. ¦ இந்த ஆவணம் வெளியிட்ட பிறகு மாற்றப்பட்டது, அல்லது காட்ட முடியவில்லை. காப்புப்பிரதியிலிருந்து மீட்டெடுங்கள். ¦ Questo documento è stato modificato dopo l'emissione o non si può mostrare. Ripristinalo da un backup.
Delete draft ¦ வரைவை நீக்கு ¦ Elimina bozza
Pay by UPI ¦ UPI மூலம் செலுத்த ¦ Paga con UPI
Hide code ¦ குறியீட்டை மறை ¦ Nascondi codice
Show code ¦ குறியீட்டைக் காட்டு ¦ Mostra codice
Open UPI app ¦ UPI செயலியைத் திற ¦ Apri app UPI
The invoice stays open until you record the payment yourself. ¦ பணம் வந்ததை நீங்களே பதிவு செய்யும் வரை பில் நிலுவையில் இருக்கும். ¦ La fattura resta aperta finché non registri tu il pagamento.
Use the advance ¦ முன்பணத்தைப் பயன்படுத்து ¦ Usa l'acconto
Cancel this invoice? ¦ இந்தப் பில்லை ரத்து செய்யவா? ¦ Annullare questa fattura?
Reason ¦ காரணம் ¦ Motivo
Only those not compared with the bank or cash box ¦ வங்கி அல்லது பணப்பெட்டியுடன் ஒப்பிடாதவை மட்டும் ¦ Solo quelli non confrontati con banca o cassa
No payments here. ¦ இங்கே பணப் பதிவுகள் இல்லை. ¦ Qui non ci sono pagamenti.
For which invoice? Without one, it is an advance. ¦ எந்தப் பில்லுக்கு? பில் இல்லையென்றால் அது முன்பணம். ¦ Per quale fattura? Senza fattura è un acconto.
Reference, such as the UTR number ¦ குறிப்பு எண், எடுத்துக்காட்டாக UTR எண் ¦ Riferimento, per esempio il numero UTR
Date ¦ தேதி ¦ Data
This payment does not exist. ¦ இந்தப் பணப் பதிவு இல்லை. ¦ Questo pagamento non esiste.
Seen on the bank statement or counted in the cash box ¦ வங்கி அறிக்கையில் பார்த்தேன் அல்லது பணப்பெட்டியில் எண்ணினேன் ¦ Visto sull'estratto conto o contato in cassa
Recorded by mistake ¦ தவறுதலாகப் பதிவானது ¦ Registrato per errore
Records money that you have given back yourself. The app sends no money. ¦ நீங்களே திரும்பக் கொடுத்த பணத்தைப் பதிவு செய்யும். செயலி பணம் அனுப்பாது. ¦ Registra il denaro che hai restituito tu. L'app non invia denaro.
Reference ¦ குறிப்பு எண் ¦ Riferimento
No expenses yet. ¦ இன்னும் செலவுகள் இல்லை. ¦ Ancora nessuna spesa.
Expense ¦ செலவு ¦ Spesa
Project (optional) ¦ திட்டம் (விருப்பம்) ¦ Progetto (facoltativo)
New recurring bill ¦ புதிய தொடர் பில் ¦ Nuova fattura ricorrente
Nothing recurring yet. Use it for maintenance, hosting and subscriptions. ¦ இன்னும் தொடர் பில்கள் இல்லை. பராமரிப்பு, ஹோஸ்டிங், சந்தாக்களுக்குப் பயன்படுத்துங்கள். ¦ Ancora niente di ricorrente. Usalo per manutenzione, hosting e abbonamenti.
Stopped ¦ நிறுத்தப்பட்டது ¦ Fermata
Recurring bill ¦ தொடர் பில் ¦ Fattura ricorrente
Title ¦ தலைப்பு ¦ Titolo
First bill ¦ முதல் பில் ¦ Prima fattura
Contract ends (optional) ¦ ஒப்பந்தம் முடியும் தேதி (விருப்பம்) ¦ Fine del contratto (facoltativa)
You are reminded 30, 14, 7 and 1 day before the end. ¦ முடிவதற்கு 30, 14, 7, 1 நாட்களுக்கு முன் நினைவூட்டப்படும். ¦ Ricevi un promemoria 30, 14, 7 e 1 giorno prima della fine.
Active ¦ செயலில் உள்ளது ¦ Attiva
Each period becomes one draft. You read and issue it yourself. ¦ ஒவ்வொரு காலத்துக்கும் ஒரு வரைவு உருவாகும். நீங்களே படித்து வெளியிடுவீர்கள். ¦ Ogni periodo diventa una bozza. La leggi e la emetti tu.
Deadline (optional) ¦ கடைசித் தேதி (விருப்பம்) ¦ Scadenza (facoltativa)
Tasks ¦ பணிகள் ¦ Compiti
New task ¦ புதிய பணி ¦ Nuovo compito
Add task ¦ பணியைச் சேர் ¦ Aggiungi compito
Show solved tickets ¦ தீர்ந்த புகார்களைக் காட்டு ¦ Mostra segnalazioni risolte
No tickets here. ¦ இங்கே புகார்கள் இல்லை. ¦ Qui non ci sono segnalazioni.
What is the problem? ¦ என்ன சிக்கல்? ¦ Qual è il problema?
Details ¦ விவரங்கள் ¦ Dettagli
Website (optional) ¦ இணையதளம் (விருப்பம்) ¦ Sito (facoltativo)
Ticket ¦ புகார் ¦ Segnalazione
This ticket does not exist. ¦ இந்தப் புகார் இல்லை. ¦ Questa segnalazione non esiste.
Please check ¦ சரிபார்க்கவும் ¦ Controlla
There is no client yet. Add one first. ¦ இன்னும் வாடிக்கையாளர் இல்லை. முதலில் ஒருவரைச் சேர்க்கவும். ¦ Non c'è ancora nessun cliente. Aggiungine uno.
Add your bank or UPI details, logo and terms under My company. They are printed on invoices. ¦ என் நிறுவனம் பகுதியில் வங்கி அல்லது UPI விவரங்கள், லோகோ, விதிமுறைகளைச் சேர்க்கவும். அவை பில்களில் அச்சிடப்படும். ¦ Aggiungi dati bancari o UPI, logo e condizioni in La mia azienda. Vengono stampati sulle fatture.
Stored encrypted on this phone only. Save a backup under More > Backup. ¦ இந்தத் தொலைபேசியில் மட்டும் மறைகுறியாக்கிச் சேமிக்கப்பட்டது. மேலும் > காப்புப்பிரதி பகுதியில் காப்புப்பிரதி எடுங்கள். ¦ Salvato cifrato solo su questo telefono. Salva un backup in Altro > Backup.
There are no invoices, payments or expenses yet. ¦ இன்னும் பில்கள், பணப் பதிவுகள், செலவுகள் இல்லை. ¦ Non ci sono ancora fatture, pagamenti o spese.
Nothing in the last 12 months. ¦ கடந்த 12 மாதங்களில் எதுவும் இல்லை. ¦ Niente negli ultimi 12 mesi.
Export invoices ¦ பில்களை ஏற்றுமதி செய் ¦ Esporta fatture
Export payments ¦ பணப் பதிவுகளை ஏற்றுமதி செய் ¦ Esporta pagamenti
Export expenses ¦ செலவுகளை ஏற்றுமதி செய் ¦ Esporta spese
The tables contain names of clients. Share them only with people who may see them. Profit is invoiced money without tax minus expenses, before income tax. ¦ அட்டவணைகளில் வாடிக்கையாளர் பெயர்கள் உள்ளன. பார்க்க அனுமதி உள்ளவர்களுடன் மட்டும் பகிருங்கள். லாபம் என்பது வரி இல்லாத பில் தொகையிலிருந்து செலவுகளைக் கழித்தது, வருமான வரிக்கு முன். ¦ Le tabelle contengono nomi di clienti. Condividile solo con chi può vederli. L'utile è il fatturato senza imposta meno le spese, prima delle imposte sul reddito.
Quotations without an answer ¦ பதில் வராத விலைப்புள்ளிகள் ¦ Preventivi senza risposta
Nothing here yet. Begin with a new enquiry. ¦ இன்னும் எதுவும் இல்லை. புதிய விசாரணையுடன் தொடங்குங்கள். ¦ Ancora niente. Comincia con una nuova richiesta.
Everything is running. ¦ எல்லாம் சீராக நடக்கிறது. ¦ Procede tutto bene.
They read your records on this phone and write drafts. They never send, issue or book anything. ¦ இவை இந்தத் தொலைபேசியில் உள்ள உங்கள் பதிவுகளைப் படித்து வரைவுகளை எழுதும். எதையும் அனுப்பவோ, வெளியிடவோ, பதிவு செய்யவோ மாட்டா. ¦ Leggono i tuoi dati su questo telefono e scrivono bozze. Non inviano, emettono o registrano mai nulla.
Allow drafting with my AI ¦ என் AI மூலம் வரைவு எழுத அனுமதி ¦ Consenti bozze con la mia AI
Before each request you see the exact text that is sent. Nothing is sent to customers. ¦ ஒவ்வொரு முறையும் அனுப்பப்படும் உரையை முன்பே பார்ப்பீர்கள். வாடிக்கையாளர்களுக்கு எதுவும் அனுப்பப்படாது. ¦ Prima di ogni richiesta vedi il testo esatto che viene inviato. Ai clienti non viene inviato nulla.
Off. All drafts are written on this phone without internet. ¦ அணைக்கப்பட்டுள்ளது. எல்லா வரைவுகளும் இணையம் இல்லாமல் இந்தத் தொலைபேசியிலேயே எழுதப்படும். ¦ Spento. Tutte le bozze sono scritte su questo telefono senza internet.
Nothing to do here at the moment. ¦ இப்போது இங்கே செய்ய எதுவும் இல்லை. ¦ Al momento qui non c'è niente da fare.
Message ¦ செய்தி ¦ Messaggio
Open ¦ திற ¦ Apri
Search ¦ தேடு ¦ Cerca
No clients here. ¦ இங்கே வாடிக்கையாளர்கள் இல்லை. ¦ Qui non ci sono clienti.
Show current clients ¦ தற்போதைய வாடிக்கையாளர்களைக் காட்டு ¦ Mostra clienti attuali
Show hidden clients ¦ மறைக்கப்பட்ட வாடிக்கையாளர்களைக் காட்டு ¦ Mostra clienti nascosti
Leads that are not clients yet ¦ இன்னும் வாடிக்கையாளர் ஆகாத விசாரணைகள் ¦ Contatti non ancora clienti
make a client ¦ வாடிக்கையாளராக்கு ¦ rendi cliente
Nothing open ¦ நிலுவை இல்லை ¦ Niente in sospeso
New client ¦ புதிய வாடிக்கையாளர் ¦ Nuovo cliente
Edit client ¦ வாடிக்கையாளரைத் திருத்து ¦ Modifica cliente
Name of the person ¦ நபரின் பெயர் ¦ Nome della persona
GSTIN of the client (optional) ¦ வாடிக்கையாளரின் GSTIN (விருப்பம்) ¦ GSTIN del cliente (facoltativo)
Currency ¦ நாணயம் ¦ Valuta
This client does not exist. ¦ இந்த வாடிக்கையாளர் இல்லை. ¦ Questo cliente non esiste.
Contacts ¦ தொடர்புகள் ¦ Referenti
Add contact ¦ தொடர்பைச் சேர் ¦ Aggiungi referente
Role ¦ பொறுப்பு ¦ Ruolo
Phone ¦ தொலைபேசி ¦ Telefono
Software and websites ¦ மென்பொருளும் தளங்களும் ¦ Software e siti
Monitored websites of this client ¦ கண்காணிக்கப்படும் இவரது தளங்கள் ¦ Siti sorvegliati di questo cliente
Documents ¦ ஆவணங்கள் ¦ Documenti
Add document ¦ ஆவணத்தைச் சேர் ¦ Aggiungi documento
Encrypted on this phone, at most 5 MB each. ¦ இந்தத் தொலைபேசியில் மறைகுறியாக்கப்படும், ஒவ்வொன்றும் அதிகபட்சம் 5 MB. ¦ Cifrati su questo telefono, al massimo 5 MB ciascuno.
Save note ¦ குறிப்பைச் சேமி ¦ Salva nota
Show this client again ¦ இந்த வாடிக்கையாளரை மீண்டும் காட்டு ¦ Mostra di nuovo questo cliente
Remove client ¦ வாடிக்கையாளரை நீக்கு ¦ Rimuovi cliente
Choose picture ¦ படத்தைத் தேர்ந்தெடு ¦ Scegli immagine
Empty fields are not printed. Issued invoices keep the details they were issued with. ¦ காலியான புலங்கள் அச்சிடப்படாது. வெளியிட்ட பில்களில் அப்போதைய விவரங்களே இருக்கும். ¦ I campi vuoti non vengono stampati. Le fatture emesse mantengono i dati di allora.
GSTIN (only if you are registered) ¦ GSTIN (பதிவு செய்திருந்தால் மட்டும்) ¦ GSTIN (solo se sei registrato)
Bank and UPI. Never enter a PIN or password here. ¦ வங்கியும் UPI-யும். PIN அல்லது கடவுச்சொல்லை இங்கே ஒருபோதும் எழுதாதீர்கள். ¦ Banca e UPI. Non inserire mai PIN o password qui.
Account name ¦ கணக்கின் பெயர் ¦ Intestatario del conto
Account number or IBAN ¦ கணக்கு எண் அல்லது IBAN ¦ Numero di conto o IBAN
Bank ¦ வங்கி ¦ Banca
Name for UPI (empty: business name) ¦ UPI-க்கான பெயர் (காலி: நிறுவனத்தின் பெயர்) ¦ Nome per UPI (vuoto: nome dell'azienda)
Links ¦ இணைப்புகள் ¦ Link
WhatsApp number ¦ WhatsApp எண் ¦ Numero WhatsApp
Start of the invoice number ¦ பில் எண்ணின் தொடக்கம் ¦ Inizio del numero di fattura
Send this text to your AI? ¦ இந்த உரையை உங்கள் AI-க்கு அனுப்பவா? ¦ Inviare questo testo alla tua AI?
Drafts ¦ வரைவுகள் ¦ Bozze
Unpaid ¦ செலுத்தப்படாதவை ¦ Da pagare
Overdue ¦ தவணை தாண்டியவை ¦ Scadute
Paid ¦ செலுத்தப்பட்டவை ¦ Pagate
This month ¦ இந்த மாதம் ¦ Questo mese
Last month ¦ கடந்த மாதம் ¦ Mese scorso
This quarter ¦ இந்தக் காலாண்டு ¦ Questo trimestre
Business year ¦ வணிக ஆண்டு ¦ Anno contabile
Clearer ¦ தெளிவாக ¦ Più chiaro
Friendlier ¦ நட்பாக ¦ Più cordiale
Firmer ¦ உறுதியாக ¦ Più deciso
In Tamil ¦ தமிழில் ¦ In tamil
In Italian ¦ இத்தாலியனில் ¦ In italiano
Cash ¦ பணமாக ¦ Contanti
Bank transfer ¦ வங்கிப் பரிமாற்றம் ¦ Bonifico
Card ¦ அட்டை ¦ Carta
Low ¦ குறைவு ¦ Bassa
Normal ¦ சாதாரணம் ¦ Normale
High ¦ அதிகம் ¦ Alta
Urgent ¦ அவசரம் ¦ Urgente
In progress ¦ நடக்கிறது ¦ In corso
Waiting for the client ¦ வாடிக்கையாளருக்காகக் காத்திருக்கிறது ¦ In attesa del cliente
Solved ¦ தீர்ந்தது ¦ Risolta
Planned ¦ திட்டமிட்டது ¦ Pianificato
Delivered ¦ ஒப்படைக்கப்பட்டது ¦ Consegnato
Every month ¦ ஒவ்வொரு மாதமும் ¦ Ogni mese
Every year ¦ ஒவ்வொரு ஆண்டும் ¦ Ogni anno
Hosting ¦ ஹோஸ்டிங் ¦ Hosting
Travel ¦ பயணம் ¦ Viaggi
Equipment ¦ கருவிகள் ¦ Attrezzature
Office ¦ அலுவலகம் ¦ Ufficio
Freelancers ¦ ஒப்பந்தப் பணியாளர்கள் ¦ Collaboratori
Taxes and fees ¦ வரிகளும் கட்டணங்களும் ¦ Tasse e commissioni
Other ¦ மற்றவை ¦ Altro tipo
Unsolved ¦ தீராதது ¦ Da risolvere
Paused ¦ நிறுத்திவைக்கப்பட்டது ¦ In pausa
Every 3 months ¦ 3 மாதங்களுக்கு ஒருமுறை ¦ Ogni 3 mesi
Every 6 months ¦ 6 மாதங்களுக்கு ஒருமுறை ¦ Ogni 6 mesi
No tax ¦ வரி இல்லை ¦ Nessuna imposta
GST, same state ¦ GST, ஒரே மாநிலம் ¦ GST, stesso Stato
GST, other state ¦ GST, வேறு மாநிலம் ¦ GST, altro Stato
Other tax ¦ வேறு வரி ¦ Altra imposta
Collections ¦ நிலுவை வசூல் ¦ Solleciti
Growth ¦ வளர்ச்சி ¦ Crescita
Sales ¦ விற்பனை ¦ Vendite
Who to contact next, with a message. ¦ அடுத்து யாரைத் தொடர்புகொள்வது, செய்தியுடன். ¦ Chi contattare adesso, con un messaggio.
Quotations that wait for an answer. ¦ பதிலுக்காகக் காத்திருக்கும் விலைப்புள்ளிகள். ¦ Preventivi in attesa di risposta.
What stops or waits before an invoice. ¦ பில் வெளியிடும் முன் தடையாக அல்லது காத்திருப்பில் உள்ளவை. ¦ Che cosa blocca o precede una fattura.
Friendly reminders for open invoices. ¦ செலுத்தப்படாத பில்களுக்கான நட்பான நினைவூட்டல்கள். ¦ Promemoria cordiali per le fatture da pagare.
Answers for open tickets. ¦ தீராத புகார்களுக்கான பதில்கள். ¦ Risposte per le segnalazioni da risolvere.
Progress reports for clients. ¦ வாடிக்கையாளர்களுக்கான முன்னேற்ற அறிக்கைகள். ¦ Aggiornamenti sui lavori per i clienti.
What a client could use next. ¦ வாடிக்கையாளருக்கு அடுத்து பயன்படக்கூடியவை. ¦ Che cosa potrebbe servire ancora a un cliente.
"""

    private const val PLAN = """
Posts from one sentence ¦ ஒரே வாக்கியத்தில் பதிவுகள் ¦ Post da una sola frase
Your AI writes them for LinkedIn, Facebook and Instagram, with a picture. You approve. ¦ உங்கள் AI LinkedIn, Facebook, Instagram-க்கு படத்துடன் எழுதும். நீங்கள் அனுமதிக்கிறீர்கள். ¦ La tua AI li scrive per LinkedIn, Facebook e Instagram, con un'immagine. Tu approvi.
What should the posts be about? ¦ பதிவுகள் எதைப் பற்றி இருக்க வேண்டும்? ¦ Di che cosa devono parlare i post?
Example: Post about my QR menu for restaurants in Bari. Add your offer or date here, because the AI may not invent any. ¦ எ.கா.: பாரி உணவகங்களுக்கான என் QR மெனு பற்றி எழுது. உங்கள் சலுகை அல்லது தேதியை இங்கே சேர்க்கவும், AI எதையும் கற்பனை செய்யக் கூடாது. ¦ Esempio: Scrivi del mio menù QR per i ristoranti di Bari. Aggiungi qui la tua offerta o la data, perché l'AI non può inventarle.
Write the posts ¦ பதிவுகளை எழுது ¦ Scrivi i post
Your sentence and the features are sent to your AI provider. Phone numbers and email addresses are removed first. ¦ உங்கள் வாக்கியமும் வசதிகளும் உங்கள் AI சேவைக்கு அனுப்பப்படும். தொலைபேசி எண்களும் மின்னஞ்சல்களும் முதலில் நீக்கப்படும். ¦ La tua frase e le funzioni vengono inviate al tuo fornitore AI. Numeri di telefono ed email vengono prima rimossi.
Use my own photo ¦ என் சொந்தப் படத்தைப் பயன்படுத்து ¦ Usa una mia foto
Read every text. An AI can sound sure and still be wrong. ¦ ஒவ்வொரு உரையையும் படிக்கவும். AI உறுதியாகப் பேசினாலும் தவறாக இருக்கலாம். ¦ Leggi ogni testo. Un'AI può sembrare sicura e sbagliare lo stesso.
Connect the backend to plan and post them automatically. Until then, share them by hand. ¦ தானாகத் திட்டமிட்டுப் பதிவிட சேவையகத்தை இணைக்கவும். அதுவரை கையால் பகிரவும். ¦ Collega il backend per pianificarli e pubblicarli automaticamente. Fino ad allora condividili a mano.
Save as drafts ¦ வரைவுகளாகச் சேமி ¦ Salva come bozze
Saving posts nothing. You approve them on the next page. ¦ சேமிப்பது எதையும் பதிவிடாது. அடுத்த பக்கத்தில் அனுமதிப்பீர்கள். ¦ Salvare non pubblica nulla. Li approvi nella pagina successiva.
Write with AI ¦ AI மூலம் எழுது ¦ Scrivi con l'AI
Review drafts one by one ¦ வரைவுகளை ஒவ்வொன்றாகப் பார் ¦ Rivedi le bozze una alla volta
Skip ¦ தவிர் ¦ Salta
Google Gemini, free plan ¦ Google Gemini, இலவசத் திட்டம் ¦ Google Gemini, piano gratuito
On the free plan Google may read and use what you send. Never enter customer data. Do not add a card in Google AI Studio, then nothing can be charged. ¦ இலவசத் திட்டத்தில் நீங்கள் அனுப்புவதை Google படித்துப் பயன்படுத்தலாம். வாடிக்கையாளர் தகவலை உள்ளிட வேண்டாம். Google AI Studio-வில் அட்டையைச் சேர்க்க வேண்டாம், அப்போது கட்டணம் வராது. ¦ Con il piano gratuito Google può leggere e usare ciò che invii. Non inserire mai dati dei clienti. Non aggiungere una carta in Google AI Studio, così non può essere addebitato nulla.
Free, without a key ¦ இலவசம், சாவி தேவையில்லை ¦ Gratis, senza chiave
For the Site Pulse code itself. An open AI model runs on GitHub, so nothing is sent to an AI provider. You start it and approve it on GitHub. ¦ Site Pulse நிரலுக்கு மட்டும். திறந்த AI மாதிரி GitHub-இல் இயங்கும், அதனால் AI சேவைக்கு எதுவும் அனுப்பப்படாது. நீங்கள் GitHub-இல் தொடங்கி அனுமதிக்கிறீர்கள். ¦ Per il codice di Site Pulse stesso. Un modello AI aperto gira su GitHub, quindi nulla viene inviato a un fornitore AI. Lo avvii e lo approvi su GitHub.
Open on GitHub ¦ GitHub-இல் திற ¦ Apri su GitHub
Dependency map ¦ சார்பு வரைபடம் ¦ Mappa delle dipendenze
Everything this website needs, and what is broken. ¦ இந்தத் தளத்துக்குத் தேவையான அனைத்தும், எது பழுது என்பதும். ¦ Tutto ciò che serve a questo sito, e che cosa è rotto.
No check history yet ¦ இன்னும் சோதனை வரலாறு இல்லை ¦ Ancora nessuna cronologia
Run on GitHub ¦ GitHub-இல் இயக்கு ¦ Esegui su GitHub
About ¦ செயலி பற்றி ¦ Informazioni
Check for updates ¦ புதிய பதிப்பைத் தேடு ¦ Cerca aggiornamenti
GitHub workflows ¦ GitHub பணிகள் ¦ Flussi GitHub
Open the Actions pages for the AM, LeadAI and Eagle workflows. ¦ AM, LeadAI, Eagle பணிகளின் Actions பக்கங்களைத் திறக்கவும். ¦ Apri le pagine Actions dei flussi AM, LeadAI ed Eagle.
AM workflows ¦ AM பணிகள் ¦ Flussi AM
LeadAI workflows ¦ LeadAI பணிகள் ¦ Flussi LeadAI
Eagle workflows ¦ Eagle பணிகள் ¦ Flussi Eagle
Why did it fail? ¦ ஏன் தோல்வியடைந்தது? ¦ Perché è fallito?
Domains ¦ டொமைன்கள் ¦ Domini
Pull requests, releases and security problems ¦ Pull request, வெளியீடுகள், பாதுகாப்புச் சிக்கல்கள் ¦ Pull request, versioni e problemi di sicurezza
Problems shortly after an update ¦ புதுப்பிப்புக்குச் சற்றுப் பின் வந்த சிக்கல்கள் ¦ Problemi poco dopo un aggiornamento
Being close in time is a hint and not a proof. ¦ நேரம் நெருக்கமாக இருப்பது ஒரு குறிப்பு மட்டுமே, ஆதாரம் அல்ல. ¦ La vicinanza nel tempo è un indizio, non una prova.
No repository is allowed yet. The backend needs an AI provider, GitHub access and the setting DEVELOPER_REPOS. ¦ இன்னும் எந்த repository-க்கும் அனுமதி இல்லை. சேவையகத்துக்கு AI சேவை, GitHub அணுகல், DEVELOPER_REPOS அமைப்பு தேவை. ¦ Nessun repository è ancora consentito. Al backend servono un fornitore AI, l'accesso a GitHub e l'impostazione DEVELOPER_REPOS.
Show the files ¦ கோப்புகளைக் காட்டு ¦ Mostra i file
Search a file ¦ கோப்பைத் தேடு ¦ Cerca un file
Test results ¦ சோதனை முடிவுகள் ¦ Risultati dei test
For a QR code, add a web page to the software or a phone number with country code to your business. ¦ QR குறியீட்டுக்கு, மென்பொருளுக்கு வலைப்பக்கத்தையோ உங்கள் வணிகத்துக்கு நாட்டுக் குறியீட்டுடன் தொலைபேசி எண்ணையோ சேர்க்கவும். ¦ Per un codice QR aggiungi una pagina web al software o un numero con prefisso internazionale alla tua attività.
Add picture ¦ படம் சேர் ¦ Aggiungi immagine
Remove picture ¦ படத்தை அகற்று ¦ Rimuovi immagine
Add logo ¦ லோகோ சேர் ¦ Aggiungi logo
Remove logo ¦ லோகோவை அகற்று ¦ Rimuovi logo
Continue there ¦ அங்கே தொடர் ¦ Continua lì
Read aloud ¦ வாசித்துக் காட்டு ¦ Leggi ad alta voce
No agent has run yet ¦ இன்னும் எந்த உதவியாளரும் இயங்கவில்லை ¦ Nessun agente è ancora stato eseguito
Nothing urgent in the data so far ¦ இதுவரை அவசரமானது எதுவும் இல்லை ¦ Per ora nulla di urgente nei dati
Do this first ¦ முதலில் இதைச் செய்யவும் ¦ Da fare per primo
Breaks the sample restaurant. The app then checks it with its real rules. ¦ மாதிரி உணவகத்தைப் பழுதாக்கும். பின்னர் செயலி உண்மையான விதிகளால் சரிபார்க்கும். ¦ Rompe il ristorante di esempio. Poi l'app lo controlla con le sue vere regole.
Record this demo ¦ இந்த டெமோவைப் பதிவு செய் ¦ Registra questa demo
Starting the recording… ¦ பதிவு தொடங்குகிறது… ¦ Avvio della registrazione…
Recording the screen ¦ திரை பதிவாகிறது ¦ Registrazione dello schermo
Stop ¦ நிறுத்து ¦ Ferma
Share video ¦ வீடியோவைப் பகிர் ¦ Condividi video
Save to phone ¦ தொலைபேசியில் சேமி ¦ Salva sul telefono
Try again ¦ மீண்டும் முயற்சி செய் ¦ Riprova
Record the screen? ¦ திரையைப் பதிவு செய்யவா? ¦ Registrare lo schermo?
Everything on the screen is recorded, also notifications that appear. Turn on Do Not Disturb first. ¦ திரையில் தெரியும் அனைத்தும், வரும் அறிவிப்புகளும் பதிவாகும். முதலில் Do Not Disturb-ஐ இயக்கவும். ¦ Viene registrato tutto ciò che appare sullo schermo, anche le notifiche. Prima attiva Non disturbare.
There is no sound. The recording ends when you tap Stop, when you leave the demo, or after 3 minutes. ¦ ஒலி இல்லை. நிறுத்து என்பதைத் தட்டும்போது, டெமோவை விட்டு வெளியேறும்போது அல்லது 3 நிமிடங்களுக்குப் பின் பதிவு முடியும். ¦ Senza audio. La registrazione finisce quando tocchi Ferma, quando esci dalla demo o dopo 3 minuti.
The video stays on this phone until you share it. Android asks you once more now. ¦ நீங்கள் பகிரும் வரை வீடியோ இந்தத் தொலைபேசியிலேயே இருக்கும். இப்போது Android மீண்டும் ஒருமுறை கேட்கும். ¦ Il video resta su questo telefono finché non lo condividi. Ora Android te lo chiede ancora una volta.
I agree, play the tour ¦ சம்மதம், விளக்கத்தை இயக்கு ¦ Accetto, avvia il tour
I agree, I show it myself ¦ சம்மதம், நானே காட்டுகிறேன் ¦ Accetto, lo mostro io
The backend checks your websites when this phone is off, stores screenshots and runs approved recoveries. It has to run on a server first. The setup steps are in backend/README.md in the SitePulse repository. ¦ இந்தத் தொலைபேசி அணைந்திருக்கும்போதும் சேவையகம் உங்கள் தளங்களைச் சரிபார்க்கும், திரைப்பிடிப்புகளைச் சேமிக்கும், அனுமதித்த மீட்புகளை இயக்கும். முதலில் அது ஒரு சேவையகத்தில் இயங்க வேண்டும். வழிமுறைகள் SitePulse repository-இல் backend/README.md-இல் உள்ளன. ¦ Il backend controlla i siti quando il telefono è spento, conserva gli screenshot ed esegue i ripristini approvati. Prima deve girare su un server. I passaggi sono in backend/README.md nel repository SitePulse.
Turn on to block every automatic action at once. ¦ எல்லாத் தானியங்கிச் செயல்களையும் உடனே நிறுத்த இதை இயக்கவும். ¦ Attiva per bloccare subito ogni azione automatica.
GitHub repository (owner/name) ¦ GitHub repository (உரிமையாளர்/பெயர்) ¦ Repository GitHub (proprietario/nome)
Workflow file ¦ பணிக் கோப்பு ¦ File del flusso
Supabase project reference ¦ Supabase திட்டக் குறியீடு ¦ Riferimento del progetto Supabase
Supabase project name ¦ Supabase திட்டப் பெயர் ¦ Nome del progetto Supabase
Save backup ¦ காப்புப்பிரதியைச் சேமி ¦ Salva backup
Date from the registry ¦ பதிவகத்திலிருந்து வந்த தேதி ¦ Data dal registro
The renewal date is not known. ¦ புதுப்பிக்கும் தேதி தெரியவில்லை. ¦ La data di rinnovo non è nota.
Site Pulse is watched automatically ¦ Site Pulse தானாகக் கண்காணிக்கப்படுகிறது ¦ Site Pulse è controllato automaticamente
Every 3 hours, also with the app closed. You are told about a failed build, a repaired build, a change that waits for your review and a new stable version. ¦ 3 மணி நேரத்துக்கு ஒருமுறை, செயலி மூடியிருந்தாலும். தோல்வியுற்ற build, சரியான build, உங்கள் பார்வைக்குக் காத்திருக்கும் மாற்றம், புதிய நிலையான பதிப்பு ஆகியவை தெரிவிக்கப்படும். ¦ Ogni 3 ore, anche con l'app chiusa. Ricevi un avviso per una build fallita, una build riparata, una modifica che aspetta la tua revisione e una nuova versione stabile.
Public data only. No token is used or stored. ¦ பொதுத் தரவு மட்டுமே. எந்த token-உம் பயன்படுத்தப்படுவதோ சேமிக்கப்படுவதோ இல்லை. ¦ Solo dati pubblici. Nessun token viene usato o salvato.
The first look comes with the next background check. ¦ அடுத்த பின்னணிச் சோதனையில் முதல் பார்வை நடக்கும். ¦ Il primo controllo arriva con la prossima verifica in background.
GitHub Watch is switched off or all agents are paused. ¦ GitHub Watch அணைந்துள்ளது அல்லது எல்லா உதவியாளர்களும் நிறுத்தப்பட்டுள்ளனர். ¦ GitHub Watch è disattivato o tutti gli agenti sono in pausa.
Change the note ¦ குறிப்பை மாற்று ¦ Cambia la nota
Campaign analytics ¦ பிரச்சாரப் பகுப்பாய்வு ¦ Analisi delle campagne
From your campaigns, the numbers you copied from each app, and your lead list. Missing numbers stay missing. ¦ உங்கள் பிரச்சாரங்கள், ஒவ்வொரு செயலியிலிருந்து நீங்கள் எடுத்த எண்கள், வாடிக்கையாளர் பட்டியல் ஆகியவற்றிலிருந்து. இல்லாத எண்கள் இல்லாமலேயே இருக்கும். ¦ Dalle tue campagne, dai numeri copiati da ogni app e dalla lista dei contatti. I numeri mancanti restano mancanti.
What the numbers say ¦ எண்கள் சொல்வது ¦ Che cosa dicono i numeri
New leads per week ¦ வாரத்துக்குப் புதிய விசாரணைகள் ¦ Nuovi contatti a settimana
No new leads in the last 8 weeks. ¦ கடந்த 8 வாரங்களில் புதிய விசாரணைகள் இல்லை. ¦ Nessun nuovo contatto nelle ultime 8 settimane.
Channels ¦ வழிகள் ¦ Canali
There is no campaign yet. ¦ இன்னும் பிரச்சாரம் இல்லை. ¦ Non c'è ancora nessuna campagna.
Share as a table ¦ அட்டவணையாகப் பகிர் ¦ Condividi come tabella
Research a city ¦ ஒரு நகரத்தை ஆய்வு செய் ¦ Analizza una città
Counts the possible buyers of these ideas on OpenStreetMap. Takes about a minute. Only the city and the trade are sent, and nobody is contacted. ¦ இந்த யோசனைகளை வாங்கக்கூடியவர்களை OpenStreetMap-இல் எண்ணும். சுமார் ஒரு நிமிடம் ஆகும். நகரமும் தொழிலும் மட்டுமே அனுப்பப்படும், யாரையும் தொடர்புகொள்ளாது. ¦ Conta i possibili acquirenti di queste idee su OpenStreetMap. Richiede circa un minuto. Vengono inviati solo la città e il settore, e nessuno viene contattato.
Count the buyers ¦ வாங்குபவர்களை எண்ணு ¦ Conta gli acquirenti
Your price ¦ உங்கள் விலை ¦ Il tuo prezzo
What one working day must bring in ¦ ஒரு வேலை நாள் ஈட்ட வேண்டிய தொகை ¦ Quanto deve rendere una giornata di lavoro
First steps ¦ முதல் படிகள் ¦ Primi passi
First message ¦ முதல் செய்தி ¦ Primo messaggio
Share the message ¦ செய்தியைப் பகிர் ¦ Condividi il messaggio
Share as PDF ¦ PDF-ஆகப் பகிர் ¦ Condividi come PDF
Lead ¦ விசாரணை ¦ Contatto
How did they find you? ¦ உங்களை எப்படிக் கண்டுபிடித்தார்கள்? ¦ Come ti hanno trovato?
Which campaign brought them? ¦ எந்தப் பிரச்சாரம் அவர்களைக் கொண்டுவந்தது? ¦ Quale campagna li ha portati?
Your business name is missing. Add it under Marketing > My business details. ¦ உங்கள் வணிகப் பெயர் இல்லை. விளம்பரம் > என் வணிக விவரங்கள் என்பதில் சேர்க்கவும். ¦ Manca il nome della tua attività. Aggiungilo in Marketing > Dati della mia attività.
Social media ¦ சமூக ஊடகம் ¦ Social media
Plan posts, look at the preview and approve them. ¦ பதிவுகளைத் திட்டமிட்டு, முன்னோட்டம் பார்த்து அனுமதிக்கவும். ¦ Pianifica i post, guarda l'anteprima e approvali.
Which campaign and which channel bring customers? ¦ எந்தப் பிரச்சாரம், எந்த வழி வாடிக்கையாளர்களைக் கொண்டுவருகிறது? ¦ Quale campagna e quale canale portano clienti?
What you could sell next, compared with your software, your leads and public counts. ¦ அடுத்து எதை விற்கலாம்: உங்கள் மென்பொருள், வாடிக்கையாளர்கள், பொது எண்ணிக்கைகளுடன் ஒப்பிட்டு. ¦ Che cosa potresti vendere dopo, confrontato con il tuo software, i tuoi contatti e i conteggi pubblici.
No confirmed features yet, so texts stay general. ¦ உறுதியான வசதிகள் இன்னும் இல்லை, அதனால் உரைகள் பொதுவாகவே இருக்கும். ¦ Ancora nessuna funzione confermata, quindi i testi restano generici.
No campaigns yet ¦ இன்னும் பிரச்சாரங்கள் இல்லை ¦ Ancora nessuna campagna
Campaigns ¦ பிரச்சாரங்கள் ¦ Campagne
Edit software ¦ மென்பொருளைத் திருத்து ¦ Modifica software
Start with + and the country code, otherwise there is no WhatsApp link. ¦ + மற்றும் நாட்டுக் குறியீட்டுடன் தொடங்கவும், இல்லையெனில் WhatsApp இணைப்பு இருக்காது. ¦ Inizia con + e il prefisso internazionale, altrimenti non c'è il link WhatsApp.
Country (optional) ¦ நாடு (விருப்பம்) ¦ Paese (facoltativo)
Where you post ¦ எங்கே பதிவிடுவீர்கள் ¦ Dove pubblichi
You get a strategy, up to 25 posts on a calendar, video scripts, a brochure text, a landing page, a sales pitch and follow-up messages. All are drafts from templates that you check first. ¦ உத்தி, நாட்காட்டியில் 25 பதிவுகள் வரை, வீடியோ வசனங்கள், சிற்றேடு உரை, வலைப்பக்கம், விற்பனைப் பேச்சு, தொடர் செய்திகள் கிடைக்கும். அனைத்தும் நீங்கள் முதலில் சரிபார்க்கும் வரைவுகள். ¦ Ricevi una strategia, fino a 25 post in calendario, copioni video, il testo di una brochure, una pagina web, un discorso di vendita e messaggi di follow-up. Sono tutte bozze da modelli, da controllare prima.
A complete web page (HTML). Share it as a file and upload it to any web host. ¦ முழுமையான வலைப்பக்கம் (HTML). கோப்பாகப் பகிர்ந்து எந்த வலைச் சேவையிலும் பதிவேற்றவும். ¦ Una pagina web completa (HTML). Condividila come file e caricala su qualsiasi hosting.
Plan this post ¦ இந்தப் பதிவைத் திட்டமிடு ¦ Pianifica questo post
Change before ¦ முந்தையதை மாற்று ¦ Cambia l'immagine iniziale
Change after ¦ பிந்தையதை மாற்று ¦ Cambia l'immagine finale
Reports ¦ அறிக்கைகள் ¦ Rapporti
Writing… ¦ எழுதுகிறது… ¦ Scrittura…
Write a report now ¦ இப்போது அறிக்கை எழுது ¦ Scrivi un rapporto ora
Share the last 7 as PDF ¦ கடைசி 7-ஐ PDF-ஆகப் பகிர் ¦ Condividi gli ultimi 7 come PDF
No report yet. ¦ இன்னும் அறிக்கை இல்லை. ¦ Ancora nessun rapporto.
Your briefings, to read again or share as PDF. ¦ உங்கள் சுருக்கங்கள்: மீண்டும் படிக்க அல்லது PDF-ஆகப் பகிர. ¦ I tuoi riepiloghi, da rileggere o condividere come PDF.
Time machine ¦ கால இயந்திரம் ¦ Macchina del tempo
What worked at an earlier moment? ¦ முந்தைய நேரத்தில் எது இயங்கியது? ¦ Che cosa funzionava in un momento passato?
Move back in time to see what worked at that moment. ¦ அந்த நேரத்தில் எது இயங்கியது என்று பார்க்கப் பின்னோக்கிச் செல்லவும். ¦ Torna indietro nel tempo per vedere che cosa funzionava in quel momento.
Now ¦ இப்போது ¦ Adesso
No open incident at that moment ¦ அந்த நேரத்தில் திறந்த சிக்கல் இல்லை ¦ Nessun problema aperto in quel momento
Open at that moment ¦ அந்த நேரத்தில் திறந்திருந்தவை ¦ Aperti in quel momento
Shared with others ¦ பிற தளங்களுடன் பகிரப்பட்டது ¦ Condiviso con altri
The name stays hidden ¦ பெயர் மறைவாகவே இருக்கும் ¦ Il nome resta nascosto
Edit project ¦ திட்டத்தைத் திருத்து ¦ Modifica progetto
Title, such as Digital menu ¦ தலைப்பு, எ.கா. டிஜிட்டல் மெனு ¦ Titolo, per esempio Menù digitale
Customer (stays on this phone) ¦ வாடிக்கையாளர் (இந்தத் தொலைபேசியிலேயே இருக்கும்) ¦ Cliente (resta su questo telefono)
The customer allowed me to use their name ¦ வாடிக்கையாளர் தம் பெயரைப் பயன்படுத்த அனுமதித்தார் ¦ Il cliente mi ha permesso di usare il suo nome
Shown instead, such as A restaurant in Bari ¦ பதிலாகக் காட்டப்படுவது, எ.கா. பாரியில் ஓர் உணவகம் ¦ Mostrato al suo posto, per esempio Un ristorante a Bari
Print measured uptime and speed of ¦ அளவிட்ட இயக்க நேரத்தையும் வேகத்தையும் அச்சிடு: ¦ Stampa disponibilità e velocità misurate di
Add the features of this software first. Without them the slides stay general. ¦ முதலில் இந்த மென்பொருளின் வசதிகளைச் சேர்க்கவும். இல்லையெனில் ஸ்லைடுகள் பொதுவாகவே இருக்கும். ¦ Aggiungi prima le funzioni di questo software. Senza di esse le slide restano generiche.
Show finished projects ¦ முடிந்த திட்டங்களைக் காட்டு ¦ Mostra i progetti finiti
Minimum records ¦ குறைந்தபட்சப் பதிவுகள் ¦ Numero minimo di elementi
Older entries are deleted now, and again whenever they pass this age. This cannot be undone. ¦ பழைய பதிவுகள் இப்போதும், இந்த வயதைக் கடக்கும் போதும் நீக்கப்படும். இதை மீட்க முடியாது. ¦ Le voci più vecchie vengono eliminate ora e ogni volta che superano questa età. Non si può annullare.
Write, look at the preview, approve. Only then can a post be sent, at the time you chose. ¦ எழுதி, முன்னோட்டம் பார்த்து, அனுமதிக்கவும். அதன் பிறகே, நீங்கள் தேர்ந்தெடுத்த நேரத்தில் பதிவு அனுப்பப்படும். ¦ Scrivi, guarda l'anteprima, approva. Solo allora un post può partire, all'ora che hai scelto.
Planned posts need your cloud backend. Without it you can share each text from a campaign by hand. ¦ திட்டமிட்ட பதிவுகளுக்கு உங்கள் மேகச் சேவையகம் தேவை. அது இல்லாமலும் பிரச்சார உரைகளைக் கையால் பகிரலாம். ¦ I post pianificati richiedono il tuo backend cloud. Senza, puoi condividere a mano ogni testo di una campagna.
Publishing is switched off on your backend. You can prepare and approve posts, but nothing is sent. ¦ உங்கள் சேவையகத்தில் வெளியீடு அணைந்துள்ளது. பதிவுகளைத் தயாரித்து அனுமதிக்கலாம், ஆனால் எதுவும் அனுப்பப்படாது. ¦ La pubblicazione è disattivata sul tuo backend. Puoi preparare e approvare i post, ma non viene inviato nulla.
Accounts ¦ கணக்குகள் ¦ Account
No account is connected. ¦ எந்தக் கணக்கும் இணைக்கப்படவில்லை. ¦ Nessun account collegato.
A grey network needs your own free developer app on the backend first. The steps are in docs/SOCIAL_SETUP.md. ¦ சாம்பல் நிற வலைப்பின்னலுக்கு முதலில் சேவையகத்தில் உங்கள் சொந்த இலவச developer app தேவை. படிகள் docs/SOCIAL_SETUP.md-இல் உள்ளன. ¦ Una rete in grigio richiede prima la tua app sviluppatore gratuita sul backend. I passaggi sono in docs/SOCIAL_SETUP.md.
Write a post ¦ பதிவு எழுது ¦ Scrivi un post
Update numbers ¦ எண்களைப் புதுப்பி ¦ Aggiorna i numeri
Stop this post ¦ இந்தப் பதிவை நிறுத்து ¦ Ferma questo post
Share by hand ¦ கையால் பகிர் ¦ Condividi a mano
I posted it myself ¦ நானே பதிவிட்டேன் ¦ L'ho pubblicato io
Approve this post? ¦ இந்தப் பதிவை அனுமதிக்கவா? ¦ Approvare questo post?
The picture could not be loaded. Do not approve before you see it. ¦ படத்தை ஏற்ற முடியவில்லை. அதைப் பார்க்கும் முன் அனுமதிக்க வேண்டாம். ¦ Impossibile caricare l'immagine. Non approvare prima di averla vista.
New post ¦ புதிய பதிவு ¦ Nuovo post
Edit post ¦ பதிவைத் திருத்து ¦ Modifica post
Text of the post ¦ பதிவின் உரை ¦ Testo del post
No account is connected yet. You can still save the draft and share it by hand. ¦ இன்னும் கணக்கு இணைக்கப்படவில்லை. வரைவைச் சேமித்துக் கையால் பகிரலாம். ¦ Nessun account è ancora collegato. Puoi comunque salvare la bozza e condividerla a mano.
Change day ¦ நாளை மாற்று ¦ Cambia giorno
Change time ¦ நேரத்தை மாற்று ¦ Cambia ora
Add a picture ¦ ஒரு படம் சேர் ¦ Aggiungi un'immagine
Change picture ¦ படத்தை மாற்று ¦ Cambia immagine
The saved picture stays. ¦ சேமித்த படம் அப்படியே இருக்கும். ¦ L'immagine salvata resta.
The backend looks every 15 minutes, so a post can go out up to 15 minutes later. ¦ சேவையகம் 15 நிமிடங்களுக்கு ஒருமுறை பார்க்கும், அதனால் பதிவு 15 நிமிடம் வரை தாமதமாகலாம். ¦ Il backend controlla ogni 15 minuti, quindi un post può partire fino a 15 minuti dopo.
Save draft ¦ வரைவைச் சேமி ¦ Salva bozza
Measure now ¦ இப்போது அளவிடு ¦ Misura ora
Load time ¦ ஏற்ற நேரம் ¦ Tempo di caricamento
Google opens the page on its own servers and rates it. The address of the page is sent to Google. Free. ¦ Google தன் சேவையகங்களில் பக்கத்தைத் திறந்து மதிப்பிடும். பக்கத்தின் முகவரி Google-க்கு அனுப்பப்படும். இலவசம். ¦ Google apre la pagina sui suoi server e la valuta. L'indirizzo della pagina viene inviato a Google. Gratis.
Computer ¦ கணினி ¦ Computer
Google is testing… ¦ Google சோதிக்கிறது… ¦ Google sta eseguendo il test…
Ask Google ¦ Google-இடம் கேள் ¦ Chiedi a Google
Google key (saved) ¦ Google சாவி (சேமிக்கப்பட்டது) ¦ Chiave Google (salvata)
Google key (optional, free) ¦ Google சாவி (விருப்பம், இலவசம்) ¦ Chiave Google (facoltativa, gratuita)
Save key ¦ சாவியைச் சேமி ¦ Salva chiave
Remove key ¦ சாவியை அகற்று ¦ Rimuovi chiave
Edit test ¦ சோதனையைத் திருத்து ¦ Modifica test
Open the provider's page, then enter what it shows. Site Pulse warns at 50, 75, 90 and 100%. It never buys or changes a plan. ¦ சேவையின் பக்கத்தைத் திறந்து அது காட்டுவதை உள்ளிடவும். Site Pulse 50, 75, 90, 100%-இல் எச்சரிக்கும். அது ஒருபோதும் திட்டம் வாங்கவோ மாற்றவோ செய்யாது. ¦ Apri la pagina del fornitore e inserisci ciò che mostra. Site Pulse avvisa al 50, 75, 90 e 100%. Non compra e non cambia mai un piano.
Neon's limit was looked up on 28 December 2026. Enter the other limits from your own account pages. ¦ Neon-இன் வரம்பு 28 டிசம்பர் 2026 அன்று பார்க்கப்பட்டது. மற்ற வரம்புகளை உங்கள் கணக்குப் பக்கங்களிலிருந்து உள்ளிடவும். ¦ Il limite di Neon è stato verificato il 28 dicembre 2026. Inserisci gli altri limiti dalle pagine dei tuoi account.
Import a CSV export from your shop, ERP or restaurant system. It needs a date and an amount column; a product column is optional. The file stays on this phone, and only totals are saved, never customer names. ¦ உங்கள் கடை, ERP அல்லது உணவக அமைப்பிலிருந்து CSV கோப்பை இறக்குமதி செய்யவும். தேதி, தொகை நெடுவரிசைகள் தேவை; பொருள் நெடுவரிசை விருப்பம். கோப்பு இந்தத் தொலைபேசியிலேயே இருக்கும், மொத்தங்கள் மட்டுமே சேமிக்கப்படும், வாடிக்கையாளர் பெயர்கள் அல்ல. ¦ Importa un CSV dal tuo negozio, ERP o sistema del ristorante. Servono una colonna data e una importo; quella del prodotto è facoltativa. Il file resta su questo telefono e si salvano solo i totali, mai i nomi dei clienti.
If your shop, ERP or restaurant system offers a sales export at a web address, Site Pulse can read it once a day. It accepts CSV, or JSON as a list. It only reads. ¦ உங்கள் அமைப்பு ஒரு வலை முகவரியில் விற்பனை ஏற்றுமதியை வழங்கினால், Site Pulse நாளுக்கு ஒருமுறை அதைப் படிக்கும். CSV அல்லது JSON பட்டியலை ஏற்கும். படிக்க மட்டுமே செய்யும். ¦ Se il tuo sistema offre un export delle vendite a un indirizzo web, Site Pulse può leggerlo una volta al giorno. Accetta CSV o JSON come lista. Legge soltanto.
Eagle Distribution ¦ Eagle Distribution செயலி ¦ Eagle Distribution
Reads orders, invoices and stock of your distribution app once a day. It only reads. Names of shops are never stored. ¦ உங்கள் விநியோகச் செயலியின் ஆர்டர்கள், பில்கள், கையிருப்பை நாளுக்கு ஒருமுறை படிக்கும். படிக்க மட்டுமே செய்யும். கடைகளின் பெயர்கள் ஒருபோதும் சேமிக்கப்படாது. ¦ Legge ordini, fatture e magazzino della tua app di distribuzione una volta al giorno. Legge soltanto. I nomi dei negozi non vengono mai salvati.
Address of the dashboard ¦ டாஷ்போர்டின் முகவரி ¦ Indirizzo della dashboard
The password is used once to sign in and is not stored. ¦ கடவுச்சொல் உள்நுழைய ஒருமுறை மட்டுமே பயன்படும், சேமிக்கப்படாது. ¦ La password serve una sola volta per accedere e non viene salvata.
Read the numbers now ¦ எண்களை இப்போது படி ¦ Leggi ora i numeri
Your database is open: strangers can read it. Finish the steps in SECURITY_SETUP.md. ¦ உங்கள் தரவுத்தளம் திறந்துள்ளது: அந்நியர்கள் அதைப் படிக்கலாம். SECURITY_SETUP.md-இல் உள்ள படிகளை முடிக்கவும். ¦ Il tuo database è aperto: degli estranei possono leggerlo. Completa i passaggi in SECURITY_SETUP.md.
Open invoices ¦ செலுத்தப்படாத பில்கள் ¦ Fatture aperte
A CSV file with the columns Amount and Due date, and optionally Paid. ¦ Amount, Due date நெடுவரிசைகளும், விருப்பமாக Paid-உம் கொண்ட CSV கோப்பு. ¦ Un file CSV con le colonne Amount e Due date, e se vuoi Paid.
Import invoices ¦ பில்களை இறக்குமதி செய் ¦ Importa fatture
Stock ¦ கையிருப்பு ¦ Magazzino
A CSV file with the columns Item and Quantity, and optionally Minimum. ¦ Item, Quantity நெடுவரிசைகளும், விருப்பமாக Minimum-உம் கொண்ட CSV கோப்பு. ¦ Un file CSV con le colonne Item e Quantity, e se vuoi Minimum.
Import stock ¦ கையிருப்பை இறக்குமதி செய் ¦ Importa magazzino
Counts businesses in a city, and how many of them list a website. Free, from OpenStreetMap. Only the city and the trade are sent. ¦ ஒரு நகரத்தில் உள்ள வணிகங்களையும், அவற்றில் எத்தனை வலைத்தளம் காட்டுகின்றன என்பதையும் எண்ணும். இலவசம், OpenStreetMap-இலிருந்து. நகரமும் தொழிலும் மட்டுமே அனுப்பப்படும். ¦ Conta le attività di una città e quante indicano un sito web. Gratis, da OpenStreetMap. Vengono inviati solo la città e il settore.
Count ¦ எண்ணு ¦ Conta
Key ¦ சாவி ¦ Chiave
Key (leave empty to keep the saved one) ¦ சாவி (சேமித்ததை வைத்திருக்கக் காலியாக விடவும்) ¦ Chiave (lascia vuoto per tenere quella salvata)
Choose a provider with a free plan. Costs, if any, are between you and the provider. The key is encrypted on this phone and is not part of a backup. ¦ இலவசத் திட்டம் உள்ள சேவையைத் தேர்ந்தெடுக்கவும். செலவு இருந்தால் அது உங்களுக்கும் சேவைக்கும் இடையிலானது. சாவி இந்தத் தொலைபேசியில் குறியாக்கம் செய்யப்படும், காப்புப்பிரதியில் சேராது. ¦ Scegli un fornitore con un piano gratuito. Eventuali costi sono tra te e il fornitore. La chiave è cifrata su questo telefono e non fa parte del backup.
Visual inspections run through your cloud backend, so that the inspector's password is never stored on this phone. Connect the backend first. ¦ தோற்றச் சோதனைகள் உங்கள் மேகச் சேவையகம் வழியாக இயங்கும், அதனால் சோதனைக் கருவியின் கடவுச்சொல் இந்தத் தொலைபேசியில் சேமிக்கப்படாது. முதலில் சேவையகத்தை இணைக்கவும். ¦ I controlli visivi passano dal tuo backend cloud, così la password dell'ispettore non viene mai salvata su questo telefono. Prima collega il backend.
Inspect now ¦ இப்போது சோதி ¦ Controlla ora l'aspetto
No inspections yet ¦ இன்னும் சோதனைகள் இல்லை ¦ Ancora nessun controllo
Inspection history ¦ சோதனை வரலாறு ¦ Cronologia dei controlli
No image is available. The inspector server returned only a hash. It needs the update described in visual-inspector/README.md. ¦ படம் இல்லை. சோதனைச் சேவையகம் குறியீட்டை மட்டுமே தந்தது. visual-inspector/README.md-இல் உள்ள புதுப்பிப்பு தேவை. ¦ Nessuna immagine disponibile. Il server ha restituito solo un hash. Serve l'aggiornamento descritto in visual-inspector/README.md.
Later inspections are compared with the approved screenshot. ¦ அடுத்த சோதனைகள் அனுமதித்த திரைப்பிடிப்புடன் ஒப்பிடப்படும். ¦ I controlli successivi vengono confrontati con lo screenshot approvato.
"""

    val lines: List<Triple<String, String, String>> = (CLOUD + SITES + BUSINESS + OFFICE + PLAN).lines().filter { it.isNotBlank() }.map { line ->
        val parts = line.split(" ¦ ")
        check(parts.size == 3) { "Not three parts: $line" }
        Triple(parts[0].trim(), parts[1].trim(), parts[2].trim())
    }

    /** Titles and texts of notifications. The website's name stays as it is. */
    val alerts: List<Triple<String, String, String>> = listOf(
        Triple(" is working again", " மீண்டும் இயங்குகிறது", " funziona di nuovo"),
        Triple(" looks broken", " பழுதாகத் தெரிகிறது", " sembra avere un problema"),
        Triple(": problem after an update", ": புதுப்பிப்புக்குப் பின் சிக்கல்", ": problema dopo un aggiornamento"),
        Triple(": Website unavailable", ": தளம் கிடைக்கவில்லை", ": sito non disponibile"),
        Triple(": Restaurant menu unavailable", ": உணவக மெனு கிடைக்கவில்லை", ": menù del ristorante non disponibile"),
        Triple(": Restaurant settings unavailable", ": உணவக அமைப்புகள் கிடைக்கவில்லை", ": impostazioni del ristorante non disponibili"),
        Triple("Recovery verified by two passing checks.", "இரண்டு வெற்றிகரமான சோதனைகளால் உறுதியானது.", "Confermato da due controlli riusciti."),
        Triple("Verified by two passing checks.", "இரண்டு வெற்றிகரமான சோதனைகளால் உறுதியானது.", "Confermato da due controlli riusciti."),
        Triple("Site Pulse backend test", "Site Pulse சேவையகச் சோதனை", "Test del backend Site Pulse"),
        Triple("Site Pulse test", "Site Pulse சோதனை", "Test di Site Pulse"),
        Triple("Notifications work on this phone.", "இந்தத் தொலைபேசியில் அறிவிப்புகள் இயங்குகின்றன.", "Le notifiche funzionano su questo telefono."),
        Triple("Cloud backend does not answer", "மேகச் சேவையகம் பதிலளிக்கவில்லை", "Il backend cloud non risponde"),
        Triple("Your website briefing", "உங்கள் தளங்களின் சுருக்கம்", "Il riepilogo dei tuoi siti"),
    )
}
