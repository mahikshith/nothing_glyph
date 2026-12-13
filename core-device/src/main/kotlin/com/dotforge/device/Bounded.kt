package com.dotforge.device

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/**
 * Reads a stream with a size limit, so a huge or endless file (a picked file, a backup entry that unpacks to
 * gigabytes, a server that never stops sending) fails cleanly instead of running the phone out of memory.
 */
object Bounded {
    class TooBig(limit: Long) : IOException("More than $limit bytes")

    fun bytes(input: InputStream, limit: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > limit) throw TooBig(limit)
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    fun text(input: InputStream, limit: Long): String = bytes(input, limit).decodeToString()

    /** Lists and catalogs from GitHub are small; anything past this is not what we asked for. */
    const val DOWNLOAD_TEXT = 4L * 1024 * 1024
    /** Designs, GIFs and compositions people pick from their files. */
    const val PICKED_FILE = 32L * 1024 * 1024
}
