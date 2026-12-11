package cc.tngg.metube

import android.app.Application

class MeTubeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
    }
}
