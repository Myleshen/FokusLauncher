package com.lu4p.fokuslauncher.data.model

import java.time.Instant

/** One unread Miniflux entry, ready for the feed page. */
data class FeedEntry(
    val id: Long,
    val title: String,
    val url: String,
    val feedTitle: String,
    val publishedAt: Instant,
    val snippet: String,
)

/** One page of unread entries plus the total unread count on the server. */
data class FeedBatch(
    val total: Int,
    val entries: List<FeedEntry>,
)
