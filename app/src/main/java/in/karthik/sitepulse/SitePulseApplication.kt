package `in`.karthik.sitepulse

import android.app.Application
import `in`.karthik.sitepulse.work.Push

class SitePulseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // A push message can start the app without its screen.
        Push.start(this)
    }
}
