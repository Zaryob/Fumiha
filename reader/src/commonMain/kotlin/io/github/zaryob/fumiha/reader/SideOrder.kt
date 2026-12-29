package io.github.zaryob.fumiha.reader

/**
 * Whether the side page stands before the book. A phone has no row to swap the two any more, so a
 * phone reads the flag it saved in the past as false; a tablet keeps the order it was left in.
 */
internal fun sidesSwapped(phone: Boolean, saved: Boolean): Boolean = !phone && saved
