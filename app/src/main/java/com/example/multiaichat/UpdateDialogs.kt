package com.example.multiaichat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File

sealed interface UpdateDialogState {
    object Hidden : UpdateDialogState
    data class Available(val update: GitHubReleaseUpdater.UpdateInfo) : UpdateDialogState
    data class Downloading(
        val update: GitHubReleaseUpdater.UpdateInfo,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = -1L
    ) : UpdateDialogState
    data class Ready(
        val update: GitHubReleaseUpdater.UpdateInfo,
        val apkFile: File
    ) : UpdateDialogState
    data class Failed(
        val update: GitHubReleaseUpdater.UpdateInfo,
        val message: String
    ) : UpdateDialogState
}

@Composable
fun UpdateAvailableDialog(
    currentVersion: String,
    update: GitHubReleaseUpdater.UpdateInfo,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    appName: String = "Multi AI Chat"
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 320.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "🚀 নতুন আপডেট এসেছে!",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "$appName এর নতুন ভার্সন (${update.latestVersion}) এখন ডাউনলোডের জন্য প্রস্তুত।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (update.releaseNotes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "নতুন কী আছে:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = update.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("পরে")
                    }
                    Button(
                        onClick = onDownload,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("আপডেট করুন")
                    }
                }
            }
        }
    }
}

@Composable
fun UpdateDownloadDialog(
    state: UpdateDialogState,
    onDismiss: () -> Unit,
    onInstall: () -> Unit
) {
    val isDownloading = state is UpdateDialogState.Downloading
    val isReady = state is UpdateDialogState.Ready
    val isFailed = state is UpdateDialogState.Failed

    val fraction = when (state) {
        is UpdateDialogState.Ready -> 1f
        is UpdateDialogState.Downloading -> {
            if (state.totalBytes > 0L) {
                (state.downloadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else 0f
        }
        else -> 0f
    }
    val pct = (fraction * 100f).toInt()

    Dialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading,
            usePlatformDefaultWidth = false
        )
    ) {
        Card(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 320.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = when {
                        isReady -> "✅ ইনস্টল করার জন্য প্রস্তুত"
                        isFailed -> "❌ ডাউনলোড ব্যর্থ হয়েছে"
                        else -> "⬇️ আপডেট ডাউনলোড হচ্ছে..."
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (isDownloading || isReady) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isDownloading) "$pct%" else "ডাউনলোড সম্পন্ন",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isFailed) {
                    Text(
                        text = (state as UpdateDialogState.Failed).message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isReady) {
                        Button(
                            onClick = onInstall,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("ইনস্টল করুন")
                        }
                    }
                    if (!isDownloading) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("বন্ধ করুন")
                        }
                    }
                }
            }
        }
    }
}
