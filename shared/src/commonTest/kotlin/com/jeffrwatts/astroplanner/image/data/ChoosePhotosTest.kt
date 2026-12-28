package com.jeffrwatts.astroplanner.image.data

import com.jeffrwatts.astroplanner.image.data.network.NetworkImage
import com.jeffrwatts.astroplanner.image.data.network.NetworkThumbnailCrop
import kotlin.test.Test
import kotlin.test.assertEquals

class ChoosePhotosTest {
    private val pelicanCrop = NetworkThumbnailCrop("ic5070", x = 0.8, y = 0.4, size = 0.3)

    @Test
    fun wholeObjectPhotoBeatsRegionAndOwnPhotoBeatsAShared() {
        val chosen = choosePhotos(
            listOf(
                NetworkImage("ngc7000", region = "wall", cloudinaryId = "dso/ngc7000-wall"),
                NetworkImage("ngc7000", cloudinaryId = "dso/ngc7000", thumbnailCrops = listOf(pelicanCrop)),
                NetworkImage("ic1396", region = "trunk", cloudinaryId = "dso/ic1396-trunk"),
                NetworkImage("ic5070", region = "head", cloudinaryId = "dso/ic5070-head"),
            ),
        )
        assertEquals(
            mapOf(
                "ngc7000" to ChosenPhoto("dso/ngc7000"),
                "ic1396" to ChosenPhoto("dso/ic1396-trunk"),
                "ic5070" to ChosenPhoto("dso/ic5070-head"),
            ),
            chosen,
        )
    }

    @Test
    fun objectWithoutAPhotoTakesACropOfOneItAppearsIn() {
        val chosen = choosePhotos(listOf(NetworkImage("ngc7000", cloudinaryId = "dso/ngc7000", thumbnailCrops = listOf(pelicanCrop))))
        assertEquals(ChosenPhoto("dso/ngc7000", pelicanCrop), chosen["ic5070"])
    }

    @Test
    fun cropNamingThePhotosOwnObjectReframesItsThumbnail() {
        val reframe = NetworkThumbnailCrop("m31", x = 0.5, y = 0.5, size = 0.4)
        val chosen = choosePhotos(listOf(NetworkImage("m31", cloudinaryId = "dso/m31", thumbnailCrops = listOf(reframe))))
        assertEquals(ChosenPhoto("dso/m31", reframe), chosen["m31"])
    }

    @Test
    fun urls() {
        val base = "https://res.cloudinary.com/jeffrwatts/image/upload"
        assertEquals("$base/w_1080,q_auto,f_jpg/dso/m42", photoUrl("dso/m42"))
        assertEquals("$base/c_limit,w_1080/c_fill,ar_1:1,g_center/w_240,q_auto,f_jpg/dso/m42", thumbnailUrl(ChosenPhoto("dso/m42")))
        assertEquals(
            "$base/c_crop,g_xy_center,x_0.8,y_0.4,w_0.3,ar_1:1/w_240,q_auto,f_jpg/dso/ngc7000",
            thumbnailUrl(ChosenPhoto("dso/ngc7000", pelicanCrop)),
        )
    }
}
