package com.lloyd.wellspring.data

/**
 * Enumeration of supported Bible translations in the application.
 *
 * @property displayName The human-readable name of the translation.
 */
enum class BibleVersion(val displayName: String) {
    /** World English Bible (WEB) - A modern English update of the American Standard Version. */
    WEB("World English Bible"),
    
    /** American Standard Version (ASV) - A 1901 revision of the King James Version. */
    ASV("American Standard Version")
}
