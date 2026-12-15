package com.localify.app.domain.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StoragePathsTest {
    @Test fun primary() = assertEquals("/storage/emulated/0/Music/a b.mp3", StoragePaths.fromDocumentId("primary:Music/a b.mp3"))
    @Test fun sdCard() = assertEquals("/storage/1A2B-3C4D/Movies/v.mp4", StoragePaths.fromDocumentId("1A2B-3C4D:Movies/v.mp4"))
    @Test fun rejects() {
        assertNull(StoragePaths.fromDocumentId(null)); assertNull(StoragePaths.fromDocumentId("nocolon")); assertNull(StoragePaths.fromDocumentId("primary:"))
        assertNull(StoragePaths.fromDocumentId("primary:../x")); assertNull(StoragePaths.fromDocumentId("raw:/sdcard/a")); assertNull(StoragePaths.fromDocumentId("msf:12"))
    }
}
