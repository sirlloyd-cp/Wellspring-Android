package com.lloyd.wellspring.data

/**
 * Represents a Bible verse associated with a specific topic.
 *
 * @property id Unique identifier for the verse in the database.
 * @property topic The thematic category assigned to this verse (e.g., "Peace", "Hope").
 * @property reference The citation (e.g., "John 3:16").
 * @property verseText The actual content of the verse.
 */
data class Verse(
    val id: Int?,
    val topic: String?,
    val reference: String?,
    val verseText: String?,
)
