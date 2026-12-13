package com.lloyd.wellspring.data

/**
 * Represents either a bundled local translation or an api.bible translation.
 */
data class BibleTranslation(
    val localVersion: BibleVersion?,
    val apiBibleId: String?,
    val displayName: String,
    val abbreviation: String
) {
    val isApiTranslation: Boolean
        get() = apiBibleId != null

    companion object {
        val WEB = BibleTranslation(
            localVersion = BibleVersion.WEB,
            apiBibleId = null,
            displayName = BibleVersion.WEB.displayName,
            abbreviation = BibleVersion.WEB.name
        )

        val ASV = BibleTranslation(
            localVersion = BibleVersion.ASV,
            apiBibleId = null,
            displayName = BibleVersion.ASV.displayName,
            abbreviation = BibleVersion.ASV.name
        )

        val localTranslations = listOf(WEB, ASV)
    }
}
