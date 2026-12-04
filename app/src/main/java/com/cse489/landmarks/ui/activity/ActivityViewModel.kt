package com.cse489.landmarks.ui.activity

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cse489.landmarks.LandmarkApp
import com.cse489.landmarks.data.local.VisitEntity
import com.cse489.landmarks.work.SyncScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ActivityViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = (app as LandmarkApp).repository

    val visits: StateFlow<List<VisitEntity>> =
        repo.recentVisits.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val outstanding: StateFlow<Int> =
        repo.outstandingVisits.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun syncNow() = SyncScheduler.enqueue(getApplication<Application>())

    fun retry(visit: VisitEntity) {
        viewModelScope.launch { repo.retryVisit(visit.localId) }
    }
}
