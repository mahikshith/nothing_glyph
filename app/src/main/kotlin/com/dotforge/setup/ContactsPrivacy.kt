package com.dotforge.setup

/**
 * What DotForge says before Android's Contacts dialog, everywhere Contacts is asked (First run's Calls card, the
 * Contacts sheet, the inline asks on the Calls, Spam and rule pages).
 *
 * Kept to a title and one line on purpose (people skip long notes). Every word has to stay true of the code:
 * - Contacts are read through ContactsContract on the phone (notify/ContactLookup, calls/CallerLookup). DotForge
 *   keeps what it needs in its own files: people picked for caller glyphs (calls.json), rules (rules.json) and
 *   blocked callers' name and number (history.json). No code path sends a contact or number off the phone.
 * - DotForge has no server and no account. Its network use is downloading public files (the spam number list,
 *   ringtones, toys) and DF Weather's forecast, which sends a rough location or the typed place to Open-Meteo.
 *   None of these carry contacts or calls. That's why the note says DotForge never *sends* them, not that they
 *   never leave the phone: Android's own backup, if it's on, includes calls.json and rules.json, and so does a
 *   .dotforge export the user makes.
 * - Contacts are used for spam checks, the caller's name on the Glyph, contact ringtones and the user's rules.
 */
object ContactsPrivacy {
    const val TITLE = "DotForge never sends your contacts"

    /** The one line under the title: what they're for, and that there's nowhere for them to go. */
    const val LINE = "Used for spam, caller names, ringtones and your rules. No account, no server."

    /** One sentence for small spaces (an inline ask under a page's own reason). */
    const val SHORT = "DotForge never sends your contacts anywhere."
}
