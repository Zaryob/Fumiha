package io.github.zaryob.fumiha.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import io.github.zaryob.fumiha.core.ui.BackPlace
import io.github.zaryob.fumiha.core.ui.BackStage
import io.github.zaryob.fumiha.core.ui.LocalBackSwipe
import io.github.zaryob.fumiha.core.ui.LocalCloth
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.isOpenedPhone
import io.github.zaryob.fumiha.state.BackLayer
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.backLayer

/**
 * The state the screen under a Back gesture is drawn from, null everywhere else. What is handed to
 * the library as a finished drawing with a state of its own, the notebooks' pane, draws this instead.
 */
val LocalStateBeneath = staticCompositionLocalOf<UiState?> { null }

/** How the library is laid out, as far as it decides what is a page of its own. */
internal data class BackLayout(
    val phone: Boolean,
    /** A phone opened out, where a shelf stands beside the library and not over it. */
    val opened: Boolean = false,
    /** The pages of settings are opened from their list one over the other, not beside it. */
    val stacked: Boolean = phone && !opened,
)

/** The sheets that are pages over the library on a phone; "home" is a tab of its bar. */
private val pageSheets = setOf("book", "sort", "filter", "authors")

/** The screen shown now, or null for one the library does not draw. */
internal fun UiState.backPlace(layout: BackLayout): BackPlace? {
    val live = catalog != null
    val phone = layout.phone
    return when (val screen = s("screen")) {
        "reader", "zones", "qbset" -> null
        "library" -> when {
            phone && s("sheet") in pageSheets -> BackPlace("sheet/${s("sheet")}")
            phone && s("sheet") == "home" -> BackPlace("more", page = false)
            phone && !layout.opened && inPart() -> BackPlace("part/${s("lib.source")}/${s("lib.dir")}/${i("lib.shelf", -1)}")
            else -> BackPlace("library", page = false)
        }
        "search" -> BackPlace(screen, page = !phone)
        "notes" -> when {
            // An open notebook closes into its cover.
            live && !b("notes.browse") -> BackPlace("notebook", page = false, apart = true)
            live && s("notes.view") in setOf("new", "cover", "bin") -> BackPlace("notes/${s("notes.view")}")
            else -> BackPlace("notes", page = false)
        }
        "settings" -> BackPlace(if (live && layout.stacked) "settings/${s("set.page")}" else screen)
        "profile" -> BackPlace(if (live && phone && b("profile.edit")) "profile/edit" else screen)
        else -> BackPlace(screen)
    }
}

/**
 * What the screen will be drawn from once Back is done, or null where Back leads to no other screen
 * the library can draw. Nothing is changed by asking.
 */
internal fun UiState.beneath(layout: BackLayout): UiState? {
    val here = backPlace(layout)?.takeIf { !it.apart } ?: return null
    var next = reduce("back")
    // A phone has no list of shelves or folders: out of the last one it shows all the books at once.
    if (layout.phone && next.s("screen") == "library" && next.s("lib.source") in setOf("shelves", "folders") && !next.inPart()) {
        next = next.reduce("set:lib.source:all")
    }
    val there = next.backPlace(layout) ?: return null
    return next.takeIf { !there.apart && there != here }
}

/** The same for the book that is open, where nothing lies over its page: null where Back asks something first, or leads to a screen that is not the library's. */
internal fun UiState.beneathBook(layout: BackLayout): UiState? {
    if (bookSpot().book == null || backLayer() != BackLayer.Book) return null
    return reduce("back").takeIf { next -> next.backPlace(layout)?.apart == false }
}

@Composable
internal fun backLayout(): BackLayout {
    val window = LocalWindowLayout.current
    val phone = phoneLibrary()
    return BackLayout(phone, opened = window.isOpenedPhone, stacked = phone && !window.isOpenedPhone && window.widthDp < 600)
}

/** The library's [screen] drawn from [state], over the one Back leads to while a finger looks for it. */
@Composable
internal fun LibraryBackStage(state: UiState, modifier: Modifier, screen: @Composable (UiState) -> Unit) {
    val layout = backLayout()
    val under = remember(state, layout) { lazy(LazyThreadSafetyMode.NONE) { state.beneath(layout) } }
    BackStage(
        place = state.backPlace(layout) ?: BackPlace("elsewhere", page = false, apart = true),
        under = { under.value?.backPlace(layout) },
        swipe = LocalBackSwipe.current,
        modifier = modifier,
        beneath = {
            under.value?.let { next ->
                CompositionLocalProvider(LocalStateBeneath provides next, LocalCloth provides libraryCloth(next)) { screen(next) }
            }
        },
    ) { screen(state) }
}
