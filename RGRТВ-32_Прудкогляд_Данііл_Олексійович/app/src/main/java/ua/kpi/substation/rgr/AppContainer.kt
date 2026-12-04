package ua.kpi.substation.rgr

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import ua.kpi.substation.rgr.data.local.SubstationDatabase
import ua.kpi.substation.rgr.data.remote.MockScadaInterceptor
import ua.kpi.substation.rgr.data.remote.ScadaApi
import ua.kpi.substation.rgr.data.repo.DefaultSubstationRepository
import ua.kpi.substation.rgr.data.repo.SubstationRepository

/** Ручне впровадження залежностей (Service Locator): один репозиторій на весь застосунок. */
class AppContainer(context: Context) {
    private val database = SubstationDatabase.create(context)
    private val api = ScadaApi.create(MockScadaInterceptor())
    val repository: SubstationRepository = DefaultSubstationRepository(
        api, database.measurementDao(), database.eventDao(), database.settingsDao()
    )
    /** Область життя збігається з процесом: опитування SCADA не зупиняється при поворотах екрана. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}

class SubstationApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.repository.start(container.appScope)
    }
}
