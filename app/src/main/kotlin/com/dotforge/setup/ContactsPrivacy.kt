package com.dotforge.setup

/**
 * What DotForge says before Android's Contacts dialog, everywhere Contacts is asked (First run's Calls card, the
 * Contacts sheet, the inline asks on the Calls, Spam and rule pages).
 *
 * Kept to a title and one line on purpose (people skip long notes). Every word has to stay true of the code:
 * - Contacts are read through ContactsContract on the phone only (notify/ContactLookup, calls/CallerLookup) and are
 *   never written to a file, a log or a network request.
 * - DotForge has no server and no account. Its only network use is downloading public files on request or on a
 *   schedule the user switched on (the spam number list, ringtones, toys, DF Weather's forecast): plain GETs that
 *   carry nothing about the user's contacts or calls.
 * - Spam checks and rules run on the phone and keep working offline; the spam number list is a cached download.
 */
object ContactsPrivacy {
    const val TITLE = "Contacts stay on your phone"

    /** The one line under the title: what they're for, and that there's nowhere for them to go. */
    const val LINE = "Only for spam and your rules. No account, no server."

    /** One sentence for small spaces (an inline ask under a page's own reason). */
    const val SHORT = "Contacts stay on this phone, only for spam and your rules."
}
