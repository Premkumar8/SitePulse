package `in`.karthik.sitepulse.work

import android.content.Context
import `in`.karthik.sitepulse.data.DomainNames
import `in`.karthik.sitepulse.data.OkHttpProbe
import `in`.karthik.sitepulse.data.PrefsKeyValueStore
import `in`.karthik.sitepulse.data.RdapClient
import `in`.karthik.sitepulse.data.RenewalStore
import `in`.karthik.sitepulse.data.SiteStore

/** Looks at domain and certificate dates during background checks and reminds the user in time. */
object RenewalCheck {
    fun run(context: Context, store: SiteStore) {
        val renewals = RenewalStore(PrefsKeyValueStore(context, "renewals"))
        val now = System.currentTimeMillis()
        val registry = RdapClient(OkHttpProbe())
        val sites = store.sites()
        sites.mapNotNull { DomainNames.registered(it.url) }.distinct().forEach { domain ->
            val record = renewals.refresh(domain, now, registry::expiry)
            record.expiresAt?.let { renewals.remind(domain, RenewalStore.DOMAIN, it, now) }?.let { Notifier.showRenewal(context, it) }
        }
        sites.forEach { site ->
            store.latestDoctorReport(site.url)?.certExpiresAt?.let { renewals.remind(site.name, RenewalStore.CERTIFICATE, it, now) }
                ?.let { Notifier.showRenewal(context, it) }
        }
    }
}
