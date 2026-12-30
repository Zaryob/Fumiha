package io.github.zaryob.fumiha

import android.graphics.RectF
import android.os.Bundle
import android.util.Log
import android.view.ActionMode
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.core.view.children
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.commitNow
import io.github.zaryob.fumiha.state.EPUB_SWEEP_FINISH
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.epubMarkName
import io.github.zaryob.fumiha.state.epubMarkSweepScript
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.flow.StateFlow
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.HyperlinkNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.epub.css.FontStyle
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.services.content.Content
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.toAbsoluteUrl

/**
 * A place in an EPUB as the EPUB engine counts it. The reader keeps and hands back such places, and
 * reads them through what follows only.
 */
internal typealias EpubPlace = Locator

/** The number the place is counted by in the book, from 1. */
internal val EpubPlace.position: Int? get() = locations.position

/**
 * What the chapter in view measures: the view's width and height, the whole of its scroll, and how
 * far into it the view stands. Which of those is a screen is not the page's to guess: the reader
 * knows whether the book runs in vertical lines, and that is what [screenCount] is told.
 */
private const val SCREEN_COUNT_SCRIPT = """
(function () {
  var d = document.scrollingElement || document.documentElement;
  return [window.innerWidth || 0, window.innerHeight || 0,
          d.scrollWidth || 0, d.scrollHeight || 0,
          window.scrollX || 0, window.scrollY || 0].join(',');
})()
"""

/** A chapter with more screens than this is not a laid-out chapter; the measure went wrong. */
internal const val SCREEN_COUNT_LIMIT = 10_000

/**
 * Which of the chapter's screens the view is on, and how many there are, from what the page
 * measures. One turn is one screen: in two columns lying across, that is the whole width of the
 * view, not one column. Every book is turned across, a book in vertical lines included, where the
 * place runs leftwards and the scroll is negative. Null when there is nothing to measure yet.
 */
internal fun screenCount(width: Int, scrollWidth: Int, scrollX: Int): Pair<Int, Int>? {
    if (width <= 0 || scrollWidth <= 0) return null
    val total = (scrollWidth + width - 1) / width
    if (total !in 1..SCREEN_COUNT_LIMIT) return null
    val screen = (abs(scrollX) + width / 2) / width + 1
    return screen.coerceIn(1, total) to total
}

/** The same answer, read from what [SCREEN_COUNT_SCRIPT] wrote: width, height, scroll width, scroll height, x, y. */
internal fun screenCountOf(raw: String?): Pair<Int, Int>? {
    val parts = raw?.trim()?.trim('"')?.split(',') ?: return null
    if (parts.size != 6) return null
    val values = parts.map { it.trim().toIntOrNull() ?: return null }
    return screenCount(width = values[0], scrollWidth = values[2], scrollX = values[4])
}

/** The file of the book the place stands in. */
internal val EpubPlace.file: String get() = href.toString()

/** What a [PageGate] knows the file of the place by. */
internal val EpubPlace.gatePage: Any get() = href

/** How far into its file the place stands, from 0 to 1. */
internal val EpubPlace.share: Double? get() = locations.progression

/** The CSS selector of the element the place stands in, when the EPUB engine gave one. */
internal val EpubPlace.selector: String? get() = locations.otherLocations["cssSelector"] as? String

/** The words the place picks out, with the ones around them. */
internal val EpubPlace.words: EpubWords
    get() = EpubWords(text.before.orEmpty(), text.highlight.orEmpty(), text.after.orEmpty())

/** The words the place picks out, null when it picks none. */
internal val EpubPlace.picked: String? get() = text.highlight

/** The head of a screen that begins [share] of the way into the same file. */
internal fun EpubPlace.atShare(share: Double): EpubPlace = copy(locations = Locator.Locations(progression = share), text = Locator.Text())

internal fun EpubPlace.inFileOf(other: EpubPlace): Boolean = href == other.href

/** The same place picking out other words. */
internal fun EpubPlace.withWords(before: String, picked: String, after: String): EpubPlace =
    copy(text = Locator.Text(before = before, highlight = picked, after = after))

/** The place as it is saved; [EpubDocument.restore] reads it back. */
internal fun EpubPlace.encoded(): String = toJSON().toString()

internal data class EpubWords(val before: String, val picked: String, val after: String)

/** A piece of the book as it is read aloud: its words, none for a piece such as a picture, and where it stands. */
internal class EpubSpoken(val text: String?, val place: EpubPlace)

@OptIn(ExperimentalReadiumApi::class)
internal suspend fun EpubSpeechIterator.nextSpoken(): EpubSpoken? =
    nextOrNull()?.let { EpubSpoken((it as? Content.TextualElement)?.text, it.locator) }

/** How the EPUB engine is asked to lay a book out. */
internal typealias EpubLook = EpubPreferences

/** The look [state] asks for in this book, in a view that is wider than tall when [landscape]. */
internal fun EpubDocument.look(state: UiState, landscape: Boolean): EpubLook = epubPreferences(
    state,
    landscape = landscape,
    vertical = vertical,
    rightToLeft = rightToLeft,
    language = publication.plainCjkLanguage(),
    keepJustified = publication.keepsJustified(),
)

/** The language the book says it is written in. */
internal val EpubDocument.bookLanguage: String? get() = publication.metadata.languages.firstOrNull()

/** A selection on the page: the words it holds and where it is drawn in the book view. */
internal class EpubSelection(val place: EpubPlace, val bounds: RectF?)

/** A tap on the page at [x], [y] in the book view, which is [width] by [height]; both are 0 without a view. */
internal class EpubTap(val x: Float, val y: Float, val width: Int, val height: Int)

/**
 * The EPUB engine's view of the open book: it lays the chapters out, turns them and runs scripts in
 * the one in view. Nothing else in the reader holds the EPUB engine's own view.
 */
@OptIn(ExperimentalReadiumApi::class)
internal class EpubView private constructor(
    private val fragment: EpubNavigatorFragment,
    /** The page of the chapter the engine last laid out, from zero, and how many it laid it in. */
    private val enginePages: IntArray,
    /** The place that page was reported for. */
    private val enginePlace: Array<EpubPlace?>,
) {
    /**
     * The screen of its chapter that [place] is, from zero, as the engine itself counted it when it
     * laid that place out; null when the engine has not reported this place, or pages another way.
     */
    fun screenAt(place: EpubPlace, vertical: Boolean): Int? = screensAt(place, vertical)?.first

    /** The same, with the number of screens the engine laid the chapter out in. */
    fun screensAt(place: EpubPlace, vertical: Boolean): Pair<Int, Int>? {
        val reported = enginePlace[0] ?: return null
        val same = reported.file == place.file &&
            kotlin.math.abs((reported.share ?: 0.0) - (place.share ?: 0.0)) < 1e-6
        return (enginePages[0] to enginePages[1]).takeIf { same && !vertical && it.first >= 0 && it.first < it.second }
    }

    private var markTaps: DecorableNavigator.Listener? = null

    /** Whether a chapter has been laid out in the view yet. */
    var pageLoaded = false
        private set

    /** Where the book is. */
    val place: EpubPlace get() = fragment.currentLocator.value
    val places: StateFlow<EpubPlace> get() = fragment.currentLocator

    fun go(target: EpubPlace): Boolean = fragment.go(target, false)
    fun goForward(): Boolean = fragment.goForward(false)
    fun goBackward(): Boolean = fragment.goBackward(false)

    suspend fun turnVerticalPage(forward: Boolean, moved: (EpubPlace) -> Unit = {}): Boolean =
        fragment.turnVerticalPage(forward, moved)
    suspend fun revealVerticalPlace(target: EpubPlace) = fragment.revealVerticalPlace(target)
    suspend fun settleHorizontalPlace(target: EpubPlace) = fragment.settleHorizontalPlace(target)
    fun showFurigana(shown: Boolean) = fragment.showFurigana(shown)

    /** Runs [script] in the chapter in view and gives its answer as the page wrote it. */
    suspend fun evaluateJavascript(script: String): String? = fragment.evaluateJavascript(script)

    /** The place of the first element the page shows. */
    suspend fun firstVisiblePlace(): EpubPlace? = fragment.firstVisibleElementLocator()

    /**
     * Which of the chapter's screens is in view, and how many screens it is laid out in now, as the
     * person turns them. A book the engine lays out itself is counted by its own pagination, which
     * counts one turn as one screen, two columns lying across included; a book in vertical lines,
     * which the reader pages itself, is measured. [measured] asks the page itself, for a layout the
     * engine has not counted again yet. Null until the chapter has been laid out.
     */
    suspend fun screens(vertical: Boolean, measured: Boolean = false): Pair<Int, Int>? {
        if (!vertical && !measured) {
            val at = enginePages[0]
            val total = enginePages[1]
            if (total in 1..SCREEN_COUNT_LIMIT && at in 0 until total) return (at + 1) to total
        }
        return screenCountOf(evaluateJavascript(SCREEN_COUNT_SCRIPT))
    }

    suspend fun selection(): EpubSelection? = fragment.currentSelection()?.let { EpubSelection(it.locator, it.rect) }
    fun clearSelection() = fragment.clearSelection()

    fun submit(look: EpubLook) = fragment.submitPreferences(look)

    /** Draws [marks] over their words, in their colours when [color]. */
    suspend fun showMarks(document: EpubDocument, marks: List<ReaderAnnotation>, color: Boolean, night: Boolean) {
        val decorations = marks.mapNotNull { mark ->
            val locator = document.restore(mark.target.locator) ?: return@mapNotNull null
            val style = mark.epubStyle(color, night)
            Decoration(mark.id, locator, style)
        } + marks.filter { it.note.isNotBlank() || it.ink.isNotEmpty() }.mapNotNull { mark ->
            // A small dot over the mark's own words says that a note is kept with them.
            val locator = document.restore(mark.target.locator) ?: return@mapNotNull null
            Decoration("${mark.id}:note", locator, EpubNoteStyle())
        }
        fragment.applyDecorations(decorations, "marks")
    }

    /** Has the mark [id] drawn over its words when [showMarks] next lays it on the page. */
    suspend fun sweepMark(id: String): Boolean {
        val name = epubMarkName(id) ?: return false
        evaluateJavascript(epubMarkSweepScript(name))
        return true
    }

    /** Ends whatever is being drawn on the page: it is whole at once. */
    suspend fun finishSweeps() {
        evaluateJavascript(EPUB_SWEEP_FINISH)
    }

    /** Underlines the words at [focus], or nothing. */
    suspend fun showFocus(focus: EpubPlace?, night: Boolean) {
        val selected = focus?.let {
            Decoration("focus", it, Decoration.Style.Underline(if (night) android.graphics.Color.WHITE else android.graphics.Color.BLACK, isActive = true))
        }
        fragment.applyDecorations(listOfNotNull(selected), "focus")
    }

    /** Lights the words at [place] up over whatever marks they have, in two blinks or still, or puts the light out. */
    suspend fun showLit(place: EpubPlace?, blinks: Boolean) {
        fragment.applyDecorations(listOfNotNull(place?.let { Decoration("lit", it, EpubLitStyle(blinks)) }), "lit")
    }

    /** [act] is asked about every tap on the page and says whether it took it. */
    fun onTap(act: (EpubTap) -> Boolean) {
        fragment.addInputListener(object : InputListener {
            override fun onTap(event: TapEvent): Boolean {
                val view = fragment.view
                return act(EpubTap(event.point.x, event.point.y, view?.width ?: 0, view?.height ?: 0))
            }
        })
    }

    /** [act] is told the mark a tap fell on, where it is drawn in the book view, and where the tap was. */
    fun onMarkTap(act: (id: String, bounds: RectF?, at: android.graphics.PointF?) -> Boolean) {
        val listener = object : DecorableNavigator.Listener {
            override fun onDecorationActivated(event: DecorableNavigator.OnActivatedEvent): Boolean =
                act(event.decoration.id, event.rect, event.point)
        }
        fragment.addDecorationListener("marks", listener)
        markTaps = listener
    }

    fun forgetMarkTaps() {
        markTaps?.let { fragment.removeDecorationListener(it) }
    }

    /** Takes the view out of [manager], which showed it. */
    fun remove(manager: FragmentManager) {
        if (!manager.isDestroyed && fragment.isAdded) {
            manager.commitNow(allowStateLoss = true) { remove(fragment) }
        }
    }

    companion object {
        /**
         * Builds the view of [document] at the place it is at and shows it in [container]. A link
         * in the text is put to [followLink] with a way to find the place it leads to; it says
         * whether the EPUB engine is to go there itself. Throws when the view cannot be built.
         */
        fun show(
            manager: FragmentManager,
            container: Int,
            classLoader: ClassLoader,
            document: EpubDocument,
            look: EpubLook,
            selectionMenu: ActionMode.Callback,
            fontName: String,
            fontFaces: List<CustomReaderFontFace>,
            followLink: (place: () -> EpubPlace?) -> Boolean,
            showFootnote: (String) -> Unit,
            onPageChanged: () -> Unit,
            onPageLoaded: () -> Unit,
        ): EpubView {
            var shown: EpubView? = null
            // The engine's own count of the chapter's screens, before anyone else's measure.
            val enginePages = intArrayOf(-1, 0)
            val enginePlace = arrayOfNulls<EpubPlace>(1)
            val config = EpubNavigatorFragment.Configuration(
                shouldApplyInsetsPadding = false,
                selectionActionModeCallback = selectionMenu,
            ).apply {
                drawOwnMarks()
                if (fontName.isNotEmpty() && fontFaces.isNotEmpty()) {
                    addFontFamilyDeclaration(
                        fontFamily = FontFamily(fontName),
                        alternates = listOf(FontFamily.SERIF),
                    ) {
                        for (face in fontFaces) {
                            val url = android.net.Uri.fromFile(File(face.path)).toAbsoluteUrl() ?: continue
                            addFontFace {
                                addSource(url)
                                setFontStyle(if (face.italic) FontStyle.ITALIC else FontStyle.NORMAL)
                                setFontWeight(face.weight..face.weight)
                            }
                        }
                    }
                }
            }
            document.pageGate.arm(document.current?.href, android.os.SystemClock.elapsedRealtime())
            val factory = EpubNavigatorFactory(document.publication).createFragmentFactory(
                initialLocator = document.current,
                initialPreferences = look,
                listener = object : EpubNavigatorFragment.Listener {
                    override fun onExternalLinkActivated(url: AbsoluteUrl) = Unit

                    override fun shouldFollowInternalLink(link: Link, context: HyperlinkNavigator.LinkContext?): Boolean {
                        if (context !is HyperlinkNavigator.FootnoteContext) {
                            return followLink { document.publication.locatorFromLink(link) }
                        }
                        showFootnote(context.noteContent)
                        return false
                    }
                },
                paginationListener = object : EpubNavigatorFragment.PaginationListener {
                    override fun onPageChanged(pageIndex: Int, totalPages: Int, locator: Locator) {
                        enginePages[0] = pageIndex
                        enginePages[1] = totalPages
                        enginePlace[0] = locator
                        onPageChanged()
                    }

                    override fun onPageLoaded() {
                        shown?.pageLoaded = true
                        onPageLoaded()
                    }
                },
                configuration = config,
            )
            val fragment = factory.instantiate(classLoader, EpubNavigatorFragment::class.java.name) as EpubNavigatorFragment
            return EpubView(fragment, enginePages, enginePlace).also {
                shown = it
                manager.commitNow(allowStateLoss = true) { add(container, fragment) }
            }
        }
    }
}

/**
 * Lets the fragment manager make the EPUB view of a reader the system brings back. It is made
 * without its book and shows nothing; [dropRestoredEpubViews] takes it away.
 */
internal fun FragmentManager.expectRestoredEpubViews() {
    fragmentFactory = EpubNavigatorFragment.createDummyFactory()
}

internal fun FragmentManager.dropRestoredEpubViews() {
    val obsolete = fragments.filterIsInstance<EpubNavigatorFragment>()
    if (obsolete.isNotEmpty()) commitNow { obsolete.forEach { remove(it) } }
}

/**
 * Lays the chapters loaded in the EPUB view [manager] shows the way [document] is read: cut into
 * pages of whole vertical lines, see [VERTICAL_PAGES_SCRIPT], or put in rows against the book's own
 * vertical styles. Their furigana is taken off unless [furigana].
 */
internal fun layEpubLines(manager: FragmentManager, document: EpubDocument, furigana: Boolean, container: Int = 0) {
    // Two books may be on screen: the view asked is the one standing in [container].
    val views = manager.fragments.filterIsInstance<EpubNavigatorFragment>()
    val navigator = views.firstOrNull { container != 0 && it.id == container } ?: views.firstOrNull()
    when {
        document.vertical -> navigator?.pageVerticalLines()
        document.horizontalOverride -> navigator?.layHorizontalLines()
    }
    if (!furigana) navigator?.showFurigana(false)
}

/**
 * The web views the EPUB engine shows its chapters in, among [root] and the views under it. The
 * EPUB engine does not hand them out, so they are looked for, and it may come to keep them
 * elsewhere: finding none is written to the log with [purpose], what they were wanted for.
 */
internal fun epubChapterViews(root: View, purpose: String): List<WebView> {
    val found = ArrayList<WebView>()
    fun visit(view: View) {
        when (view) {
            is WebView -> found += view
            is ViewGroup -> view.children.forEach(::visit)
        }
    }
    visit(root)
    if (found.isEmpty()) Log.w("Fumiha", "No EPUB chapter view found $purpose")
    return found
}

/** Keeps every chapter of an EPUB view that [this] comes to show from loading anything over the network. */
internal fun FragmentManager.keepEpubViewsOffline() {
    registerFragmentLifecycleCallbacks(object : FragmentManager.FragmentLifecycleCallbacks() {
        override fun onFragmentViewCreated(manager: FragmentManager, fragment: Fragment, view: View, saved: Bundle?) {
            // The view of the book itself holds no chapter yet: each comes as a fragment of its own.
            if (fragment is EpubNavigatorFragment) return
            keepOffline(view, again = true)
        }
    }, true)
}

private fun keepOffline(view: View, again: Boolean) {
    val chapters = epubChapterViews(view, "to keep off the network")
    for (chapter in chapters) chapter.settings.blockNetworkLoads = true
    // A chapter that makes its web view late is looked at once more when its turn on the main thread comes.
    if (chapters.isEmpty() && again) view.post { keepOffline(view, again = false) }
}
