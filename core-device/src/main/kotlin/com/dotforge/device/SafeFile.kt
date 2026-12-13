package com.dotforge.device

import java.io.File
import java.io.FileOutputStream

/**
 * Saves that survive a crash or power loss mid-write, and loads that never let a damaged file be overwritten.
 *
 * [write] puts the text in a temp file beside the real one, syncs it to disk, then renames it over the real one,
 * so the real file is always either the old version or the new one, never half of each.
 * [read] parses the file; if it can't, it keeps a copy as `<name>.corrupt` before returning null, so the store's
 * next save (of its fresh defaults) doesn't destroy what the user had.
 */
object SafeFile {
    const val CORRUPT_SUFFIX = ".corrupt"
    private const val TMP_SUFFIX = ".tmp"

    fun write(file: File, text: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + TMP_SUFFIX)
        try {
            FileOutputStream(tmp).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }
            if (!tmp.renameTo(file)) {
                // some file systems won't rename over an existing file
                file.delete()
                if (!tmp.renameTo(file)) throw java.io.IOException("Couldn't replace ${file.name}")
            }
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    /** The parsed file, or null when it's missing or can't be parsed (a damaged file is kept as `.corrupt`). */
    fun <T> read(file: File, parse: (String) -> T): T? {
        if (!file.exists()) return null
        val text = runCatching { file.readText() }.getOrNull()
        val parsed = text?.let { runCatching { parse(it) }.getOrNull() }
        if (parsed == null) quarantine(file)
        return parsed
    }

    /** Copies a damaged file aside (the newest damaged copy wins) so it can be recovered by hand or by Backup. */
    fun quarantine(file: File) {
        runCatching { file.copyTo(File(file.parentFile, file.name + CORRUPT_SUFFIX), overwrite = true) }
    }
}
