package com.coremax.app

import android.app.Application
import android.content.Context
import com.coremax.core.database.ChangeJournal
import com.coremax.core.database.CoreMaxDatabase
import com.coremax.core.privileged.ShizukuShell
import com.coremax.engine.CoreMaxEngine

class CoreMaxApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.start()
    }
}

/**
 * Injeção de dependências manual.
 * Simples e sem geração de código; pode migrar para Hilt se o grafo crescer.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: CoreMaxDatabase by lazy { CoreMaxDatabase.build(appContext) }
    val journal: ChangeJournal by lazy { ChangeJournal(database.changeRecordDao()) }
    val shell: ShizukuShell by lazy { ShizukuShell(appContext) }
    val engine: CoreMaxEngine by lazy { CoreMaxEngine(appContext, shell, journal) }

    fun start() {
        shell.start()
        engine.start()
    }
}
