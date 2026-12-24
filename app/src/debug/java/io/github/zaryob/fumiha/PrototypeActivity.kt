package io.github.zaryob.fumiha

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.zaryob.fumiha.state.FakePrototypeRepository
import io.github.zaryob.fumiha.state.PrototypeRepository
import io.github.zaryob.fumiha.library.PrototypeLibrary
import io.github.zaryob.fumiha.reader.PrototypeReader
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PrototypeTheme
import io.github.zaryob.fumiha.core.ui.ProvideWindowLayout

class PrototypeActivity : ComponentActivity() {
    // Half of a phone in split screen is the size of a flip phone's cover screen; only the window
    // itself can say which one it is. Android has cover screens; iOS does not.
    private val windowSharing = WindowSharing(this)

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        windowSharing.refresh()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        windowSharing.refresh()
    }

    private val model by viewModels<PrototypeModel> {
        viewModelFactory {
            initializer { PrototypeModel(FakePrototypeRepository(applicationContext)) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        windowSharing.refresh()
        enableEdgeToEdge()
        hideSystemBars()
        if (savedInstanceState == null) loadDebugTour(intent)
        setContent {
            val state = model.state
            val screen = state.s("screen")
            BackHandler { model.dispatch("back") }
            val windowFold = rememberWindowFold(this@PrototypeActivity)
            ProvideWindowLayout(
                fold = windowFold.fold,
                posture = windowFold.posture,
                sharesScreen = windowSharing.sharesScreen,
                hasCoverScreen = true,
            ) {
            PrototypeTheme(state.s("labels") == "all", state.leftHand, model::dispatch) {
                Box(Modifier.fillMaxSize().background(Paper).testTag("prototype:$screen")) {
                    when (screen) {
                        "reader", "zones", "qbset" -> PrototypeReader(state)
                        else -> PrototypeLibrary(state)
                    }
                }
            }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        loadDebugTour(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val state = model.state
        val volumePaging = state.b("opt.volKeys") && !state.b("r.tts")
        val right = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_RIGHT -> true
            KeyEvent.KEYCODE_DPAD_LEFT -> false
            KeyEvent.KEYCODE_VOLUME_DOWN -> if (volumePaging) !state.b("opt.invKeys") else null
            KeyEvent.KEYCODE_VOLUME_UP -> if (volumePaging) state.b("opt.invKeys") else null
            else -> null
        }
        val command = when (state.s("screen")) {
            "reader" -> "turn"
            "library" -> if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) "lpage" else null
            else -> null
        }
        if (right != null && command != null) {
            model.dispatch("$command:${if (right) 1 else -1}")
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    internal fun selectTour(number: Int) = model.selectTour(number)

    private fun loadDebugTour(intent: Intent) {
        if (!BuildConfig.DEBUG) return
        model.selectTour(intent.getIntExtra("tour", 0))
        if (intent.getBooleanExtra("leftHand", false)) model.dispatch("set:hand:left")
        if (intent.getBooleanExtra("labels", false)) model.dispatch("set:labels:all")
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

private class PrototypeModel(private val repository: PrototypeRepository) : ViewModel() {
    var state by mutableStateOf(repository.initial())
        private set

    fun dispatch(action: String) {
        state = repository.dispatch(state, action)
    }

    fun selectTour(number: Int) {
        if (number in 1..repository.tourCount) state = repository.tour(number)
    }
}
