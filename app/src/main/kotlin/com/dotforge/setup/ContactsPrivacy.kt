package com.dotforge.setup

/**
 * What DotForge says before Android's Contacts dialog, everywhere Contacts is asked (First run's Calls card, the
 * Contacts sheet, the inline asks on the Calls, Spam and rule pages).
 *
 * Every line has to stay true of the code:
 * - Contacts are read through ContactsContract on the phone only (notify/ContactLookup, calls/CallerLookup) and are
 *   never written to a file, a log or a network request.
 * - DotForge has no server and no account. Its only network use is downloading public files on request or on a
 *   schedule the user switched on (the spam number list, ringtones, toys, DF Weather's forecast): plain GETs that
 *   carry nothing about the user's contacts or calls.
 * - Spam checks and rules run on the phone and keep working offline; the spam number list is a cached download.
 */
object ContactsPrivacy {
    const val TITLE = "Your contacts stay on this phone"

    val POINTS = listOf(
        "DotForge runs entirely on your phone and works without internet.",
        "There's no DotForge server or account, so nothing is uploaded.",
        "Contacts are only used to spot spam and to follow your rules.",
    )

    /** The honest footnote: the one time DotForge goes online, and what it never sends. */
    const val DOWNLOADS = "DotForge only goes online to download things like the spam number list or ringtones, and never sends your contacts."

    /** One sentence for small spaces (an inline ask under a page's own reason). */
    const val SHORT = "Read on this phone only, never uploaded. DotForge works offline and has no server."
}
