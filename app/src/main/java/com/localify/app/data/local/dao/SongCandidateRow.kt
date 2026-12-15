package com.localify.app.data.local.dao

/** Lagu ringkas untuk pencocokan video, dengan kunci kanonik (atau id) sebagai [key]. */
data class SongCandidateRow(val id: String, val key: String, val title: String, val artistName: String?, val durationMs: Long)
