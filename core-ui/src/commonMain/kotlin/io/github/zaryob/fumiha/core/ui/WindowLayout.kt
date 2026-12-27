package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** How wide the window is, in the three width classes the layouts reason about. */
enum class WindowWidthClass {
    /** Narrower than 600 dp: a phone held upright. */
    Compact,

    /** 600 dp up to (not including) 840 dp: a small tablet or a phone on its side. */
    Medium,

    /** 840 dp and wider: a large tablet or a window with room to spare. */
    Expanded,
}

/** Which way a fold runs across the window. */
enum class FoldOrientation { Vertical, Horizontal }

/**
 * A hinge or fold in the screen, measured inside the window: [position] is the distance from the
 * window's left edge for a vertical fold and from its top edge for a horizontal one.
 * [separatesWindow] says whether the two halves are separate windows (a book fold) rather than one
 * continuous surface.
 *
 * [start] and [end] are the two edges of the hinge area, measured the same way as [position]: the
 * left and right edges of a vertical fold, the top and bottom edges of a horizontal one. They are
 * equal when the fold is a line with no thickness. [occludes] marks a hinge that hides whatever is
 * drawn under it, so the UI has to keep clear of the whole [start]..[end] strip.
 */
@Immutable
data class FoldLine(
    val position: Dp,
    val orientation: FoldOrientation,
    val separatesWindow: Boolean,
    val start: Dp = position,
    val end: Dp = position,
    val occludes: Boolean = false,
) {
    /** How wide the hinge area is across the fold. */
    val thickness: Dp get() = end - start
}

/** How the device is held. [Flat] is every device without a hinge. */
enum class WindowPosture { Flat, HalfOpened, Book, Tabletop }

/**
 * The window the UI is drawn in: its size, its width class, its fold line, its posture, and the
 * part of the screen it owns.
 *
 * Every layout decision that used to ask the screen or the configuration for a width breakpoint
 * reads this value instead, so a window in Split View, Stage Manager or on a foldable is measured
 * by the space it actually has rather than by the display behind it. The named breakpoints below
 * keep the exact numbers each layout adopted; they are not meant to be unified.
 *
 * [hasCoverScreen] says whether this platform has flip phones with a cover screen at all; [sharesScreen]
 * says whether this window shares the display with another app. Both come from the platform root,
 * because a size on its own cannot tell a cover screen from half of a phone in split screen.
 *
 * [folds] carries every folding feature the window reports, in order from the left (a horizontal
 * fold is ordered by its distance from the top). A one-hinge phone still has one entry, and a
 * window without a hinge has none. [fold] stays the first of them, so every rule built on it keeps
 * its exact meaning on one-hinge and hingeless windows.
 */
@Immutable
data class WindowLayout(
    val widthDp: Int = 0,
    val heightDp: Int = 0,
    val fold: FoldLine? = null,
    val posture: WindowPosture = WindowPosture.Flat,
    val sharesScreen: Boolean = false,
    val hasCoverScreen: Boolean = false,
    val folds: List<FoldLine> = emptyList(),
    /** The measured width before it is rounded to [widthDp]; zero where only whole dp are known. */
    val measuredWidthDp: Float = 0f,
) {
    /**
     * The window's width as a view filling it measures its own: unrounded, for the few decisions
     * a page makes by its exact width, where half a dp short of a mark is short of it.
     */
    val exactWidthDp: Float get() = if (measuredWidthDp > 0f) measuredWidthDp else widthDp.toFloat()

    /** Whether a real window size has been measured. The platform roots always set one. */
    val isSpecified: Boolean get() = widthDp > 0 && heightDp > 0

    val widthClass: WindowWidthClass
        get() = when {
            widthDp < 600 -> WindowWidthClass.Compact
            widthDp < 840 -> WindowWidthClass.Medium
            else -> WindowWidthClass.Expanded
        }

    /** The window's narrow side, which answers what the screen's smallest width used to answer. */
    val smallestWidthDp: Int get() = if (widthDp < heightDp) widthDp else heightDp

    /** Narrower than 400 dp: the tightest phone width, where menu words are shortened. */
    val isVeryNarrowWidth: Boolean get() = widthDp < 400

    /** Narrower than 480 dp: a phone held upright. */
    val isPhoneWidth: Boolean get() = widthDp < 480

    /** At least 560 dp: two panes, or a book and its notebook, fit beside each other. */
    val showsSideBySide: Boolean get() = widthDp >= 560

    /** At least 600 dp: tablet-class width for full labels and side sheets. */
    val isTabletWidth: Boolean get() = widthDp >= 600

    /** The narrow side is below 600 dp, whatever the window's orientation. */
    val isNarrowScreen: Boolean get() = smallestWidthDp < 600

    /** A phone, which wears the phone's look: a narrow screen, or one that folds and is opened out (see [isOpenedPhone]). */
    val isSmallScreen: Boolean get() = isNarrowScreen || isOpenedPhone

    /** The narrow side is at least 840 dp: a ten-inch e-ink tablet held either way. */
    val isLargeScreen: Boolean get() = smallestWidthDp >= 840

    /** At least 700 dp: the reader's split tabs and full status row fit on one line. */
    val isWideWidth: Boolean get() = widthDp >= 700

    /** Shorter than 480 dp: a phone on its side. */
    val isShortWindow: Boolean get() = heightDp < 480

    /** Shorter than 700 dp: a low window, where stacked content has to give way. */
    val isLowWindow: Boolean get() = heightDp < 700

    /**
     * Whether the window is a flip phone's cover screen: the platform has cover screens
     * ([hasCoverScreen]), the window does not share the display with another app
     * ([sharesScreen]), it is small in both directions, from [COVER_WINDOW_MIN_DP] to
     * [COVER_WINDOW_MAX_DP] dp on each side, and taller than it is wide.
     *
     * Size alone cannot tell a cover from half of a phone in split screen: 360x800 dp split in
     * two leaves a 360x395 dp window, and 393x873, 412x915 and 430x932 leave halves in the same
     * range. Such a half is where the person was reading beside another app, so it is never a
     * cover. A platform that has no flip phones (iOS, where a small iPad window is a real reader
     * window) says so at its root rather than being guessed from a size coincidence.
     *
     * An upright phone is too tall, a phone on its side too wide, and a split-screen half also
     * shares the screen: a cover screen is the one small surface that stands upright on its own.
     * A low window that takes the side bar is wider than it is tall as well, so every layout that
     * exists today stays as it is.
     */
    val isCoverWindow: Boolean
        get() = hasCoverScreen && !sharesScreen &&
            widthDp in COVER_WINDOW_MIN_DP..COVER_WINDOW_MAX_DP &&
            heightDp in COVER_WINDOW_MIN_DP..COVER_WINDOW_MAX_DP &&
            heightDp > widthDp

    /**
     * Whether the reader puts its one bar down the window's right edge instead of above and
     * below the page: the window lies across (wider than it is tall) and has less than 480 dp
     * of height to spare, so a top and a bottom bar would each take a line off the page. A
     * phone on its side, a foldable's cover screen held across and a narrow window split on a
     * desktop all answer yes; tablets, desktop windows, upright phones and e-ink readers keep
     * their usual bars. A device lying half-folded on a table has its own two bands instead.
     */
    val usesSideBar: Boolean
        get() = isShortWindow && widthDp > heightDp && posture != WindowPosture.Tabletop

    /** Every fold the window reports, with [fold] standing in when a root only knows one. */
    private val allFolds: List<FoldLine>
        get() = folds.ifEmpty { listOfNotNull(fold) }

    /**
     * Whether two folds run across the window and leave it in three parts. A two-page gutter can
     * sit on one fold only by wasting the third part, so a spread keeps the whole width there
     * instead of following either hinge. One-fold windows are not this shape.
     */
    val twoVerticalFolds: Boolean
        get() = allFolds.count { it.orientation == FoldOrientation.Vertical } >= 2

    /**
     * The width, in dp, a two-page spread gets once the pages are kept clear of a separating
     * vertical fold: the narrower half twice over, so the gutter between the pages sits on the
     * fold. A flat window, a fold that leaves the window whole, and a window folding in three
     * (whose gutter cannot sit on a fold without wasting a part) get the window's own width.
     */
    val spreadWidthDp: Int
        get() {
            if (twoVerticalFolds) return widthDp
            val fold = fold ?: return widthDp
            if (!fold.separatesWindow || fold.orientation != FoldOrientation.Vertical) return widthDp
            val position = fold.position.value
            return (2f * minOf(position, widthDp - position)).roundToInt().coerceAtLeast(0)
        }

    /**
     * Whether the reader may lay an EPUB out as two pages across: the pages get at least
     * [TWO_PAGE_MIN_WIDTH_DP] dp of width (two 350 dp columns) and together are wider than they
     * are tall. A low window that keeps its bar down the right edge already spends its width on
     * the bar, so it shows one page. This is the only place the width rule lives; a caller still
     * has to leave out the notebook, a second book, vertical lines and fixed-layout books.
     */
    val canShowTwoPages: Boolean
        get() = spreadWidthDp >= TWO_PAGE_MIN_WIDTH_DP && spreadWidthDp > heightDp && !usesSideBar

    /**
     * How far a two-page spread is inset from the window's left and right edges so that the gutter
     * between its two pages sits on the fold. Zero when the window has no separating vertical fold,
     * and zero when it folds in three: no single fold can hold the gutter without leaving one of
     * the three parts empty, so the spread takes the whole width.
     */
    val twoPageInsets: Pair<Dp, Dp>
        get() {
            if (twoVerticalFolds) return 0.dp to 0.dp
            val fold = fold ?: return 0.dp to 0.dp
            if (!fold.separatesWindow || fold.orientation != FoldOrientation.Vertical) return 0.dp to 0.dp
            val position = fold.position.value
            return if (position >= widthDp / 2f) {
                (2f * position - widthDp).dp to 0.dp
            } else {
                0.dp to (widthDp - 2f * position).dp
            }
        }

    /**
     * Whether the reader may lay three panels across: the window reports exactly two vertical
     * folds, and the three parts they leave — left of the first, between the two, right of the
     * second — are each at least [THREE_PANEL_MIN_DP] (300) dp wide, measured clear of the hinge
     * strips themselves.
     *
     * This is not a width rule. A wide tablet, an e-ink reader or a desktop window with no fold,
     * and a one-hinge foldable, all answer no however wide they are; only a phone that folds in
     * three, fully open, has three parts wide enough to read, write and choose a chapter in.
     * A window that is folded down to two or one parts reports fewer folds and keeps today's
     * layout; a part pinched below the readable width also keeps it.
     */
    val threePanels: Boolean
        get() {
            if (!isSpecified || isCoverWindow) return false
            // A low window keeps its one bar down the right edge; three columns would have to
            // share that width and one of them would fall under the bar. It keeps its layout.
            if (usesSideBar) return false
            // A horizontal fold would cut across the three columns, so three panels across is
            // never the right shape for it.
            if (folds.any { it.orientation == FoldOrientation.Horizontal }) return false
            val vertical = folds.filter { it.orientation == FoldOrientation.Vertical }
                .sortedBy { it.position.value }
            if (vertical.size != 2) return false
            val first = vertical[0]
            val second = vertical[1]
            // A hinge keeps its whole strip empty, so measure each part clear of start..end.
            val left = first.start.value
            val middle = second.start.value - first.end.value
            val right = widthDp - second.end.value
            return left >= THREE_PANEL_MIN_DP &&
                middle >= THREE_PANEL_MIN_DP &&
                right >= THREE_PANEL_MIN_DP
        }
}

/**
 * The narrowest window that shows two readable pages across: two 350 dp columns. Below it the
 * pages are too narrow to read, and the reader keeps one.
 */
const val TWO_PAGE_MIN_WIDTH_DP = 700

/**
 * The narrowest part of a three-panel window that is still usable: a phone that folds in three
 * leaves three upright columns, and each has to be about a phone's width to hold a contents list,
 * a page or a notebook. Below it the reader keeps its one- or two-panel layout.
 */
const val THREE_PANEL_MIN_DP = 300

/**
 * The smallest and largest side, in dp, of a flip phone's cover screen. Below 300 dp nothing
 * readable fits on it; above 480 dp the surface is a small phone or a split pane, not a cover.
 */
const val COVER_WINDOW_MIN_DP = 300
const val COVER_WINDOW_MAX_DP = 480

/**
 * Whether a window [widthDp] by [heightDp] dp may show two pages across, for platforms that ask
 * without holding a [WindowLayout] (the iOS reader measures its own page, not the Compose window).
 */
fun windowAllowsTwoPages(widthDp: Int, heightDp: Int): Boolean =
    WindowLayout(widthDp = widthDp, heightDp = heightDp).canShowTwoPages

/**
 * The window layout in force. Platform roots replace the default with a measured value; the
 * default has no size and is only a fallback for previews and isolated tests.
 */
val LocalWindowLayout = staticCompositionLocalOf { WindowLayout() }

/**
 * Measures the hosting window and provides it as [LocalWindowLayout]. The size comes from
 * [LocalWindowInfo.containerSize], which is the window (not the display), so Stage Manager,
 * Split View and a windowed desktop app are measured by the space they really have.
 *
 * The platform root also says whether the platform has flip phones with a cover screen
 * ([hasCoverScreen]) and, on Android, whether this window shares the screen with another app
 * ([sharesScreen]); neither can be read from a size.
 */
@Composable
fun ProvideWindowLayout(
    fold: FoldLine? = null,
    folds: List<FoldLine> = emptyList(),
    posture: WindowPosture = WindowPosture.Flat,
    sharesScreen: Boolean = false,
    hasCoverScreen: Boolean = false,
    content: @Composable () -> Unit,
) {
    val info = LocalWindowInfo.current
    val density = LocalDensity.current.density
    // Before the window has been measured, fall back to the platform's own screen width so the
    // first frame is laid out as it was before this value existed.
    val fallbackWidth = screenWidthDp()
    val fallbackHeight = screenHeightDp()
    val container = info.containerSize
    val widthPx = container.width
    val heightPx = container.height
    val layout = remember(
        widthPx, heightPx, density, fallbackWidth, fallbackHeight,
        fold, folds, posture, sharesScreen, hasCoverScreen,
    ) {
        val measuredWidth = if (widthPx > 0 && density > 0f) (widthPx / density).roundToInt() else 0
        val measuredHeight = if (heightPx > 0 && density > 0f) (heightPx / density).roundToInt() else 0
        WindowLayout(
            widthDp = measuredWidth.takeIf { it > 0 } ?: fallbackWidth,
            heightDp = measuredHeight.takeIf { it > 0 } ?: fallbackHeight,
            fold = fold,
            posture = posture,
            sharesScreen = sharesScreen,
            hasCoverScreen = hasCoverScreen,
            // A root that only knows one fold still tells the layouts about it.
            folds = folds.ifEmpty { listOfNotNull(fold) },
            measuredWidthDp = if (measuredWidth > 0) widthPx / density else 0f,
        )
    }
    CompositionLocalProvider(LocalWindowLayout provides layout, content = content)
}
