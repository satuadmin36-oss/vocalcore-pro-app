package com.vocalcore.console

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.vocalcore.console.ui.ConsoleScreen
import com.vocalcore.console.ui.theme.ConsoleColors
import com.vocalcore.console.ui.theme.VocalCoreConsoleTheme

class MainActivity : ComponentActivity() {

    private enum class PhotoPickTarget { OWNER_AVATAR, CONSOLE_WALLPAPER }

    private val viewModel: ConsoleViewModel by viewModels()
    private var pendingPadImportIndex: Int = -1
    private var pendingPhotoTarget: PhotoPickTarget = PhotoPickTarget.OWNER_AVATAR
    private var micGranted by mutableStateOf(false)
    private var permissionPromptedOnce = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted
        if (granted) {
            viewModel.onMicPermissionGranted()
        }
    }

    private val importAudioLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && pendingPadImportIndex >= 0) {
            viewModel.importPadAudio(pendingPadImportIndex, uri)
        }
        pendingPadImportIndex = -1
    }

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            when (pendingPhotoTarget) {
                PhotoPickTarget.OWNER_AVATAR -> viewModel.saveOwnerPhoto(uri)
                PhotoPickTarget.CONSOLE_WALLPAPER -> viewModel.saveConsoleWallpaper(uri)
            }
        }
    }

    private val legacyPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            when (pendingPhotoTarget) {
                PhotoPickTarget.OWNER_AVATAR -> viewModel.saveOwnerPhoto(uri)
                PhotoPickTarget.CONSOLE_WALLPAPER -> viewModel.saveConsoleWallpaper(uri)
            }
        }
    }

    private fun launchPhotoPicker(target: PhotoPickTarget) {
        pendingPhotoTarget = target
        val launchedModern = runCatching {
            if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(this)) {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
                true
            } else {
                false
            }
        }.getOrDefault(false)

        if (!launchedModern) {
            runCatching {
                legacyPhotoLauncher.launch("image/*")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        runCatching {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        micGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (micGranted) {
            viewModel.onMicPermissionGranted()
        }

        setContent {
            VocalCoreConsoleTheme {
                if (micGranted) {
                    ConsoleScreen(
                        viewModel = viewModel,
                        onRequestImportPadAudio = { padIdx ->
                            pendingPadImportIndex = padIdx
                            runCatching {
                                importAudioLauncher.launch(arrayOf("audio/*"))
                            }
                        },
                        onPickOwnerPhoto = { launchPhotoPicker(PhotoPickTarget.OWNER_AVATAR) },
                        onPickConsoleWallpaper = { launchPhotoPicker(PhotoPickTarget.CONSOLE_WALLPAPER) }
                    )
                } else {
                    LaunchedEffect(Unit) {
                        if (!permissionPromptedOnce) {
                            permissionPromptedOnce = true
                            runCatching {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ConsoleColors.ChassisBg)
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "VocalCore Pro requires Microphone / USB OTG Audio permission to engage the 48kHz Oboe DSP Engine.",
                            color = ConsoleColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Button(
                            onClick = {
                                runCatching {
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.padding(top = 16.dp)
                        ) {
                            Text("Grant Audio Permission & Launch Autopilot")
                        }
                    }
                }
            }
        }

        window.decorView.post {
            enableImmersiveFullscreen()
        }
    }

    override fun onResume() {
        super.onResume()
        val grantedNow = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (grantedNow && !micGranted) {
            micGranted = true
            viewModel.onMicPermissionGranted()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enableImmersiveFullscreen()
        }
    }

    private fun enableImmersiveFullscreen() {
        runCatching {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            WindowInsetsControllerCompat(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }
}
