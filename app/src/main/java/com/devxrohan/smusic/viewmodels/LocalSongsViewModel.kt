package com.devxrohan.smusic.viewmodels

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.content.ContentUris
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.devxrohan.smusic.models.LocalSong
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

internal fun localAudioPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

internal fun Context.hasLocalAudioAccess(): Boolean =
    ContextCompat.checkSelfPermission(this, localAudioPermission()) == PackageManager.PERMISSION_GRANTED

@HiltViewModel
class LocalSongsViewModel @Inject constructor(
    application: Application
) : AndroidViewModel(application) {

    private val _songs = MutableStateFlow<List<LocalSong>>(emptyList())
    val songs: StateFlow<List<LocalSong>> = _songs.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filteredSongs = MutableStateFlow<List<LocalSong>>(emptyList())
    val filteredSongs: StateFlow<List<LocalSong>> = _filteredSongs.asStateFlow()

    private val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            loadSongs()
        }
    }

    private var observing = false
    private var loadJob: Job? = null

    fun setSongAccess(enabled: Boolean) {
        val context = getApplication<Application>()
        val allowed = enabled && context.hasLocalAudioAccess()
        if (!allowed) {
            loadJob?.cancel()
            if (observing) {
                context.contentResolver.unregisterContentObserver(contentObserver)
                observing = false
            }
            _songs.value = emptyList()
            _filteredSongs.value = emptyList()
            _isLoading.value = false
            return
        }
        if (!observing) {
            try {
                context.contentResolver.registerContentObserver(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, contentObserver,
                )
                observing = true
            } catch (_: SecurityException) {
                // The media permission may have been revoked after the check.
                return
            }
        }
        loadSongs()
    }

    fun loadSongs() {
        val context = getApplication<Application>()
        if (!observing || !context.hasLocalAudioAccess()) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch(Dispatchers.IO) {
            if (!context.hasLocalAudioAccess()) return@launch
            _isLoading.value = true
            val songList = mutableListOf<LocalSong>()

            val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.ALBUM_ID,
            )

            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 30000"
            val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

            try {
                context.contentResolver.query(
                    collection,
                    projection,
                    selection,
                    null,
                    sortOrder
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                    val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val albumId = cursor.getLong(albumIdCol)
                        val contentUri = ContentUris.withAppendedId(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id
                        )
                        val albumArtUri = ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"), albumId
                        )

                        songList += LocalSong(
                            id = id,
                            title = cursor.getString(titleCol) ?: "Unknown Title",
                            artist = cursor.getString(artistCol) ?: "Unknown Artist",
                            album = cursor.getString(albumCol) ?: "Unknown Album",
                            duration = cursor.getLong(durationCol),
                            uri = contentUri,
                            albumArtUri = albumArtUri,
                            size = cursor.getLong(sizeCol),
                            dateAdded = cursor.getLong(dateCol),
                        )
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            ensureActive()
            if (!context.hasLocalAudioAccess()) {
                _isLoading.value = false
                return@launch
            }
            _songs.value = songList
            applyFilter(songList, _searchQuery.value)
            _isLoading.value = false
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
        applyFilter(_songs.value, query)
    }

    private fun applyFilter(songs: List<LocalSong>, query: String) {
        _filteredSongs.value = if (query.isBlank()) {
            songs
        } else {
            songs.filter { song ->
                song.title.contains(query, ignoreCase = true) ||
                        song.artist.contains(query, ignoreCase = true) ||
                        song.album.contains(query, ignoreCase = true)
            }
        }
    }

    override fun onCleared() {
        setSongAccess(false)
        super.onCleared()
    }
}
