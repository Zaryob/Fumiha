package io.github.zaryob.fumiha
import kotlinx.coroutines.NonCancellable
import io.github.zaryob.fumiha.core.ui.litStrength
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.PageSweeps
import io.github.zaryob.fumiha.core.ui.linePieces
import io.github.zaryob.fumiha.core.ui.SpokenMark
import io.github.zaryob.fumiha.core.ui.spokenMarkNow
import io.github.zaryob.fumiha.core.ui.spokenWash
import io.github.zaryob.fumiha.state.EPUB_PICKED_SCRIPT
import io.github.zaryob.fumiha.state.MARK_SWEEP_MS
import io.github.zaryob.fumiha.core.ui.LIT_STILL_MS
import io.github.zaryob.fumiha.core.ui.LIT_SETTLE_MS
import io.github.zaryob.fumiha.core.ui.LIT_BLINKS_MS
import io.github.zaryob.fumiha.core.ui.LONG_MESSAGE_MS
import io.github.zaryob.fumiha.boox.BooxDisplay
import io.github.zaryob.fumiha.boox.BooxRect
import io.github.zaryob.fumiha.boox.InkPreviewRepaint
import io.github.zaryob.fumiha.boox.OnyxPenSession
import io.github.zaryob.fumiha.boox.OnyxPenTarget
import io.github.zaryob.fumiha.boox.OnyxStrokeRenderer
import io.github.zaryob.fumiha.boox.OnyxSystemEvent
import io.github.zaryob.fumiha.boox.OnyxSystemReceiver
import io.github.zaryob.fumiha.boox.PREVIEWED_PEN_TOOLS
import io.github.zaryob.fumiha.boox.computeOnyxStrokeWidthPx
import io.github.zaryob.fumiha.pdf.pdfViewport
import io.github.zaryob.fumiha.pdf.FixedPageDocument
import io.github.zaryob.fumiha.pdf.PdfDocument
import io.github.zaryob.fumiha.pdf.PdfFrame
import io.github.zaryob.fumiha.pdf.PdfPreview
import io.github.zaryob.fumiha.pdf.PdfReflowPage
import io.github.zaryob.fumiha.pdf.PdfTextView
import io.github.zaryob.fumiha.pdf.PdfViewport
import io.github.zaryob.fumiha.pdf.ReadingDocument
import io.github.zaryob.fumiha.pdf.TextTarget
import io.github.zaryob.fumiha.pdf.buildPdfToneMatrix
import io.github.zaryob.fumiha.pdf.sharpenPdfBitmap
import io.github.zaryob.fumiha.pdf.R as PdfR

import io.github.zaryob.fumiha.reader.R as ReaderR
import io.github.zaryob.fumiha.reader.ExportedFileNotice
import io.github.zaryob.fumiha.reader.exportedNoticeOnTablet
import io.github.zaryob.fumiha.reader.PdfOcrView
import io.github.zaryob.fumiha.reader.ReaderSpreadInk
import android.Manifest
import io.github.zaryob.fumiha.core.ui.motionAllowed
import android.content.ActivityNotFoundException
import android.os.Build
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.share.NearbyShare
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Bundle
import android.view.ActionMode
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.KeyboardShortcutInfo
import android.view.MotionEvent
import android.view.WindowManager
import android.view.Menu
import android.view.MenuItem
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.zaryob.fumiha.state.inkBoundToLayout
import io.github.zaryob.fumiha.state.notebookInTab
import io.github.zaryob.fumiha.state.notebookInkColor
import io.github.zaryob.fumiha.state.notebookTabInFront
import io.github.zaryob.fumiha.state.pdfSpread
import io.github.zaryob.fumiha.state.PAGE_MARGIN_BOTTOM_DEFAULT
import io.github.zaryob.fumiha.state.PAGE_MARGIN_TOP_DEFAULT
import io.github.zaryob.fumiha.state.PAGE_MARGIN_VERTICAL_MAX
import io.github.zaryob.fumiha.state.lineSnapPadding
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import io.github.zaryob.fumiha.state.BackLayer
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.changesScreen
import io.github.zaryob.fumiha.state.closesSheet
import io.github.zaryob.fumiha.state.ReaderShortcut
import io.github.zaryob.fumiha.state.readerShortcutAction
import io.github.zaryob.fumiha.state.InkProjection
import io.github.zaryob.fumiha.state.DemoStroke
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.encodeInkSamples
import io.github.zaryob.fumiha.state.LASSO_PATH
import io.github.zaryob.fumiha.state.lassoAction
import io.github.zaryob.fumiha.state.buildShapeStrokePoints
import io.github.zaryob.fumiha.state.penEraseMode
import io.github.zaryob.fumiha.state.penEraserRadius
import io.github.zaryob.fumiha.state.penMarkTools
import io.github.zaryob.fumiha.state.penToolWidth
import androidx.compose.ui.platform.LocalDensity
import io.github.zaryob.fumiha.state.touchZoneIndex
import io.github.zaryob.fumiha.library.BookOpening
import io.github.zaryob.fumiha.library.CatalogCovers
import io.github.zaryob.fumiha.library.LocalCatalogCovers
import io.github.zaryob.fumiha.library.LocalProfilePhoto
import io.github.zaryob.fumiha.library.ProfilePhotoLoader
import io.github.zaryob.fumiha.library.PrototypeLibrary
import io.github.zaryob.fumiha.reader.DemoTourScreen
import io.github.zaryob.fumiha.reader.LocalMarkSnapper
import io.github.zaryob.fumiha.core.ui.LocalCustomTemplateBitmap
import io.github.zaryob.fumiha.core.ui.LocalNotebookPane
import io.github.zaryob.fumiha.reader.LocalNativeLiveInkPreview
import io.github.zaryob.fumiha.ink.devicePenEngine
import io.github.zaryob.fumiha.reader.LocalNativeStrokeRenderer
import io.github.zaryob.fumiha.reader.LocalNativeStylusInput
import io.github.zaryob.fumiha.reader.foldPenBar
import io.github.zaryob.fumiha.reader.NativeInkPreview
import io.github.zaryob.fumiha.reader.PrototypeReader
import io.github.zaryob.fumiha.core.ui.LocalOverlayBounds
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.PrototypeTheme
import io.github.zaryob.fumiha.core.ui.ProvideWindowLayout
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONTokener
import org.readium.r2.navigator.preferences.ColumnCount

class ReadingActivity : FragmentActivity() {
    private val primary: ReadingModel by viewModels()

    /**
     * The reader the menu, the tools and the keys act on. With one book open that is the only
     * reader there is; with two side by side it is the one whose book was touched last.
     */
    private val model: ReadingModel get() = primary.front

    /** Whether either open book is being read aloud, or waits paused. */
    private val listening: Boolean
        get() = primary.state.b("r.tts") || primary.beside?.state?.b("r.tts") == true

    /**
     * The reader whose notebook is on screen: the touched book's own when it was opened over the
     * pages, the first reader's when it stands beside the book.
     */
    private val notebookReader: ReadingModel get() = model.takeIf { it !== primary && it.state.b("r.scrap.full") } ?: primary
    private val calibre: CalibreCatalogModel by viewModels()
    private val booxDisplay by lazy { BooxDisplay.detect(this) }
    private val wakeTimer by lazy {
        ReadingWakeTimer(
            clock = android.os.SystemClock::uptimeMillis,
            keepScreenOn = { on ->
                if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                screenKeptOn = on
                updateStandbyLock()
            },
            sleepScreen = ::dimForSleep,
            wakeScreen = ::restoreAfterSleep,
        )
    }
    /** Whether the wake timer wants the screen on; the window flag follows it at once. */
    private var screenKeptOn = false
    /**
     * A Boox puts itself on standby after its own auto-sleep time and ignores the window's
     * keep-screen-on flag; only a wake lock holds it off. It grants one only to apps with full
     * power access, which newer Booxes offer nowhere in their settings, and releases it itself after
     * 90 minutes; otherwise the request is refused with a warning in the log and nothing else
     * happens. The lock then counts as held here all the same, so [deviceSleepTime] is relied on.
     * The lock is held only while the reader is in front, since unlike the flag it would otherwise
     * outlive the window.
     */
    private val standbyLock by lazy {
        booxDisplay?.let {
            @Suppress("DEPRECATION")
            (getSystemService(POWER_SERVICE) as android.os.PowerManager)
                .newWakeLock(android.os.PowerManager.FULL_WAKE_LOCK, "Fumiha:reading")
                .apply { setReferenceCounted(false) }
        }
    }
    /**
     * The front light changed. A swipe along a Boox's edge sets it over the open book, which never
     * leaves the front, so nothing else tells the sliders; the device keeps the value in its settings.
     */
    private val lightWatch = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refreshFrontLightIfVisible()
    }
    private val deviceSleepTime by lazy {
        DeviceSleepTime(
            getSharedPreferences("reading", MODE_PRIVATE),
            read = { android.provider.Settings.System.getInt(contentResolver, android.provider.Settings.System.SCREEN_OFF_TIMEOUT, 0) },
            write = { millis ->
                android.provider.Settings.System.canWrite(this) && runCatching {
                    android.provider.Settings.System.putInt(contentResolver, android.provider.Settings.System.SCREEN_OFF_TIMEOUT, millis)
                }.getOrDefault(false)
            },
        )
    }
    /** How long the device may stay untouched before it sleeps, or null while no book holds it. */
    private var wantedSleep: Int? = null
    /** Whether the device goes by the reader's sleep timer, so that the timer here leaves the count to it. */
    private var deviceSleepHeld by mutableStateOf(false)
    /** The screen's brightness as it was before the sleep timer darkened it. */
    private var brightnessBeforeSleep = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    /** The touch that woke the screen goes no further, so it does not also turn the page. */
    private var swallowingWakeTouch = false

    /** Back from the left edge of the app, where the system has no gesture of its own while its bars are hidden. */
    private val edgeBack by lazy { EdgeBack(onBackPressedDispatcher) { window.decorView } }
    /** Where the pen writes on the page, and the bars and panels over it, for the pen's hover. */
    private var penHoverPages: List<BooxRect> = emptyList()
    /** The notebooks on screen whose pen bar folds as the pen nears a page. */
    private var penHoverNotebooks: List<ScrapbookController> = emptyList()
    private var penHoverOverlays: List<BooxRect> = emptyList()
    private var penHoverFolded = false
    /** A finger is writing on a page the pen engine holds. */
    private var fingerOnPenPage = false
    /** The pen came into range over a bar or panel, as it does when it lifts from pressing one. */
    private var penHoverFromBar = false
    /** The page area the pen writes in, and whether the pen engine is taking the pen there now. */
    private var penSurface: BooxRect? = null
    private var penEngineActive = false
    /** A pen touch on the page that the engine takes, kept from the views beneath. */
    private var swallowingPenTouch = false
    private val refreshCadence = ReaderRefreshCadence()
    private val pagedRenderHandle get() = pagedHandle(model)
    private var onyxPenSession: OnyxPenSession? = null
    private var notebookPenSession: OnyxPenSession? = null
    private var livePadPenSession: OnyxPenSession? = null
    /** Beside the book, the notebook's pen session also writes on the page: it owns the one pen input. */
    private var sharedPenSession: OnyxPenSession? = null
    private val liveNotePad = io.github.zaryob.fumiha.reader.LiveNotePad()
    private val nativeStrokeRenderer by lazy {
        booxDisplay?.let { display ->
            display.maximumPenPressure().takeIf { it > 0f }?.let { OnyxStrokeRenderer(it, display.useHardwareInkPreview) }
        }.also { devicePenEngine = it != null }
    }
    private var penUiRevision by androidx.compose.runtime.mutableIntStateOf(0)
    private var onyxNotificationOpen = false
    private var onyxFloatMenuOpen = false
    private var readerResumed = false
    /** Keeps asking for a quiet sync while the app is on the screen, so a book kept open hears of the other devices. */
    private var syncTicker: Job? = null
    private var frontLightReadback: Job? = null
    /** The page's own text selection in an EPUB, kept while its strip is open. */
    private var epubSelectionMode: ActionMode? = null
    /** Whose page the selection is on, of two books side by side. */
    private var epubSelectionOwner: ReadingModel? = null
    private var epubSelectionSettle: Job? = null
    private var epubSelectionShown: String? = null
    private var epubSelectionDismiss: Job? = null
    /** When the words were picked, and the tap that let them go: see [PageTaps.last]. That tap has done its work and turns no page. */
    private var epubSelectionPickedAt = 0L
    private var epubSelectionEndedBy: Long? = null
    /** Whether the page shows its own selection, which the reader's focus mark must not cover twice. */
    private var epubPageSelection by mutableStateOf(false)
    /**
     * Whether the EPUB view was wider than tall as last laid out: what "automatic" columns mean
     * here. Kept for the ink warning, which asks the same question before a setting moves the page.
     */
    private val epubLandscapeOf = java.util.WeakHashMap<ReadingModel, Boolean>()
    // Each of two books side by side has a view of its own; the one asked about is the touched one's.
    private val epubColumnsLandscape: Boolean get() = epubLandscapeOf[model] == true
    private val onyxReceiver by lazy {
        OnyxSystemReceiver { event ->
            when (event) {
                is OnyxSystemEvent.NotificationPanelChanged -> {
                    onyxNotificationOpen = event.open
                    if (!event.open && !onyxFloatMenuOpen) {
                        booxDisplay?.refresh(window.decorView)
                        refreshFrontLightIfVisible()
                    }
                }
                is OnyxSystemEvent.FloatMenuConflictChanged -> onyxFloatMenuOpen = event.open
                OnyxSystemEvent.ScreenTurnedOn -> booxDisplay?.refresh(window.decorView)
            }
            updateNativePenFocus()
        }
    }
    /** The folder an earlier build saved that the open folder picker is choosing again, if any. */
    private var relinkingFolder: String? = null
    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val previous = relinkingFolder
        relinkingFolder = null
        if (uri == null) return@registerForActivityResult
        if (previous != null) primary.relinkFolder(previous, uri) else primary.addFolder(uri)
    }
    private val dictionaryPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        if (files.isNotEmpty()) model.importDictionary(files)
    }
    private val bookPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        if (files.isNotEmpty()) primary.addBooks(files)
    }
    private val relinkPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) primary.relinkFile(uri)
    }
    private val fontPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        model.importCustomFont(uris)
    }
    private val notesPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        model.finishNotesExport(uri)
    }
    private val notesMarkdownPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        model.finishNotesExport(uri)
    }
    private val notesTextPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        model.finishNotesExport(uri)
    }
    private val inkPdfPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        model.finishInkPdfExport(uri)
    }
    /** The reader whose notebook is being written out to a file: of two notebooks side by side, the one asked. */
    private var studyExportReader: ReadingModel? = null
    private fun finishStudyExport(uri: android.net.Uri?) {
        val reader = studyExportReader?.takeIf { it === primary.notebookBeside } ?: primary
        studyExportReader = null
        reader.finishStudyExport(uri)
    }
    private val studyExportPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        finishStudyExport(uri)
    }
    private val studyPdfPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        finishStudyExport(uri)
    }
    private val backupDestination = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) primary.backup(uri, restore = false)
    }
    // Asked once, when speech first starts; refusing it stops nothing, the notification is only not shown.
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        primary.setNotificationPromptOpen(false)
    }
    /** Where the paper of the page beside the book lies inside that page's own area, while one is shown. */
    private var sidePaper by mutableStateOf<InkProjection?>(null)

    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val permission = android.Manifest.permission.POST_NOTIFICATIONS
        if (checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val asked = getSharedPreferences("reading", MODE_PRIVATE)
        if (asked.getBoolean("notifications.asked", false)) return
        asked.edit().putBoolean("notifications.asked", true).apply()
        // The dialog pauses this screen; the model must not take that for the reader being left.
        primary.setNotificationPromptOpen(true)
        notificationPermission.launch(permission)
    }
    // A book waiting to go nearby while the reader is asked to let Fumiha start a hotspot.
    private var pendingNearby: Pair<Book, android.net.Uri>? = null
    private val hotspotPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        val (book, uri) = pendingNearby ?: return@registerForActivityResult
        pendingNearby = null
        primary.startNearbySend(book, uri, allowHotspot = granted.values.all { it })
    }
    private val backupSource = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) primary.backup(uri, restore = true)
    }
    private var pendingCustomTemplateCallback: ((String) -> Unit)? = null
    private val customTemplatePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val callback = pendingCustomTemplateCallback
        pendingCustomTemplateCallback = null
        if (uri != null) primary.importCustomTemplate(uri, callback)
    }
    // The system photo picker reads the chosen image for the app; no storage permission is needed.
    private val profilePhotoPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) primary.importProfilePhoto(uri)
    }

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

    override fun onCreate(savedInstanceState: Bundle?) {
        supportFragmentManager.expectRestoredEpubViews()
        super.onCreate(savedInstanceState)
        windowSharing.refresh()
        supportFragmentManager.keepEpubViewsOffline()
        supportFragmentManager.dropRestoredEpubViews()
        enableEdgeToEdge()
        primary.setDisplayCapabilities(booxDisplay != null, booxDisplay?.usesTemperatureControl == true)
        hideSystemBars()
        val callback = window.callback
        window.callback = object : Window.Callback by callback {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.action == KeyEvent.ACTION_DOWN) primary.noteReadingActivity()
                if (event.action == KeyEvent.ACTION_DOWN && wakeTimer.activity()) return true
                return dispatchShortcutKey(event) || dispatchReaderKey(event) || callback.dispatchKeyEvent(event)
            }

            override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
                foldPenToolsOnHover(event)
                return callback.dispatchGenericMotionEvent(event)
            }

            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    primary.noteReadingActivity()
                    swallowingWakeTouch = wakeTimer.activity()
                }
                if (swallowingWakeTouch) {
                    if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                        swallowingWakeTouch = false
                    }
                    return true
                }
                if (keepPenTouchFromViews(event)) return true
                val taken = edgeBack.takes(event, may = ::edgeGoesBack, picksWords = pageShown(model.state)) { ended ->
                    handPageToFinger(ended)
                    callback.dispatchTouchEvent(ended)
                }
                if (taken) return true
                handPageToFinger(event)
                return callback.dispatchTouchEvent(event)
            }
        }
        setContent {
            val state = model.state
            // Whether the phone is in its dark appearance, and the ground the whole app is read on:
            // a reader's choice of paper holds for the library and the notebooks as it does for the page.
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val ground = state.readingBackground()
            androidx.compose.runtime.DisposableEffect(systemDark) {
                io.github.zaryob.fumiha.state.SystemAppearance.dark = systemDark
                onDispose { }
            }
            val groundTablet = io.github.zaryob.fumiha.core.ui.tabletLayout()
            androidx.compose.runtime.DisposableEffect(ground, groundTablet) {
                io.github.zaryob.fumiha.core.ui.useGround(ground, groundTablet)
                onDispose { }
            }
            // The tour is a world of its own drawn over this one; the app's state is never replaced
            // and never written by it. Nothing remembers that it was seen.
            var tourOpen by remember { mutableStateOf(false) }
            var tourLeaving by remember { mutableStateOf(false) }
            val settingsShown = state.s("screen") == "settings"
            LaunchedEffect(settingsShown, state.b("r.tool.importing")) {
                if (settingsShown) primary.refreshDictionarySources()
            }
            LaunchedEffect(state.b("r.menu"), state.s("r.panel"), state.s("r.more")) {
                refreshFrontLightIfVisible()
            }
            // The screen stays on while a book is open; with a sleep timer it goes dark once left untouched.
            val reading = state.s("screen") == "reader"
            val keepAwake = reading && state.b("opt.awake", true)
            val sleepMinutes = state.i("opt.sleep", DEFAULT_SLEEP_MINUTES)
            val readingAloud = state.b("r.tts") && !state.b("r.ttsPaused")
            LaunchedEffect(keepAwake, sleepMinutes, readingAloud) {
                wantedSleep = when {
                    booxDisplay == null || !keepAwake -> null
                    readingAloud || sleepMinutes <= 0 -> DeviceSleepTime.NEVER
                    else -> sleepMinutes * 60_000
                }
                updateDeviceSleep()
            }
            LaunchedEffect(keepAwake, sleepMinutes, deviceSleepHeld) {
                val deviceSleep = if (booxDisplay != null) deviceSleepTime.own.toLong()
                    .coerceAtLeast(if (deviceSleepHeld) sleepMinutes * 60_000L else 0L) else android.provider.Settings.System.getLong(
                    contentResolver, android.provider.Settings.System.SCREEN_OFF_TIMEOUT, 0L)
                wakeTimer.run(keepAwake, sleepMinutes * 60_000L, deviceSleep, busy = { model.state.b("r.tts") })
            }
            // Paused, nothing plays, and the volume keys would otherwise set the ringer.
            val voiceKeys = listening
            LaunchedEffect(voiceKeys) {
                volumeControlStream = if (voiceKeys) AudioManager.STREAM_MUSIC else AudioManager.USE_DEFAULT_STREAM_TYPE
            }
            ReportDrawnWhen {
                state.catalog?.loading == false && (intent.action != Intent.ACTION_VIEW ||
                    model.document != null || state.b("r.err") || state.s("msg").isNotBlank())
            }
            val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            LaunchedEffect(landscape) { primary.setLandscape(landscape) }
            // A book of fixed pages is held its own way; flowing books share theirs.
            val direction = when {
                state.s("screen") !in listOf("reader", "zones", "qbset") -> null
                model.document is FixedPageDocument -> state.s("r.pdf.direction")
                model.document != null -> state.s(io.github.zaryob.fumiha.reader.FLOW_SCREEN_DIRECTION).ifEmpty { "system" }
                else -> null
            }
            LaunchedEffect(direction) {
                val orientation = when (direction) {
                    "landscape" -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                    "portrait" -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
                if (requestedOrientation != orientation) requestedOrientation = orientation
                // Some e-ink firmware keeps the screen as its own settings have it whatever an app
                // asks. Saying so beats a choice that silently does nothing.
                if (direction == "landscape" || direction == "portrait") {
                    kotlinx.coroutines.delay(1500)
                    val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                    if (landscape != (direction == "landscape")) model.report(getString(R.string.orientation_held_by_device))
                }
            }
            // Back is the app's for as long as something is open; with nothing left it leaves the app.
            // A gesture shows the library's screen underneath while the finger is still down.
            val backSwipe = remember { io.github.zaryob.fumiha.core.ui.BackSwipe() }
            io.github.zaryob.fumiha.reader.SwipeBackHandler(
                enabled = model.backLayer() != io.github.zaryob.fumiha.state.BackLayer.Leave,
                swipe = backSwipe,
                follows = { model.backLayer().let { it.changesScreen || it.closesSheet } || model.backLeavesBook() },
            ) { dispatch("back") }
            val overlayBounds = remember { mutableStateMapOf<String, BooxRect>() }
            val refreshDocument = model.document.takeIf { state.s("screen") == "reader" }
            val refreshProfile = state.s("r.rf.mode")
            val pdfTextVisible = model.pdfText != null
            // A notebook on its own screen is written on as a book page is, so it updates the panel in the
            // same grey waveform: the device's fast one left a charcoal or pencil stroke thin and pale
            // once the pen engine handed it over.
            val notebookScreen = state.s("screen") == "notes"
            DisposableEffect(refreshDocument != null, refreshDocument is ComicDocument, refreshProfile, pdfTextVisible, notebookScreen) {
                val view = window.decorView
                val readerMode = booxDisplay?.takeIf { refreshDocument != null || notebookScreen }
                readerMode?.applyReaderUpdateMode(view, refreshProfile,
                    textPage = refreshDocument != null && refreshDocument !is ComicDocument)
                onDispose { readerMode?.restoreUpdateMode(view) }
            }
            // While the pen is on, the pen engine holds the screen and lets the bars through faint and
            // see-through. When a bar or panel opens or closes, the pen session hands the screen back
            // with the handwriting repaint, which redraws without the full black flash.
            val penOn = state.b("r.pen.on")
            val barKey = listOf(state.penExpanded(), state.b("r.menu")) to state.s("r.pen.sub") + state.s("r.pen.tool")
            val previousBars = remember { arrayOf(barKey) }
            LaunchedEffect(barKey) {
                val changed = previousBars[0] != barKey
                previousBars[0] = barKey
                if (!changed || !penOn || refreshDocument == null) return@LaunchedEffect
                // Wait for the pen session to take the new bar bounds; a just-picked pen may still be starting.
                // A fold means the pen is on its way down, and once it writes the bar stays on the
                // panel until it lifts, so that first wait is kept short.
                repeat(8) { attempt ->
                    delay(if (attempt == 0 && !model.state.penToolsOpen()) PEN_FOLD_FLUSH_DELAY_MS else PEN_BAR_FLUSH_DELAY_MS)
                    if (onyxPenSession?.requestPanelFlush(fullClear = false) == true) return@LaunchedEffect
                }
            }
            // Another book, the library, or a notebook coming or going: one full refresh once it is drawn.
            val shownView = panelView(state.s("screen"), state.i("r.book"), state.b("r.loading"),
                state.b("r.scrap.full"), state.s("r.split").let { if (it == "ink") "text" else it })
            val previousView = remember { arrayOf(shownView ?: "") }
            LaunchedEffect(shownView) {
                val now = shownView ?: return@LaunchedEffect
                val before = previousView[0]
                previousView[0] = now
                if (booxDisplay == null || !leavesGhostsBehind(before, now)) return@LaunchedEffect
                delay(NOTEBOOK_SWITCH_REFRESH_MS)
                cleanPanel()
            }
            var nativeStylusActive by remember { mutableStateOf(false) }
            val nativeLivePreview = remember { mutableStateOf<NativeInkPreview?>(null) }
            // A shape the app draws under the pen reaches the panel area by area, in the fast waveform.
            val inkPreviewRepaint = remember(booxDisplay) { booxDisplay?.let { InkPreviewRepaint(it, window.decorView) } }
            DisposableEffect(inkPreviewRepaint) { onDispose { inkPreviewRepaint?.finish() } }
            // A BOOX is e-ink, and so is a reader of another make whose owner says so: they keep their
            // own colours, and nothing moves on them, nor when the reader or Android asks for less motion.
            val eInkScreen = booxDisplay != null || state.b("r.epd") || state.b("opt.eink")
            val motion = motionAllowed(eInk = eInkScreen, reduceMotion = state.b("opt.reduceMotion"))
            val windowFold = rememberWindowFold(this@ReadingActivity)
            ProvideWindowLayout(
                fold = windowFold.fold,
                folds = windowFold.folds,
                posture = windowFold.posture,
                sharesScreen = windowSharing.sharesScreen,
                hasCoverScreen = true,
            ) {
            val window = LocalWindowLayout.current
            io.github.zaryob.fumiha.core.ui.useLook(eInk = eInkScreen, colour = state.markColors)
            LaunchedEffect(window.widthDp, window.heightDp, window.threePanels) {
                if (window.isSpecified) primary.noteWindowLayout(window.widthDp, window.heightDp, window.threePanels)
            }
            // A flip phone's cover screen asks for the open book's cover while the library is not on screen.
            val coverRevision by model.coverChanges.collectAsStateWithLifecycle()
            val readerCovers = remember(coverRevision) {
                io.github.zaryob.fumiha.reader.ReaderCoverLoader(coverRevision) { id -> model.cover(id)?.asImageBitmap() }
            }
            // A phone's contents show the pages of a book of fixed pages small.
            val pagePictures = remember(model) {
                io.github.zaryob.fumiha.reader.ReaderPagePictures { _, page ->
                    (model.document as? FixedPageDocument)?.let { pages ->
                        withContext(PAGE_PICTURES) {
                            try {
                                pages.thumbnail(page)?.asImageBitmap()
                            } catch (stopped: CancellationException) {
                                throw stopped
                            } catch (_: Exception) {
                                null
                            }
                        }
                    }
                }
            }
            // The one pen a book and a notebook beside it share; its bar lives in the notebook.
            val notebookPenLink = remember { io.github.zaryob.fumiha.reader.NotebookPenLink() }
            // Its bar is still open after the activity is made again for a turned or resized window.
            io.github.zaryob.fumiha.reader.NotebookPenBarLasts(
                io.github.zaryob.fumiha.reader.notebookPlace(notebookReader.state, window.threePanels),
                primary.scrapbook, model.scrapbook, primary.notebookBeside?.scrapbook,
                onLeave = { io.github.zaryob.fumiha.reader.penAfterNotebook(model.state)?.let(::dispatch) },
            )
            PrototypeTheme(
                state.s("labels") == "all",
                state.leftHand,
                // The library's one quiet way in; nothing else can start the tour.
                { action -> if (action == "tour") { tourLeaving = false; tourOpen = true } else dispatch(action) },
                motion,
            ) {
                Box(Modifier.fillMaxSize()) {
                CompositionLocalProvider(
                    io.github.zaryob.fumiha.reader.LocalNotebookPen provides notebookPenLink,
                    io.github.zaryob.fumiha.core.ui.LocalEInk provides eInkScreen,
                    androidx.compose.foundation.LocalIndication provides
                        if (eInkScreen) io.github.zaryob.fumiha.core.ui.EInkPressIndication else androidx.compose.foundation.LocalIndication.current,
                    io.github.zaryob.fumiha.reader.LocalReaderCover provides readerCovers,
                    io.github.zaryob.fumiha.reader.LocalReaderPagePictures provides pagePictures,
                    LocalCustomTemplateBitmap provides { id ->
                        primary.templateBitmapRevision
                        primary.customTemplateBitmap(id)
                    },
                    LocalPickCustomTemplateFile provides { onImported ->
                        pendingCustomTemplateCallback = onImported
                        try {
                            customTemplatePicker.launch(arrayOf("image/*", "application/pdf"))
                        } catch (_: ActivityNotFoundException) {
                            pendingCustomTemplateCallback = null
                            model.report(getString(R.string.tools_open_file_error))
                        }
                    },
                    io.github.zaryob.fumiha.core.ui.LocalBackSwipe provides backSwipe,
                    LocalNotebookPane provides { modifier, placement ->
                        val reader = notebookReader
                        val besideNotebook = primary.notebookBeside
                        val beneath = io.github.zaryob.fumiha.library.LocalStateBeneath.current
                        // Two notebooks side by side are drawn each from its own reader.
                        if (beneath != null) ScrapbookPane(reader, beneath, placement, modifier, {})
                        else if (placement == "full" && besideNotebook != null) {
                            NotebookPairPane(primary, besideNotebook, modifier, ::dispatchOnNotebook)
                        } else ScrapbookPane(reader, reader.state, placement, modifier, ::dispatch)
                    },
                    LocalNativeStylusInput provides nativeStylusActive,
                    io.github.zaryob.fumiha.reader.LocalFingerBesidePen provides fingerBesidePen(state),
                    io.github.zaryob.fumiha.reader.LocalPenOnlyDrawing provides (booxDisplay != null),
                    io.github.zaryob.fumiha.reader.LocalInkPreviewFrame provides inkPreviewRepaint,
                    io.github.zaryob.fumiha.reader.LocalLiveNotePad provides liveNotePad,
                    LocalNativeStrokeRenderer provides nativeStrokeRenderer,
                    LocalNativeLiveInkPreview provides nativeLivePreview,
                    LocalMarkSnapper provides { samples, tool -> model.snapPageMark(state.i("r.page"), tool, samples) },
                    LocalOverlayBounds provides { key, rect ->
                        if (rect == null) {
                            overlayBounds.remove(key)
                        } else {
                            overlayBounds[key] = BooxRect(
                                rect.left.roundToInt(),
                                rect.top.roundToInt(),
                                rect.right.roundToInt(),
                                rect.bottom.roundToInt(),
                            )
                        }
                    },
                ) {
                    // A phone's camera stands in the screen's top edge; nothing is drawn under it.
                    val aroundCamera = if (state.s("screen") == "reader" && state.readingBackground() == "night") Color.Black else Paper
                    // On BOOX the page stays where it is, as the pen engine is told of it in the screen's own measures.
                    val clearOfBars = systemBarsStay() && booxDisplay == null
                    // One padding for both: two that follow each other's insets kept each other busy without end.
                    val edges = if (clearOfBars) WindowInsets.displayCutout.union(WindowInsets.systemBars) else WindowInsets.displayCutout
                    Box(Modifier.fillMaxSize().background(aroundCamera).padding(edges.asPaddingValues()).background(Paper)) {
                        // Of two notebooks side by side each sheet is the pen's: the one input writes on both.
                        val pairReader = primary.notebookBeside?.takeIf { state.s("screen") == "notes" }
                        val pairSheet = pairReader?.scrapbook?.penSheet
                        val ownSheet = notebookReader.scrapbook.penSheet
                        val penSheet = ownSheet ?: pairSheet
                        val penNotebook = if (ownSheet != null) notebookReader.scrapbook else pairReader?.scrapbook
                        // A notebook stands beside the book: the one raw input belongs to both, so
                        // the notebook's session is given the page too, not just its own sheet.
                        val notebookBeside = io.github.zaryob.fumiha.reader.notebookBesideBook(
                            state.s("r.split").let { if (it == "ink") "text" else it }, window.threePanels,
                            // Behind its tab the notebook is alone on the screen, or the book is.
                        ) && !state.b("r.scrap.full") && !state.notebookInTab()
                        val penModal = model.bookMap != null || model.pdfText != null || model.pdfOcr != null || calibre.visible
                        // The pen engine draws on one surface at a time. Beside a book with its pen
                        // picked, the notebook's sheet has it, even if the book's own pen was out.
                        // Shapes and fills are drawn by the app, which shows them as they are dragged.
                        if (booxDisplay != null && penSheet != null && penNotebook != null &&
                            state.notebookTool() !in PREVIEWED_PEN_TOOLS &&
                            (!state.b("r.pen.on") || notebookPenLink.penPicked) && state.s("r.tool.mode").isEmpty()) {
                            NotebookPenHost(
                                booxDisplay!!, penNotebook, penSheet,
                                besideNotebook = pairReader?.scrapbook?.takeIf { ownSheet != null && pairSheet != null },
                                besideSheet = pairSheet?.takeIf { ownSheet != null },
                                // Beside the book both surfaces' bars are the engine's to leave free;
                                // alone, the notebook keeps its pen button and the bar that opens from it.
                                // The notebook's own pane is one of them for the page's pen; here it is
                                // where this pen writes, so it is never left out.
                                if (notebookBeside) io.github.zaryob.fumiha.boox.penExcludedAreas(overlayBounds, notebookWritable = true)
                                else io.github.zaryob.fumiha.boox.notebookAloneExcludedAreas(overlayBounds),
                                bookRegion = overlayBounds["inkViewport"],
                                bookBeside = notebookBeside,
                                hasModal = penModal,
                                // The notebook's session reports for the page as well while it
                                // writes there; the page's own layers then stand aside for it.
                                onPagePenAvailability = { available ->
                                    nativeStylusActive = available
                                    penEngineActive = available
                                },
                            )
                        } else if (notebookReader.scrapbook.nativePen || pairReader?.scrapbook?.nativePen == true) {
                            androidx.compose.runtime.SideEffect {
                                notebookReader.scrapbook.nativePen = false
                                pairReader?.scrapbook?.nativePen = false
                            }
                        }
                        val livePadBounds = liveNotePad.bounds
                        // The pad in front: the live note's, or a highlight's note card over it.
                        val padInFront = if (liveNotePad.prefix == "note") {
                            state.s("r.tool.mode") in listOf("selectionNote", "annotationNote")
                        } else {
                            state.liveNoteOpen() && state.s("r.tool.mode").isEmpty()
                        }
                        if (booxDisplay != null && livePadBounds != null && penSheet == null && padInFront && !state.b("r.pen.on")) {
                            LiveNotePenHost(booxDisplay!!, livePadBounds, liveNotePad.place ?: livePadBounds, overlayBounds.filterKeys { it in NOTE_PEN_OVERLAYS }.values.toList())
                        } else if (liveNotePad.nativePen) {
                            androidx.compose.runtime.SideEffect { liveNotePad.nativePen = false }
                        }
                        when (state.s("screen")) {
                            "reader", "zones", "qbset" -> {
                                val document = model.document
                                // The pen engine is wanted while any page on screen can be written on.
                                val writable = listOfNotNull(primary.document, primary.beside?.document).any { it is FixedPageDocument || it is EpubDocument }
                                if (booxDisplay != null && writable && state.s("screen") == "reader") {
                                    OnyxHardwarePenHost(
                                        boox = booxDisplay!!,
                                        state = state,
                                        region = overlayBounds["inkViewport"],
                                        areas = overlayBounds.toMap(),
                                        hasModal = penModal,
                                        notebookBeside = notebookBeside,
                                        onAvailabilityChanged = {
                                            // Beside the notebook its session owns the one pen input,
                                            // and it reports for the page as well as the sheet.
                                            if (!notebookBeside) {
                                                nativeStylusActive = it
                                                penEngineActive = it
                                            }
                                        },
                                        onLivePreview = { nativeLivePreview.value = it },
                                    )
                                }
                                // Each book's page is drawn by its own reader and made once: touched
                                // or not, alone or beside another, the same view is moved to its
                                // place. A book made anew there stood empty and had to find its page again.
                                val pages = remember { mutableMapOf<ReadingModel, @Composable (Modifier) -> Unit>() }
                                val second = primary.beside
                                val pageOf = { reader: ReadingModel -> pages.getOrPut(reader) { bookPage(reader) } }
                                androidx.compose.runtime.SideEffect { pages.keys.retainAll { it === primary || it === primary.beside } }
                                val other = second?.let { if (primary.besideFront) primary else it }
                                val frontPage = remember(model) { pageOf(model) }
                                val otherPage = remember(other) { other?.let(pageOf) }
                                PrototypeReader(
                                    primary.frontState(),
                                    comparisonContent = { modifier -> ComparisonPage(primary.comparisonDocument, primary.state, modifier) },
                                    pageContent = frontPage,
                                    companion = if (other != null && otherPage != null) {
                                        io.github.zaryob.fumiha.reader.ReaderCompanion(
                                            other.state, { action -> dispatchOn(other, action) }, otherPage,
                                            snapMark = { samples, tool -> other.snapPageMark(other.state.i("r.page"), tool, samples) },
                                        )
                                    } else null,
                                )
                                model.bookMap?.let { BookMap(it, ::dispatch) }
                                if (document is PdfDocument) model.pdfText?.let { snapshot ->
                                    val onPageDisplayed: ((View) -> Unit)? = if (state.b("r.epd")) {
                                        { view -> onDisplayPage(document, snapshot.page.toString(), view) }
                                    } else null
                                    PdfTextView(snapshot, ::dispatch, onPageDisplayed) { figure ->
                                        document.renderFigure(snapshot.page, figure)
                                    }
                                }
                                model.pdfOcr?.let { io.github.zaryob.fumiha.reader.TabletBookCloth(state) { PdfOcrView(it, ::dispatch) } }
                            }
                            else -> {
                                // The library is idle: let the first book opened find its engine ready.
                                WarmUpWebViewOnIdle { state.s("screen") != "reader" && model.document == null }
                                val revision by model.coverChanges.collectAsStateWithLifecycle()
                                val covers = remember(revision) { CatalogCovers(revision) { id -> model.cover(id)?.asImageBitmap() } }
                                val profilePhoto = remember {
                                    ProfilePhotoLoader { name -> primary.profilePhoto(name)?.asImageBitmap() }
                                }
                                CompositionLocalProvider(
                                    LocalCatalogCovers provides covers,
                                    LocalProfilePhoto provides profilePhoto,
                                ) {
                                    PrototypeLibrary(state)
                                }
                            }
                        }
                        io.github.zaryob.fumiha.reader.HeldPageOverlay(primary.state, primary.heldPage) { primary.heldPage = null }
                        io.github.zaryob.fumiha.library.BookOpeningOverlay(state)
                        io.github.zaryob.fumiha.library.NearbyReceiveDialog(state)
                        io.github.zaryob.fumiha.library.SyncOfferDialog(state, primary.syncOfferGate)
                        val dragQuote = primary.activeScrapDragQuote()
                        val gripHeld = model.selectionDragging && state.s("r.tool.mode") == "selection"
                        io.github.zaryob.fumiha.reader.ToolSheets(state, held = gripHeld) {
                            if (!gripHeld) ReaderToolDialog(state, model.selectionAnchor, dragHandle = if (dragQuote == null) null else {
                                { ScrapbookDragHandle(notebookReader.scrapbook, dragQuote, onClick = { dispatch("scrapAdd:split") },
                                    onDrop = { dispatch("dismissTool") }) }
                            }, dispatch = ::dispatch)
                        }
                        val exportedUri = state.s("exportedFileUri")
                        if (exportedUri.isNotEmpty()) {
                            LaunchedEffect(exportedUri) {
                                delay(LONG_MESSAGE_MS)
                                dispatch("set:exportedFileUri:")
                            }
                            val exportedName = state.s("exportedFileName").ifEmpty { exportedUri }
                            if (io.github.zaryob.fumiha.reader.selectionMenuIsSheet() || exportedNoticeOnTablet(state)) ExportedFileNotice(
                        state, fileName = exportedName, onOpen = { dispatch("openExportedFile") }, onDismiss = { dispatch("set:exportedFileUri:") },
                    ) else Row(
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    // Above the menu's strip and the pages' status lines, never over their words.
                                    .padding(start = 16.dp, end = 16.dp, bottom = 108.dp)
                                    .widthIn(max = 520.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    // A grey plane on a tablet, a framed one elsewhere.
                                    .then(if (io.github.zaryob.fumiha.core.ui.tabletLayout()) Modifier.background(io.github.zaryob.fumiha.core.ui.PaperTint)
                                    else Modifier.background(io.github.zaryob.fumiha.core.ui.PaperLift)
                                        .border(1.5.dp, io.github.zaryob.fumiha.core.ui.Ink, RoundedCornerShape(10.dp)))
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    stringResource(R.string.tools_export_saved_named, exportedName),
                                    Modifier.weight(1f),
                                    color = io.github.zaryob.fumiha.core.ui.Ink,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    // On one line a phone cut the name before the word that says what happened to it.
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Box(
                                    Modifier.heightIn(min = io.github.zaryob.fumiha.core.ui.touchSize(40.dp)).clip(RoundedCornerShape(6.dp))
                                        .then(if (io.github.zaryob.fumiha.core.ui.tabletLayout()) Modifier
                                        else Modifier.border(1.dp, io.github.zaryob.fumiha.core.ui.Ink, RoundedCornerShape(6.dp)))
                                        .clickable(role = Role.Button) { dispatch("openExportedFile") }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(stringResource(R.string.tools_export_open_file), color = io.github.zaryob.fumiha.core.ui.Ink,
                                        fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                Box(
                                    Modifier.heightIn(min = io.github.zaryob.fumiha.core.ui.touchSize(40.dp)).clip(RoundedCornerShape(6.dp))
                                        .clickable(role = Role.Button) { dispatch("set:exportedFileUri:") }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(stringResource(ReaderR.string.tools_close), color = Color(0xFF5A5750), fontSize = 13.sp)
                                }
                            }
                        }
                        // One sentence at a time on e-ink: each new sentence redraws only its own area,
                        // and the whole screen flashes as often as the reader's full-refresh setting says.
                        val singleSentence = state.s("r.ttsFull").takeIf { state.b("r.ttsSingle") && state.b("r.tts") }
                        LaunchedEffect(singleSentence) {
                            if (singleSentence != null && booxDisplay != null) onSingleSentence(singleSentence)
                        }
                        CalibreCatalogDialog(calibre)
                        LegacyFolderDialog(state, ::dispatch)
                        FasterVoiceDialog(state, ::dispatch)
                        SleepPermissionDialog(state, ::dispatch)
                    }
                }
                if (tourOpen) {
                    BackHandler { tourLeaving = true }
                    // Drawn over the app, on its own state, and thrown away when it closes.
                    Box(Modifier.fillMaxSize().background(Paper)) {
                        DemoTourScreen(
                            onClose = { addBook, sample ->
                                tourOpen = false
                                sample?.let(primary::keepSampleBook)
                                if (addBook) dispatch("catalog:openFile")
                            },
                            // The sample page is set by the reader's own text page, with the
                            // person's reading settings, read once and never written back.
                            page = { page, pageModifier -> TourBookPage(page, pageModifier) },
                            reading = state,
                            library = { tourState, libraryModifier -> PrototypeLibrary(tourState, libraryModifier) },
                            leaving = tourLeaving,
                        )
                    }
                }
                }
            }
            }
        }
        if (savedInstanceState == null) openIncoming(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openIncoming(intent)
    }

    private fun openIncoming(intent: Intent) {
        if (intent.action != Intent.ACTION_VIEW) return
        val data = intent.data ?: return
        when {
            primary.isDriveAnswer(data) -> primary.finishDriveSignIn(data)
            data.scheme == "fumiha" && data.host == "receive" -> primary.receiveNearby(data)
            data.scheme == "content" -> primary.openFile(data, intent.type)
            data.scheme == "fumiha" && data.host == "open" -> {
                val bookId = data.getQueryParameter("bookId").orEmpty()
                // A link without a page, as from the home screen card, opens where the reader left off.
                val page = data.getQueryParameter("page")?.toIntOrNull()?.takeIf { it > 0 }
                when {
                    bookId.isEmpty() -> Unit
                    // The app icon's Listen opens the book and goes on reading it aloud.
                    data.getQueryParameter("listen") == "1" -> primary.listenDeepLink(bookId)
                    else -> primary.openDeepLink(bookId, page)
                }
            }
            // The home screen widgets: the library, a notebook, all notebooks, or a new one.
            data.scheme == "fumiha" && data.host == "library" -> {
                BookOpening.leaveQuietly()
                primary.dispatch("libDirect")
            }
            data.scheme == "fumiha" && data.host == "notes" -> when {
                data.path == "/new" -> primary.openNewNotebook(getString(R.string.widget_new_notebook_title))
                else -> primary.openNotebook(data.getQueryParameter("id"))
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
            refreshFrontLightIfVisible()
        }
        updateNativePenFocus()
    }

    override fun onStart() {
        super.onStart()
        wakeTimer.returned()
        primary.forgetStoredDrafts()
        primary.backInApp()
        if (booxDisplay != null) {
            onyxReceiver.register(this)
            for (light in listOf("screen_ctm_brightness", "screen_ctm_temperature")) {
                contentResolver.registerContentObserver(android.provider.Settings.System.getUriFor(light), false, lightWatch)
            }
        }
        primary.onNotificationNeeded = ::askForNotifications
        primary.onSleepPermission = ::openSleepPermission
        primary.pagePicture = ::pictureOfEpubPage
        io.github.zaryob.fumiha.core.ui.LeftPage.picturing = ::pictureLeftEpubPages
        io.github.zaryob.fumiha.core.ui.LeftPage.clearing = ::clearLeftEpubPages
        startSyncTicker()
    }

    override fun onStop() {
        wakeTimer.left()
        stopSyncTicker()
        if (booxDisplay != null) {
            onyxReceiver.unregister(this)
            contentResolver.unregisterContentObserver(lightWatch)
        }
        primary.onNotificationNeeded = null
        primary.onSleepPermission = null
        primary.pagePicture = null
        io.github.zaryob.fumiha.core.ui.LeftPage.picturing = null
        io.github.zaryob.fumiha.core.ui.LeftPage.clearing = null
        clearLeftEpubPages()
        // A reader that is really gone must not keep turning pages, whatever a pending dialog said.
        primary.setNotificationPromptOpen(false)
        readerResumed = false
        onyxNotificationOpen = false
        onyxFloatMenuOpen = false
        updateNativePenFocus()
        if (!isChangingConfigurations) {
            model.stopPdfOcr()
            primary.leftApp()
            // The app may not come back to a note that was being written.
            primary.keepOpenNote()
            primary.beside?.keepOpenNote()
            primary.storeDrafts()
        }
        primary.flushReaderEdits()
        // What was read and marked here reaches the other devices when the app is left.
        if (!isChangingConfigurations) primary.syncDrive(quiet = true, leaving = true)
        FumihaWidgets.refreshSoon(this)
        super.onStop()
    }

    private fun openSystemFolderPicker(start: android.net.Uri? = null) {
        val initial = start ?: primary.lastFolderUri()?.takeIf { it.scheme == "content" }
            ?: android.net.Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADocuments")
        try {
            folderPicker.launch(initial)
        } catch (_: ActivityNotFoundException) {
            model.report(getString(R.string.file_picker_missing))
        }
    }

    private fun openDictionaryPicker() {
        try {
            dictionaryPicker.launch(arrayOf("*/*"))
        } catch (_: ActivityNotFoundException) {
            model.report(getString(R.string.file_picker_missing))
        }
    }

    override fun onResume() {
        super.onResume()
        primary.setReaderForeground(true)
        readerResumed = true
        updateNativePenFocus()
        updateStandbyLock()
        updateDeviceSleep()
    }

    /** Asks for a quiet sync at once and then while the app stays on the screen; the model's own gap keeps it rare. */
    private fun startSyncTicker() {
        if (syncTicker?.isActive == true) return
        syncTicker = lifecycleScope.launch {
            while (true) {
                primary.syncDrive(quiet = true)
                delay(SYNC_TICK_MS)
            }
        }
    }

    private fun stopSyncTicker() {
        syncTicker?.cancel()
        syncTicker = null
    }

    /**
     * Folds the pen bar and its panels as the pen comes near a page, before it writes: once the
     * pen engine holds the screen, a panel folded at the first touch only went away when the pen
     * lifted. A pen held over a bar or panel leaves it open, so its buttons can still be pressed.
     */
    private fun foldPenToolsOnHover(event: MotionEvent) {
        if (event.getToolType(0) != MotionEvent.TOOL_TYPE_STYLUS) return
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_EXIT -> {
                penHoverFolded = false
                penHoverFromBar = false
            }
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> {
                // On a notebook, alone or beside a book, its session owns the pen input.
                (notebookPenSession ?: onyxPenSession)?.penHovered()
                if (penHoverFolded) return
                val x = event.x.roundToInt()
                val y = event.y.roundToInt()
                fun BooxRect.holds(margin: Int) = x in (left - margin)..(right + margin) && y in (top - margin)..(bottom + margin)
                val overBar = penHoverOverlays.any { it.holds(PEN_HOVER_MARGIN_PX) }
                if (event.actionMasked == MotionEvent.ACTION_HOVER_ENTER) penHoverFromBar = overBar
                // A pen that has just pressed a button on the bar stays in range as it lifts and passes
                // over the page: the panel it opened stays until the pen leaves or touches the page.
                if (penHoverFromBar || overBar || penHoverPages.none { it.holds(0) }) return
                penHoverFolded = foldPenBar()
            }
        }
    }

    /**
     * Whether a finger writes beside the BOOX pen: while the pen bar is open, and not under the touch
     * lock. A notebook that is being written on has the one bar on screen, also beside a book.
     */
    private fun fingerBesidePen(state: UiState): Boolean {
        if (booxDisplay == null || state.penPalmLock()) return false
        val notebooks = listOfNotNull(primary.scrapbook, model.scrapbook, primary.notebookBeside?.scrapbook).filter { it.penSheet != null }
        return if (notebooks.isNotEmpty()) notebooks.any { it.penBarOpen }
        else state.s("screen") == "reader" && state.b("r.pen.on") && state.penExpanded()
    }

    /** Tells the pen engine when a finger writes on a page it holds, so the finger's line is seen as it is drawn. */
    private fun handPageToFinger(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val x = event.x.roundToInt()
                val y = event.y.roundToInt()
                fun BooxRect.holds() = x in left..right && y in top..bottom
                fingerOnPenPage = event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER && penHoverPages.any { it.holds() } &&
                    penHoverOverlays.none { it.holds() } && fingerBesidePen(model.state)
                if (fingerOnPenPage) (notebookPenSession ?: onyxPenSession)?.fingerDown()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (fingerOnPenPage) {
                fingerOnPenPage = false
                (notebookPenSession ?: onyxPenSession)?.fingerUp()
            }
        }
    }

    /** Folds the bar the pen was picked from, the reader's or the notebook's. False when none was open. */
    private fun foldPenBar(): Boolean {
        val state = model.state
        val reader = !state.b("r.menu") && (state.penToolsOpen() || (state.b("r.pen.on") && state.penExpanded()))
        val notebooks = penHoverNotebooks.any { it.mode == "pen" && it.penBarOpen }
        if (!reader && !notebooks) return false
        // The engine takes the larger page without pausing.
        (notebookPenSession ?: onyxPenSession)?.expectFold()
        if (reader) dispatch("penFoldBar")
        penHoverNotebooks.forEach { it.foldPenBar() }
        return true
    }

    /**
     * The pen engine reads the pen itself, but the window is handed the same touch: on the page it
     * reached the book view, and a pen set down in a page-turn zone turned the page. While the engine
     * takes the pen, a pen touch on the page goes no further. The pen still presses the bars and
     * panels, and while the engine pauses the app's own ink layer still takes the stroke.
     */
    private fun keepPenTouchFromViews(event: MotionEvent): Boolean {
        val pen = event.getToolType(0).let { it == MotionEvent.TOOL_TYPE_STYLUS || it == MotionEvent.TOOL_TYPE_ERASER }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val surface = penSurface
            val x = event.x.roundToInt()
            val y = event.y.roundToInt()
            fun BooxRect.holds() = x in left..right && y in top..bottom
            swallowingPenTouch = pen && penEngineActive && surface != null && surface.holds() &&
                penHoverOverlays.none { it.holds() }
        }
        val swallow = swallowingPenTouch
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            swallowingPenTouch = false
        }
        return swallow
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Once the reader is out of sight (or the system runs short) its caches are only weight.
        @Suppress("DEPRECATION")
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) primary.trimMemory()
    }

    override fun onPause() {
        readerResumed = false
        updateNativePenFocus()
        updateStandbyLock()
        updateDeviceSleep()
        primary.setReaderForeground(false)
        super.onPause()
    }

    private fun updateStandbyLock() {
        val lock = standbyLock ?: return
        if (screenKeptOn && readerResumed) {
            if (!lock.isHeld) {
                lock.acquire()
            }
        } else if (lock.isHeld) {
            lock.release()
        }
    }

    /** Holds the device's auto-sleep time while a book is in front, and puts the device's own back after. */
    private fun updateDeviceSleep() {
        if (booxDisplay == null) return
        val wanted = wantedSleep.takeIf { readerResumed }
        if (wanted == null) {
            deviceSleepTime.release()
            return
        }
        // A device that waits as long by itself needs nothing.
        val refused = deviceSleepTime.own < wanted && !deviceSleepTime.hold(wanted)
        deviceSleepHeld = !refused
        primary.noteScreenHold(refused)
    }

    private fun openSleepPermission() {
        try {
            startActivity(Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:$packageName")))
        } catch (_: ActivityNotFoundException) {
            primary.report(getString(R.string.sleep_permission_nowhere))
        }
    }

    private fun updateNativePenFocus() {
        val foreground = readerResumed && hasWindowFocus() && !onyxNotificationOpen && !onyxFloatMenuOpen
        onyxPenSession?.setForeground(foreground)
        notebookPenSession?.setForeground(foreground)
        livePadPenSession?.setForeground(foreground)
    }

    private fun dispatchReaderKey(event: KeyEvent): Boolean {
        val state = model.state
        // Escape closes what is open and stops there; it never leaves the book, as Back can.
        if (event.keyCode == KeyEvent.KEYCODE_ESCAPE && event.action == KeyEvent.ACTION_DOWN &&
            state.s("screen") == "reader" && model.document != null
        ) {
            model.dispatch("escape")
            return true
        }
        val reading = state.s("screen") == "reader" && model.document != null && !state.b("r.menu") &&
            // A selection's menu does not hold the page: turning it puts the menu away.
            state.s("r.tool.mode").let { it.isEmpty() || it == "selection" || it == "annotation" } &&
            // The keys are the text box's while it is typed in, and the quick note's while that is open.
            !state.b("r.pen.textDraft.open") && !state.liveNoteOpen() &&
            !state.b("r.pdf.select") && model.bookMap == null &&
            model.pdfText == null && model.pdfOcr == null &&
            // The notebook's tab is in front: a page turned now would be turned unseen.
            !state.notebookTabInFront()
        if (!reading || !event.hasNoModifiers()) return false
        // Arrow keys adjust the thickness slider while the pen settings panel is open.
        val arrowPaging = state.s("r.split") != "text" && !(state.b("r.pen.on") && state.penPanel() == "style")
        // While a book is read aloud the volume keys are the voice's, as in any player.
        val volumePaging = state.b("opt.volKeys") && !listening
        val volumeDirection = if (state.b("opt.invKeys")) -1 else 1
        // In a right-to-left book the next page lies to the left, and so does the arrow that turns to it.
        val arrowDirection = if (state.rightToLeft) -1 else 1
        val direction = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (arrowPaging) -arrowDirection else 0
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (arrowPaging) arrowDirection else 0
            KeyEvent.KEYCODE_PAGE_UP -> if (arrowPaging) -1 else 0
            KeyEvent.KEYCODE_PAGE_DOWN -> if (arrowPaging) 1 else 0
            KeyEvent.KEYCODE_VOLUME_UP -> if (volumePaging) -volumeDirection else 0
            KeyEvent.KEYCODE_VOLUME_DOWN -> if (volumePaging) volumeDirection else 0
            else -> 0
        }
        if (direction == 0) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            model.dispatch("turn:$direction")
        }
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (model.state.s("screen") == "library") {
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> model.dispatch("lpage:-1")
                KeyEvent.KEYCODE_DPAD_RIGHT -> model.dispatch("lpage:1")
                else -> return super.onKeyDown(keyCode, event)
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    /**
     * The reader's keyboard shortcuts, beside the arrows and the volume keys the page has always
     * answered. A key the reader may not use here — a text field has it, or the screen is not the
     * reader — is left to the view that holds the keyboard.
     */
    private fun dispatchShortcutKey(event: KeyEvent): Boolean {
        val shortcut = readerShortcutFor(event.keyCode, event.metaState) ?: return false
        val state = model.state
        val paging = shortcut == ReaderShortcut.PageNext || shortcut == ReaderShortcut.PagePrevious
        // The arrows keep their own path, which knows the right-to-left book and the pen's slider.
        if (paging && event.keyCode != KeyEvent.KEYCODE_SPACE) return false
        val usable = when (shortcut) {
            ReaderShortcut.PageNext, ReaderShortcut.PagePrevious ->
                state.readerPageKeysFree() && model.document != null &&
                    model.bookMap == null && model.pdfText == null && model.pdfOcr == null
            ReaderShortcut.NewNote -> state.s("screen") == "reader" || state.s("screen") == "notes"
            else -> state.s("screen") == "reader" && model.document != null
        }
        if (!usable) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            readerShortcutAction(shortcut, state.i("r.page", 1), state.bookQuotes())?.let(::dispatch)
        }
        // The key is the reader's: holding it down does not let it through to a view.
        return true
    }

    /** Lists the reader's shortcuts where the system shows them, held under Meta and /. */
    override fun onProvideKeyboardShortcuts(
        data: MutableList<KeyboardShortcutGroup>,
        menu: Menu?,
        category: Int,
    ) {
        super.onProvideKeyboardShortcuts(data, menu, category)
        val previous = getString(ReaderR.string.reader_shortcut_previous_page)
        val next = getString(ReaderR.string.reader_shortcut_next_page)
        data += KeyboardShortcutGroup(
            getString(ReaderR.string.reader_shortcut_group),
            listOf(
                KeyboardShortcutInfo(previous, KeyEvent.KEYCODE_DPAD_LEFT, 0),
                KeyboardShortcutInfo(next, KeyEvent.KEYCODE_DPAD_RIGHT, 0),
                KeyboardShortcutInfo(next, KeyEvent.KEYCODE_SPACE, 0),
                KeyboardShortcutInfo(previous, KeyEvent.KEYCODE_SPACE, KeyEvent.META_SHIFT_ON),
            ),
        )
        // Ctrl combinations are the menu's to show; the helper reads them from the alphabetic keys.
        if (menu == null) return
        menu.removeGroup(SHORTCUT_GROUP)
        fun add(title: Int, key: Char, order: Int) {
            menu.add(SHORTCUT_GROUP, order + 1, order, title)
                .setAlphabeticShortcut(key, KeyEvent.META_CTRL_ON)
        }
        add(ReaderR.string.reader_shortcut_find, 'f', 0)
        add(ReaderR.string.reader_shortcut_new_note, 'n', 1)
        add(ReaderR.string.reader_shortcut_split_notebook, 'd', 2)
        add(ReaderR.string.reader_shortcut_previous_quote, '[', 3)
        add(ReaderR.string.reader_shortcut_next_quote, ']', 4)
    }

    /**
     * Hides the system's bars again whenever they are shown for good, and tells whether they stay all
     * the same. Asked for once, some phones forget it, as after the screen was locked, and their
     * navigation keys then lie over the app's own bar. Bars swiped in for a moment are not told of.
     */
    @Composable
    private fun systemBarsStay(): Boolean {
        val density = LocalDensity.current
        val bars = WindowInsets.systemBars
        val shown = bars.getTop(density) > 0 || bars.getBottom(density) > 0
        // The keyboard brings the navigation keys along, to be closed with.
        val typing = WindowInsets.ime.getBottom(density) > 0
        val focused = LocalWindowInfo.current.isWindowFocused
        var stay by remember { mutableStateOf(false) }
        LaunchedEffect(shown, typing, focused) {
            if (!shown || typing) stay = false
            else if (focused) {
                repeat(3) {
                    hideSystemBars()
                    delay(400)
                }
                stay = true
                while (true) {
                    delay(3_000)
                    hideSystemBars()
                }
            }
        }
        return stay
    }

    /** A book's or a notebook's page has the screen: its edges are the page's, to be turned, written on and pulled at. */
    private fun pageShown(state: UiState): Boolean =
        state.s("screen") == "reader" || state.s("screen") == "notes" && !state.b("notes.browse")

    /** How wide the left edge is that goes back, in pixels; 0 where the device has keys for that, and on BOOX. */
    private fun backEdge(): Int {
        if (booxDisplay != null) return 0
        val navigation = runCatching { android.provider.Settings.Secure.getInt(contentResolver, "navigation_mode", -1) }.getOrDefault(-1)
        val sides = androidx.core.view.ViewCompat.getRootWindowInsets(window.decorView)
            ?.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemGestures())
        return if (goesBackBySwipe(navigation, (sides?.left ?: 0) + (sides?.right ?: 0))) (BACK_EDGE_DP * resources.displayMetrics.density).roundToInt() else 0
    }

    /**
     * Hides the system's bars. While they are hidden the system does not go back by a swipe from the
     * side: the first one would only bring them in. So the left edge is the app's own (see [EdgeBack]),
     * and is kept from the system, which then neither shows its bars for a swipe there nor goes back a
     * second time for the same one. The other edges are the system's.
     */
    private fun hideSystemBars() {
        val view = window.decorView
        val edge = backEdge()
        edgeBack.edge = edge
        val screen = resources.displayMetrics
        val height = maxOf(view.width, view.height, maxOf(screen.widthPixels, screen.heightPixels))
        androidx.core.view.ViewCompat.setSystemGestureExclusionRects(
            view, if (edge > 0) listOf(android.graphics.Rect(0, 0, edge, height)) else emptyList(),
        )
        WindowCompat.getInsetsController(window, view).apply {
            // Swiped in, they leave again by themselves. By default they stayed, over the app's own bars.
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    /**
     * Whether a finger from the left edge goes back now. Over a page with the pen out, or with something
     * in hand that is dragged, it is the page's. Everywhere else it is Back's, also where that leaves the app.
     */
    private fun edgeGoesBack(): Boolean {
        val state = model.state
        if (!pageShown(state)) return true
        if (model.backLayer() in setOf(BackLayer.PenPanel, BackLayer.Pen, BackLayer.NotebookPen, BackLayer.Selection)) return false
        if (listOf("r.pdf.cropSelect", "r.pdf.regionSelect", "r.pdf.select").any(state::b)) return false
        if (state.s("screen") != "notes" && !state.b("r.scrap.full") && !state.notebookTabInFront()) return true
        return listOfNotNull(notebookReader, primary.notebookBeside).map { it.scrapbook }
            .none { it.mode == "pen" || it.penBarOpen || it.selection.isNotEmpty() }
    }

    private fun dispatch(action: String) {
        // Page turns and pen strokes that do not pass through the touch path still count as reading.
        // What the screen does by itself, taking a message away, is nobody's touch.
        if (action !in UNASKED) {
            wakeTimer.activity()
            // Anything done before the library is drawn leaves the sync question for the next launch.
            if (!action.startsWith("sync:")) primary.syncOfferGate.touched()
        }
        val inkEdit = action.startsWith("undo") || action.startsWith("redo") || action.startsWith("clearink")
        when {
            // A tap on the page puts an open selection away instead of turning the page under it, on a
            // PDF page as on any other.
            (action.startsWith("zone:") || action.startsWith("reader:tap:")) &&
                model.state.s("r.tool.mode") in listOf("selection", "annotation") ->
                model.dispatch("dismissTool")
            action.startsWith("reader:selectText:") -> {
                val parts = action.removePrefix("reader:selectText:").split(':')
                val x = parts.getOrNull(0)?.toFloatOrNull()
                val y = parts.getOrNull(1)?.toFloatOrNull()
                if (x != null && y != null) {
                    pagedRenderHandle.extractTargetAt(model.state.i("r.page"), x, y)?.let(model::selectPagedText)
                }
            }
            action == "openCalibre" -> calibre.open()
            action == "profile:choosePhoto" -> profilePhotoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
            action == "profile:removePhoto" -> primary.removeProfilePhotoDraft()
            // The draft photo is moved into place before the reducer saves its name.
            action == "profileSave" -> if (primary.commitProfilePhotoDraft()) model.dispatch(action)
            action == "profileCancel" -> {
                primary.discardProfilePhotoDraft()
                model.dispatch(action)
            }
            action == "back" && model.state.s("screen") == "profile" && model.state.b("profile.edit") -> {
                primary.discardProfilePhotoDraft()
                model.dispatch(action)
            }
            action == "catalog:import" || action == "catalog:importSystem" -> openSystemFolderPicker()
            action.startsWith("catalog:relinkFolder:") -> {
                val folder = action.removePrefix("catalog:relinkFolder:")
                relinkingFolder = folder
                openSystemFolderPicker(legacyFolderPickerStart(folder))
            }
            action == "openExportedFile" -> {
                val rawUri = model.state.s("exportedFileUri")
                val mime = model.state.s("exportedFileMime").ifEmpty { "text/markdown" }
                model.dispatch("set:exportedFileUri:")
                if (rawUri.isNotEmpty()) {
                    val intent = Intent(Intent.ACTION_VIEW)
                        .setDataAndType(android.net.Uri.parse(rawUri), mime)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    try {
                        startActivity(Intent.createChooser(intent, getString(R.string.tools_export_open_file)))
                    } catch (_: ActivityNotFoundException) {
                        model.report(getString(R.string.tools_open_file_error))
                    }
                }
            }
            action == "catalog:openFile" -> bookPicker.launch(arrayOf("*/*"))
            action == "relinkPickFile" -> relinkPicker.launch(arrayOf("*/*"))
            action == "catalog:exportBackup" -> backupDestination.launch("Fumiha-backup.json")
            action == "sync:later" -> primary.settleSyncOffer()
            action == "sync:drive" -> if (primary.driveConnected) primary.syncDrive(quiet = false) else {
                primary.settleSyncOffer()
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, primary.driveSignInUri()))
                } catch (_: ActivityNotFoundException) {
                    model.report(getString(R.string.sync_drive_failed), failed = true)
                }
            }
            // The copy on Drive cannot be brought back, so one tap is not enough to delete it.
            action == "sync:driveForget" -> android.app.AlertDialog.Builder(this)
                .setTitle(R.string.sync_forget_ask)
                .setMessage(R.string.sync_forget_ask_help)
                .setPositiveButton(R.string.sync_forget_yes) { _, _ -> primary.forgetDrive() }
                .setNegativeButton(R.string.sync_forget_no, null)
                .show()
            // The phone's settings have asked on their own page.
            action == "sync:driveForgetNow" -> primary.forgetDrive()
            action == "catalog:restoreBackup" -> backupSource.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
            action == "importDictionary" -> openDictionaryPicker()
            action.startsWith("textApp:") -> {
                val opens = textAppIntent(action.substringAfter(':'), model.state.s("r.tool.text"))
                model.dispatch("dismissTool")
                try {
                    if (opens != null) startActivity(opens)
                } catch (_: ActivityNotFoundException) {
                    model.report(getString(R.string.tools_text_app_error))
                } catch (_: SecurityException) {
                    model.report(getString(R.string.tools_text_app_error))
                }
            }
            action == "importFont" -> fontPicker.launch(arrayOf("font/*", "application/font-sfnt", "application/x-font-ttf", "application/x-font-otf", "*/*"))
            action == "copySelection" -> {
                // A card that is not about chosen words, such as a footnote's, copies the words it shows.
                (model.selectedText() ?: model.state.s("r.tool.text").takeIf { it.isNotBlank() })?.let { text ->
                    getSystemService(ClipboardManager::class.java).setPrimaryClip(
                        ClipData.newPlainText(getString(R.string.tools_mark_selection), text),
                    )
                }
                model.dispatch("dismissTool")
            }
            action == "copyTranslation" -> {
                val translated = model.state.s("r.translate.selResult")
                if (translated.isNotBlank()) {
                    getSystemService(ClipboardManager::class.java).setPrimaryClip(
                        ClipData.newPlainText(getString(R.string.tools_translate), translated),
                    )
                    model.report(getString(R.string.tools_translate_copy))
                }
            }
            action == "shareSelection" -> {
                model.selectedText()?.let { text ->
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    try {
                        startActivity(Intent.createChooser(send, getString(R.string.tools_share_selection)))
                    } catch (_: ActivityNotFoundException) {
                        android.widget.Toast.makeText(this, R.string.tools_share_selection_error, android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                model.dispatch("dismissTool")
            }
            action == "exportNotes" || action == "exportSelectedNotes" -> {
                val selectedOnly = action == "exportSelectedNotes"
                if (!model.tryDirectNotesExport(selectedOnly)) {
                    model.beginNotesExport(selectedOnly)?.let { filename ->
                        val picker = when {
                            filename.endsWith(".md") -> notesMarkdownPicker
                            filename.endsWith(".txt") -> notesTextPicker
                            else -> notesPicker
                        }
                        try {
                            picker.launch(filename)
                        } catch (_: ActivityNotFoundException) {
                            model.finishNotesExport(null)
                            model.report(getString(R.string.tools_notes_export_error))
                        }
                    }
                }
            }
            action == "exportInkPdf" -> model.beginInkPdfExport()?.let { filename ->
                try {
                    inkPdfPicker.launch(filename)
                } catch (_: ActivityNotFoundException) {
                    model.finishInkPdfExport(null)
                    model.report(getString(R.string.tools_notes_export_error))
                }
            }
            // Of two notebooks side by side, the one the menu is open on is written out.
            action == "exportStudyNote" -> primary.notebookFront.also { studyExportReader = it }.beginStudyExport()?.let { filename ->
                try {
                    (if (filename.endsWith(".pdf")) studyPdfPicker else studyExportPicker).launch(filename)
                } catch (_: ActivityNotFoundException) {
                    finishStudyExport(null)
                    model.report(getString(R.string.tools_study_export_error))
                }
            }
            action == "boox:refresh" || action == "quick:refresh" -> if (booxDisplay != null) {
                refreshDisplay()
            } else {
                window.decorView.postInvalidate()
                model.dispatch("refresh")
            }
            action == "rotateScreen" -> {
                val landscapeNow = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                // A PDF has its own direction setting, which is what turns the screen; turning it
                // behind that setting's back left the panel showing a direction the screen was not in.
                // On a notebook's own screen the book left open behind it has no say.
                val flowHeld = model.state.s(io.github.zaryob.fumiha.reader.FLOW_SCREEN_DIRECTION) in listOf("portrait", "landscape")
                if (model.document is FixedPageDocument && model.state.s("screen") == "reader") {
                    model.dispatch("set:r.pdf.direction:${if (landscapeNow) "portrait" else "landscape"}")
                } else if (model.document != null && flowHeld && model.state.s("screen") == "reader") {
                    // A flowing book that is held one way is turned by its setting too.
                    model.dispatch("set:${io.github.zaryob.fumiha.reader.FLOW_SCREEN_DIRECTION}:${if (landscapeNow) "portrait" else "landscape"}")
                } else {
                    requestedOrientation = if (landscapeNow) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                }
                model.dispatch("set:r.menu:false")
            }
            action.startsWith("boox:setLight:") -> {
                val channel = action.removePrefix("boox:setLight:").substringBefore(':')
                val index = action.substringAfterLast(':').toIntOrNull() ?: return
                if (channel in listOf("cold", "warm")) applyFrontLightStep(channel == "warm", index)
            }
            action.startsWith("catalog:nearby:") -> {
                val book = action.substringAfterLast(':').toIntOrNull()?.let(model::book) ?: return
                val (source, folder) = model.scopeLocation(book)
                val uri = bookUri(this, book, source, folder)
                when {
                    uri == null -> model.report(getString(R.string.nearby_no_book))
                    // On no Wi-Fi the phone offers a hotspot of its own, which Android lets it start only when allowed.
                    NearbyShare.localAddress(this) == null -> {
                        pendingNearby = book to uri
                        hotspotPermission.launch(
                            if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
                            else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    }
                    else -> primary.startNearbySend(book, uri)
                }
            }
            action.startsWith("catalog:external:") || action.startsWith("catalog:share:") -> {
                val book = action.substringAfterLast(':').toIntOrNull()?.let(model::book) ?: return
                val (source, folder) = model.scopeLocation(book)
                val message = if (action.startsWith("catalog:share:")) shareBook(this, book, source, folder)
                else openBook(this, book, source, folder, true) { model.openedExternally(book) }
                model.report(message)
            }
            // Two columns are another layout, and the ink written on the one page belongs to it:
            // a chapter with ink that does not know its text asks before the pages move under it.
            // The iOS reader asks about any ink, in FumihaIosBridge.warnBeforeLayoutChange.
            action.startsWith("set:r.a.cols:") && columnsChangeHidesInk(action.substringAfterLast(':')) -> {
                val reader = model
                askBeforeLayoutChange { reader.dispatch(action) }
            }
            // A second page of a book laid out for the page is its second column: another layout,
            // asked about above as any change of columns is. Closing it puts the columns back.
            (action == "compare:same" || action == "compare:close") && primary.beside == null &&
                model.document is EpubDocument && model.state.s("r.split").isEmpty() -> {
                val columns = if (action == "compare:same") "2" else model.columnsAfterSpread(autoIsTwo = epubColumnsLandscape)
                if (action == "compare:same" || model.state.s("r.a.cols") == "2") dispatch("set:r.a.cols:$columns")
            }
            // With something beside the book, that closes first and the columns change after it:
            // the same question, asked before either.
            action == "compare:same" && model.document is EpubDocument && columnsChangeHidesInk("2") -> {
                val reader = model
                askBeforeLayoutChange { primary.dispatchTo(reader, action) }
            }
            // Of two notebooks side by side, the one touched last is asked.
            primary.notebookBeside != null -> primary.dispatchToNotebook(primary.notebookFront, action)
            else -> primary.dispatchTo(model, action)
        }
        if (action == "scrapUndo" || action == "scrapRedo" || action == "scrapClearInk") {
            notebookPenSession?.requestPanelFlush(fullClear = action == "scrapClearInk")
        }
        if (inkEdit) {
            // Beside a notebook its session writes on the page, so it is the one that hands over.
            (sharedPenSession ?: onyxPenSession)?.requestPanelFlush(fullClear = action.startsWith("clearink")) ?: run {
                penUiRevision++
            }
        }
    }

    /**
     * Whether choosing [value] for the columns would hide ink of the page in view. Ink that stands
     * by its text is shown in the new columns too, and needs no question.
     */
    private fun columnsChangeHidesInk(value: String): Boolean =
        columnsChangeRelaysThePage(value) && model.state.b("r.epub") &&
            model.state.inkBoundToLayout().first

    private fun askBeforeLayoutChange(apply: () -> Unit) {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.layout_change_title)
            .setMessage(if (model.state.inkBoundToLayout().second) R.string.layout_change_message_some else R.string.layout_change_message)
            .setPositiveButton(R.string.layout_change_apply) { _, _ -> apply() }
            .setNegativeButton(R.string.layout_change_keep, null)
            .show()
    }

    /**
     * Whether choosing [value] for the columns setting would actually lay the open EPUB out
     * differently. Only then is the ink on the layout in view about to be hidden, and only then
     * does the reader ask before the page moves under it: "automatic" and "two" are the same
     * layout on a wide tablet lying across, and so are "automatic" and "one" upright.
     */
    private fun columnsChangeRelaysThePage(value: String): Boolean {
        if (model.document !is EpubDocument) return false
        // "Automatic" is two columns exactly when the book view was wider than tall as last laid
        // out, the same question shouldUseTwoColumns answers with the view's size.
        fun twoColumns(setting: String) = when (setting) {
            "1" -> false
            "2" -> true
            else -> epubColumnsLandscape
        }
        return twoColumns(value) != twoColumns(model.state.s("r.a.cols", "auto"))
    }

    /**
     * Lets the screen sleep when the sleep timer runs out. A phone or tablet is darkened here, and
     * the system's own sleep follows, since the screen is no longer kept on. Android does not let an
     * app switch the screen off itself.
     *
     * An e-ink reader keeps its front light: the device goes by its own auto-sleep time, which
     * [updateDeviceSleep] sets to the reader's timer, and the light stays at the level the reader
     * chose, through the sleep and after it.
     */
    private fun dimForSleep() {
        if (sleepScreenOn(booxDisplay != null) == SleepScreen.LeaveToDevice) return
        window.attributes = window.attributes.also {
            brightnessBeforeSleep = it.screenBrightness
            it.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF
        }
    }

    private fun restoreAfterSleep() {
        if (sleepScreenOn(booxDisplay != null) == SleepScreen.LeaveToDevice) return
        window.attributes = window.attributes.also { it.screenBrightness = brightnessBeforeSleep }
    }

    private fun applyFrontLightStep(warm: Boolean, index: Int) {
        frontLightReadback?.cancel()
        val level = booxDisplay?.setFrontLightStep(warm, index)
        if (level == null) {
            refreshFrontLightReadout()
            model.report(getString(R.string.tools_display_unavailable))
            return
        }
        primary.updateFrontLightLevel(warm, level)
        frontLightReadback = lifecycleScope.launch {
            // The firmware can publish the new index after the setter has returned.
            delay(250)
            refreshFrontLightReadout()
        }
    }

    private fun refreshFrontLightIfVisible() {
        // The light sliders sit in the view panel and under More; both need the device's range.
        if (booxDisplay != null && model.state.b("r.menu") && model.state.s("r.panel") in FRONT_LIGHT_PANELS) {
            if (frontLightReadback?.isActive != true) refreshFrontLightReadout()
        }
    }

    private fun refreshFrontLightReadout() {
        primary.updateFrontLightLevels(booxDisplay?.frontLightLevel(warm = false), booxDisplay?.frontLightLevel(warm = true))
    }

    private fun refreshDisplay(view: View = window.decorView) {
        if (booxDisplay?.refresh(view) == true) refreshCadence.resetCount()
        else model.report(getString(R.string.tools_display_unavailable))
    }

    private fun onSingleSentence(sentence: String, view: View = window.decorView) {
        val boox = booxDisplay ?: return
        val every = model.state.i("r.rf.every")
        val full = refreshCadence.pageDisplayed(model.document ?: this, "sentence:$sentence", every)
        view.postOnAnimation {
            if (!view.isShown || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@postOnAnimation
            if (full) refreshDisplay(view)
            // The listening bar under the sentence stays as it was.
            else boox.refreshRegion(view, android.graphics.Rect(0, 0, view.width, view.height - (SINGLE_BAR_DP * resources.displayMetrics.density).toInt()), fast = false)
        }
    }

    private fun onDisplayPage(document: ReadingDocument, key: String, view: View = window.decorView) {
        if (booxDisplay == null || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        val every = model.state.i("r.rf.every")
        if (!refreshCadence.pageDisplayed(document, key, every)) return
        view.postOnAnimation {
            if (model.document === document && view.isShown && view.hasWindowFocus() &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && model.state.i("r.rf.every") == every) {
                refreshDisplay(view)
            }
        }
    }

    /**
     * Writes on the notebook sheet through the device's own pen engine, which paints the stroke
     * as the pen moves instead of waiting for the app to redraw the page. The finished stroke is
     * then handed to the notebook like any other. Beside the book the same session is also given
     * the page: the pen engine has one raw input, and it writes on whichever surface the pen
     * touches first.
     */
    @Composable
    private fun NotebookPenHost(
        boox: BooxDisplay,
        notebook: ScrapbookController,
        sheet: androidx.compose.ui.geometry.Rect,
        /** The second of two notebooks side by side and where its sheet lies; a stroke on it is saved to it alone. */
        besideNotebook: ScrapbookController?,
        besideSheet: androidx.compose.ui.geometry.Rect?,
        overlays: List<BooxRect>,
        bookRegion: BooxRect?,
        bookBeside: Boolean,
        hasModal: Boolean,
        /** Whether the page, as well as the sheet, is under the engine's pen now. */
        onPagePenAvailability: (Boolean) -> Unit,
    ) {
        val penLink = io.github.zaryob.fumiha.reader.LocalNotebookPen.current
        val bounds = BooxRect(sheet.left.roundToInt(), sheet.top.roundToInt(), sheet.right.roundToInt(), sheet.bottom.roundToInt())
        // The notebook writes with the reader's pen in hand, so a pen set up once writes the same
        // on the page, in the notebook and in the live note.
        val density = LocalDensity.current.density
        val pen = notePen(model.state, sheet, density, notebook.sheetDark)
        val target = OnyxPenTarget(NOTEBOOK_PEN_TARGET, notebook.pageIndex, InkProjection(sheet.left, sheet.top, sheet.width, sheet.height), bounds,
            pen.tool, pen.mode, pen.color, pen.argb, pen.widthDp, pen.widthPx, false)
        // Beside the book the notebook's bar is the one pen menu, and its pen writes on the page
        // too. The notebook leads: its bar chose the brush the engine holds.
        val bookTarget = if (bookBeside && penLink?.penPicked == true) {
            sharedBookPenTarget(model.state, bookRegion, hasModal,
                notePen(model.state, sheet, density, dark = model.state.readingBackground() == "night"))
        } else null
        // The second notebook's sheet is a target of its own: the same pen in hand, its own bounds.
        val besideTarget = if (besideNotebook != null && besideSheet != null) {
            val besidePen = notePen(model.state, besideSheet, density, besideNotebook.sheetDark)
            io.github.zaryob.fumiha.boox.notebookSheetTarget(
                NOTEBOOK_BESIDE_PEN_TARGET, besideNotebook.pageIndex,
                BooxRect(besideSheet.left.roundToInt(), besideSheet.top.roundToInt(), besideSheet.right.roundToInt(), besideSheet.bottom.roundToInt()),
                besidePen.tool, besidePen.mode, besidePen.color, besidePen.argb, besidePen.widthDp, besidePen.widthPx,
            )
        } else null
        val targets = listOfNotNull(target, besideTarget, bookTarget)
        val currentBookTarget by androidx.compose.runtime.rememberUpdatedState(bookTarget)
        val currentBeside by androidx.compose.runtime.rememberUpdatedState(besideNotebook)
        val currentBesideSheet by androidx.compose.runtime.rememberUpdatedState(besideSheet)
        var surface by remember { mutableStateOf<SurfaceView?>(null) }
        AndroidView(factory = { context -> SurfaceView(context).also { surface = it } }, modifier = Modifier.fillMaxSize())
        val host = surface ?: return
        val session = remember(host, boox, notebook) {
            OnyxPenSession(host, boox, onStroke = { strokeTarget, samples, erasing ->
                if (strokeTarget.book == NOTEBOOK_PEN_TARGET) {
                    // The width in pixels the engine drew with, so the kept stroke is as thick as the one written.
                    val current = notePen(model.state, sheet, density)
                    val scribbled = notebook.commitPenStroke(
                        samples, current.tool, current.widthPx / sheet.width * notebook.page.width, current.color,
                        eraseMode = if (erasing) model.state.eraseModeFor(current.tool) else null,
                        scribbleErase = model.state.penScribbleErase(),
                    )
                    if (scribbled) notebookPenSession?.requestQuickFlush()
                } else if (strokeTarget.book == NOTEBOOK_BESIDE_PEN_TARGET) {
                    // The second notebook's own stroke, measured on its own sheet and saved by its own reader.
                    val beside = currentBeside
                    val besideArea = currentBesideSheet
                    if (beside != null && besideArea != null) {
                        val current = notePen(model.state, besideArea, density)
                        val scribbled = beside.commitPenStroke(
                            samples, current.tool, current.widthPx / besideArea.width * beside.page.width, current.color,
                            eraseMode = if (erasing) model.state.eraseModeFor(current.tool) else null,
                            scribbleErase = model.state.penScribbleErase(),
                        )
                        if (scribbled) notebookPenSession?.requestQuickFlush()
                    }
                } else {
                    // The page's own stroke, saved through the reader's path; the notebook's bar
                    // remembers the page was written on, so undo crosses both surfaces.
                    if (commitNativeInk(strokeTarget, samples, erasing) { notebookPenSession?.requestQuickFlush() }) {
                        penLink?.wrote("book")
                    }
                }
            }, onAvailabilityChanged = { available ->
                notebook.nativePen = available
                currentBeside?.nativePen = available
                // Beside the book this one input writes on the page as well, so the page's own
                // layers stand aside for it just as they do when the page's pen is alone.
                if (currentBookTarget != null) {
                    onPagePenAvailability(available)
                }
            }, hardwarePreview = true,
                // The pen bar's panel folds as soon as the pen touches either surface; the engine
                // takes the new screen once the pen lifts.
                onPenDownTarget = { touched ->
                    if (touched.book == NOTEBOOK_PEN_TARGET) penLink?.wrote("notebook")
                    // Each sheet counts its own touches: that tells two notebooks side by side which was written on.
                    val written = currentBeside?.takeIf { touched.book == NOTEBOOK_BESIDE_PEN_TARGET } ?: notebook
                    written.penTouches++
                    runOnUiThread { foldPenBar() }
                })
        }
        DisposableEffect(session) {
            notebookPenSession = session
            session.attach()
            updateNativePenFocus()
            onDispose {
                if (notebookPenSession === session) {
                    notebookPenSession = null
                    penHoverPages = emptyList()
                    penHoverNotebooks = emptyList()
                }
                if (sharedPenSession === session) {
                    sharedPenSession = null
                    penSurface = null
                    if (currentBookTarget != null) onPagePenAvailability(false)
                }
                session.detach()
                notebook.nativePen = false
                currentBeside?.nativePen = false
            }
        }
        // The second notebook's sheet is the engine's only while it stands beside the first.
        DisposableEffect(session, besideNotebook) {
            besideNotebook?.nativePen = session.isPenAvailable()
            onDispose { besideNotebook?.nativePen = false }
        }
        // Hovering over the page folds the notebook's bar as it does over the sheet: this is the
        // session that owns the pen input while the book stands beside the notebook.
        SideEffect {
            penHoverPages = targets.map { it.bounds }
            penHoverNotebooks = listOfNotNull(notebook, besideNotebook)
            penHoverOverlays = overlays
            if (bookTarget != null) {
                sharedPenSession = session
                penSurface = bookRegion
                onPagePenAvailability(session.isPenAvailable())
            } else if (sharedPenSession === session) {
                sharedPenSession = null
                penSurface = null
                onPagePenAvailability(false)
            }
        }
        // Anything else that changes either page has to reach the screen, so the engine yields for it.
        // Not whether undo is possible: that turns on with the first stroke, and taking the engine off then
        // would interrupt the writing. Undo and clearing hand the screen over themselves.
        // The pen panel opening or folding is drawn by the app, so it counts too, as on a book page.
        val revision = listOf(notebook.pageIndex, notebook.page.items, notebook.selection, notebook.penPanel) +
            (besideNotebook?.let { listOf(it.pageIndex, it.page.items, it.selection, it.penPanel) } ?: emptyList()) +
            if (bookBeside) listOf(penUiRevision) else emptyList()
        LaunchedEffect(session, targets, revision, overlays) { session.configure(targets, overlays, revision, 0) }
        // As on a book page: the engine lets a panel that opens or folds through faint and see-through,
        // so once it has taken the new bounds it hands the screen back with the handwriting repaint.
        val barKey = listOf(notebook.penPanel, notebook.penBarOpen, pen.tool)
        val previousBars = remember { arrayOf(barKey) }
        LaunchedEffect(session, barKey) {
            val changed = previousBars[0] != barKey
            previousBars[0] = barKey
            if (!changed) return@LaunchedEffect
            repeat(8) {
                delay(PEN_BAR_FLUSH_DELAY_MS)
                if (session.requestPanelFlush(fullClear = false)) return@LaunchedEffect
            }
        }
    }

    /** The pen in hand, as a notebook page or the live note's pad draws with it. */
    private data class NotePen(val tool: String, val mode: String, val color: String, val argb: Int, val widthDp: Float, val widthPx: Float)

    private fun notePen(
        state: UiState, surface: androidx.compose.ui.geometry.Rect, density: Float,
        /** The pen writes on a dark page, where black is shown light, and not on a light one, where white is shown dark; the stroke keeps the pen's own colour. */
        dark: Boolean = false,
    ): NotePen {
        val tool = state.notePenTool()
        val color = state.s("r.pen.color", "#1E1D1B")
        // The pad draws a kept stroke in the colour below; the engine writes it in the same one, so
        // the line keeps its tone after the pen lifts, on a black-and-white panel most of all.
        val argb = io.github.zaryob.fumiha.reader.notebookInkShown(
            notebookInkColor(tool, color), state.color, dark,
            io.github.zaryob.fumiha.core.ui.highlightsInGrey,
        ).toArgb()
        if (tool == "eraser") {
            val mode = penEraseMode(state.s("r.pen.erase"))
            val reach = 2f * penEraserRadius(mode) / READER_INK_WIDTH * surface.width
            return NotePen(tool, mode, "#000000", android.graphics.Color.BLACK, reach / density, reach)
        }
        val widthDp = penToolWidth(tool, state.i("r.pen.w", 3).toFloat())
        return NotePen(tool, "line", color, argb, widthDp, computeOnyxStrokeWidthPx(tool, widthDp, density))
    }

    /**
     * The book's page as the notebook's bar writes on it: the same pen in hand, the page's own
     * area and projection, and the width in pixels that page's scale gives it. A finger is left
     * alone (no touch lock), so the book still turns its pages while the pen is out.
     */
    private fun sharedBookPenTarget(
        state: UiState,
        region: BooxRect?,
        hasModal: Boolean,
        pen: NotePen,
    ): OnyxPenTarget? {
        if (region == null || state.s("screen") != "reader") return null
        val document = model.document
        if (document !is FixedPageDocument && document !is EpubDocument) return null
        if (state.b("r.menu") || state.liveNoteOpen() || hasModal || state.s("r.tool.mode").isNotEmpty()) return null
        if (state.i("r.pdf.grid") > 1 || state.b("r.scrap.full") || state.pdfSpread()) return null
        if (!state.b("r.epub") && state.i("r.inkPage") != state.i("r.page")) return null
        // The page says where its paper lies inside its own area; the engine wants the screen's measures.
        val projection = (state.value("r.inkProjection") as? InkProjection)
            ?.let { io.github.zaryob.fumiha.boox.paperOnScreen(it, region) } ?: return null
        val bounds = io.github.zaryob.fumiha.boox.paperBounds(projection, region) ?: return null
        // The eraser's reach is in the page's own pixels, as it is when the page's pen is alone.
        // The engine holds one brush, the notebook's, which the firmware only takes again when raw
        // drawing is turned off: the track over the page is drawn as wide as the sheet's until the
        // pen lifts, and every saved stroke keeps the width of the surface it was written on.
        val widthPx = if (pen.tool == "eraser") {
            2f * penEraserRadius(pen.mode) / READER_INK_WIDTH * projection.width
        } else {
            pen.widthPx
        }
        return OnyxPenTarget(
            state.i("r.book"), state.inkSheet(), projection, bounds, pen.tool,
            if (pen.tool == "eraser") pen.mode else state.penShape(),
            pen.color, pen.argb, pen.widthDp, widthPx, false,
        )
    }

    /**
     * Writes in the live note's pad through the device's pen engine, as on a notebook page; the
     * app alone could only follow the pen a few times a second on E Ink.
     */
    @Composable
    private fun LiveNotePenHost(
        boox: BooxDisplay, seen: androidx.compose.ui.geometry.Rect,
        /** The whole pad, of which [seen] is what can be written on. */
        pad: androidx.compose.ui.geometry.Rect, overlays: List<BooxRect>,
    ) {
        val bounds = BooxRect(seen.left.roundToInt(), seen.top.roundToInt(), seen.right.roundToInt(), seen.bottom.roundToInt())
        val pen = notePen(model.state, pad, LocalDensity.current.density, io.github.zaryob.fumiha.core.ui.currentLook.dark)
        val target = OnyxPenTarget(-2, 0, InkProjection(pad.left, pad.top, pad.width, pad.height), bounds,
            pen.tool, pen.mode, pen.color, pen.argb, pen.widthDp, pen.widthPx, false)
        var surface by remember { mutableStateOf<SurfaceView?>(null) }
        AndroidView(factory = { context -> SurfaceView(context).also { surface = it } }, modifier = Modifier.fillMaxSize())
        val host = surface ?: return
        val shapes by androidx.compose.runtime.rememberUpdatedState(
            "${pad.width / pad.height.coerceAtLeast(1f)}:${io.github.zaryob.fumiha.reader.notePadShape(pad.width, LocalDensity.current.density)}")
        val session = remember(host, boox) {
            OnyxPenSession(host, boox, onStroke = { _, samples, erasing ->
                val current = notePen(model.state, pad, 1f)
                val pts = samples.joinToString(" ") { "${it.x.roundToInt()},${it.y.roundToInt()}" }
                if (erasing) {
                    val mode = model.state.eraseModeFor(current.tool)
                    if (samples.isNotEmpty()) dispatch("${liveNotePad.prefix}Erase:$mode:${penEraserRadius(mode).roundToInt()}:$pts:$shapes")
                } else if (samples.size > 1) {
                    val padKey = if (liveNotePad.prefix == "note") "r.tool.ink" else "r.live.ink"
                    val beforeCount = model.state.list(padKey).size
                    dispatch("${liveNotePad.prefix}Ink:${current.widthDp}:${notebookInkColor(current.tool, current.color)}:$pts:$shapes:${current.tool}")
                    if (model.state.list(padKey).size < beforeCount) livePadPenSession?.requestQuickFlush()
                }
            }, onAvailabilityChanged = { liveNotePad.nativePen = it }, hardwarePreview = true)
        }
        DisposableEffect(session) {
            livePadPenSession = session
            session.attach()
            updateNativePenFocus()
            onDispose {
                if (livePadPenSession === session) livePadPenSession = null
                session.detach()
                liveNotePad.nativePen = false
            }
        }
        val revision = listOf(model.state.list("r.live.ink").size, model.state.s("r.live.text"), overlays)
        LaunchedEffect(session, target, revision) { session.configure(target, overlays, revision, 0) }
    }

    @Composable
    private fun OnyxHardwarePenHost(
        boox: BooxDisplay,
        state: UiState,
        region: BooxRect?,
        /** Everything the reader has registered on screen, by name: the pages and all that lies over them. */
        areas: Map<String, BooxRect>,
        hasModal: Boolean,
        /** A notebook beside the book has the one pen engine: the page waits while it is in view. */
        notebookBeside: Boolean,
        onAvailabilityChanged: (Boolean) -> Unit,
        onLivePreview: (NativeInkPreview?) -> Unit,
    ) {
        val kind = state.s("r.pen.tool", "pen")
        // Two books side by side: the first keeps the book's place on screen, whichever was touched last.
        val second = primary.beside
        val bookState = if (second != null) primary.state else state
        // The page says where its paper lies inside its own area; the engine wants the screen's measures.
        val projection = (bookState.value("r.inkProjection") as? InkProjection)?.let { paper ->
            region?.let { io.github.zaryob.fumiha.boox.paperOnScreen(paper, it) }
        }
        // What holds for every page the pen might write on, whichever it is.
        val penFree = state.b("r.pen.on") && !notebookBeside && !state.b("r.menu") && !state.liveNoteOpen() && !hasModal &&
            state.s("r.tool.mode").isEmpty() && !state.b("r.scrap.full") &&
            // While the pen engine holds the screen the panel shows nothing the app draws until the
            // pen lifts, so a shape being dragged appeared only once placed. Shapes and marks, which
            // the firmware cannot draw itself, are taken by the app as ordinary pen input instead.
            kind !in PREVIEWED_PEN_TOOLS
        fun pageWritable(page: UiState) = penFree && page.i("r.pdf.grid") <= 1 &&
            !page.pdfSpread() && (page.b("r.epub") || page.i("r.inkPage") == page.i("r.page"))
        val canDraw = pageWritable(bookState)
        val density = LocalDensity.current.density
        val color = state.s("r.pen.color", "#1E1D1B")
        val nightPage = bookState.readingBackground() == "night"
        // The engine is given the very colour the app draws the kept stroke in, mono mapping and all,
        // so that a stroke does not change tone the moment the pen lifts.
        fun inkArgb(night: Boolean) =
            io.github.zaryob.fumiha.reader.penEngineInk(kind, color, state.color, night, io.github.zaryob.fumiha.core.ui.highlightsInGrey).toArgb()
        // One page as the engine writes on it: its paper on screen, the part of it inside its own
        // area, and the pen in hand at that page's own scale.
        fun pageTarget(book: Int, page: Int, paper: InkProjection, area: BooxRect, night: Boolean, side: Boolean): OnyxPenTarget? {
            val bounds = io.github.zaryob.fumiha.boox.paperBounds(paper, area) ?: return null
            return if (kind == "eraser") {
                // The firmware draws the eraser's track as wide as the eraser reaches.
                val mode = penEraseMode(state.s("r.pen.erase"))
                val reachPx = 2f * penEraserRadius(mode) / READER_INK_WIDTH * paper.width
                OnyxPenTarget(book, page, paper, bounds, kind, mode, "#000000",
                    android.graphics.Color.BLACK, reachPx / density, reachPx, state.penPalmLock(), side)
            } else {
                val width = penToolWidth(kind, state.i("r.pen.w", 3).toFloat())
                OnyxPenTarget(book, page, paper, bounds, kind, state.penShape(), color,
                    inkArgb(night), width, computeOnyxStrokeWidthPx(kind, width, density), state.penPalmLock(), side)
            }
        }
        val target = if (canDraw && region != null && projection != null) {
            pageTarget(bookState.i("r.book"), bookState.inkSheet(), projection, region, nightPage, side = false)
        } else null
        // A page of a book beside the book is written on with the same pen: another page of this
        // book, or a page of a second one, each kept with its own book under its own number.
        val sideArea = areas[io.github.zaryob.fumiha.boox.SIDE_PAGE_AREA]
        val sideTarget = if (second != null) {
            // A second book beside the first: its page is written on as it is when read alone,
            // under that book's own key and that page's own number.
            val page = second.state
            (page.value("r.inkProjection") as? InkProjection)?.takeIf { sideArea != null && pageWritable(page) }?.let { paper ->
                val area = sideArea!!
                pageTarget(page.i("r.book"), page.inkSheet(), io.github.zaryob.fumiha.boox.paperOnScreen(paper, area), area,
                    night = page.readingBackground() == "night", side = true)
            }
        } else sidePaper?.takeIf {
            penFree && sideArea != null && state.s("r.split") == "doc" && primary.comparisonDocument != null &&
                state.i("r.compare.total") > 0
        }?.let { paper ->
            val area = sideArea!!
            pageTarget(state.i("r.compare.book"), state.i("r.compare.page", 1),
                io.github.zaryob.fumiha.boox.paperOnScreen(paper, area), area, night = nightPage, side = true)
        }
        val targets = listOfNotNull(target, sideTarget)
        val overlays = io.github.zaryob.fumiha.boox.penExcludedAreas(areas, sidePageWritable = sideTarget != null)
        // The pen's hover folds a panel open beside the pen bar over the page it writes on, not over the bars themselves.
        // Beside a notebook, its session owns the pen and the page, and sets these for both.
        androidx.compose.runtime.SideEffect {
            if (!notebookBeside) {
                penHoverPages = targets.map { it.bounds }
                penHoverOverlays = overlays
                penSurface = region.takeIf { target != null }
            }
        }

        var surface by remember { mutableStateOf<SurfaceView?>(null) }
        AndroidView(factory = { context -> SurfaceView(context).also { surface = it } }, modifier = Modifier.fillMaxSize())
        val host = surface ?: return
        val session = remember(host, boox) {
            OnyxPenSession(host, boox, { target, samples, erasing -> commitNativeInk(target, samples, erasing) }, onAvailabilityChanged, onLivePreview,
                // The pen bar folds as soon as the pen writes on the page, as in a notebook; the engine
                // takes the new screen once the pen lifts.
                onPenDown = {
                    runOnUiThread {
                        // Folding at the touch is the same fold as at the hover: the engine takes the
                        // larger page without pausing, which lost the next touches for a moment.
                        foldPenBar()
                    }
                })
        }
        DisposableEffect(session) {
            onyxPenSession = session
            session.attach()
            updateNativePenFocus()
            onDispose {
                if (onyxPenSession === session) onyxPenSession = null
                session.detach()
            }
        }
        // Toolbar state and non-pen ink edits repaint app UI; the session pauses raw input for them.
        val uiRevision = listOf(kind, state.i("r.pen.slot"), state.penSub(), state.penPalmLock(),
            state.penScribbleErase(), state.penCircleHighlight(), state.penDock(),
            state.penExpanded(), state.penShape(), state.value(LASSO_PATH) != null, penUiRevision)
        LaunchedEffect(session, targets, overlays, uiRevision) {
            session.configure(targets, overlays, uiRevision, penUiRevision)
        }
    }

    /** One full refresh. A pen engine holding the screen has to hand it over for that. */
    private fun cleanPanel() {
        android.util.Log.i("FumihaInk", "full refresh after the screen changed")
        val handedOver = (notebookPenSession ?: onyxPenSession ?: livePadPenSession)?.requestPanelFlush(fullClear = true)
        if (handedOver != true) refreshDisplay(window.decorView)
    }

    /** Returns whether the stroke was written; a page that moved away takes it with it. */
    private fun commitNativeInk(
        target: OnyxPenTarget,
        samples: List<InkSample>,
        erasing: Boolean,
        quickFlush: () -> Unit = { onyxPenSession?.requestQuickFlush() },
    ): Boolean {
        // Of two books side by side, the stroke belongs to the reader whose page it was written on.
        val second = primary.beside
        if (second != null) {
            val reader = if (target.side) second else primary
            primary.wroteOn(reader)
            return commitNativeInkOn(reader, target, samples, erasing, quickFlush)
        }
        if (target.side) {
            // The page beside the book: saved with the book it belongs to, under its own number.
            if (model.state.i("r.compare.book") != target.book || model.state.i("r.compare.page", 1) != target.page) return false
            if (model.state.penToolsOpen() && !model.state.b("r.menu")) dispatch("penFold")
            if (erasing) {
                val mode = model.state.eraseModeFor(target.tool)
                primary.eraseSidePageInkAt(mode, penEraserRadius(mode), samples)
            } else {
                val markWidth = if (target.tool in penMarkTools) target.widthPx / target.projection.width * READER_INK_WIDTH else 0f
                primary.commitSidePageStroke(target.tool, target.widthDp, target.color, samples, markWidth)
            }
            return true
        }
        return commitNativeInkOn(model, target, samples, erasing, quickFlush)
    }

    /** Writes a stroke of the pen engine on the page [model] shows, or erases there. */
    private fun commitNativeInkOn(
        model: ReadingModel,
        target: OnyxPenTarget,
        samples: List<InkSample>,
        erasing: Boolean,
        quickFlush: () -> Unit,
    ): Boolean {
        // The sheet may have changed under the pen while the page stayed: the stroke goes to the one in view.
        if (model.state.i("r.book") != target.book) return false
        val sheet = model.state.inkSheetFor(target.page) ?: return false
        // A pen touch on the page folds a panel open beside the pen bar, as a finger does. It
        // waits for the lift: changing the bars mid-stroke would interrupt the pen.
        if (model.state.penToolsOpen() && !model.state.b("r.menu")) dispatch("penFold")
        if (erasing) {
            val mode = model.state.eraseModeFor(target.tool)
            val radius = penEraserRadius(mode)
            // The pen session hands the screen back once the erased page is drawn.
            model.erasePageInkAt(mode, radius, samples)
            return true
        }
        val endpoints = samples.map { it.x to it.y }
        if (target.tool == "lasso") {
            dispatchOn(model, model.state.lassoAction(endpoints) ?: return false)
            return true
        }
        val points = if (target.tool == "shapes" && endpoints.size >= 2) {
            buildShapeStrokePoints(target.shape, endpoints.first(), endpoints.last()).map { (x, y) -> InkSample(x, y) }
        } else samples
        val markWidth = if (target.tool in penMarkTools) target.widthPx / target.projection.width * READER_INK_WIDTH else 0f
        val dash = if (target.tool == "shapes") model.state.penDash() else ""
        model.commitSnappedPageStroke(
            target.book,
            sheet,
            target.tool,
            target.widthDp,
            target.color,
            points,
            markWidth,
            dash,
            onTransformed = quickFlush,
        )
        return true
    }

    /** The page of [reader]'s book as a piece of the screen: the one place either of two books side by side is drawn from. */
    private fun bookPage(reader: ReadingModel): @Composable (Modifier) -> Unit =
        androidx.compose.runtime.movableContentOf { modifier: Modifier -> BookPage(reader, modifier) }

    /** What is done on [reader]'s notebook, one of two side by side: that notebook is the one touched last from here on. */
    private fun dispatchOnNotebook(reader: ReadingModel, action: String) {
        primary.notebookTouched(reader)
        dispatch(action)
    }

    /** What is done on [reader]'s own page: that book is the one touched last from here on. */
    private fun dispatchOn(reader: ReadingModel, action: String) {
        primary.touched(reader)
        dispatch(action)
    }

    private val pagedHandles = java.util.WeakHashMap<ReadingModel, PagedTextRenderHandle>()

    /** Where [reader]'s page of plain text says what stands under a touch. */
    private fun pagedHandle(reader: ReadingModel) = pagedHandles.getOrPut(reader) { PagedTextRenderHandle() }

    /**
     * One book's page, drawn from its own reader: its document, its marks and its place. What is
     * touched on it goes to that reader and makes its book the one the menu belongs to.
     */
    @Composable
    private fun BookPage(model: ReadingModel, modifier: Modifier) {
        val state = model.state
        val document = model.document
        val dispatch: (String) -> Unit = remember(model) { { action -> dispatchOn(model, action) } }
        val moves = LocalMotion.current
        val turning = io.github.zaryob.fumiha.reader.LocalPageCurl.current
        androidx.compose.runtime.SideEffect {
            model.pageMoves = moves
            model.pageTurning = { turning?.turning == true }
        }
        // An EPUB's page draws the mark itself.
        if (document !is EpubDocument) DrawMadeMark(model)
        key(document) {
            val reflowContext = LocalContext.current
            val fontKey = state.s("r.f.family", "serif")
            val customPath = state.s("r.f.customPath")
            val encodedFaces = state.s("r.f.customFaces")
            val weight = state.n("r.f.weight", 400.0).roundToInt().coerceIn(300, 800)
            val pdfTypeface = remember(reflowContext, fontKey, customPath, encodedFaces, weight) {
                reflowTypeface(reflowContext, fontKey, customPath, encodedFaces, weight)
            }
            when (document) {
                is FixedPageDocument -> when {
                    document is PdfDocument && model.pdfText != null -> Box(modifier)
                    state.i("r.pdf.grid") > 1 ->
                        PdfPreview(document, state, modifier, { action ->
                            dispatch(action)
                        }, model::onPreviewFirstVisible)
                    document is PdfDocument && state.s("r.pdf.layout") == "reflow" ->
                        PdfReflowPage(
                            document = document,
                            reflow = model.pdfReflow,
                            state = state,
                            typeface = pdfTypeface,
                            dispatch = dispatch,
                            onPageDisplayed = {
                                BookOpening.pageShown(state.i("r.book"))
                                onDisplayPage(document, state.i("r.page").toString())
                            },
                            modifier = modifier,
                        )
                    else -> PdfPage(model, dispatch, document, state, modifier)
                }
                is EpubDocument -> EpubPage(model, dispatch, document, state, modifier)
                is PagedTextDocument -> PagedTextPage(
                    document = document,
                    state = state,
                    marks = model.annotations,
                    focus = model.textFocus,
                    litPlace = model.litPlace,
                    onLitOver = model::unlight,
                    made = model.madeMark,
                    renderHandle = pagedHandle(model),
                    onMetrics = model::onPagedTextMetrics,
                    onPageDisplayed = { doc, pg, offset ->
                        model.onPagedTextShown(doc, pg, offset)
                        BookOpening.pageShown(state.i("r.book"))
                        onDisplayPage(doc, pg.toString())
                    },
                    modifier = modifier,
                )
                null -> Box(modifier)
            }
        }
    }

    @Composable
    private fun PdfPage(model: ReadingModel, dispatch: (String) -> Unit, document: FixedPageDocument, state: UiState, modifier: Modifier) {
        var size by remember { mutableStateOf(IntSize.Zero) }
        val spread = state.pdfSpread() && state.i("r.page") < document.timeline.pages
        val viewport = state.pdfViewport(if (spread) size.width / 2 else size.width, size.height)
        val image by produceState<PdfPages?>(null, document, viewport, spread) {
            if (viewport.width == 0 || viewport.height == 0) return@produceState
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    val pages = withContext(Dispatchers.IO) {
                        val first = document.render(viewport) ?: return@withContext null
                        val facing = if (spread) document.render(viewport.copy(page = viewport.page + 1)) else null
                        PdfPages(first, facing)
                    }
                    val last = pages?.facing?.page ?: viewport.page
                    if (pages != null && model.onPdfPageRendered(document, viewport, pages.first, last)) {
                        value = pages
                        BookOpening.pageShown(state.i("r.book"))
                        onDisplayPage(document, viewport.page.toString())
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    android.util.Log.w("Fumiha", "Could not render PDF page", error)
                    model.documentError(document)
                }
            }
        }
        val spoken = spokenLine(model.textFocus, state.b("r.tts")) { page -> image?.let { it.first.page == page || it.facing?.page == page } == true }
        fun tone(key: String) = state.i("r.tonePreview.$key", state.i("r.pdf.$key")).coerceIn(0, 100)
        val contrast = tone("contrast")
        val enh = tone("enh")
        val bleach = tone("bleach")
        val watermark = tone("watermark")
        val sharpen = tone("sharpen")
        val bgMode = state.readingBackground()
        val night = bgMode == "night"
        val sepia = bgMode == "sepia"
        val filter = remember(contrast, enh, bleach, watermark, night, sepia) {
            buildPdfToneMatrix(contrast, enh, bleach, watermark, invert = night, sepia = sepia)
                ?.let { ColorFilter.colorMatrix(ColorMatrix(it)) }
        }
        Box(modifier.onSizeChanged { size = it }) {
            image?.let { pages ->
                val facing = pages.facing
                if (spread && facing != null) {
                    Row(Modifier.fillMaxSize()) {
                        // A right-to-left book opens with its earlier page on the right.
                        val sides = if (state.rightToLeft) listOf(facing, pages.first) else listOf(pages.first, facing)
                        sides.forEach { PdfSurface(model, dispatch, state, it, filter, true, Modifier.weight(1f).fillMaxSize(), sharpen = sharpen, spoken = spoken) }
                    }
                } else if (!spread && facing == null) {
                    PdfSurface(model, dispatch, state, pages.first, filter, false, Modifier.fillMaxSize(), sharpen = sharpen, spoken = spoken)
                }
            }
        }
    }

    @Composable
    private fun ComparisonPage(document: FixedPageDocument?, state: UiState, modifier: Modifier) {
        val page = state.i("r.compare.page", 1)
        var size by remember { mutableStateOf(IntSize.Zero) }
        // Another page of the book being read is drawn as the book's own page is: the same crop,
        // fit and zoom, the same paper and the same tone. A page of another book is shown whole.
        val sameBook = !state.b("r.compare.reader") && state.i("r.compare.book") == state.i("r.book")
        val viewport = remember(state, page, size, sameBook) {
            if (sameBook) {
                state.update("r.page" to page, "r.pdf.panX" to 0, "r.pdf.panY" to 0, "r.pdf.column" to 0)
                    .pdfViewport(size.width, size.height)
            } else PdfViewport(page, size.width, size.height, "fit", 1f, 0, 0)
        }
        // The page in view stays until the next one is drawn, so a turn shows no empty page between.
        val frame by produceState<PdfFrame?>(null, document, viewport) {
            if (document == null || size.width <= 0 || size.height <= 0) return@produceState
            val drawn = withContext(Dispatchers.IO) {
                try {
                    document.render(viewport)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
            value = drawn
        }
        fun tone(key: String) = state.i("r.tonePreview.$key", state.i("r.pdf.$key")).coerceIn(0, 100)
        val contrast = tone("contrast")
        val enh = tone("enh")
        val bleach = tone("bleach")
        val watermark = tone("watermark")
        val night = state.readingBackground() == "night"
        val sepia = state.readingBackground() == "sepia"
        val filter = remember(sameBook, contrast, enh, bleach, watermark, night, sepia) {
            if (!sameBook) null
            else buildPdfToneMatrix(contrast, enh, bleach, watermark, invert = night, sepia = sepia)?.let { ColorFilter.colorMatrix(ColorMatrix(it)) }
        }
        Box(modifier.onSizeChanged { size = it }) {
            frame?.let {
                PdfSurface(primary, this@ReadingActivity::dispatch, state, it, filter, false, Modifier.fillMaxSize(), comparison = true,
                    sharpen = if (sameBook) tone("sharpen") else 0, bookPaper = sameBook)
            }
            val shown = frame?.takeIf { it.page == page }
            shown?.let {
                // Where the paper lies inside this page, as the book's own page says it of itself.
                val projection = InkProjection(it.offsetX, it.offsetY, it.pageWidth * it.scale, it.pageHeight * it.scale)
                io.github.zaryob.fumiha.reader.SidePageInk(state, projection, Modifier.fillMaxSize())
            }
            val paper = shown?.let { InkProjection(it.offsetX, it.offsetY, it.pageWidth * it.scale, it.pageHeight * it.scale) }
            androidx.compose.runtime.SideEffect { if (sidePaper != paper) sidePaper = paper }
            DisposableEffect(Unit) { onDispose { sidePaper = null } }
        }
    }

    @Composable
    private fun PdfSurface(
        model: ReadingModel, dispatch: (String) -> Unit, state: UiState, frame: PdfFrame, filter: ColorFilter?, spread: Boolean, modifier: Modifier, comparison: Boolean = false, sharpen: Int = 0,
        /** A page beside the book that is the book's own keeps the book's paper; another book's page is shown as printed. */
        bookPaper: Boolean = !comparison,
        spoken: SpokenLine? = null,
    ) {
        var origin by remember { mutableStateOf(Offset.Zero) }
        val accessibleText = if (comparison) null else model.currentPdfAccessibleText(frame.page)
        val ocrScanLabel = stringResource(R.string.tools_ocr_scan_page)
        val surfaceBg = when (if (bookPaper) state.readingBackground() else "doc") {
            "night" -> Color(0xFF121212)
            "sepia" -> Color(0xFFF6EFE2)
            else -> Color.White
        }
        val sharpened by produceState<Pair<PdfFrame, android.graphics.Bitmap>?>(null, frame, sharpen) {
            value = null
            if (sharpen > 0) {
                val created = withContext(Dispatchers.Default) {
                    try {
                        sharpenPdfBitmap(frame.bitmap, sharpen)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Throwable) {
                        frame.bitmap
                    }
                }
                value = created.takeIf { it !== frame.bitmap }?.let { frame to it }
            }
        }
        DisposableEffect(sharpened?.second) {
            val bmp = sharpened?.second
            onDispose { if (bmp != null && bmp !== frame.bitmap && !bmp.isRecycled) bmp.recycle() }
        }
        val paper = io.github.zaryob.fumiha.reader.LocalPagePaper.current.takeIf { !comparison && !spread }
        if (paper != null) {
            val sheet = androidx.compose.ui.geometry.Rect(
                frame.region.left * frame.scale + frame.offsetX, frame.region.top * frame.scale + frame.offsetY,
                frame.region.right * frame.scale + frame.offsetX, frame.region.bottom * frame.scale + frame.offsetY,
            )
            androidx.compose.runtime.SideEffect { if (paper.bounds != sheet) paper.bounds = sheet }
            DisposableEffect(paper) { onDispose { paper.bounds = null } }
        }
        Box(modifier.onGloballyPositioned { origin = it.positionInRoot() }) {
            val activeBitmap = sharpened?.takeIf { it.first === frame && !it.second.isRecycled }?.second ?: frame.bitmap
            val bitmap = remember(activeBitmap) { activeBitmap.asImageBitmap() }
            val pageLabel = stringResource(PdfR.string.tools_notes_export_page, frame.page)
            val summary = if (accessibleText.isNullOrBlank()) pageLabel else "$pageLabel. $accessibleText"
            Canvas(Modifier.fillMaxSize().background(surfaceBg)
                .testTag(if (comparison) "comparison-page-${frame.page}" else "rendered-page-${frame.page}").semantics {
                contentDescription = summary
                role = Role.Image
                if (!comparison) {
                    customActions = listOf(CustomAccessibilityAction(ocrScanLabel) {
                        dispatch("pdfOcrScanPage")
                        true
                    })
                }
            }) {
                val raster = frame.rasterBounds
                val left = (raster.left * size.width).roundToInt()
                val top = (raster.top * size.height).roundToInt()
                val right = (raster.right * size.width).roundToInt()
                val bottom = (raster.bottom * size.height).roundToInt()
                if (right > left && bottom > top) drawImage(bitmap, dstOffset = IntOffset(left, top),
                    dstSize = IntSize(right - left, bottom - top), colorFilter = filter)
            }
            if (comparison || !spread && frame.page != state.i("r.page")) return@Box
            val marks = model.annotations.filter { it.target.page == frame.page }
            val made = model.madeMark
            val focus = model.textFocus?.takeIf { it.page == frame.page }
            // A night page is black: lines are drawn light on it, and washes laid on thicker to show at all.
            val night = !comparison && state.readingBackground() == "night"
            val line = if (night) Color.White else Color.Black
            val lit = model.litPlace?.takeIf { it.target.page == frame.page && it.fresh }
            val litNow = litStrength(lit) { lit?.let(model::unlight) }
            if (marks.isNotEmpty() || focus != null || lit != null) Canvas(Modifier.fillMaxSize()) {
                // [share] of the mark is drawn, from the start of its first line to the end of its last.
                fun drawMark(target: TextTarget, style: String, tint: Color, share: ClosedFloatingPointRange<Float> = 0f..1f) {
                    val stroke = 2.dp.toPx()
                    val way = sweepWay(target.text, target.boxes.map { it.width() to it.height() })
                    val pieces = linePieces(target.boxes.map { (if (way == SweepWay.Down) it.height() else it.width()) * frame.scale }, share.start, share.endInclusive)
                    for ((at, box) in target.boxes.withIndex()) {
                        val piece = pieces[at] ?: continue
                        val rect = android.graphics.RectF(box)
                        if (!rect.intersect(frame.region)) continue
                        val left = rect.left * frame.scale + frame.offsetX
                        val top = rect.top * frame.scale + frame.offsetY
                        val width = rect.width() * frame.scale
                        val height = rect.height() * frame.scale
                        // Of a line still on its way only the part that is there; a whole one is drawn as it is.
                        val partly = piece.start > 0f || piece.endInclusive < (if (way == SweepWay.Down) box.height() else box.width()) * frame.scale
                        if (partly) {
                            drawContext.canvas.save()
                            when (way) {
                                SweepWay.Right -> (box.left * frame.scale + frame.offsetX).let { drawContext.canvas.clipRect(it + piece.start, 0f, it + piece.endInclusive, size.height) }
                                SweepWay.Left -> (box.right * frame.scale + frame.offsetX).let { drawContext.canvas.clipRect(it - piece.endInclusive, 0f, it - piece.start, size.height) }
                                SweepWay.Down -> (box.top * frame.scale + frame.offsetY).let { drawContext.canvas.clipRect(0f, it + piece.start, size.width, it + piece.endInclusive) }
                            }
                        }
                        when (style) {
                            // Just under the letters' tails, and no thicker than small print can bear.
                            "underline" -> minOf(stroke, (height * .1f).coerceAtLeast(1f)).let { thin ->
                                val y = top + height + thin / 2
                                drawLine(tint, Offset(left, y), Offset(left + width, y), thin)
                            }
                            "strike" -> drawLine(tint, Offset(left, top + height * .56f), Offset(left + width, top + height * .56f), stroke)
                            "wavy" -> {
                                val wave = 3.dp.toPx()
                                val base = top + height + wave * .5f
                                val path = androidx.compose.ui.graphics.Path().apply {
                                    moveTo(left, base)
                                    var x = left
                                    var up = true
                                    while (x < left + width) {
                                        val next = minOf(x + wave * 2, left + width)
                                        quadraticTo((x + next) / 2, base + if (up) -wave else wave, next, base)
                                        x = next
                                        up = !up
                                    }
                                }
                                drawPath(path, tint, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke * .75f))
                            }
                            // Its sides stand just outside the first and the last letter.
                            "box" -> minOf(stroke, (height * .1f).coerceAtLeast(1f)).let { thin ->
                                drawRect(tint, Offset(left - thin / 2, top), Size(width + thin, height),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(thin))
                            }
                            else -> drawRect(tint, Offset(left, top), Size(width, height))
                        }
                        if (partly) drawContext.canvas.restore()
                    }
                }
                for (mark in marks) {
                    val markColor = if (mark.style == "box") {
                        io.github.zaryob.fumiha.core.ui.boxMarkColour(mark.colorIndex, state.markColors, night)
                    } else if (mark.style != "highlight") {
                        line
                    } else if (io.github.zaryob.fumiha.core.ui.highlightsInGrey) {
                        io.github.zaryob.fumiha.core.ui.highlightVeil(mark.colorIndex, night)
                    } else if (state.markColors && mark.colorIndex in 0..3) {
                        when (mark.colorIndex) {
                            1 -> Color(0xFF2E5E8E).copy(alpha = if (night) .6f else .22f)
                            2 -> Color(0xFF3D7051).copy(alpha = if (night) .6f else .22f)
                            3 -> Color(0xFFB5527A).copy(alpha = if (night) .5f else .22f)
                            else -> Color(0xFFD4A017).copy(alpha = if (night) .45f else .26f)
                        }
                    } else line.copy(alpha = if (night) .28f else .18f)
                    drawMark(mark.target, mark.style, markColor, 0f..(made?.takeIf { it.id == mark.id }?.share ?: 1f))
                    // A mark that has a note keeps a small sign of it beside its words.
                    if (mark.note.isNotBlank() || mark.ink.isNotEmpty()) {
                        mark.target.boxes.firstOrNull()?.let { box ->
                            val dot = 2.5.dp.toPx()
                            val x = ((box.right + 6f) * frame.scale + frame.offsetX).coerceIn(dot, size.width - dot)
                            val y = ((box.top + 2f) * frame.scale + frame.offsetY).coerceIn(dot, size.height - dot)
                            drawCircle(line, dot, Offset(x, y))
                        }
                    }
                }
                lit?.let { drawMark(it.target, "highlight", Color.Gray.copy(alpha = .5f * litNow)) }
                // The sentence being read aloud is washed where colours show, and underlined on black-and-white e-ink;
                // a place just found is washed grey.
                val speechMark = spokenMarkNow
                val speechTint = if (speechMark == SpokenMark.Line) line else spokenWash(night)
                fun drawSpoken(target: TextTarget, share: ClosedFloatingPointRange<Float> = 0f..1f) =
                    drawMark(target, if (speechMark == SpokenMark.Line) "underline" else "highlight", speechTint, share)
                focus?.let {
                    val passing = spoken?.takeIf { line -> line.now == it }
                    if (state.b("r.tts") && passing != null) {
                        val parts = passing.parts(ahead = passing.before == null || comesAfter(passing.before.boxes, it.boxes))
                        passing.before?.let { before -> drawSpoken(before, parts.old) }
                        drawSpoken(it, parts.now)
                    } else if (state.b("r.tts")) drawSpoken(it) else drawMark(it, "highlight", line.copy(alpha = if (night) .32f else .26f)) }
            }
            val tool = state.s("r.tool.mode")
            val shown = focus?.boxes.orEmpty().mapNotNull { box ->
                android.graphics.RectF(box).takeIf { it.intersect(frame.region) }?.let {
                    androidx.compose.ui.geometry.Rect(
                        it.left * frame.scale + frame.offsetX, it.top * frame.scale + frame.offsetY,
                        it.right * frame.scale + frame.offsetX, it.bottom * frame.scale + frame.offsetY,
                    )
                }
            }
            if (tool in listOf("selection", "annotation") && shown.isNotEmpty()) {
                val bounds = shown.reduce { a, b ->
                    androidx.compose.ui.geometry.Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))
                }
                val first = shown.first()
                val last = shown.last()
                val geometry = SelectionGeometry(
                    bounds = bounds.translate(origin),
                    start = Offset(first.left, first.bottom) + origin, startLine = first.height,
                    end = Offset(last.right, last.bottom) + origin, endLine = last.height,
                    surface = origin,
                )
                androidx.compose.runtime.SideEffect { if (model.selectionAnchor != geometry) model.selectionAnchor = geometry }
            }
            if (spread) ReaderSpreadInk(state, frame.page, InkProjection(frame.offsetX, frame.offsetY,
                frame.pageWidth * frame.scale, frame.pageHeight * frame.scale), Modifier.fillMaxSize())
        }
    }

    private data class PdfPages(val first: PdfFrame, val facing: PdfFrame?)

    /** The view each reader's EPUB is shown in. */
    private val epubHosts = HashMap<ReadingModel, View>()

    /** The EPUB page [model] shows, as it stands on the screen; null for a book that is there at once. */
    private fun pictureOfEpubPage(model: ReadingModel, book: Int): io.github.zaryob.fumiha.reader.HeldPage? {
        val view = epubHosts[model]?.takeIf { it.isAttachedToWindow && it.width > 0 && it.height > 0 } ?: return null
        return runCatching {
            val picture = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(picture))
            val at = IntArray(2).also(view::getLocationInWindow)
            val paper = androidx.compose.ui.graphics.Color(picture.getPixel(0, picture.height - 1))
            io.github.zaryob.fumiha.reader.HeldPage(book, picture.asImageBitmap(), Offset(at[0].toFloat(), at[1].toFloat()), paper)
        }.getOrNull()
    }

    /** What lies over each reader's EPUB page in the screen's kept picture; empty while the book is read. */
    private val epubStandIns = HashMap<ReadingModel, androidx.compose.ui.graphics.layer.GraphicsLayer>()

    /** An EPUB's view draws nothing once it has left the screen, so the kept picture of the book left now gets its page as a bitmap. */
    private fun pictureLeftEpubPages() = epubStandIns.forEach { (reader, over) ->
        val page = pictureOfEpubPage(reader, book = 0)?.picture ?: return@forEach
        over.record(androidx.compose.ui.unit.Density(this), androidx.compose.ui.unit.LayoutDirection.Ltr, IntSize(page.width, page.height)) {
            drawImage(page)
        }
    }

    /** Takes those bitmaps off the pages that are still there. */
    private fun clearLeftEpubPages() = epubStandIns.values.forEach { over ->
        over.record(androidx.compose.ui.unit.Density(this), androidx.compose.ui.unit.LayoutDirection.Ltr, IntSize(1, 1)) { }
    }

    /** Lets this EPUB view of [model]'s have its picture in its place, in what is kept of the screen. */
    @Composable
    private fun Modifier.standsInWhenLeft(model: ReadingModel): Modifier {
        if (!LocalMotion.current) return this
        val density = LocalDensity.current
        val over = androidx.compose.ui.graphics.rememberGraphicsLayer()
        DisposableEffect(model, over) {
            over.record(density, androidx.compose.ui.unit.LayoutDirection.Ltr, IntSize(1, 1)) { }
            epubStandIns[model] = over
            onDispose { epubStandIns.remove(model, over) }
        }
        return drawWithContent {
            drawContent()
            drawLayer(over)
        }
    }

    /** Lays the loaded chapters the way [document] is read, with or without their furigana. */
    private fun layEpubLines(model: ReadingModel, document: EpubDocument, container: Int) =
        layEpubLines(supportFragmentManager, document, furigana = !model.state.b("r.a.noruby"), container = container)

    /** Reads the answer of [EPUB_PICKED_SCRIPT]: the picked letters and the ones after them. */
    private fun pickedRun(answer: String?): Pair<String, String>? {
        var value = JSONTokener(answer ?: return null).nextValue()
        if (value is String) value = JSONTokener(value).nextValue()
        val letters = value as? JSONArray ?: return null
        return letters.optString(0).takeIf { it.isNotEmpty() }?.let { it to letters.optString(1) }
    }

    /** Lays the page's marks over their words again, now and whenever the words move. */
    private fun settleEpubMarks(model: ReadingModel) {
        lifecycleScope.launch { runCatching { model.epubNavigator?.evaluateJavascript(EPUB_PAGE_SCRIPT) } }
    }

    /**
     * Tells every chapter the book view holds how wide the view is now. The engine's pages take
     * their width from a value they set themselves when their own body changes size; that body is
     * as wide as the value says, so a view made wider or narrower alone never changed it, and the
     * page kept the layout of the old width, cut off at the side of a narrower view. Setting the
     * value from the view's real width, in the engine's own words, has the page lay itself out and
     * settle on its place as it does when it is first shown. The chapters before and after are
     * held ready in views of their own and are told too.
     */
    private fun fitEpubPagesToView(host: ViewGroup) {
        for (index in 0 until host.childCount) {
            when (val child = host.getChildAt(index)) {
                is android.webkit.WebView -> child.evaluateJavascript(EPUB_FIT_WIDTH_SCRIPT, null)
                is ViewGroup -> fitEpubPagesToView(child)
            }
        }
    }

    /** The chapters' views in [host], none while the book is still being opened. */
    private fun webViewsIn(host: ViewGroup): List<android.webkit.WebView> = buildList {
        fun visit(view: View) {
            when (view) {
                is android.webkit.WebView -> add(view)
                is ViewGroup -> for (index in 0 until view.childCount) visit(view.getChildAt(index))
            }
        }
        visit(host)
    }

    @Composable
    private fun EpubPage(model: ReadingModel, dispatch: (String) -> Unit, document: EpubDocument, state: UiState, modifier: Modifier) {
        val lifecycleState by lifecycle.currentStateFlow.collectAsState()
        if (!lifecycleState.isAtLeast(Lifecycle.State.STARTED)) return
        var container by remember { mutableStateOf<ReaderSwipeContainer?>(null) }
        var navigator by remember { mutableStateOf<EpubView?>(null) }
        var epubOrigin by remember { mutableStateOf(Offset.Zero) }
        // Where the page's own corner is: beside the view's while a lone column stands in the middle.
        val latestOrigin by androidx.compose.runtime.rememberUpdatedState(epubOrigin + Offset(model.epubPageShift, 0f))
        var epubSize by remember { mutableStateOf(IntSize.Zero) }
        // How much width the fold insets took from the view last frame, added back when asking
        // whether the book lies wide: the decision must be the one the uninset view makes.
        var epubFoldInsetPx by remember { mutableStateOf(0) }
        val landscape = shouldUseTwoColumns(
            widthPx = epubSize.width + epubFoldInsetPx,
            heightPx = epubSize.height,
            density = resources.displayMetrics.density,
            // The hosting window's narrow side, so a split window is not read as a tablet.
            smallestScreenWidthDp = LocalWindowLayout.current.smallestWidthDp,
            minTwoColumnDp = TWO_COLUMN_WIDTH,
        )
        val preferences = document.look(state, landscape)
        // A two-column page keeps clear of a separating fold, so the gutter between its pages
        // lies on it. Without a fold, beside a notebook that already gives the book one side, or
        // on a window folding in three (where no single fold can hold the gutter), these are zero
        // and the view keeps its whole width.
        val window = LocalWindowLayout.current
        val twoColumns = preferences.columnCount == ColumnCount.TWO
        // A book standing beside another has half the window, as one beside a notebook has.
        val (spreadLeft, spreadRight) = if (twoColumns && state.s("r.split").isEmpty() && primary.beside == null) {
            window.twoPageInsets
        } else {
            0.dp to 0.dp
        }
        val foldInsetPx = with(LocalDensity.current) { (spreadLeft + spreadRight).roundToPx() }
        androidx.compose.runtime.SideEffect {
            epubLandscapeOf[model] = landscape
            epubFoldInsetPx = foldInsetPx
        }
        val topMargin = state.n("r.f.marginTop", PAGE_MARGIN_TOP_DEFAULT)
            .coerceIn(0.0, PAGE_MARGIN_VERTICAL_MAX)
        val bottomMargin = state.n("r.f.marginBottom", PAGE_MARGIN_BOTTOM_DEFAULT)
            .coerceIn(0.0, PAGE_MARGIN_VERTICAL_MAX)
        // The engine's line box is its type size times the line-height setting, in CSS pixels.
        val lineDp = (state.n("r.f.size", 19.0) / 19.0 * 16.0) * state.n("r.f.line", 1.55)
        BoxWithConstraints(modifier) {
            // A page as tall as a whole number of lines cannot cut its last line at the foot. Both
            // margins default to 0 and snapping waits for one of them: the view keeps the size it
            // had before these margins existed, so the layout key of existing EPUB ink does not
            // change and the ink still shows.
            val snapPadding = if (topMargin > 0.0 || bottomMargin > 0.0) {
                lineSnapPadding(maxHeight.value - topMargin - bottomMargin, lineDp)
            } else 0.0
            AndroidView(
                factory = { context ->
                    ReaderSwipeContainer(context).apply {
                        id = View.generateViewId()
                        isFocusableInTouchMode = true
                        descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
                        // A swipe turns as it does on iOS, chapter ends included; an open menu closes first.
                        onSwipe = { direction ->
                            val now = model.state
                            when {
                                now.b("r.menu") -> dispatch("zone:4")
                                now.readerTouchEnabled() -> dispatch("turn:${swipeTurn(direction, now.rightToLeft)}")
                            }
                        }
                        swipeAllowed = {
                            val now = model.state
                            now.s("r.sel").isEmpty() && now.s("r.tool.mode").isEmpty() &&
                                // A folded pen bar leaves the finger its swipe; beside the BOOX pen a hand rests on the page.
                                (!now.b("r.pen.on") || (booxDisplay == null && !now.penExpanded()))
                        }
                        besidePage = { x -> x < model.epubPageShift }
                        onTapBeside = { x, y ->
                            if (!model.state.liveNoteOpen() && width > 0 && height > 0) {
                                if (model.state.s("r.split") != "text") requestFocus()
                                dispatch("zone:${touchZoneIndex(x / width, y / height)}")
                            }
                        }
                    }.also { container = it }
                },
                modifier = Modifier
                    .fillMaxSize()
                    // The pages stay clear of a separating fold, so the gutter between them lies on
                    // it; without one these are zero and the view keeps its whole width.
                    .padding(
                        start = spreadLeft,
                        end = spreadRight,
                        top = topMargin.dp,
                        bottom = (bottomMargin + snapPadding).dp,
                    )
                    .onGloballyPositioned {
                        epubOrigin = it.positionInRoot()
                        epubSize = it.size
                    }
                    .standsInWhenLeft(model),
            )
            // While the pen bar is open the book view takes no touch of its own: a stroke or a resting
            // hand must not turn the page or start a selection under the ink. Folded, it leaves the finger the page. With the device's own pen
            // engine the pen never reaches the view, so a finger keeps its taps and long presses there,
            // and the palm lock is what keeps a resting hand off the page.
            if (state.b("r.pen.on") && state.penExpanded() && !io.github.zaryob.fumiha.reader.LocalNativeStylusInput.current) {
                Box(Modifier.matchParentSize().pointerInteropFilter { true })
            }
        }
        val layoutKey = preferences.toString()
        val loneMoves by androidx.compose.runtime.rememberUpdatedState(
            loneColumnMoves(io.github.zaryob.fumiha.core.ui.castsShadow && io.github.zaryob.fumiha.core.ui.tabletLayout(), landscape, twoColumns, window),
        )
        val columns = remember(document, container) {
            EpubColumnPlacer { answer, screen, width -> if (loneMoves) model.epubColumnShift(answer, screen, width) else 0 }
        }
        // The size the page's ink was last matched to. A view that changes size while it stands,
        // under a dragged divider or in a resized window, is taken at the size it comes to rest
        // at: the page is laid out for that size and its ink is picked for it in the same moment,
        // so the two never speak for different layouts.
        var inkSize by remember(document) { mutableStateOf(IntSize.Zero) }
        LaunchedEffect(document, layoutKey, epubSize) {
            if (inkSize.width != 0 && epubSize.width != 0 && epubSize != inkSize) delay(EPUB_RESIZE_REST_MS)
            if (epubSize.width != 0) inkSize = epubSize
            model.onEpubLayout(document, layoutKey, epubSize.width, epubSize.height)
        }
        // A page made narrower and then wide again, as beside a notebook, came back a page further on:
        // the book is sent to the words it showed once it has taken its new shape. Beside another page
        // the book gets a view of its own, so where it was is known by the book and not by the view.
        var settledSize by remember(document) { mutableStateOf(IntSize.Zero) }
        val resizedAt = remember(document) { longArrayOf(0L) }
        val opened = remember(document) { document.current }
        LaunchedEffect(document, epubSize, navigator) {
            val before = settledSize
            val view = navigator
            if (epubSize.width == 0 || view == null) return@LaunchedEffect
            if (epubSize == before || before.width == 0) {
                settledSize = epubSize
                val letter = document.firstLetter
                if (before.width == 0 && letter != null && !letter.shownAt(epubSize.width, epubSize.height) && letter.stillAt(opened?.file, opened?.share)) {
                    withTimeoutOrNull(EPUB_LOADED_WAIT_MS) { while (!view.pageLoaded) delay(30) }
                    model.goEpubLetter(document, view, letter, epubSize.width, epubSize.height)
                }
                model.keepEpubLetter(document, view, epubSize.width, epubSize.height)
                return@LaunchedEffect
            }
            val place = document.current
            // A page that opens or closes beside the book changes its size once: it is laid out for it at
            // once, or its lines stood cut off meanwhile. A window drawn larger by hand passes through many
            // sizes, each starting this again: then the page is laid out where the view rests.
            val now = android.os.SystemClock.uptimeMillis()
            val alone = now - resizedAt[0] > EPUB_RESIZE_APART_MS
            resizedAt[0] = now
            if (alone) container?.let(::fitEpubPagesToView)
            delay(if (alone) EPUB_RESIZE_ONCE_MS else EPUB_RESIZE_REST_MS)
            settledSize = epubSize
            container?.let(::fitEpubPagesToView)
            if (place == null) return@LaunchedEffect
            val letter = document.firstLetter?.takeIf { it.stillAt(place.file, place.share) }
            if (letter == null) {
                delay(EPUB_RESHAPE_MS)
                model.goEpub(place)
            } else if (!model.returnToEpubLetter(document, view, letter, epubSize.width, epubSize.height)) model.goEpub(place)
            settleEpubMarks(model)
            model.keepEpubLetter(document, view, epubSize.width, epubSize.height)
        }
        val host = container ?: return
        val curl = io.github.zaryob.fumiha.reader.LocalPageCurl.current
        androidx.compose.runtime.SideEffect { host.curl = curl }
        DisposableEffect(host, model) {
            epubHosts[model] = host
            onDispose { epubHosts.remove(model, host) }
        }
        DisposableEffect(host, columns) {
            val drawn = android.view.ViewTreeObserver.OnPreDrawListener {
                columns.place(webViewsIn(host))
                true
            }
            host.viewTreeObserver.addOnPreDrawListener(drawn)
            onDispose { host.viewTreeObserver.removeOnPreDrawListener(drawn) }
        }
        // What the last screens hold is asked for each layout, and again as chapters come.
        var chaptersCame by remember(document) { mutableStateOf(0) }
        LaunchedEffect(columns, layoutKey, epubSize, loneMoves) { columns.forget() }
        LaunchedEffect(columns, layoutKey, epubSize, loneMoves, chaptersCame) {
            if (!loneMoves || epubSize.width == 0) {
                model.forgetEpubLoneColumns(document)
                return@LaunchedEffect
            }
            // A chapter may be laid out once more a moment after it has answered.
            for (wait in LONE_COLUMN_ASKS_MS) {
                delay(wait)
                for (chapter in webViewsIn(host)) {
                    val said = withTimeoutOrNull(LONE_COLUMN_WAIT_MS) {
                        kotlinx.coroutines.suspendCancellableCoroutine { go ->
                            chapter.evaluateJavascript(EPUB_LONE_COLUMN_SCRIPT) { if (go.isActive) go.resumeWith(Result.success(it)) }
                        }
                    }
                    parseLoneColumn(epubScriptText(said))?.let { columns.answered(chapter, it) }
                }
                model.onEpubLoneColumns(document, columns.known)
                host.invalidate()
            }
        }
        val customFontName = state.s("r.f.customName")
        val customFontPath = state.s("r.f.customPath")
        val encodedFaces = state.s("r.f.customFaces")
        val customFaces = remember(encodedFaces, customFontPath) { readCustomFontFaces(encodedFaces, customFontPath) }
        DisposableEffect(host, document, customFontName, customFaces) {
            var observe: Job? = null
            // The book this view shows, so a page it lays out is never taken for another book's.
            val bookId = model.state.i("r.book")
            val attach = Runnable {
                if (!host.isAttachedToWindow || isDestroyed) return@Runnable
                // The EPUB engine found the opening place before the chapter was laid in rows.
                var opening = document.current?.takeIf { document.horizontalOverride }
                val fragment = try {
                    EpubView.show(
                        manager = supportFragmentManager,
                        container = host.id,
                        classLoader = classLoader,
                        document = document,
                        look = preferences,
                        selectionMenu = epubSelectionMenu(model, dispatch, host.taps) { latestOrigin },
                        fontName = customFontName,
                        fontFaces = customFaces,
                        followLink = { place ->
                            model.onEpubLink()
                            // The EPUB engine would not bring the linked place into view on a page of vertical lines.
                            val target = if (document.vertical || document.horizontalOverride) place() else null
                            target == null || !model.goEpub(target)
                        },
                        showFootnote = model::showFootnote,
                        onPageChanged = {
                            layEpubLines(model, document, host.id)
                            // The engine laid the chapter in another number of screens; count anew.
                            model.onEpubPageChanged(document)
                            chaptersCame++
                        },
                        onPageLoaded = {
                            chaptersCame++
                            layEpubLines(model, document, host.id)
                            // Once a key is pressed the system lays a grey over the view the keys go to: over the page.
                            for (chapter in epubChapterViews(host, "to keep its paper white")) chapter.defaultFocusHighlightEnabled = false
                            // The chapter is there to answer now: which screen it shows is asked at once.
                            model.onEpubPageChanged(document)
                            opening?.let(model::settleEpubPlace)
                            opening = null
                            // The cover over this view waits for this: the sheet under it is blank
                            // until the first page is laid out, and that must not be seen.
                            BookOpening.pageShown(bookId)
                            if (model === primary) primary.heldPage?.takeIf { it.book == bookId }?.drawn = true
                            settleEpubMarks(model)
                            // No path may leave the page empty until it is touched.
                            model.guardEpubFirstPage(document) {
                                for (chapter in epubChapterViews(host, "to draw a loaded chapter again")) {
                                    chapter.requestLayout()
                                    chapter.invalidate()
                                }
                                fitEpubPagesToView(host)
                            }
                        },
                    )
                } catch (error: Exception) {
                    android.util.Log.w("Fumiha", "Could not attach EPUB reader", error)
                    model.documentError(document)
                    return@Runnable
                }
                fragment.onTap { tap ->
                    if (model.state.liveNoteOpen()) return@onTap true
                    if (tap.width == 0 || tap.height == 0) return@onTap false
                    if (model.state.s("r.split") != "text") host.requestFocus()
                    // A tap on a pen mark opens the words it marks instead of turning the page.
                    val across = tap.x + model.epubPageShift
                    if (model.openEpubInkMark(across, tap.y)) return@onTap true
                    if (host.taps.last.let { it != null && it == epubSelectionEndedBy }) return@onTap true
                    dispatch("zone:${touchZoneIndex(across / tap.width, tap.y / tap.height)}")
                    true
                }
                fragment.onMarkTap { id, bounds, at ->
                    val now = model.state
                    val width = host.width.toFloat()
                    val shift = model.epubPageShift
                    if (at != null && bounds != null && width > 0f && host.height > 0 && now.readerTouchEnabled() &&
                        io.github.zaryob.fumiha.state.markTapIsPages((at.x + shift) / width, (bounds.left + shift) / width, (bounds.right + shift) / width,
                            toolsOpen = now.s("r.tool.mode") in listOf("annotation", "annotationNote") && now.s("r.tool.id") == id)
                    ) {
                        if (now.s("r.tool.mode") in listOf("annotation", "annotationNote")) model.dispatch("dismissTool")
                        if (host.taps.last.let { it != null && it == epubSelectionEndedBy }) return@onMarkTap true
                        // The tools' own place on the page opens the menu, and the sides turn the page.
                        dispatch("zone:${touchZoneIndex((at.x + shift) / width, at.y / host.height)}")
                        return@onMarkTap true
                    }
                    val rect = bounds?.let {
                        androidx.compose.ui.geometry.Rect(bounds.left, bounds.top, bounds.right, bounds.bottom).translate(latestOrigin)
                    }
                    if (rect != null && !rect.isEmpty) {
                        model.selectionAnchor = SelectionGeometry(
                            bounds = rect,
                            start = Offset(rect.left, rect.bottom),
                            startLine = rect.height,
                            end = Offset(rect.right, rect.bottom),
                            endLine = rect.height,
                            surface = latestOrigin,
                        )
                    } else {
                        model.selectionAnchor = null
                    }
                    dispatch("annotationInspect:$id")
                    true
                }
                // Retain focus when switching from touch to directional keys.
                if (model.state.s("r.split") != "text") host.requestFocus()
                model.epubNavigator = fragment
                navigator = fragment
                observe = lifecycleScope.launch {
                    fragment.places.collect {
                        model.onEpubPosition(document, it)
                        onDisplayPage(document, "${it.file}:${it.share}")
                    }
                }
            }
            host.post(attach)
            onDispose {
                host.removeCallbacks(attach)
                observe?.cancel()
                navigator?.let { fragment ->
                    fragment.forgetMarkTaps()
                    if (model.epubNavigator === fragment) model.epubNavigator = null
                    fragment.remove(supportFragmentManager)
                }
            }
        }
        // Another type size or margin breaks the chapter into other pages, and the share of it that was
        // the head of a page lies elsewhere: the book goes back to the letter the page began with. One
        // step after another, as the size is made larger, all go back to the letter there was before the first.
        var shownLook by remember(document, navigator) { mutableStateOf<EpubLook?>(null) }
        var returnTo by remember(document) { mutableStateOf<EpubFirstLetter?>(null) }
        LaunchedEffect(navigator, preferences) {
            val view = navigator ?: return@LaunchedEffect
            val changed = shownLook != null && shownLook != preferences
            shownLook = preferences
            if (changed && returnTo == null) returnTo = document.firstLetter?.takeIf { letter ->
                document.current?.let { letter.stillAt(it.file, it.share) } == true
            }
            view.submit(preferences)
            val letter = returnTo ?: return@LaunchedEffect
            model.returnToEpubLetter(document, view, letter, epubSize.width, epubSize.height)
            returnTo = null
            settleEpubMarks(model)
        }
        val furigana = !state.b("r.a.noruby")
        // A view that has laid out no chapter yet has none to change; they are laid as they load.
        LaunchedEffect(navigator, furigana) { navigator?.takeIf { it.pageLoaded }?.showFurigana(furigana) }
        val marks = model.annotations
        // While the page shows its own selection the reader's focus mark would draw it a second time.
        val focus = model.textFocus?.takeUnless { epubPageSelection }
        val night = state.readingBackground() == "night"
        LaunchedEffect(navigator, marks, focus, night, state.markColors, io.github.zaryob.fumiha.core.ui.highlightsInGrey) {
            model.madeMark?.let { made ->
                val view = navigator?.takeIf { it.pageLoaded }
                if (view != null && marks.any { it.id == made.id } && runCatching { view.sweepMark(made.id) }.getOrDefault(false)) {
                    lifecycleScope.launch { PageSweeps.away(MARK_SWEEP_MS + 200L) { lifecycleScope.launch { runCatching { view.finishSweeps() } } } }
                }
                model.markDrawn(made)
            }
            navigator?.showMarks(document, marks, state.markColors, night)
            navigator?.showFocus(document.restore(focus?.locator), night)
            // A chapter not laid out yet has nothing to move: it settles its marks as it loads, in
            // onPageLoaded, so the opening page is not asked to lay them out twice before it is drawn.
            if (navigator?.pageLoaded == true) settleEpubMarks(model)
        }
        val lit = model.litPlace
        val motion = LocalMotion.current
        LaunchedEffect(navigator, lit) {
            val view = navigator ?: return@LaunchedEffect
            val words = lit?.takeIf { it.fresh }?.let { document.restore(it.target.locator) } ?: return@LaunchedEffect
            withTimeoutOrNull(LIT_WAIT_MS) { while (!view.pageLoaded) delay(40) } ?: return@LaunchedEffect
            delay(LIT_SETTLE_MS)
            try {
                view.showLit(words, blinks = motion)
                delay(if (motion) LIT_BLINKS_MS else LIT_STILL_MS)
            } finally {
                withContext(NonCancellable) { view.showLit(null, blinks = false) }
                model.unlight(lit)
            }
        }
        // A mark saved, a note begun or the strip closed: the selection on the page has been used.
        val toolMode = state.s("r.tool.mode")
        LaunchedEffect(toolMode) {
            model.selectionDragging = false
            if (toolMode != "selection") {
                releaseEpubSelection(model)
                return@LaunchedEffect
            }
            // The system says nothing while a handle is dragged, and starts the selection anew once it is
            // let go (see settle): the page itself is asked whether its selection is changing.
            var since = 0L
            while (epubPageSelection) {
                delay(EPUB_DRAG_CHECK_MS)
                val changing = epubSelectionDragged(navigator?.evaluateJavascript(EPUB_SELECTION_CHANGING_SCRIPT))
                val now = android.os.SystemClock.uptimeMillis()
                if (changing) {
                    since = now
                    model.selectionDragging = true
                } else if (model.selectionDragging && now - since > EPUB_DRAG_MOST_MS) model.selectionDragging = false
            }
        }
    }

    /**
     * A selection in an EPUB goes straight to the reader's own strip. The system's floating bar is
     * started without items, so it never shows; it used to come first and offer half of the same
     * actions, and a mark like underline took a second menu to reach.
     */
    private fun epubSelectionMenu(
        model: ReadingModel, dispatch: (String) -> Unit, taps: PageTaps, surfaceOrigin: () -> Offset,
    ) = object : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            if (model.state.liveNoteOpen()) return false
            // Of two books side by side, the one a selection is made in is the one its strip is for.
            primary.touched(model)
            epubSelectionDismiss?.cancel()
            epubSelectionOwner = model
            epubSelectionMode = mode
            epubSelectionPickedAt = android.os.SystemClock.uptimeMillis()
            epubPageSelection = true
            epubSelectionShown = null
            settle(mode)
            return true
        }

        // The web view asks again each time the selection or its handles move.
        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            settle(mode)
            return false
        }

        override fun onGetContentRect(mode: ActionMode, view: View, outRect: android.graphics.Rect) {
            super.onGetContentRect(mode, view, outRect)
            settle(mode)
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem) = false

        override fun onDestroyActionMode(mode: ActionMode) {
            if (epubSelectionMode !== mode) return
            epubSelectionMode = null
            epubSelectionShown = null
            epubSelectionSettle?.cancel()
            // The selection was let go on the page, not through the strip: the strip goes with it.
            // A handle dragged makes the web view end its action mode and start a new one at once,
            // so the strip waits a moment: closing it at once also ended the new selection. A tap that
            // let the words go starts nothing anew, and is not waited for.
            epubSelectionDismiss?.cancel()
            epubSelectionDismiss = lifecycleScope.launch {
                val tap = withTimeoutOrNull(EPUB_SELECTION_SETTLE_MS) {
                    while (taps.last.let { it == null || it < epubSelectionPickedAt } ||
                        !epubTapLetGo(taps.last, epubSelectionPickedAt, model.epubNavigator?.evaluateJavascript(EPUB_SELECTION_CHANGING_SCRIPT))
                    ) delay(EPUB_TAP_CHECK_MS)
                    taps.last
                }
                if (epubSelectionMode != null) return@launch
                if (tap != null) epubSelectionEndedBy = tap
                epubPageSelection = false
                if (model.state.s("r.tool.mode") == "selection") dispatch("dismissTool")
            }
        }

        /**
         * The strip opens once the selection holds still, and the web view keeps the selection and
         * its handles meanwhile, so a held word can still be dragged out over the next ones. It
         * used to open at the first word and clear the selection at once, leaving nothing to drag.
         */
        private fun settle(mode: ActionMode) {
            epubSelectionSettle?.cancel()
            epubSelectionSettle = lifecycleScope.launch {
                delay(EPUB_SELECTION_SETTLE_MS)
                if (epubSelectionMode !== mode) return@launch
                model.selectionDragging = false
                val navigator = model.epubNavigator ?: return@launch
                val selection = navigator.selection() ?: return@launch
                val key = selection.place.encoded()
                if (key == epubSelectionShown && model.state.s("r.tool.mode") == "selection") return@launch
                epubSelectionShown = key
                val origin = surfaceOrigin()
                val bounds = selection.bounds?.let { rect ->
                    androidx.compose.ui.geometry.Rect(rect.left, rect.top, rect.right, rect.bottom).translate(origin)
                }
                model.selectionAnchor = bounds?.takeIf { !it.isEmpty }?.let { rect ->
                    SelectionGeometry(
                        bounds = rect,
                        start = Offset(rect.left, rect.bottom),
                        startLine = rect.height,
                        end = Offset(rect.right, rect.bottom),
                        endLine = rect.height,
                        surface = origin,
                        grips = false,
                    )
                }
                val run = try {
                    pickedRun(navigator.evaluateJavascript(EPUB_PICKED_SCRIPT))
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
                model.selectEpub(selection.place, run)
            }
        }
    }

    /** Lets the page's own selection go once the strip has used it or been closed. */
    private fun releaseEpubSelection(model: ReadingModel) {
        if (epubSelectionOwner != null && epubSelectionOwner !== model) return
        val mode = epubSelectionMode ?: return
        epubSelectionMode = null
        epubPageSelection = false
        epubSelectionShown = null
        epubSelectionSettle?.cancel()
        mode.finish()
        model.epubNavigator?.clearSelection()
    }
}

/** The narrowest book view, in dp, that two columns of text are set in: half a phone left four words to a line. */
private const val TWO_COLUMN_WIDTH = 700

/** How long after a chapter came or was laid out its last screen is looked at, and how long until it is looked at again. */
/** The pages' small pictures are drawn one at a time, off the screen's own thread. */
private val PAGE_PICTURES = Dispatchers.IO.limitedParallelism(1)

private val LONE_COLUMN_ASKS_MS = longArrayOf(0L, 300L, 900L)
private const val LONE_COLUMN_WAIT_MS = 1_500L

/** How often the app on the screen asks for a quiet sync; the model's own gap decides whether one is made. */
private const val SYNC_TICK_MS = 60_000L

private const val EPUB_SELECTION_SETTLE_MS = 450L

/** How often it is looked meanwhile whether a tap has let the words go. */
private const val EPUB_TAP_CHECK_MS = 16L

/** How long a book takes to lay its text out again in a page of another size. */
private const val EPUB_RESHAPE_MS = 600L

/** How long a chapter is waited for before the book is left where the engine opened it. */
private const val EPUB_LOADED_WAIT_MS = 10_000L

/** How long a book view keeps one size before the page is laid out for it; a dragged divider passes through many. */
private const val EPUB_RESIZE_REST_MS = 200L

/** A change of size this long after the last is one of its own, and how long the page is then given before it is fitted once more. */
private const val EPUB_RESIZE_APART_MS = 600L
private const val EPUB_RESIZE_ONCE_MS = 60L

/** Sets the width a chapter lays itself out for from the width of its view, as the engine's own page script writes it. */
private const val EPUB_FIT_WIDTH_SCRIPT =
    "(function(){if(!window.Android||!Android.getViewportWidth)return;" +
        "document.documentElement.style.setProperty('--RS__viewportWidth'," +
        "'calc('+Android.getViewportWidth()+'px / '+window.devicePixelRatio+')','important');})()"

private val FRONT_LIGHT_PANELS = setOf("display", "look", "more")

/** The pen session reconfigures its excluded bars on the next frame; the flush follows it. */
private const val PEN_BAR_FLUSH_DELAY_MS = 250L
/** How wide the left edge is from which a finger goes back. */
private const val BACK_EDGE_DP = 24

private const val PEN_FOLD_FLUSH_DELAY_MS = 80L

// The pen bar and its options panel on a notebook page or in the live note; the pen engine keeps off them.
private val NOTE_PEN_OVERLAYS = setOf("notePenBar", "penPanel")
/** The notebook's own surface in the pen engine; a book page carries its book number instead. */
private const val NOTEBOOK_PEN_TARGET = io.github.zaryob.fumiha.boox.NOTEBOOK_PEN_TARGET
private const val NOTEBOOK_BESIDE_PEN_TARGET = io.github.zaryob.fumiha.boox.NOTEBOOK_BESIDE_PEN_TARGET

/** How near to a pen bar or panel the pen may hover and still leave it open, for its buttons. */
private const val PEN_HOVER_MARGIN_PX = 48

/** The height of the listening bar under the single-sentence view, left alone when a sentence changes. */
private const val SINGLE_BAR_DP = 96

/** The menu group the keyboard-shortcut helper's Ctrl combinations live in, and are replaced in. */
private const val SHORTCUT_GROUP = 0x5f10

/** The commands that no touch or key stands behind. */
private val UNASKED = setOf("messageOver", "dictionaryMessageOver")

/** How long the words gone to wait for their chapter to be drawn before they are not lit at all. */
private const val LIT_WAIT_MS = 5_000L

/** How often a page is asked whether its selection is changing, and how long a handle held still is waited for. */
private const val EPUB_DRAG_CHECK_MS = 150L
private const val EPUB_DRAG_MOST_MS = 8_000L
