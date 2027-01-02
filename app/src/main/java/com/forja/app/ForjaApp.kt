package com.forja.app

import android.app.Application
import com.forja.app.crash.CrashReporter
import com.forja.app.data.ForjaDatabase
import com.forja.app.data.ForjaRepository
import com.forja.app.data.Settings
import com.forja.app.work.DailyWorker
import kotlinx.coroutines.launch

open class ForjaApp : Application() {
    lateinit var repo: ForjaRepository
        private set
    lateinit var social: com.forja.app.data.SocialRepository
        private set
    lateinit var backup: com.forja.app.backup.GoogleBackup
        private set
    /** La conversación con Pudo, mientras la app siga abierta. */
    internal val chat by lazy { com.forja.app.ui.screens.ChatState() }
    val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        repo = ForjaRepository(this, ForjaDatabase.create(this), Settings(this))
        social = com.forja.app.data.SocialRepository(this, repo)
        backup = com.forja.app.backup.GoogleBackup(this, repo, social)
        AppColors.boot(this, appScope)
        repo.onChanged = { social.pushSoon(appScope); backup.backupSoon(appScope); appScope.launch { runCatching { com.forja.app.work.Reminders.schedule(this@ForjaApp) } } }
        if (com.forja.app.data.SocialApi.enabled) com.forja.app.data.SocialRepository.schedule(this)
        DailyWorker.schedule(this)
        appScope.launch { runCatching { com.forja.app.work.Reminders.schedule(this@ForjaApp) } }
        Store.start(this)
    }
}
