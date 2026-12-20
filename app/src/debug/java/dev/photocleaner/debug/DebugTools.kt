package dev.photocleaner.debug

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Test tools, present only in debug builds. The release build has an empty version of this function
 * under the same name, so none of this code ships.
 */
@Composable
fun DebugTools(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var lab by remember { mutableStateOf(false) }
    if (lab) NonPhotoLab(onClose = { lab = false })

    Column(modifier) {
        Text(
            text = "Ferramentas de teste (só no build de debug)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            enabled = !busy,
            modifier = Modifier.padding(top = 8.dp),
            onClick = {
                scope.launch {
                    busy = true
                    status = try {
                        val created = TestPhotoGenerator.generate(context, count = 20)
                        "$created fotos de teste criadas em Pictures/PhotoCleanerTest e colocadas na lixeira."
                    } catch (e: Exception) {
                        "Falhou: ${e.message}"
                    }
                    busy = false
                }
            },
        ) {
            Text("Gerar 20 fotos de teste")
        }
        OutlinedButton(
            modifier = Modifier.padding(top = 8.dp),
            onClick = {
                // Forgets the levels and congratulations already shown, so the dialogs can be seen again.
                (context.applicationContext as dev.photocleaner.PhotoCleanerApp).container.reviewerLog.reset()
                status = "Conquistas de revisão zeradas."
            },
        ) { Text("Zerar conquistas de revisão") }
        OutlinedButton(
            modifier = Modifier.padding(top = 8.dp),
            onClick = { status = forgetTestDecisions(context) },
        ) { Text("Esquecer decisões das fotos de teste de 2001") }
        OutlinedButton(
            modifier = Modifier.padding(top = 8.dp),
            onClick = { status = forgetOrphanDecisions(context) },
        ) { Text("Esquecer decisões de itens que não existem mais") }
        OutlinedButton(modifier = Modifier.padding(top = 8.dp), onClick = { lab = true }) { Text("Laboratório de não-fotos") }
        OutlinedButton(
            modifier = Modifier.padding(top = 8.dp),
            onClick = { status = nonPhotoRows(context, delete = false) },
        ) { Text("Contar análise de não-fotos gravada") }
        OutlinedButton(
            modifier = Modifier.padding(top = 8.dp),
            onClick = { status = nonPhotoRows(context, delete = true) },
        ) { Text("Apagar análise de não-fotos") }
        OutlinedButton(
            enabled = !busy,
            modifier = Modifier.padding(top = 8.dp),
            onClick = {
                scope.launch {
                    busy = true
                    status = try {
                        // What the periodic worker does, on demand: count the new items and show the reminder.
                        val container = (context.applicationContext as dev.photocleaner.PhotoCleanerApp).container
                        val count = container.mediaReminder.check()
                        if (count == null) {
                            "Lembrete: ainda não há 50 mídias novas (ou está desligado)."
                        } else {
                            dev.photocleaner.reminder.ReminderNotification.show(context, count)
                            "Lembrete mostrado para $count+ mídias novas."
                        }
                    } catch (e: Exception) {
                        "Falhou: ${e.message}"
                    }
                    busy = false
                }
            },
        ) {
            Text("Verificar lembrete de mídias agora")
        }
        OutlinedButton(
            enabled = !busy,
            modifier = Modifier.padding(top = 8.dp),
            onClick = {
                scope.launch {
                    busy = true
                    status = try {
                        val created = TestPhotoGenerator.generateBursts(context)
                        "$created fotos de teste criadas em DCIM/Camera: 3 em rajada e 2 a 30 s."
                    } catch (e: Exception) {
                        "Falhou: ${e.message}"
                    }
                    busy = false
                }
            },
        ) {
            Text("Gerar rajadas de teste")
        }
        OutlinedButton(
            enabled = !busy,
            modifier = Modifier.padding(top = 8.dp),
            onClick = {
                scope.launch {
                    busy = true
                    status = try {
                        val created = TestPhotoGenerator.generateLookalikes(context)
                        "$created fotos de teste criadas em Pictures/PhotoCleanerTest: grupos A e B, e C, D, E, F, G sozinhas."
                    } catch (e: Exception) {
                        "Falhou: ${e.message}"
                    }
                    busy = false
                }
            },
        ) {
            Text("Gerar fotos parecidas de teste (gerais)")
        }
        status?.let {
            Text(text = it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/**
 * The saved "not photos" verdicts, counted or forgotten, straight on the database file: lets a test start the first
 * analysis again without touching the decisions (kept, trashed) that the app also keeps there.
 */
private fun nonPhotoRows(context: android.content.Context, delete: Boolean): String = try {
    android.database.sqlite.SQLiteDatabase.openDatabase(
        context.getDatabasePath("photocleaner.db").path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE,
    ).use { db ->
        if (delete) db.execSQL("DELETE FROM non_photo")
        db.rawQuery("SELECT COUNT(*) FROM non_photo", null).use { c ->
            c.moveToFirst()
            (if (delete) "Análise apagada. " else "") + "Análises gravadas: ${c.getInt(0)}"
        }
    }
} catch (e: Exception) {
    "Falhou: ${e.message}"
}

/**
 * Forgets the decisions made on the test pictures named `IMG-2001*-WA*`, found in MediaStore, so testing the
 * congratulations does not leave decisions behind in the user's progress. Run it before deleting the files.
 */
private fun forgetTestDecisions(context: android.content.Context): String = try {
    val ids = ArrayList<Long>()
    context.contentResolver.query(
        android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        arrayOf(android.provider.MediaStore.Images.Media._ID),
        "${android.provider.MediaStore.Images.Media.DISPLAY_NAME} LIKE ?",
        arrayOf("IMG-2001%-WA%"),
        null,
    )?.use { while (it.moveToNext()) ids += it.getLong(0) }
    android.database.sqlite.SQLiteDatabase.openDatabase(
        context.getDatabasePath("photocleaner.db").path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE,
    ).use { db ->
        var removed = 0
        ids.chunked(500).forEach { chunk ->
            removed += db.delete("media_decision", "mediaId IN (${chunk.joinToString(",")})", null)
        }
        "Fotos de teste: ${ids.size}; decisões esquecidas: $removed"
    }
} catch (e: Exception) {
    "Falhou: ${e.message}"
}

/**
 * Forgets the kept and trashed decisions about items that are no longer in MediaStore (test pictures deleted from the
 * phone). Decisions marked as deleted for good stay: those items are gone on purpose.
 */
private fun forgetOrphanDecisions(context: android.content.Context): String = try {
    val existing = HashSet<Long>()
    for (uri in listOf(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI)) {
        context.contentResolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns._ID), null, null, null)?.use { while (it.moveToNext()) existing += it.getLong(0) }
    }
    android.database.sqlite.SQLiteDatabase.openDatabase(
        context.getDatabasePath("photocleaner.db").path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE,
    ).use { db ->
        val orphans = ArrayList<Long>()
        db.rawQuery("SELECT mediaId FROM media_decision WHERE decision != 'DELETED'", null).use { c ->
            while (c.moveToNext()) if (c.getLong(0) !in existing) orphans += c.getLong(0)
        }
        orphans.chunked(500).forEach { chunk -> db.delete("media_decision", "mediaId IN (${chunk.joinToString(",")})", null) }
        "Decisões esquecidas de itens que não existem mais: ${orphans.size}"
    }
} catch (e: Exception) {
    "Falhou: ${e.message}"
}
