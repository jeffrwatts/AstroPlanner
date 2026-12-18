package com.jeffrwatts.astroplanner.image.data

import com.jeffrwatts.astroplanner.image.data.network.NetworkImage
import com.jeffrwatts.astroplanner.image.data.network.NetworkThumbnailCrop
import kotlin.test.Test
import kotlin.test.assertEquals

class ChoosePhotosTest {
    @Test
    fun wholeObjectPhotoBeatsRegionAndSharedPhotosFillGaps() {
        val chosen = choosePhotos(
            listOf(
                NetworkImage("ngc7000", region = "wall", cloudinaryId = "dso/ngc7000-wall"),
                NetworkImage("ngc7000", cloudinaryId = "dso/ngc7000", thumbnailCrops = listOf(NetworkThumbnailCrop("ic5070"))),
                NetworkImage("ic1396", region = "trunk", cloudinaryId = "dso/ic1396-trunk"),
                NetworkImage("ic5070", region = "head", cloudinaryId = "dso/ic5070-head"),
            ),
        )
        assertEquals(
            mapOf("ngc7000" to "dso/ngc7000", "ic1396" to "dso/ic1396-trunk", "ic5070" to "dso/ic5070-head"),
            chosen,
            "an object's own photo, even of a region, beats appearing in another's",
        )
    }

    @Test
    fun objectWithoutAPhotoUsesTheOneItAppearsIn() {
        val chosen = choosePhotos(listOf(NetworkImage("ngc7000", cloudinaryId = "dso/ngc7000", thumbnailCrops = listOf(NetworkThumbnailCrop("ic5070")))))
        assertEquals("dso/ngc7000", chosen["ic5070"])
    }

    @Test
    fun photoUrlAsksForA1080PixelJpeg() {
        assertEquals("https://res.cloudinary.com/jeffrwatts/image/upload/w_1080,q_auto,f_jpg/dso/m42", photoUrl("dso/m42"))
    }
}
