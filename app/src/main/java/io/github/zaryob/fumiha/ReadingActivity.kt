package io.github.zaryob.fumiha

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.commitNow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.touchZoneIndex
import io.github.zaryob.fumiha.prototype.library.CatalogCovers
import io.github.zaryob.fumiha.prototype.library.LocalCatalogCovers
import io.github.zaryob.fumiha.prototype.library.PrototypeLibrary
import io.github.zaryob.fumiha.prototype.reader.PrototypeReader
import io.github.zaryob.fumiha.prototype.ui.PrototypeTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.shared.ExperimentalReadiumApi

class ReadingActivity : FragmentActivity() {
    private val model: ReadingModel by viewModels()
    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) model.addFolder(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        supportFragmentManager.fragmentFactory = EpubNavigatorFragment.createDummyFactory()
        super.onCreate(savedInstanceState)
        val obsolete = supportFragmentManager.fragments.filterIsInstance<EpubNavigatorFragment>()
        if (obsolete.isNotEmpty()) supportFragmentManager.commitNow { obsolete.forEach { remove(it) } }
        enableEdgeToEdge()
        hideSystemBars()
        setContent {
            val state = model.state
            BackHandler(enabled = state.s("screen") != "library" || state.s("lib.source") != "all" ||
                state.s("sheet").isNotEmpty() || state.b("lib.select")) { dispatch("back") }
            PrototypeTheme(state.s("labels") == "all", state.leftHand, ::dispatch) {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    when (state.s("screen")) {
                        "reader", "zones" -> {
                            val document = model.document
                            PrototypeReader(state, pageContent = { modifier ->
                                key(document) {
                                    when (document) {
                                        is PdfDocument -> PdfPage(document, state, modifier)
                                        is EpubDocument -> EpubPage(document, state, modifier)
                                        null -> Box(modifier)
                                    }
                                }
                            })
                        }
                        else -> {
                            val revision by model.coverChanges.collectAsStateWithLifecycle()
                            val covers = remember(revision) { CatalogCovers(revision, model::cover) }
                            CompositionLocalProvider(LocalCatalogCovers provides covers) {
                                PrototypeLibrary(state)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val state = model.state
        val reader = state.s("screen") == "reader"
        val direction = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> -1
            KeyEvent.KEYCODE_DPAD_RIGHT -> 1
            KeyEvent.KEYCODE_VOLUME_UP -> if (reader && state.b("opt.volKeys")) -1 else 0
            KeyEvent.KEYCODE_VOLUME_DOWN -> if (reader && state.b("opt.volKeys")) 1 else 0
            else -> 0
        }
        if (direction != 0 && (reader || state.s("screen") == "library")) {
            model.dispatch("${if (reader) "turn" else "lpage"}:$direction")
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun dispatch(action: String) {
        when {
            action == "catalog:import" -> folderPicker.launch(null)
            action.startsWith("catalog:external:") || action.startsWith("catalog:share:") -> {
                val book = action.substringAfterLast(':').toIntOrNull()?.let(model::book) ?: return
                val (source, folder) = model.scopeLocation(book)
                val message = if (action.startsWith("catalog:share:")) shareBook(this, book, source, folder)
                else openBook(this, book, source, folder, true) { model.openedExternally(book) }
                model.report(message)
            }
            else -> model.dispatch(action)
        }
    }

    @Composable
    private fun PdfPage(document: PdfDocument, state: UiState, modifier: Modifier) {
        var size by remember { mutableStateOf(IntSize.Zero) }
        val viewport = PdfViewport(
            state.i("r.page"), size.width, size.height, state.s("r.pdf.zoom"),
            (state.n("r.pdf.manual") / 100).toFloat().coerceIn(1f, 2.5f),
            state.i("r.pdf.panX"), state.i("r.pdf.panY"),
        )
        val image by produceState<PdfFrame?>(null, document, viewport) {
            if (size.width == 0 || size.height == 0) return@produceState
            try {
                val frame = withContext(Dispatchers.IO) { document.render(viewport) }
                if (frame != null) {
                    value = frame
                    model.onPdfPageRendered(document, viewport, frame)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Could not render PDF page", error)
                model.documentError(document)
            }
        }
        Box(modifier.onSizeChanged { size = it }) {
            image?.let { frame ->
                val bitmap = remember(frame) { frame.bitmap.asImageBitmap() }
                Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            }
        }
    }

    @OptIn(ExperimentalReadiumApi::class)
    @Composable
    private fun EpubPage(document: EpubDocument, state: UiState, modifier: Modifier) {
        val lifecycleState by lifecycle.currentStateFlow.collectAsState()
        if (!lifecycleState.isAtLeast(Lifecycle.State.STARTED)) return
        var container by remember { mutableStateOf<FragmentContainerView?>(null) }
        var navigator by remember { mutableStateOf<EpubNavigatorFragment?>(null) }
        val preferences = typography(state)
        AndroidView(
            factory = { context -> FragmentContainerView(context).apply { id = View.generateViewId() }.also { container = it } },
            modifier = modifier,
        )
        val host = container ?: return
        DisposableEffect(host, document) {
            var observe: Job? = null
            val attach = Runnable {
                if (!host.isAttachedToWindow || isDestroyed) return@Runnable
                val fragment = try {
                    val factory = EpubNavigatorFactory(document.publication).createFragmentFactory(
                        initialLocator = document.current,
                        initialPreferences = preferences,
                        configuration = EpubNavigatorFragment.Configuration(shouldApplyInsetsPadding = false),
                    )
                    (factory.instantiate(classLoader, EpubNavigatorFragment::class.java.name) as EpubNavigatorFragment).also {
                        supportFragmentManager.commitNow(allowStateLoss = true) { add(host.id, it) }
                    }
                } catch (error: Exception) {
                    android.util.Log.w("Fumiha", "Could not attach EPUB reader", error)
                    model.documentError(document)
                    return@Runnable
                }
                fragment.addInputListener(object : InputListener {
                    override fun onTap(event: TapEvent): Boolean {
                        val view = fragment.view ?: return false
                        if (view.width == 0 || view.height == 0) return false
                        dispatch("zone:${touchZoneIndex(event.point.x / view.width, event.point.y / view.height)}")
                        return true
                    }
                })
                model.epubNavigator = fragment
                navigator = fragment
                observe = lifecycleScope.launch {
                    fragment.currentLocator.collect { model.onEpubPosition(document, it) }
                }
            }
            host.post(attach)
            onDispose {
                host.removeCallbacks(attach)
                observe?.cancel()
                navigator?.let { fragment ->
                    if (model.epubNavigator === fragment) model.epubNavigator = null
                    if (!supportFragmentManager.isDestroyed && fragment.isAdded) {
                        supportFragmentManager.commitNow(allowStateLoss = true) { remove(fragment) }
                    }
                }
            }
        }
        LaunchedEffect(navigator, preferences) { navigator?.submitPreferences(preferences) }
    }
}

@OptIn(ExperimentalReadiumApi::class)
private fun typography(state: UiState) = EpubPreferences(
    fontFamily = when (state.s("r.f.family")) {
        "sans" -> FontFamily.SANS_SERIF
        "mono" -> FontFamily.MONOSPACE
        else -> FontFamily.SERIF
    },
    fontSize = state.n("r.f.size") / 19,
    lineHeight = state.n("r.f.line"),
    pageMargins = state.n("r.f.margin") / 56,
    textAlign = if (state.s("r.a.align") == "left") TextAlign.START else TextAlign.JUSTIFY,
    publisherStyles = false,
    scroll = false,
)
