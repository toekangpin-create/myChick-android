package id.mychick.app

import android.app.Application
import id.mychick.app.data.HmiRepository
import id.mychick.app.data.SettingsStore

class MyChickApplication : Application() {
    lateinit var repository: HmiRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = HmiRepository(applicationContext, SettingsStore(applicationContext))
        repository.start()
    }
}
