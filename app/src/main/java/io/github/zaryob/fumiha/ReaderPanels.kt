package io.github.zaryob.fumiha

/** The splits that stand a second book beside the book being read. */
internal val COMPARISON_SPLITS = listOf("doc", "other")

/**
 * Whether the notebook already stands in the third panel beside an open comparison, so an action
 * that would open the notebook has nothing to open and must leave the comparison where it is.
 *
 * Only a window folding in three shows this layout (`threePanels`); on a flat or one-hinge window
 * the notebook is never already in view beside a comparison, and today's behaviour stands.
 */
internal fun notebookStaysBesideComparison(split: String, threePanels: Boolean): Boolean =
    threePanels && split in COMPARISON_SPLITS
