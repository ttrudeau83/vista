package dev.drewett.vista.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.drewett.vista.data.immich.ImmichReachability
import dev.drewett.vista.data.immich.ImmichRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/** [offlineHost] is set when photos are configured but the server cannot be reached. */
data class ImmichBackgroundState(val file: File? = null, val fit: Boolean = false, val offlineHost: String? = null)

/** Photo work is independent of app discovery and never triggered by card focus. */
class ImmichBackgroundViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = ImmichRepository.get(app)
    private val _photo = MutableStateFlow(ImmichBackgroundState())
    val photo: StateFlow<ImmichBackgroundState> =
        combine(_photo, repository.config, ImmichReachability.unreachableHost) { state, config, host ->
            state.copy(offlineHost = host.takeIf { config.configured && config.albumId != null })
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ImmichBackgroundState())

    init {
        viewModelScope.launch {
            combine(repository.config, repository.currentPhoto, repository.photoRevision) { config, current, _ -> config to current }
                .collectLatest { (config, current) ->
                    _photo.value = ImmichBackgroundState(current?.cachedFile, config.fit)
                    if (config.loading || !config.configured || config.albumId == null) return@collectLatest
                    if (current?.cachedFile != null) return@collectLatest
                    // Keep trying while nothing is cached, so photos appear once the server is back.
                    while (isActive) {
                        try {
                            val file = repository.photo()
                            _photo.value = ImmichBackgroundState(file, config.fit)
                            if (file != null) return@collectLatest
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // Keep upstream artwork usable when the photo integration is unavailable.
                        }
                        delay(30_000)
                    }
                }
        }
    }
}
