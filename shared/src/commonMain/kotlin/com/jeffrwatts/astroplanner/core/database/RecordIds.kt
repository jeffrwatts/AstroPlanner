package com.jeffrwatts.astroplanner.core.database

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * A new id for a user record (a site, an equipment setup): a random UUID, so records made on
 * different devices never share an id and can be merged by id (ADR 0039).
 */
@OptIn(ExperimentalUuidApi::class)
internal fun newRecordId(): String = Uuid.random().toString()
