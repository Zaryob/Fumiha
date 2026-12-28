package io.github.zaryob.fumiha.state

/** How two pages stand on an upright phone, as it was chosen: [SPLIT_IN_TABS], [SPLIT_STACKED], or nothing yet. */
const val SPLIT_FORM = "r.splitForm"

/** Each page takes the whole screen, and two tabs at the foot go from one to the other. */
const val SPLIT_IN_TABS = "tabs"

/** The two pages share the screen, one above the other. */
const val SPLIT_STACKED = "stack"

/** Which of the book and its notebook is in view behind their tabs: "book", or the notebook. */
private const val SPLIT_TAB = "r.splitTab"

/** The reader has laid the book and its notebook out behind tabs. Only the reader knows how large its window is. */
private const val SPLIT_TABBED = "r.splitTabbed"

/**
 * Whether two pages of an upright phone stand behind tabs. Until it is chosen they do, but on e-ink
 * ([eInk]) they stand one above the other: there a change of the whole page is slow to draw.
 */
fun UiState.splitInTabs(eInk: Boolean): Boolean = when (s(SPLIT_FORM)) {
    SPLIT_IN_TABS -> true
    SPLIT_STACKED -> false
    else -> !eInk
}

/** Of the book and its notebook the notebook's tab is the chosen one; a notebook just opened is. */
fun UiState.notebookTabChosen(): Boolean = s(SPLIT_TAB) != "book"

/** The book and its notebook stand behind tabs now, so only one of the two is on the screen. */
fun UiState.notebookInTab(): Boolean =
    b(SPLIT_TABBED) && s("r.split").let { it == "text" || it == "ink" } && !b("r.scrap.full")

/** The notebook's tab covers the book. */
fun UiState.notebookTabInFront(): Boolean = notebookInTab() && notebookTabChosen()

/** Tells the state how the reader has laid the two out. */
fun splitTabbedAction(tabbed: Boolean): String = "splitTabbed:$tabbed"

/** Brings the notebook, or the book, to the front. */
fun splitTabAction(notebook: Boolean): String = "splitTab:${if (notebook) "side" else "book"}"

/** Forgets the chosen tab: the next notebook opens in front again. */
const val SPLIT_TAB_FORGET = "splitTab:"

/**
 * What the reader's own "notebook" button does where the notebook has a tab: opens it there, or
 * brings the one that is open to the front. Asked twice, "split:text" would close it.
 */
fun UiState.notebookTabActions(): List<String> =
    if (s("r.split") == "text") listOf(splitTabAction(notebook = true)) else listOf("split:text", "set:r.menu:false")

/** The fields a change of tab writes, by name. */
internal fun splitTabFields(tab: String): Map<String, Any?> = when (tab) {
    // What stood open over the page left behind would lie over the other one.
    "book", "side" -> mapOf(
        SPLIT_TAB to tab, "r.menu" to false, "r.panel" to null, "r.more" to null, "r.focus" to null,
        "r.sel" to null, "r.tool.mode" to null, "r.goto" to false,
    )
    else -> mapOf(SPLIT_TAB to null)
}
