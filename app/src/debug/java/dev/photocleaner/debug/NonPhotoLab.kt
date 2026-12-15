package dev.photocleaner.debug

import android.content.ContentResolver
import android.content.Context
import android.media.ExifInterface
import android.util.Size
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dev.photocleaner.data.media.MediaStoreSource
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.domain.model.MetadataHint
import dev.photocleaner.domain.model.NonPhotoSignals
import dev.photocleaner.domain.model.metadataHint
import dev.photocleaner.domain.model.nonPhotoKind
import dev.photocleaner.domain.model.nonPhotoScore
import dev.photocleaner.domain.model.nonPhotoSignals
import dev.photocleaner.platform.mediaUri
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** One measured image of the sample. [textFraction] is -1 when the text recognition could not run. */
data class LabRow(
    val item: MediaItem,
    val hint: MetadataHint,
    val signals: NonPhotoSignals,
    val textFraction: Double,
    val textChars: Int,
) {
    val score: Double = nonPhotoScore(signals, textFraction.coerceAtLeast(0.0), hint)
    val kind = nonPhotoKind(score, textFraction.coerceAtLeast(0.0), hint)
    val predictedNonPhoto: Boolean get() = kind != null
}

private const val SIGNAL_PX = 256
private const val TEXT_PX = 640

/** A sample of the gallery: every screenshot/download/non-JPEG (up to 120), plus WhatsApp, camera and Instagram pictures. */
private fun sample(all: List<MediaItem>): List<MediaItem> {
    val images = all.filter { it.type == MediaType.IMAGE }
    fun path(i: MediaItem) = i.relativePath.orEmpty().lowercase()
    val special = images.filter { "screenshot" in path(it) || "download" in path(it) || it.mimeType != "image/jpeg" }
    val rest = images - special.toSet()
    val rnd = java.util.Random(43)
    fun pick(list: List<MediaItem>, n: Int) = list.shuffled(rnd).take(n)
    return special.take(120) +
        pick(rest.filter { "whatsapp" in path(it) }, 250) +
        pick(rest.filter { path(it).startsWith("dcim/camera") }, 100) +
        pick(rest.filter { "instagram" in path(it) }, 50)
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }.addOnFailureListener { c.resumeWithException(it) }
}

private fun hasCameraExif(resolver: ContentResolver, item: MediaItem): Boolean = try {
    resolver.openInputStream(mediaUri(MediaType.IMAGE, item.id))?.use { ExifInterface(it).getAttribute(ExifInterface.TAG_MAKE) != null } ?: false
} catch (e: Exception) {
    false
}

/** Measures [item]: pixel signals on a 256 px thumbnail, text on a 640 px one. */
private suspend fun measure(resolver: ContentResolver, item: MediaItem, recognizer: com.google.mlkit.vision.text.TextRecognizer): Pair<LabRow?, String?> {
    val uri = mediaUri(MediaType.IMAGE, item.id)
    val (signals, hint) = withContext(Dispatchers.IO) {
        val bmp = try { resolver.loadThumbnail(uri, Size(SIGNAL_PX, SIGNAL_PX), null) } catch (e: Exception) { return@withContext null to MetadataHint.NONE }
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val s = nonPhotoSignals(px, bmp.width, bmp.height)
        bmp.recycle()
        s to metadataHint(item, hasCameraExif(resolver, item))
    }
    if (signals == null) return null to null
    var fraction = -1.0
    var chars = 0
    var error: String? = null
    try {
        val bmp = withContext(Dispatchers.IO) { resolver.loadThumbnail(uri, Size(TEXT_PX, TEXT_PX), null) }
        val text = recognizer.process(InputImage.fromBitmap(bmp, 0)).await()
        val area = text.textBlocks.sumOf { (it.boundingBox?.let { r -> r.width().toLong() * r.height() } ?: 0L) }
        fraction = (area.toDouble() / (bmp.width.toLong() * bmp.height)).coerceIn(0.0, 1.0)
        chars = text.text.length
        bmp.recycle()
    } catch (e: Exception) {
        error = e.javaClass.simpleName + ": " + (e.message ?: "")
    }
    return LabRow(item, hint, signals, fraction, chars) to error
}

private fun csvHeader() = "id,folder,name,mime,width,height,hint,flat,colors,dominant,hard,saturation,rows,textFraction,textChars,score,kind,predictedNonPhoto,markedPhoto"

private fun csvLine(r: LabRow, wrong: Boolean) = listOf(
    r.item.id, "\"${r.item.relativePath.orEmpty()}\"", "\"${r.item.displayName.orEmpty()}\"", r.item.mimeType.orEmpty(), r.item.width, r.item.height,
    r.hint, f(r.signals.flatFraction), r.signals.distinctColors, f(r.signals.dominantShare), f(r.signals.edgeHardness), f(r.signals.saturation),
    f(r.signals.uniformRows), f(r.textFraction), r.textChars, f(r.score), r.kind ?: "PHOTO", r.predictedNonPhoto, wrong,
).joinToString(",")

private fun f(v: Double) = String.format(Locale.US, "%.3f", v)

private fun saveCsv(context: Context, name: String, rows: List<LabRow>, wrong: Set<Long>): File =
    File(context.filesDir, name).also { file ->
        file.writeText((listOf(csvHeader()) + rows.map { csvLine(it, it.item.id in wrong) }).joinToString("\n") + "\n")
    }

/**
 * Debug-only lab for the non-photo detector: measures a sample of the gallery, shows it sorted by score with the
 * verdict, and lets the person tap the ones the verdict got wrong. Everything goes to CSV files in the app's
 * private folder (`run-as dev.photocleaner cat files/nonphoto_labels.csv`); no picture is moved or deleted.
 */
@Composable
fun NonPhotoLab(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<LabRow>>(emptyList()) }
    var status by remember { mutableStateOf("Toque em Medir para analisar a amostra (cerca de 500 imagens).") }
    var running by remember { mutableStateOf(false) }
    val wrong: SnapshotStateMap<Long, Boolean> = remember { mutableStateMapOf() }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(enabled = !running, onClick = {
                        scope.launch {
                            running = true
                            wrong.clear()
                            val resolver = context.contentResolver
                            val picked = sample(MediaStoreSource(resolver).loadMedia())
                            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                            val out = ArrayList<LabRow>()
                            var firstError: String? = null
                            picked.forEachIndexed { index, item ->
                                val (row, error) = measure(resolver, item, recognizer)
                                if (row != null) out += row
                                if (firstError == null) firstError = error
                                if (index % 10 == 0) status = "Medindo ${index + 1} de ${picked.size}..."
                            }
                            recognizer.close()
                            rows = out
                            saveCsv(context, "nonphoto_scores.csv", out, emptySet())
                            status = "${out.size} imagens medidas." + (firstError?.let { " Texto indisponível: $it" } ?: " Toque em TODAS as que são fotos (em qualquer seção); as sem marca contam como não-foto.")
                            running = false
                        }
                    }) { Text("Medir") }
                    OutlinedButton(enabled = rows.isNotEmpty(), onClick = {
                        saveCsv(context, "nonphoto_labels.csv", rows, wrong.keys.toSet())
                        status = "Salvo: ${wrong.size} marcadas como foto de ${rows.size}."
                    }) { Text("Salvar marcações") }
                    OutlinedButton(onClick = onClose) { Text("Fechar") }
                }
                Text(status, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp))
                val predicted = rows.filter { it.predictedNonPhoto }.sortedByDescending { it.score }
                val photos = rows.filter { !it.predictedNonPhoto }.sortedByDescending { it.score }
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    item(span = { GridItemSpan(maxLineSpan) }) { Text("Previstas como NÃO-FOTO (${predicted.size}): toque nas que SÃO FOTO", style = MaterialTheme.typography.titleSmall) }
                    items(predicted, key = { it.item.id }) { LabCell(it, wrong) }
                    item(span = { GridItemSpan(maxLineSpan) }) { Text("Previstas como FOTO (${photos.size}): toque nas que SÃO FOTO", style = MaterialTheme.typography.titleSmall) }
                    items(photos, key = { it.item.id }) { LabCell(it, wrong) }
                }
            }
        }
    }
}

@Composable
private fun LabCell(row: LabRow, wrong: SnapshotStateMap<Long, Boolean>) {
    val isWrong = wrong[row.item.id] == true
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.extraSmall)
            .then(if (isWrong) Modifier.border(BorderStroke(4.dp, Color(0xFF2E7D32))) else Modifier)
            .clickable { if (isWrong) wrong.remove(row.item.id) else wrong[row.item.id] = true },
    ) {
        AsyncImage(model = mediaUri(MediaType.IMAGE, row.item.id), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Text(
            text = String.format(Locale.US, "%.2f %s\nf%.2f c%d h%.2f t%.2f", row.score, row.kind?.name?.take(4) ?: "FOTO", row.signals.flatFraction, row.signals.distinctColors, row.signals.edgeHardness, row.textFraction),
            color = Color.White, fontSize = 9.sp, lineHeight = 10.sp,
            modifier = Modifier.align(Alignment.BottomStart).background9(),
        )
        if (isWrong) Text("É FOTO", color = Color.Green, fontSize = 12.sp, modifier = Modifier.align(Alignment.TopEnd).background9())
    }
}

private fun Modifier.background9(): Modifier = background(Color(0x99000000))
