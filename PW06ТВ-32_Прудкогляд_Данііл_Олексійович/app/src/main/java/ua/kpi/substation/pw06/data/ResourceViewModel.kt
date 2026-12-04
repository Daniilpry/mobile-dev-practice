package ua.kpi.substation.pw06.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import ua.kpi.substation.pw06.logic.ResourceLogic
import ua.kpi.substation.pw06.logic.ResourceSnapshot

/** Стан екрана моніторингу: поточний знімок і короткі історії для графіків (до 40 точок). */
data class ResourceUi(
    val current: ResourceSnapshot? = null,
    val cpuHistory: List<Int> = emptyList(),
    val ramHistory: List<Int> = emptyList(),
)

class ResourceViewModel(app: Application) : AndroidViewModel(app) {
    private val monitor = ResourceMonitor(app)

    /**
     * Потік підписується лише поки екран видимий (WhileSubscribed): у фоні збір зупиняється,
     * економлячи батарею. runningFold накопичує історію для графіків.
     */
    val ui: StateFlow<ResourceUi> = monitor.snapshots(1000)
        .runningFold(ResourceUi()) { acc, s ->
            ResourceUi(
                current = s,
                cpuHistory = (acc.cpuHistory + s.cpuPercent).takeLast(40),
                ramHistory = (acc.ramHistory + ResourceLogic.percent(s.ramUsedBytes, s.ramTotalBytes)).takeLast(40),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ResourceUi())
}
