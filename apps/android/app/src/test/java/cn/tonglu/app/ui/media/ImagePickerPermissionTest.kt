package cn.tonglu.app.ui.media

import android.Manifest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImagePickerPermissionTest {
    @Test fun android14RequestsFullAndPartialPhotoAccessTogether() {
        assertArrayEquals(arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED),
            galleryPermissions(34))
    }

    @Test fun android13RequestsOnlyImageMediaAccess() {
        assertArrayEquals(arrayOf(Manifest.permission.READ_MEDIA_IMAGES), galleryPermissions(33))
    }

    @Test fun onlyPartialAccessStillOpensTheAndroid14Gallery() {
        assertTrue(hasGalleryPermission(34) { it == Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED })
    }

    @Test fun olderAndroidUsesItsStorageReadPermissionForGallery() {
        assertArrayEquals(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), galleryPermissions(32))
    }
}
