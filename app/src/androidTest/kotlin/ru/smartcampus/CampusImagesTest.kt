package ru.smartcampus

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import ru.smartcampus.ui.CampusImage
import ru.smartcampus.ui.CampusImages

@RunWith(AndroidJUnit4::class)
class CampusImagesTest {
    @Test fun concurrentRequestsShareTheEntranceButKeepFullSizePreviewsSeparate() = runBlocking {
        val images = CampusImages()
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val entrance = CampusImage(0)
        val card = async { images.load(assets, entrance) }
        val facade = async { images.load(assets, entrance) }
        val result = checkNotNull(card.await())
        assertEquals(860, result.width)
        assertSame(result, facade.await())
        val preview = checkNotNull(images.load(assets, CampusImage(0, 1720)))
        assertEquals(1720, preview.width)
        assertNotSame(result, preview)
        assertSame(result, images[entrance])
        assertNull(images.load(assets, CampusImage(99)))
        assertNull(images[CampusImage(99)])
    }
}
