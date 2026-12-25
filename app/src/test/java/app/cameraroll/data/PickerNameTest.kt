package app.cameraroll.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PickerNameTest {
    @Test
    fun readsTheIdOfAPickerUri() {
        assertEquals(
            75L,
            PickerName.mediaStoreId("content://media/picker/0/com.android.providers.media.photopicker/media/75"),
        )
    }

    @Test
    fun ignoresOtherUris() {
        assertNull(PickerName.mediaStoreId("content://media/external/images/media/75"))
        assertNull(PickerName.mediaStoreId("content://com.android.providers.downloads.documents/document/12"))
        assertNull(PickerName.mediaStoreId("content://media/picker/0/com.android.providers.media.photopicker/media/abc"))
    }

    @Test
    fun usesTheStoreNameForTheSameFile() {
        assertEquals("IMG_20261225_200500.jpg", PickerName.choose("75.jpg", 1234L, "IMG_20261225_200500.jpg", 1234L))
    }

    @Test
    fun keepsThePickerNameWhenTheFileDiffers() {
        assertEquals("75.jpg", PickerName.choose("75.jpg", 1234L, "IMG_other.jpg", 999L))
        assertEquals("75.jpg", PickerName.choose("75.jpg", null, "IMG_other.jpg", 999L))
        assertEquals("75.jpg", PickerName.choose("75.jpg", 1234L, null, null))
    }
}
