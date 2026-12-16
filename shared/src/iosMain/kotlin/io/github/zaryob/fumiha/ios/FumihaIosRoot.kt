package io.github.zaryob.fumiha.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.viewinterop.UIKitView
import androidx.compose.ui.window.ComposeUIViewController
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.prototype.data.CatalogView
import io.github.zaryob.fumiha.prototype.data.DemoBook
import io.github.zaryob.fumiha.prototype.data.DemoShelf
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.initialCatalogState
import io.github.zaryob.fumiha.prototype.library.CatalogCovers
import io.github.zaryob.fumiha.prototype.library.LocalCatalogCovers
import io.github.zaryob.fumiha.prototype.library.PrototypeLibrary
import io.github.zaryob.fumiha.prototype.reader.PrototypeReader
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PrototypeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import platform.UIKit.UIView
import platform.UIKit.UIViewController

interface FumihaIosPlatform {
    fun handleAction(action: String, state: UiState): Boolean
    fun createReaderPageView(bookId: Int, page: Int): UIView
    fun updateReaderPageView(view: UIView, bookId: Int, page: Int, background: String)
    fun loadCoverBytes(bookId: Int): ByteArray?
}

class FumihaIosController(private val platform: FumihaIosPlatform) {
    var state: UiState by mutableStateOf(initialIosState())
    var coverRevision: Long by mutableLongStateOf(0L)

    fun currentState(): UiState = state

    fun replaceState(next: UiState) {
        state = next
    }

    fun reduceAction(action: String) {
        state = state.reduce(action)
    }

    fun dispatch(action: String) {
        if (!platform.handleAction(action, state)) {
            state = state.reduce(action)
        }
    }

    fun bumpCovers() {
        coverRevision++
    }

    fun makeViewController(): UIViewController = ComposeUIViewController {
        FumihaIosAppRoot(controller = this, platform = platform)
    }
}

@Composable
private fun FumihaIosAppRoot(
    controller: FumihaIosController,
    platform: FumihaIosPlatform,
) {
    val state = controller.state
    val covers = remember(controller.coverRevision, platform) {
        CatalogCovers(controller.coverRevision) { id ->
            withContext(Dispatchers.Default) {
                platform.loadCoverBytes(id)?.let(::decodeCoverBitmap)
            }
        }
    }
    PrototypeTheme(
        labels = state.b("labels"),
        leftHand = state.leftHand,
        dispatch = controller::dispatch,
    ) {
        CompositionLocalProvider(LocalCatalogCovers provides covers) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Paper)
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                when (state.s("screen")) {
                    "reader", "zones", "qbset" -> PrototypeReader(
                        state = state,
                        modifier = Modifier.fillMaxSize(),
                        pageContent = { mod ->
                            val bookId = state.i("r.book")
                            val page = state.i("r.page", 1)
                            val background = state.readingBackground()
                            UIKitView(
                                factory = { platform.createReaderPageView(bookId, page) },
                                update = { view -> platform.updateReaderPageView(view, bookId, page, background) },
                                modifier = mod,
                            )
                        },
                    )
                    else -> PrototypeLibrary(state = state, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

private fun decodeCoverBitmap(bytes: ByteArray): ImageBitmap? = runCatching {
    Image.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()

fun initialIosState(): UiState = initialCatalogState()
    .withCatalog(emptyList(), CatalogView(loading = false, appVersion = "1.0"))
    .update("screen" to "library", "lib.view" to "grid")

fun applyCatalogSnapshot(
    state: UiState,
    books: List<DemoBook>,
    shelves: List<DemoShelf>,
    recent: List<DemoBook>,
    loading: Boolean,
    appVersion: String,
): UiState = state.withCatalog(
    books = books,
    catalog = CatalogView(
        shelves = shelves,
        recent = recent,
        loading = loading,
        appVersion = appVersion,
    ),
)

fun openBookInState(
    state: UiState,
    bookId: Int,
    page: Int,
    totalPages: Int,
    bookmarks: List<Int>,
    chapters: List<DocumentChapter>,
): UiState {
    val safePages = totalPages.coerceAtLeast(1)
    val safePage = page.coerceIn(1, safePages)
    val progress = ((safePage * 100f) / safePages).toInt().coerceIn(0, 100)
    return state
        .reduce("open:$bookId")
        .withDocument(DocumentTimeline(pages = safePages, chapters = chapters, passages = emptyList()))
        .update(
            "screen" to "reader",
            "r.book" to bookId,
            "r.page" to safePage,
            "r.prev" to safePage,
            "r.bookmarks" to bookmarks,
            "r.progress" to progress,
            "r.loading" to false,
            "r.err" to false,
            "r.menu" to false,
            "r.panel" to null,
            "r.epub" to false,
            "r.searchSupported" to true,
        )
}

fun updatePageInState(
    state: UiState,
    page: Int,
    bookmarks: List<Int>? = null,
): UiState {
    val total = state.document.pages.coerceAtLeast(1)
    val safePage = page.coerceIn(1, total)
    val progress = ((safePage * 100f) / total).toInt().coerceIn(0, 100)
    val base = state.update(
        "r.page" to safePage,
        "r.progress" to progress,
    )
    return if (bookmarks != null) base.update("r.bookmarks" to bookmarks) else base
}

fun setMessageInState(state: UiState, message: String): UiState = state.update("msg" to message)
