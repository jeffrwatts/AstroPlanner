package com.jeffrwatts.astroplanner.android.image

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import coil3.annotation.ExperimentalCoilApi
import coil3.network.CacheStrategy
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.request.Options
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

@OptIn(ExperimentalCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SuccessOnlyCacheStrategyTest {
    private val strategy = SuccessOnlyCacheStrategy()
    private val request = NetworkRequest("https://storage.googleapis.com/astroplanner-sky-images/dss2color/5deg/347.2133_17.2156.jpg")
    private val options = Options(ApplicationProvider.getApplicationContext())
    private val ok = NetworkResponse(code = 200)
    private val notFound = NetworkResponse(code = 404)

    @Test
    fun coilsDefaultStoresA404WhichIsTheBug() = runBlocking {
        assertNotEquals(CacheStrategy.WriteResult.DISABLED, CacheStrategy.DEFAULT.write(null, request, notFound, options))
    }

    @Test
    fun aStored404IsIgnoredAndFetchedAgain() = runBlocking {
        val read = strategy.read(notFound, request, options)
        assertSame(request, read.request)
        assertNull(read.response)
    }

    @Test
    fun aStoredImageIsUsed() = runBlocking {
        assertSame(ok, strategy.read(ok, request, options).response)
    }

    @Test
    fun a404IsNotStored() = runBlocking {
        assertEquals(CacheStrategy.WriteResult.DISABLED, strategy.write(null, request, notFound, options))
    }

    @Test
    fun anImageIsStored() = runBlocking {
        assertSame(ok, strategy.write(null, request, ok, options).response)
    }
}
