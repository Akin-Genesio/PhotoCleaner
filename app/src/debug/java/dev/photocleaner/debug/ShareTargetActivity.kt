// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.debug

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import java.security.MessageDigest

/**
 * A debug-only share target: reads every item it is offered and logs its name, type, size and SHA-256 under the tag
 * `ShareTest`, so a share can be checked against the original files. It shows nothing and closes at once.
 */
class ShareTargetActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uris: List<Uri> = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            listOfNotNull(intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        }
        Log.i(TAG, "received ${uris.size} item(s), type=${intent.type}, action=${intent.action}")
        for (uri in uris) {
            try {
                val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                }
                val digest = MessageDigest.getInstance("SHA-256")
                var size = 0L
                contentResolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        digest.update(buffer, 0, n)
                        size += n
                    }
                }
                Log.i(TAG, "item name=$name mime=${contentResolver.getType(uri)} size=$size sha256=${digest.digest().joinToString("") { "%02x".format(it) }}")
            } catch (e: Exception) {
                Log.e(TAG, "item $uri unreadable: $e")
            }
        }
        finish()
    }

    private companion object {
        const val TAG = "ShareTest"
    }
}
