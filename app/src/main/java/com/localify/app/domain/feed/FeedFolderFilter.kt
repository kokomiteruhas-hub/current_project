package com.localify.app.domain.feed

import com.localify.app.domain.home.FeaturedFolderRules

/** Aturan folder untuk indeks feed: hasil [FeaturedFolderRules.isVideoAllowed] dihitung sekali per folder berbeda (memo), bukan per video. */
object FeedFolderFilter {
    fun videos(list: List<FeedVideoCandidate>, blocked: Set<String>): List<FeedVideoCandidate> {
        if (blocked.isEmpty()) return list
        val memo = HashMap<String, Boolean>()
        return list.filter { c -> memo.getOrPut(c.volumeName + "|" + c.relativePath) { FeaturedFolderRules.isVideoAllowed(blocked, c.volumeName, c.relativePath) } }
    }
}
