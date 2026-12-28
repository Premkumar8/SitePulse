package `in`.karthik.sitepulse.data

/** English ¦ Tamil ¦ Italian, one text per line. */
internal object MoreWords {
    private const val CLOUD = """
Reads your providers through the backend. It cannot change, buy or delete anything there. ¦ சேவையகம் வழியாக உங்கள் சேவைகளைப் படிக்கும். அங்கே எதையும் மாற்றவோ, வாங்கவோ, நீக்கவோ முடியாது. ¦ Legge i tuoi fornitori tramite il backend. Non può modificare, comprare o eliminare nulla.
Connect the backend ¦ சேவையகத்தை இணை ¦ Collega il backend
Checks after an update ¦ புதுப்பிப்புக்குப் பின் சோதனைகள் ¦ Controlli dopo un aggiornamento
Choose the Vercel project of a website. After each new version the backend checks the website, and warns you if it became broken or much slower. It never goes back to an older version by itself. ¦ தளத்தின் Vercel திட்டத்தைத் தேர்ந்தெடுக்கவும். ஒவ்வொரு புதிய பதிப்புக்குப் பிறகும் சேவையகம் தளத்தைச் சரிபார்த்து, பழுதானாலோ மிக மெதுவானாலோ எச்சரிக்கும். தானாகப் பழைய பதிப்புக்குத் திரும்பாது. ¦ Scegli il progetto Vercel di un sito. Dopo ogni nuova versione il backend controlla il sito e ti avvisa se si è rotto o è molto più lento. Non torna mai da solo a una versione precedente.
Vercel project name or ID (empty turns it off) ¦ Vercel திட்டப் பெயர் அல்லது ID (காலியாக இருந்தால் அணைந்திருக்கும்) ¦ Nome o ID del progetto Vercel (vuoto = disattivato)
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
Contains websites, checks, results, incidents, leads, quotations, campaigns and settings. ¦ தளங்கள், சோதனைகள், முடிவுகள், சிக்கல்கள், விசாரணைகள், விலைப்பட்டியல்கள், பிரச்சாரங்கள், அமைப்புகள் இதில் உள்ளன. ¦ Contiene siti, controlli, risultati, problemi, contatti, preventivi, campagne e impostazioni.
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
Break the menu ¦ மெனுவைப் பழுதாக்கு ¦ Rompi il menù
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
Applies to resolved incidents, alerts and agent activity. Leads, quotations and campaigns are never deleted. ¦ தீர்ந்த சிக்கல்கள், அறிவிப்புகள், உதவியாளர் செயல்களுக்குப் பொருந்தும். விசாரணைகள், விலைப்பட்டியல்கள், பிரச்சாரங்கள் ஒருபோதும் நீக்கப்படாது. ¦ Vale per problemi risolti, avvisi e attività degli agenti. Contatti, preventivi e campagne non vengono mai eliminati.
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
Screenshot ¦ திரைப்படம் ¦ Screenshot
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
Quotations ¦ விலைப்பட்டியல்கள் ¦ Preventivi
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
Write quotation ¦ விலைப்பட்டியல் எழுது ¦ Scrivi preventivo
Call ¦ அழை ¦ Chiama
Plan demo ¦ விளக்கம் திட்டமிடு ¦ Pianifica demo
History ¦ வரலாறு ¦ Cronologia
Delete lead ¦ விசாரணையை நீக்கு ¦ Elimina contatto
Leads are stored only on this phone. ¦ விசாரணைகள் இந்தத் தொலைபேசியில் மட்டுமே உள்ளன. ¦ I contatti sono salvati solo su questo telefono.
The lead, its notes and its quotations are removed. This cannot be undone. ¦ விசாரணையும் அதன் குறிப்புகளும் விலைப்பட்டியல்களும் அகற்றப்படும். திரும்பப் பெற முடியாது. ¦ Il contatto, le note e i preventivi vengono rimossi. Non si può annullare.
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
Add your business name and phone number first. They appear on posts, ads and quotations. ¦ முதலில் வணிகப் பெயரையும் தொலைபேசி எண்ணையும் சேர்க்கவும். அவை பதிவுகள், விளம்பரங்கள், விலைப்பட்டியல்களில் வரும். ¦ Aggiungi prima nome e telefono dell'attività. Compaiono su post, annunci e preventivi.
Posters, stories and banners from 15 templates. Works offline and is free. ¦ 15 வார்ப்புருக்களில் சுவரொட்டிகள், ஸ்டோரிகள், பேனர்கள். இணையம் இல்லாமலும் இலவசமாகவும் இயங்கும். ¦ Locandine, storie e banner da 15 modelli. Funziona offline ed è gratis.
What you could sell next with the software you already have. ¦ உங்களிடம் உள்ள மென்பொருளால் அடுத்து எதை விற்கலாம். ¦ Che cosa potresti vendere con il software che hai già.
In your software list ¦ உங்கள் மென்பொருள் பட்டியலில் உள்ளது ¦ Nel tuo elenco software
Add to my software ¦ என் மென்பொருளில் சேர் ¦ Aggiungi al mio software
Who buys it ¦ யார் வாங்குவார்கள் ¦ Chi lo compra
Which problem does it solve? ¦ எந்தச் சிக்கலைத் தீர்க்கிறது? ¦ Quale problema risolve?
Features that work today, one per line ¦ இன்று இயங்கும் அம்சங்கள், வரிக்கு ஒன்று ¦ Funzioni che oggi funzionano, una per riga
Campaigns repeat these as facts. Do not name a client or show a client's brand without permission. ¦ பிரச்சாரங்கள் இவற்றை உண்மைகளாகச் சொல்லும். அனுமதியின்றி வாடிக்கையாளர் பெயரையோ சின்னத்தையோ குறிப்பிட வேண்டாம். ¦ Le campagne le ripetono come fatti. Non nominare un cliente o mostrarne il marchio senza permesso.
Planned features, one per line ¦ திட்டமிட்ட அம்சங்கள், வரிக்கு ஒன்று ¦ Funzioni previste, una per riga
Only a list for you. Move a line up when it works. ¦ உங்களுக்கான பட்டியல் மட்டும். இயங்கத் தொடங்கியதும் வரியை மேலே நகர்த்தவும். ¦ Solo un elenco per te. Sposta su una riga quando funziona.
Web page for customers (optional) ¦ வாடிக்கையாளருக்கான பக்கம் (விருப்பம்) ¦ Pagina web per i clienti (facoltativa)
Remove from the catalogue ¦ பட்டியலிலிருந்து அகற்று ¦ Rimuovi dal catalogo
My business ¦ என் வணிகம் ¦ La mia attività
Slogan ¦ முழக்கம் ¦ Slogan
Phone with country code, such as +39 ¦ நாட்டுக் குறியீட்டுடன் தொலைபேசி, எ.கா. +91 ¦ Telefono con prefisso, ad esempio +39
Website ¦ இணையதளம் ¦ Sito web
Address ¦ முகவரி ¦ Indirizzo
Tax number on quotations (optional) ¦ விலைப்பட்டியலில் வரி எண் (விருப்பம்) ¦ Partita IVA sui preventivi (facoltativa)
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
Choose before ¦ முந்தைய படம் ¦ Scegli il prima
Choose after ¦ பிந்தைய படம் ¦ Scegli il dopo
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
Get the numbers from the backend ¦ சேவையகத்திலிருந்து எண்களைப் பெறு ¦ Prendi i numeri dal backend
Connect your system ¦ உங்கள் அமைப்பை இணை ¦ Collega il tuo sistema
Key (optional) ¦ சாவி (விருப்பம்) ¦ Chiave (facoltativa)
Get sales now ¦ விற்பனையை இப்போது பெறு ¦ Prendi le vendite ora
Remove the connection ¦ இணைப்பை அகற்று ¦ Rimuovi il collegamento
"""

    val lines: List<Triple<String, String, String>> = (CLOUD + SITES + BUSINESS).lines().filter { it.isNotBlank() }.map { line ->
        val parts = line.split(" ¦ ")
        check(parts.size == 3) { "Not three parts: $line" }
        Triple(parts[0].trim(), parts[1].trim(), parts[2].trim())
    }

    /** Titles and texts of notifications. The website's name stays as it is. */
    val alerts: List<Triple<String, String, String>> = listOf(
        Triple(" is working again", " மீண்டும் இயங்குகிறது", " funziona di nuovo"),
        Triple(" looks broken", " பழுதாகத் தெரிகிறது", " sembra rotto"),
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
