package com.jeffrwatts.astroplanner.mylist

import com.jeffrwatts.astroplanner.mylist.data.MyListSave

/** Why a My list name was refused, for the screen to say. */
enum class NameProblem {
    /** Another item already has this name (case ignored). */
    TAKEN,

    /** The name is empty. */
    EMPTY,
}

/** The problem a save reports, or null when it saved. */
internal fun MyListSave.problem(): NameProblem? = when (this) {
    is MyListSave.Saved -> null
    MyListSave.NameTaken -> NameProblem.TAKEN
    MyListSave.NameEmpty -> NameProblem.EMPTY
}
