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
