package com.bmindfull.app.overlay

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.bmindfull.app.system.AudioFiles
import com.bmindfull.app.system.UserReflection
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.bmindfull.app.data.SettingsRepository
import com.bmindfull.app.system.BlockScreen
import com.bmindfull.app.system.BlockUi
import com.bmindfull.app.system.ForegroundAppDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Swallows Back so the block cannot be dismissed with it. */
private class BackBlockingLayout(context: Context) : FrameLayout(context) {
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        if (event.keyCode == KeyEvent.KEYCODE_BACK) true else super.dispatchKeyEvent(event)
}

/**
 * Full-screen overlay window. Tapping an essential app shrinks it to a small pill while that
 * app is open; opening anything else brings the full block back.
 */
class OverlayBlockScreen(
    context: Context,
    private val settings: SettingsRepository,
    private val audio: AudioFiles,
) : BlockScreen {
    private val context = context.applicationContext
    private val windows = this.context.getSystemService(WindowManager::class.java)
    private val detector = ForegroundAppDetector(this.context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val current = MutableStateFlow<BlockUi?>(null)
    private val apps = MutableStateFlow<List<AllowedApp>>(emptyList())
    private val canRecord = MutableStateFlow(false)

    override var onSubmit: suspend (UserReflection) -> Unit = {}
    override var onExitPreview: suspend () -> Unit = {}

    private class Attached(val view: View, val owner: OverlayLifecycleOwner)

    private var fullAttached: Attached? = null
    private var full: Attached?
        get() = fullAttached
        set(value) {
            fullAttached = value
            BlockState.fullBlockShowing.value = value != null
        }
    private var pill: Attached? = null
    private var watcher: Job? = null

    override fun show(ui: BlockUi) {
        scope.launch {
            current.value = ui
            if (full == null && pill == null) showFull()
        }
    }

    override fun hide() {
        scope.launch {
            watcher?.cancel()
            detach(full); full = null
            detach(pill); pill = null
            current.value = null
        }
    }

    private fun showFull() {
        scope.launch { apps.value = loadAllowedApps() }
        canRecord.value = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        full = attach(
            fullParams(),
            BackBlockingLayout(context),
        ) { owner ->
            ComposeView(context).apply {
                setContent {
                    MaterialTheme(colorScheme = darkColorScheme()) {
                        val ui by current.collectAsState()
                        val allowed by apps.collectAsState()
                        val recordable by canRecord.collectAsState()
                        ui?.let { value ->
                            BlockContent(
                                ui = value,
                                allowedApps = allowed,
                                canRecord = recordable,
                                onSubmit = { onSubmit(it) },
                                onExitPreview = { scope.launch { onExitPreview() } },
                                onOpenApp = { enterPassThrough(it.packageName) },
                                onRecord = {
                                    context.startActivity(
                                        Intent(context, RecordingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                },
                                onStopRecording = { RecordingBus.stopRequests.tryEmit(Unit) },
                                onDiscardVoice = { audio.delete(it) },
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun loadAllowedApps(): List<AllowedApp> {
        if (!detector.hasAccess()) return emptyList() // Without Usage Access the pill cannot be enforced.
        val allowed = settings.settings.first().allowedApps
        val pm = context.packageManager
        return allowed.mapNotNull { pkg ->
            runCatching {
                AllowedApp(pkg, pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(), pm.getApplicationIcon(pkg))
            }.getOrNull()
        }.sortedBy { it.label.lowercase() }
    }

    private fun enterPassThrough(packageName: String) {
        val launch = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
        val enteredAt = System.currentTimeMillis()
        detach(full); full = null
        pill = attach(pillParams(), FrameLayout(context)) { owner ->
            ComposeView(context).apply {
                setContent { MaterialTheme(colorScheme = darkColorScheme()) { ReturnPill(::returnToBlock) } }
            }
        }
        context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

        watcher?.cancel()
        watcher = scope.launch {
            val allowed = settings.settings.first().allowedApps + context.packageName + "com.android.systemui"
            while (true) {
                delay(600)
                val front = detector.latestSince(enteredAt)
                val timedOut = front == null && System.currentTimeMillis() - enteredAt > 6_000
                if (timedOut || (front != null && front.packageName !in allowed)) {
                    returnToBlock()
                    return@launch
                }
            }
        }
    }

    private fun returnToBlock() {
        watcher?.cancel()
        detach(pill); pill = null
        if (current.value != null && full == null) showFull()
    }

    private fun attach(params: WindowManager.LayoutParams, root: FrameLayout, content: (OverlayLifecycleOwner) -> View): Attached {
        val owner = OverlayLifecycleOwner().also { it.start() }
        // Compose resolves the owners from the window root, so they must be set there.
        root.bind(owner)
        root.addView(content(owner))
        windows.addView(root, params)
        return Attached(root, owner)
    }

    private fun detach(attached: Attached?) {
        attached ?: return
        runCatching { windows.removeView(attached.view) }
        attached.owner.stop()
    }

    private fun View.bind(owner: OverlayLifecycleOwner) {
        setViewTreeLifecycleOwner(owner)
        setViewTreeSavedStateRegistryOwner(owner)
        setViewTreeViewModelStoreOwner(owner)
    }

    private fun fullParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        // Cover the status and navigation bar areas too, so nothing shows through.
        setFitInsetsTypes(0)
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    private fun pillParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.END }
}
