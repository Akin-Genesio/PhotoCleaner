// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest

class VaultFileStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun store() = VaultFileStore(folder.newFolder("vault"))

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun `a copy is kept under its uuid with the hash of what was read`() = runBlocking {
        val store = store()
        val bytes = ByteArray(300_000) { (it % 251).toByte() }

        val hash = store.copyIn(bytes.inputStream(), "abc")

        assertEquals(sha(bytes), hash)
        assertArrayEquals(bytes, store.file("abc").readBytes())
        assertEquals(listOf("abc"), store.file("abc").parentFile!!.list()!!.toList()) // no temporary file left
    }

    @Test
    fun `a stream that fails halfway leaves nothing and gives no hash`() = runBlocking {
        val store = store()
        val broken = object : InputStream() {
            var served = 0
            override fun read(): Int = error("unused")
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (served > 0) throw java.io.IOException("disk gone")
                served++
                return 10.also { b.fill(1, off, off + 10) }
            }
        }

        assertNull(store.copyIn(broken, "abc"))
        assertFalse(store.file("abc").exists())
        assertEquals(0, store.file("abc").parentFile!!.list()!!.size)
    }

    @Test
    fun `copyTo hands the bytes back and delete removes the file`() = runBlocking {
        val store = store()
        store.copyIn("hello".toByteArray().inputStream(), "x")

        val out = ByteArrayOutputStream()
        store.copyTo("x", out)
        assertEquals("hello", out.toString())

        store.delete("x")
        assertFalse(store.file("x").exists())
        assertNotNull(store.file("x"))
    }

    @Test
    fun `the hash of a stream is the one a copy of it reports`() = runBlocking {
        val store = store()
        val bytes = ByteArray(200_000) { (it % 199).toByte() }

        assertEquals(sha(bytes), store.sha256(bytes.inputStream()))
        assertEquals(store.sha256(bytes.inputStream()), store.copyIn(bytes.inputStream(), "x"))
    }
}
