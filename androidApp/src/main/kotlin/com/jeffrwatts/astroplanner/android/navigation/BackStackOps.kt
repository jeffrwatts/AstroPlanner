package com.jeffrwatts.astroplanner.android.navigation

import androidx.navigation3.runtime.NavKey

/**
 * Pops the top key only while another remains below it, so a tab's stack never loses its root.
 * A second Back before the first recomposes (a double tap) is then a no-op instead of leaving
 * the display with no entries. Returns whether a key was popped.
 */
internal fun MutableList<NavKey>.popOrKeepRoot(): Boolean {
    if (size <= 1) return false
    removeAt(lastIndex)
    return true
}

/** Pops back to the first screen of the stack. */
internal fun MutableList<NavKey>.popToRoot() {
    repeat(size - 1) { removeAt(lastIndex) }
}

/** Restores the invariant that a stack holds at least its [root], e.g. for state saved while empty. */
internal fun MutableList<NavKey>.ensureRoot(root: NavKey) {
    if (isEmpty()) add(root)
}
