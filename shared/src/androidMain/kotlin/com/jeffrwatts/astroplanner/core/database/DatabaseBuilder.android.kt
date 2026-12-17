package com.jeffrwatts.astroplanner.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase

internal fun databaseBuilder(context: Context): RoomDatabase.Builder<AstroPlannerDatabase> {
    val appContext = context.applicationContext
    return Room.databaseBuilder<AstroPlannerDatabase>(
        context = appContext,
        name = appContext.getDatabasePath(DATABASE_NAME).absolutePath,
    )
}
