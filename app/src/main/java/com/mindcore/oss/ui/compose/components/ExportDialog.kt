package com.mindcore.oss.ui.compose.components

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.mindcore.oss.export.ExportMediaSizes
import com.mindcore.oss.export.ExportOptions
import com.mindcore.oss.export.ExportState
import com.mindcore.oss.export.ExportableNote
import com.mindcore.oss.export.MindCoreExportMapper
import com.mindcore.oss.export.MindCoreExporter
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Selective ZIP export dialog backed by Android's Storage Access Framework.
 */
@Composable
fun ExportDialog(
    onDismiss: () -> Unit,
    onResultMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme

    var notes by remember { mutableStateOf<List<ExportableNote>>(emptyList()) }
    var imageSizeBytes by remember { mutableStateOf(0L) }
    var audioSizeBytes by remember { mutableStateOf(0L) }
    var isLoading by remember { mutableStateOf(true) }

    var includeText by remember { mutableStateOf(true) }
    var includeImages by remember { mutableStateOf(false) }
    var includeAudio by remember { mutableStateOf(false) }
    var exportState by remember { mutableStateOf<ExportState>(ExportState.Idle) }
    var pendingOptions by remember { mutableStateOf<ExportOptions?>(null) }

    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "1.0" }
    }

    LaunchedEffect(Unit) {
        val loadedNotes = try {
            MindCoreExportMapper.loadExportableNotes(context)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Throwable) {
            emptyList()
        }
        val sizes = try {
            MindCoreExportMapper.calculateMediaSizes(loadedNotes)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Throwable) {
            ExportMediaSizes()
        }
        notes = loadedNotes
        imageSizeBytes = sizes.imageSizeBytes
        audioSizeBytes = sizes.audioSizeBytes
        isLoading = false
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val options = pendingOptions
        pendingOptions = null
        if (uri != null && options != null) {
            scope.launch {
                val progressFlow = MutableStateFlow<Pair<Float, String>?>(null)
                val progressCollector = launch {
                    progressFlow.filterNotNull().collect { (progress, status) ->
                        exportState = ExportState.Exporting(progress, status)
                    }
                }
                val result = MindCoreExporter(context).exportToZip(
                    targetUri = uri,
                    notes = notes,
                    options = options,
                    appVersion = appVersion
                ) { progress, status ->
                    progressFlow.value = progress to status
                }
                progressCollector.cancel()
                exportState = result.fold(
                    onSuccess = { ExportState.Success(it) },
                    onFailure = { error ->
                        ExportState.Error(error.message ?: "Unable to create archive")
                    }
                )
            }
        }
    }

    LaunchedEffect(exportState) {
        when (val state = exportState) {
            is ExportState.Success -> {
                onResultMessage("Exported ${state.exportedFiles} files")
                exportState = ExportState.Idle
                onDismiss()
            }
            is ExportState.Error -> {
                onResultMessage("Export failed: ${state.message}")
                exportState = ExportState.Idle
                onDismiss()
            }
            else -> Unit
        }
    }

    val isExporting = exportState is ExportState.Exporting
    val exportingState = exportState as? ExportState.Exporting
    val options = ExportOptions(
        includeText = includeText,
        includeImages = includeImages && imageSizeBytes > 0L,
        includeAudio = includeAudio && audioSizeBytes > 0L
    )

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isExporting,
            dismissOnClickOutside = !isExporting
        ),
        shape = MindCoreShapeTokens.Dialog,
        containerColor = colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "Export Data",
                style = MaterialTheme.typography.headlineSmall,
                color = colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Choose what to include in your ZIP archive.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant
                )
                ExportOptionRow(
                    label = "Text & Notes",
                    subtitle = "JSON + Markdown (Recommended)",
                    checked = includeText,
                    enabled = !isLoading && !isExporting,
                    onCheckedChange = { includeText = it }
                )
                ExportOptionRow(
                    label = "Images",
                    subtitle = if (isLoading) {
                        "Calculating..."
                    } else {
                        Formatter.formatShortFileSize(context, imageSizeBytes)
                    },
                    checked = includeImages && imageSizeBytes > 0L,
                    enabled = !isLoading && !isExporting && imageSizeBytes > 0L,
                    onCheckedChange = { includeImages = it }
                )
                ExportOptionRow(
                    label = "Audio",
                    subtitle = if (isLoading) {
                        "Calculating..."
                    } else {
                        Formatter.formatShortFileSize(context, audioSizeBytes)
                    },
                    checked = includeAudio && audioSizeBytes > 0L,
                    enabled = !isLoading && !isExporting && audioSizeBytes > 0L,
                    onCheckedChange = { includeAudio = it }
                )

                if (exportingState != null) {
                    LinearProgressIndicator(
                        progress = { exportingState.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = exportingState.status,
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isExporting
            ) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    pendingOptions = options
                    createDocumentLauncher.launch(defaultExportFileName())
                },
                enabled = options.isValid && !isLoading && !isExporting
            ) {
                Text(if (isExporting) "Exporting..." else "Export")
            }
        }
    )
}

@Composable
private fun ExportOptionRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MindCoreShapeTokens.Box)
            .background(colorScheme.surfaceContainer)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onCheckedChange
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.5f)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 0.9f else 0.5f)
            )
        }
    }
}

private fun defaultExportFileName(): String {
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
    return "MindCore_Export_$timestamp.zip"
}
