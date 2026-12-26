package com.mindcore.oss.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.mindcore.oss.R
import com.mindcore.oss.audio.AudioCaptureActivity
import com.mindcore.oss.data.CapturedMemoryStore
import com.mindcore.oss.ocr.ScreenshotOcrProcessor
import com.mindcore.oss.ui.compose.MindCoreApp
import com.mindcore.oss.ui.compose.navigation.MindCoreDestination
import com.mindcore.oss.ui.conversation.ConversationActivity
import com.mindcore.oss.ui.search.SearchActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private var dataRefreshTrigger by mutableIntStateOf(0)
    private var newlyCapturedMemoryId by mutableStateOf<String?>(null)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    private val recordAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchAudioCaptureActivity()
        } else {
            Toast.makeText(
                this,
                R.string.voice_capture_hint_permission,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private val audioCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        dataRefreshTrigger++
    }

    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            importSelectedImage(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val initialDestination = resolveInitialDestination(intent)
        val initialMemoryId = intent?.getStringExtra(EXTRA_INITIAL_MEMORY_ID)

        setContent {
            MindCoreApp(
                initialDestination = initialDestination,
                initialMemoryId = initialMemoryId,
                onOpenChat = {
                    startActivity(Intent(this, ConversationActivity::class.java))
                },
                onOpenSearch = {
                    startActivity(Intent(this, SearchActivity::class.java))
                },
                onRecordVoiceMemo = {
                    requestAndLaunchAudioCapture()
                },
                onUploadImage = {
                    imagePickerLauncher.launch("image/*")
                },
                dataRefreshTrigger = dataRefreshTrigger,
                newlyCapturedMemoryId = newlyCapturedMemoryId,
                onConsumedNewCapture = {
                    newlyCapturedMemoryId = null
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val memId = intent.getStringExtra(EXTRA_INITIAL_MEMORY_ID)
        if (!memId.isNullOrBlank()) {
            newlyCapturedMemoryId = memId
        }
        dataRefreshTrigger++
    }

    override fun onResume() {
        super.onResume()
        dataRefreshTrigger++
    }

    private fun resolveInitialDestination(intent: Intent?): MindCoreDestination {
        val raw = intent?.getStringExtra(EXTRA_INITIAL_TAB)?.lowercase() ?: return MindCoreDestination.Memories
        return when (raw) {
            "reminders" -> MindCoreDestination.Reminders
            "collections" -> MindCoreDestination.Collections
            "settings" -> MindCoreDestination.Settings
            else -> MindCoreDestination.Memories
        }
    }

    private fun requestAndLaunchAudioCapture() {
        val hasPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            launchAudioCaptureActivity()
        } else {
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun launchAudioCaptureActivity() {
        audioCaptureLauncher.launch(Intent(this, AudioCaptureActivity::class.java))
    }

    private fun importSelectedImage(uri: Uri) {
        val appContext = applicationContext
        lifecycleScope.launch {
            val savedId = withContext(Dispatchers.IO) {
                runCatching {
                    val mime = appContext.contentResolver.getType(uri)
                    val ext = MimeTypeMap.getSingleton()
                        .getExtensionFromMimeType(mime)
                        ?.takeIf { it.isNotBlank() }
                        ?: "png"
                    val capturesDir = File(appContext.filesDir, "captures").apply { mkdirs() }
                    val outFile = File(capturesDir, "mindcore_upload_${System.currentTimeMillis()}.$ext")
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output)
                        }
                    } ?: return@runCatching -1L

                    if (!outFile.exists() || outFile.length() == 0L) {
                        outFile.delete()
                        return@runCatching -1L
                    }

                    CapturedMemoryStore.addCapture(appContext, outFile.absolutePath)
                    ScreenshotOcrProcessor.processCapturedFileSuspend(
                        context = appContext,
                        filePath = outFile.absolutePath,
                        sourcePackage = "Photo Picker"
                    )
                }.getOrDefault(-1L)
            }

            if (savedId > 0L) {
                Toast.makeText(this@MainActivity, R.string.capture_saved_toast, Toast.LENGTH_SHORT).show()
                dataRefreshTrigger++
                newlyCapturedMemoryId = savedId.toString()
            } else {
                Toast.makeText(this@MainActivity, R.string.capture_failed_toast, Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
        const val EXTRA_INITIAL_MEMORY_ID = "extra_initial_memory_id"
    }
}
