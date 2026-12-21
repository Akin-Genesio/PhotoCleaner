// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/**
 * The vault's files, in a folder only the app can read. A file is named by its uuid, so the disk says nothing about
 * what is inside. A copy is written to a temporary name, read back and compared byte for byte (by SHA-256) with what was
 * read from the original, and only then given its final name.
 */
class VaultFileStore(private val folder: File) {

    fun file(uuid: String): File = File(folder, uuid)

    /**
     * Copies [input] into the file called [uuid]. Returns the SHA-256 of the bytes, or null when the copy does not
     * read back the same (nothing is left behind then).
     */
    suspend fun copyIn(input: InputStream, uuid: String): String? = withContext(Dispatchers.IO) {
        folder.mkdirs()
        val temp = File(folder, "$uuid.tmp")
        try {
            val written = MessageDigest.getInstance("SHA-256")
            temp.outputStream().use { out -> input.use { stream -> copy(stream, out, written) } }
            val expected = hex(written.digest())
            if (sha256(temp) == expected && temp.renameTo(file(uuid))) expected else null
        } catch (e: Exception) {
            null
        } finally {
            temp.delete()
        }
    }

    /** Writes the file called [uuid] to [out]. */
    suspend fun copyTo(uuid: String, out: OutputStream) = withContext(Dispatchers.IO) {
        file(uuid).inputStream().use { it.copyTo(out) }
    }

    suspend fun delete(uuid: String) = withContext(Dispatchers.IO) {
        file(uuid).delete()
        File(folder, "$uuid.tmp").delete()
    }

    suspend fun sha256(file: File): String = file.inputStream().use { sha256(it) }

    /** The SHA-256 of everything [input] gives, in hexadecimal; reads it through and closes nothing. */
    suspend fun sha256(input: InputStream): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        copy(input, null, digest)
        hex(digest.digest())
    }

    /** Reads the stream through, feeding [digest] and [out] when there is one. */
    private fun copy(input: InputStream, out: OutputStream?, digest: MessageDigest) {
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
            out?.write(buffer, 0, n)
        }
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
}
