package com.coremax.app

import android.app.Application
import android.content.Context
import com.coremax.core.database.ChangeJournal
import com.coremax.core.database.CoreMaxDatabase

class CoreMaxApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/**
 * Injeção de dependências manual.
 * Mantém o grafo simples e sem geração de código enquanto há poucos serviços;
 * pode migrar para Hilt quando os módulos de engine e vendor entrarem.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: CoreMaxDatabase by lazy { CoreMaxDatabase.build(appContext) }
    val journal: ChangeJournal by lazy { ChangeJournal(database.changeRecordDao()) }
}
