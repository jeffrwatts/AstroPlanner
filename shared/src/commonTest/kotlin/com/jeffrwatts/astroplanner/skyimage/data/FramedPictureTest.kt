package com.jeffrwatts.astroplanner.skyimage.data

import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FramedPictureTest {
    private val m51 = EquatorialPosition(13.497975, 47.1951667)

    /** The example of AstroPlannerBackend `specs/sky-images.md`: the backend writes pictures at these paths. */
    @Test
    fun pathsMatchTheBackendSpec() {
        assertEquals("dss2color/hero/24arcmin/202.4696_47.1952.jpg", framedPicturePath(m51, 24, FramedPicture.HERO))
        assertEquals("dss2color/thumb/24arcmin/202.4696_47.1952.jpg", framedPicturePath(m51, 24, FramedPicture.THUMB))
    }

    @Test
    fun anObjectWithoutAFrameHasNoPicture() {
        assertNull(framedPictureUrl(m51, null, FramedPicture.THUMB))
        assertEquals(
            "https://storage.googleapis.com/astroplanner-sky-images/dss2color/thumb/24arcmin/202.4696_47.1952.jpg",
            framedPictureUrl(m51, 24, FramedPicture.THUMB),
        )
    }

    @Test
    fun theOwnersPhotoWinsOverTheSurveyPicture() {
        val withFrame = DeepSkyObject("m51", "Whirlpool Galaxy", 13.497975, 47.1951667, ObjectType.GALAXY, "Spiral Galaxy", null, frameArcmin = 24)
        val photographed = withFrame.copy(id = "m42")
        val saved = withFrame.copy(id = "custom-ugc1810", frameArcmin = null)
        val photos = mapOf("m42" to "https://photos.test/m42", "jupiter" to "https://photos.test/jupiter")

        val thumbnails = thumbnailsWithSurveyPictures(listOf(withFrame, photographed, saved), photos)

        assertEquals("https://storage.googleapis.com/astroplanner-sky-images/dss2color/thumb/24arcmin/202.4696_47.1952.jpg", thumbnails["m51"])
        assertEquals("https://photos.test/m42", thumbnails["m42"])
        assertEquals("https://photos.test/jupiter", thumbnails["jupiter"], "photos of the Moon and planets are kept")
        assertNull(thumbnails["custom-ugc1810"], "a saved lookup has no frame, so it keeps its drawn picture")
    }

    @Test
    fun photometryTargetsKeepTheirDrawnPicture() {
        val field = DeepSkyObject("sa98", "SA 98", 6.8666667, -0.33, ObjectType.STANDARD_FIELD, "Landolt standard field", null, frameArcmin = 30)
        val variable = field.copy(id = "mpuma", type = ObjectType.VARIABLE_STAR)

        assertEquals(emptyMap(), thumbnailsWithSurveyPictures(listOf(field, variable), emptyMap()))
    }
}
