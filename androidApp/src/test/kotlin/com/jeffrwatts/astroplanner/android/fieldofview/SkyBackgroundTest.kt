package com.jeffrwatts.astroplanner.android.fieldofview

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The Android side of the background measurement: reading pixels from a software bitmap.
 * Robolectric does not model hardware bitmaps (they draw like software ones), so the failure of
 * reading a hardware bitmap is avoided by construction in [SkyBackground.measure] (software
 * copy requested) and is not reproduced here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SkyBackgroundTest {

    @Test
    fun uniformGreyBitmapMeasuresThatGrey() {
        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(40, 40, 40))

        val level = assertNotNull(SkyBackground.level(bitmap))

        assertEquals(40.0, level, absoluteTolerance = 2.0)
    }

    @Test
    fun brightStarsDoNotMoveTheBackground() {
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(60, 60, 60))
        for (i in 0 until 8) bitmap.setPixel(i, i, Color.WHITE)

        val level = assertNotNull(SkyBackground.level(bitmap))

        assertEquals(60.0, level, absoluteTolerance = 2.0)
    }
}
