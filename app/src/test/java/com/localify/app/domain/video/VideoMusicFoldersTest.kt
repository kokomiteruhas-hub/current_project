package com.localify.app.domain.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoMusicFoldersTest {
    @Test fun folderNamesContainingMusic() {
        for (p in listOf("music/", "music 1/", "music b/", "My Music/", "movies/music/klip/", "download/music 2/", "MUSIC/")) {
            assertTrue(p, VideoMusicFolders.isMusicFolder(p))
        }
    }

    @Test fun subfolderOfMusicFolder_isIncluded() {
        assertTrue(VideoMusicFolders.isMusicFolder("music/rock/live/"))
    }

    @Test fun otherFolders_areNot() {
        for (p in listOf("movies/trip/", "download/", "musik/", "muzik/")) assertFalse(p, VideoMusicFolders.isMusicFolder(p))
    }

    @Test fun nullOrEmpty_isNot() {
        assertFalse(VideoMusicFolders.isMusicFolder(null))
        assertFalse(VideoMusicFolders.isMusicFolder(""))
    }
}
