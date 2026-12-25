package com.jeffrwatts.astroplanner.photometry.model

import com.jeffrwatts.astroplanner.deepsky.model.ObjectType

/** What kind of target it is, in words: "δ Scuti variable", "Landolt standard field". */
val PhotometryTarget.typeLabel: String
    get() = when (kind) {
        PhotometryKind.STANDARD_FIELD -> "Landolt standard field"
        PhotometryKind.VARIABLE -> variableTypeLabel(variableType)
    }

/** VSX's type codes in words, for the common ones; others as "Variable star (CODE)". */
internal fun variableTypeLabel(code: String?): String {
    val type = code?.trim().orEmpty()
    return when {
        type.isEmpty() -> "Variable star"
        type.startsWith("HADS") -> "High-amplitude δ Scuti variable"
        type.startsWith("DSCT") -> "δ Scuti variable"
        type.startsWith("SXPHE") -> "SX Phoenicis variable"
        type.startsWith("RRAB") || type.startsWith("RRC") || type.startsWith("RR") -> "RR Lyrae variable"
        type.startsWith("EW") -> "W Ursae Majoris eclipsing binary"
        type.startsWith("EA") -> "Algol eclipsing binary"
        type.startsWith("EB") -> "β Lyrae eclipsing binary"
        else -> "Variable star ($type)"
    }
}

/** The object type a target is shown as elsewhere in the app: in My list, details and pictures. */
val PhotometryKind.objectType: ObjectType
    get() = when (this) {
        PhotometryKind.VARIABLE -> ObjectType.VARIABLE_STAR
        PhotometryKind.STANDARD_FIELD -> ObjectType.STANDARD_FIELD
    }
