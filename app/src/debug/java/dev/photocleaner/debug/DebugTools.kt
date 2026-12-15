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
