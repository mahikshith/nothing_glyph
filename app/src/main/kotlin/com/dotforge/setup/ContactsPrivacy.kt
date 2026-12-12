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
    const val TITLE = "Your contacts never leave your phone"

    val POINTS = listOf(
        "DotForge reads your contacts on this phone and never uploads them.",
        "There's no DotForge account or server to send them to.",
        "They're only used to spot spam and to follow your rules.",
    )

    /** The honest footnote: when DotForge does go online, and what it never sends. */
    const val DOWNLOADS = "DotForge goes online only to download things like the spam number list, ringtones and the weather. Your contacts are never sent."

    /** One sentence for small spaces (an inline ask under a page's own reason). */
    const val SHORT = "Your contacts never leave this phone. They're only used for spam and your rules."
}
