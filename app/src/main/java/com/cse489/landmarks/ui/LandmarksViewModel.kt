package com.cse489.landmarks.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cse489.landmarks.LandmarkApp
import com.cse489.landmarks.data.local.LandmarkEntity
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Shared (activity-scoped) by the Map and Landmarks tabs. */
class LandmarksViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = (app as LandmarkApp).repository

    /** Cached landmarks from Room — available offline. */
    val landmarks: StateFlow<List<LandmarkEntity>> =
        repo.activeLandmarks.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** List tab search text, matched against the title. Blank = show everything. */
    val searchQuery = MutableStateFlow("")

    val sortDescending = MutableStateFlow(true)
    /** null = no minimum. Scores can be negative, so 0 is not a safe "show everything" default. */
    val minScore = MutableStateFlow<Double?>(null)

    /** (lat, lon) the map should move to, e.g. a landmark that was just added. Cleared by the map. */
    val mapFocus = MutableStateFlow<Pair<Double, Double>?>(null)

    /** List tab: filtered by title search and minimum score, sorted by score. */
    val visibleLandmarks: StateFlow<List<LandmarkEntity>> =
        combine(landmarks, sortDescending, minScore, searchQuery) { list, desc, min, query ->
            val text = query.trim()
            val filtered = list.filter {
                (min == null || it.score >= min) && it.title.contains(text, ignoreCase = true)
            }
            if (desc) filtered.sortedByDescending { it.score } else filtered.sortedBy { it.score }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    // Channel (not SharedFlow) so an error from the first load is kept until the UI collects it.
    private val _errors = Channel<Throwable>(Channel.BUFFERED)
    val errors: Flow<Throwable> = _errors.receiveAsFlow()

    init { refresh() }

    fun refresh() {
        if (_refreshing.value) return
        viewModelScope.launch {
            _refreshing.value = true
            repo.refreshLandmarks().onFailure { _errors.trySend(it) }
            _refreshing.value = false
        }
    }
}
