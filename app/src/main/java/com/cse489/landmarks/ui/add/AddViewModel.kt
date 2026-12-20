package com.cse489.landmarks.ui.add

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cse489.landmarks.LandmarkApp
import com.cse489.landmarks.data.local.LandmarkEntity
import com.cse489.landmarks.util.ImageUtils
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class AddViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = (app as LandmarkApp).repository

    sealed class Event {
        data class Created(val id: String, val lat: Double, val lon: Double) : Event()
        data class Error(val error: Throwable) : Event()
    }

    /** Compressed JPEG ready to upload (kept here so it survives rotation). */
    val imageFile = MutableStateFlow<File?>(null)
    val submitting = MutableStateFlow(false)
    val processingImage = MutableStateFlow(false)

    private val _events = Channel<Event>(Channel.BUFFERED)
    val events: Flow<Event> = _events.receiveAsFlow()

    val deleted: StateFlow<List<LandmarkEntity>> =
        repo.deletedLandmarks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Set once we auto-filled the GPS position, so we don't overwrite the user's edits. */
    var autoLocationDone = false

    fun setImage(uri: Uri) {
        viewModelScope.launch {
            processingImage.value = true
            try {
                imageFile.value = ImageUtils.prepareForUpload(getApplication<Application>(), uri)
            } catch (e: Exception) {
                _events.trySend(Event.Error(e))
            } finally {
                processingImage.value = false
            }
        }
    }

    fun clearImage() { imageFile.value = null }

    fun submit(title: String, lat: Double, lon: Double) {
        if (submitting.value) return
        viewModelScope.launch {
            submitting.value = true
            repo.createLandmark(title, lat, lon, imageFile.value)
                .onSuccess {
                    imageFile.value = null
                    _events.trySend(Event.Created(it, lat, lon))
                }
                .onFailure { _events.trySend(Event.Error(it)) }
            submitting.value = false
        }
    }
}
