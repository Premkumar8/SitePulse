package `in`.karthik.sitepulse.work

import android.content.Context
import `in`.karthik.sitepulse.data.Backup
import `in`.karthik.sitepulse.data.OfficeFiles
import `in`.karthik.sitepulse.data.OfficeJson
import `in`.karthik.sitepulse.data.OfficeRefused
import `in`.karthik.sitepulse.data.OfficeState
import `in`.karthik.sitepulse.data.OfficeStore
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.SecretKeyValueStore
import `in`.karthik.sitepulse.data.SealedStore
import `in`.karthik.sitepulse.data.VaultCrypto
import `in`.karthik.sitepulse.officina.Refused
import `in`.karthik.sitepulse.officina.Store
import `in`.karthik.sitepulse.officina.Workshop
import java.io.File

/** Where the business data lives on this phone. The key is in the phone's keystore and never leaves it. */
object OfficeVault {
    private fun prefs(context: Context) = PrefsKeyValueStore(context, Backup.OFFICE)
    private fun secret(context: Context) = SecretKeyValueStore(prefs(context))
    fun store(context: Context) = OfficeStore(secret(context))
    fun files(context: Context) = OfficeFiles(File(context.applicationContext.filesDir, "office"))
    private var sealed: SealedStore? = null

    /** Leads and quotations. Readable values of older versions are encrypted at the first use. */
    fun sales(context: Context): SealedStore = synchronized(this) { sealed ?: PrefsKeyValueStore(context, "sales").let { p -> SealedStore(p, p::dump, p::replaceAll) }.also { sealed = it } }
    fun used(context: Context): Boolean = prefs(context).dump().isNotEmpty()

    /** Everything for a backup. The business data is opened here, because the key of this phone is useless elsewhere. */
    fun stores(context: Context): Map<String, Map<String, String>> = Backup.STORES.associateWith { name ->
        when (name) {
            Backup.OFFICE -> secret(context).let { kv -> prefs(context).dump().keys.associateWith { kv.get(it)!! } }
            Backup.OFFICE_FILES -> files(context).dump()
            Backup.GARAGE -> try { Workshop.dump(context) } catch (e: Refused) { throw OfficeRefused(e.en) }
            "sales" -> sales(context).let { kv -> PrefsKeyValueStore(context, name).dump().keys.filter { it != SealedStore.MARK }.mapNotNull { k -> kv.get(k)?.let { k to it } }.toMap().also { if (kv.broken) throw OfficeRefused("The leads cannot be opened on this phone, so a backup would be incomplete.") } }
            else -> PrefsKeyValueStore(context, name).dump()
        }
    }

    /** [stores] was checked by [Backup.read]. A file without business data leaves the business data alone. [sure] accepts that newer documents are lost. */
    fun restore(context: Context, stores: Map<String, Map<String, String>>, sure: Boolean = false): Boolean {
        val business = stores[Backup.OFFICE]?.takeIf { it.isNotEmpty() }
        if (business != null && !sure) {
            fun numbers(s: OfficeState) = (s.invoices.filter { it.issued }.map { it.number } + s.payments.map { it.number }).toSet()
            val here = runCatching { numbers(store(context).state()) }.getOrDefault(emptySet())
            val lost = here - numbers(OfficeJson.read(business.getValue("state")))
            if (lost.isNotEmpty()) throw OfficeRefused("This phone has ${lost.size} issued documents that are not in the file, such as ${lost.sorted().last()}. Save a backup of them first. Tap Replace again to give them up.")
        }
        val plain = stores.filterKeys { it != Backup.OFFICE && it != Backup.OFFICE_FILES && it != Backup.GARAGE }.all { (name, values) ->
            PrefsKeyValueStore(context, name).replaceAll(if (name == "sales") values.mapValues { VaultCrypto.encrypt(it.value) } + (SealedStore.MARK to "1") else values)
        }
        synchronized(this) { sealed = null }
        if (business != null) files(context).replaceAll(stores[Backup.OFFICE_FILES].orEmpty())
        val office = business?.let { values -> prefs(context).replaceAll(values.mapValues { VaultCrypto.encrypt(it.value) }) } ?: true
        // Like the business data: a file without a garage leaves the garage alone.
        val garage = stores[Backup.GARAGE]?.get("data")?.let { runCatching { Workshop.restore(context, Store.read(it)) }.isSuccess } ?: true
        return plain && office && garage
    }

    /** Drafts of recurring bills and reminders. Issues nothing, sends nothing. */
    fun daily(context: Context) {
        if (!used(context)) return
        try {
            val store = store(context)
            store.runRecurring()
            Notifier.showOffice(context, store.takeReminders())
        } catch (e: OfficeRefused) { /* the page of the business shows the reason */ }
    }
}
