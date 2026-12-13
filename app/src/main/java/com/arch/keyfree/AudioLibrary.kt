package com.arch.keyfree

import android.provider.MediaStore
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AudioTrack(val title: String, val artist: String, val uri: String, val durationMs: Long)

@Composable
fun AudioLibraryDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var tracks by remember { mutableStateOf<List<AudioTrack>>(emptyList()) }
    LaunchedEffect(Unit) {
        tracks = withContext(Dispatchers.IO) {
            val list = mutableListOf<AudioTrack>()
            runCatching {
                val proj = arrayOf(
                    MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DURATION
                )
                ctx.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj, null, null,
                    MediaStore.Audio.Media.TITLE + " ASC")?.use { c ->
                    while (c.moveToNext() && list.size < 300) {
                        list.add(AudioTrack(
                            c.getString(0) ?: "Unknown", c.getString(1) ?: "Unknown artist",
                            c.getString(2) ?: "", c.getLong(3)
                        ))
                    }
                }
            }
            list
        }
    }
    val filtered = tracks.filter {
        query.isBlank() || it.title.contains(query, true) || it.artist.contains(query, true)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Audio Library") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("Search audio or artist") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Tap a track to add it as an audio layer.", style = MaterialTheme.typography.bodySmall)
                if (filtered.isEmpty()) Text("No matching audio.")
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(filtered.take(80)) { t ->
                        Row(Modifier.fillMaxWidth().clickable { onPick("file://${t.uri}") }.padding(vertical = 8.dp)) {
                            Column {
                                Text(t.title, maxLines = 1)
                                Text("${t.artist} · ${fmtTime(t.durationMs)}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
