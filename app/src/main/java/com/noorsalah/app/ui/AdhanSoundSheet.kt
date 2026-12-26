package com.noorsalah.app.ui

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.noorsalah.app.data.AdhanSound
import com.noorsalah.app.notifications.AdhanSoundRes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdhanSoundSheet(
    selectedSound: AdhanSound,
    onSelectSound: (AdhanSound) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var previewingSound by remember { mutableStateOf<AdhanSound?>(null) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopPreview() {
        runCatching {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                reset()
                release()
            }
        }
        mediaPlayer = null
        previewingSound = null
    }

    fun togglePreview(sound: AdhanSound) {
        if (previewingSound == sound) {
            stopPreview()
            return
        }
        stopPreview()
        val rawRes = AdhanSoundRes.rawResIdFor(sound) ?: return
        runCatching {
            val afd = context.resources.openRawResourceFd(rawRes)
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                setOnCompletionListener { stopPreview() }
                setOnErrorListener { _, _, _ ->
                    stopPreview()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            previewingSound = sound
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopPreview() }
    }

    val fullAdhans = remember { AdhanSound.entries.filter { it.hasFullAdhanAudio } }
    val simpleModes = remember { AdhanSound.entries.filter { !it.hasFullAdhanAudio } }

    ModalBottomSheet(onDismissRequest = {
        stopPreview()
        onDismiss()
    }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Adhan & Alert Sound",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Pick an authentic full Adhan or switch to a simple notification ping.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(4.dp))
            Text(
                text = "FULL ADHAN AUDIO",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )

            fullAdhans.forEach { sound ->
                AdhanOptionRow(
                    sound = sound,
                    isSelected = sound == selectedSound,
                    isPreviewing = previewingSound == sound,
                    onSelect = { onSelectSound(sound) },
                    onTogglePreview = { togglePreview(sound) }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Text(
                text = "SIMPLE NOTIFICATION",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )

            simpleModes.forEach { sound ->
                AdhanOptionRow(
                    sound = sound,
                    isSelected = sound == selectedSound,
                    isPreviewing = false,
                    onSelect = {
                        stopPreview()
                        onSelectSound(sound)
                    },
                    onTogglePreview = null
                )
            }

            Spacer(Modifier.height(22.dp))
        }
    }
}

@Composable
private fun AdhanOptionRow(
    sound: AdhanSound,
    isSelected: Boolean,
    isPreviewing: Boolean,
    onSelect: () -> Unit,
    onTogglePreview: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = isSelected, onClick = onSelect)
            Column(modifier = Modifier.padding(start = 4.dp)) {
                Text(
                    text = sound.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                )
                Text(
                    text = sound.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (onTogglePreview != null) {
            IconButton(onClick = onTogglePreview) {
                Icon(
                    imageVector = if (isPreviewing) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    contentDescription = if (isPreviewing) "Stop preview" else "Preview ${sound.displayName}",
                    tint = if (isPreviewing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
