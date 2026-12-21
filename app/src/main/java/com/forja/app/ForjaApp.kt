package com.forja.app

import android.app.Application
import com.forja.app.crash.CrashReporter
import com.forja.app.data.ForjaDatabase
import com.forja.app.data.ForjaRepository
import com.forja.app.data.Settings
import com.forja.app.work.DailyWorker

class ForjaApp : Application() {
    lateinit var repo: ForjaRepository
        private set
    lateinit var social: com.forja.app.data.SocialRepository
        private set
    val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        repo = ForjaRepository(this, ForjaDatabase.create(this), Settings(this))
        social = com.forja.app.data.SocialRepository(this, repo)
        repo.onChanged = { social.pushSoon(appScope) }
        if (com.forja.app.data.SocialApi.enabled) com.forja.app.data.SocialRepository.schedule(this)
        DailyWorker.schedule(this)
        com.forja.app.update.Updater.schedule(this)
    }
}
