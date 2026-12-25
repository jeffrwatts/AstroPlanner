package com.jeffrwatts.astroplanner.mylist

import com.jeffrwatts.astroplanner.mylist.data.MyListSave

/**
 * The names to try, in order, when an object is first saved: its name, then the name with its
 * designation, then its catalog id. Names on My list are unique, so a later one is used only if
 * the user has already given an earlier one to another item.
 */
internal fun myListNames(name: String, designation: String?, objectId: String): List<String> =
    listOfNotNull(name, designation?.let { "$name ($it)" }, objectId).distinct()

/** Calls [save] with each of [names] until one is not taken; the result of the last call. */
internal suspend fun saveUnderAFreeName(names: List<String>, save: suspend (String) -> MyListSave): MyListSave {
    var result: MyListSave = MyListSave.NameEmpty
    for (name in names) {
        result = save(name)
        if (result != MyListSave.NameTaken) break
    }
    return result
}
