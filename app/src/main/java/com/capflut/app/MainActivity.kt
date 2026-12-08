package com.capflut.app

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.*
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.effect.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.*
import androidx.media3.ui.PlayerView
import com.google.common.collect.ImmutableList
import java.io.File

private val Bg = Color(0xFF0B0B10); private val Card = Color(0xFF16161E)
private val Accent = Color(0xFF7C5CFF); private val Accent2 = Color(0xFF00E0C6)

data class Clip(
    val uri: Uri, val durationMs: Long,
    val startMs: Long = 0, val endMs: Long = durationMs,
    val speed: Float = 1f, val muted: Boolean = false, val rotation: Float = 0f
)

enum class Quality(val label: String, val height: Int, val bitrate: Int) {
    HD("HD 720p", 720, 6_000_000),
    FHD("Full HD 1080p", 1080, 12_000_000),
    UHD("4K 2160p", 2160, 40_000_000)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Bg, surface = Card)) {
                Surface(Modifier.fillMaxSize(), color = Bg) { Editor() }
            }
        }
    }
}

fun durationOf(ctx: android.content.Context, uri: Uri): Long {
    val r = android.media.MediaMetadataRetriever()
    return try {
        r.setDataSource(ctx, uri)
        r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L
    } catch (e: Exception) { 0L } finally { r.release() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Editor() {
    val ctx = LocalContext.current
    val clips = remember { mutableStateListOf<Clip>() }
    var sel by remember { mutableStateOf(0) }
    var title by remember { mutableStateOf("") }
    var showExport by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(-1f) }
    var status by remember { mutableStateOf("") }
    var tool by remember { mutableStateOf("Recortar") }

    val player = remember { ExoPlayer.Builder(ctx).build() }
    DisposableEffect(Unit) { onDispose { player.release() } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        uris.forEach { u -> val d = durationOf(ctx, u); if (d > 0) clips.add(Clip(u, d)) }
    }

    val c = clips.getOrNull(sel)
    LaunchedEffect(c) {
        if (c != null) {
            player.setMediaItem(MediaItem.Builder().setUri(c.uri).setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder().setStartPositionMs(c.startMs).setEndPositionMs(c.endMs).build()).build())
            player.setPlaybackSpeed(c.speed); player.volume = if (c.muted) 0f else 1f
            player.prepare()
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        // Barra superior
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("CapFlut", fontSize = 22.sp, color = Color.White, modifier = Modifier.weight(1f))
            Button(onClick = { showExport = true }, enabled = clips.isNotEmpty() && progress < 0,
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent)) { Text("Exportar") }
        }
        // Vista previa
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black),
            contentAlignment = Alignment.Center) {
            if (c == null) Text("Toca + para importar videos", color = Color.Gray)
            else AndroidView(factory = { PlayerView(it).apply { this.player = player; useController = true } },
                modifier = Modifier.fillMaxSize())
            if (title.isNotBlank()) Text(title, color = Color.White, fontSize = 26.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp))
        }
        if (progress >= 0) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(12.dp), color = Accent2)
            Text(status, color = Color.White, modifier = Modifier.padding(horizontal = 12.dp))
        }
        // Línea de tiempo
        LazyRow(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            itemsIndexed(clips) { i, cl ->
                val w = ((cl.endMs - cl.startMs) / cl.speed / 1000f * 18f).coerceIn(64f, 260f).dp
                Box(Modifier.width(w).height(56.dp).clip(RoundedCornerShape(10.dp))
                    .background(Brush.horizontalGradient(listOf(Accent, Accent2.copy(alpha = .7f))))
                    .clickable { sel = i },
                    contentAlignment = Alignment.Center) {
                    Text("${i + 1} · ${"%.1f".format((cl.endMs - cl.startMs) / cl.speed / 1000f)}s", color = Color.White, fontSize = 12.sp)
                    if (i == sel) Box(Modifier.matchParentSize().background(Color.White.copy(alpha = .18f)))
                }
            }
            item {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(Card).clickable { picker.launch("video/*") },
                    contentAlignment = Alignment.Center) { Icon(Icons.Default.Add, null, tint = Accent2) }
            }
        }
        // Panel de herramienta
        if (c != null) Column(Modifier.fillMaxWidth().background(Card).padding(12.dp)) {
            when (tool) {
                "Recortar" -> {
                    Text("Recortar (inicio–fin)", color = Color.White)
                    var r by remember(c.uri, sel) { mutableStateOf(c.startMs.toFloat()..c.endMs.toFloat()) }
                    RangeSlider(value = r, onValueChange = { r = it }, valueRange = 0f..c.durationMs.toFloat(),
                        onValueChangeFinished = { clips[sel] = c.copy(startMs = r.start.toLong(), endMs = r.endInclusive.toLong()) })
                }
                "Velocidad" -> {
                    Text("Velocidad: ${"%.2f".format(c.speed)}x", color = Color.White)
                    Slider(value = c.speed, onValueChange = { clips[sel] = c.copy(speed = it) }, valueRange = 0.25f..4f)
                }
                "Dividir" -> Button(onClick = {
                    val mid = (player.currentPosition + c.startMs).coerceIn(c.startMs + 200, c.endMs - 200)
                    clips[sel] = c.copy(endMs = mid); clips.add(sel + 1, c.copy(startMs = mid))
                }) { Text("Dividir en el cabezal") }
                "Texto" -> OutlinedTextField(title, { title = it }, label = { Text("Título sobre el video") }, modifier = Modifier.fillMaxWidth())
                else -> {}
            }
        }
        // Barra de herramientas
        LazyRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
            val tools = listOf<Triple<String, ImageVector, () -> Unit>>(
                Triple("Recortar", Icons.Default.ContentCut) { tool = "Recortar" },
                Triple("Dividir", Icons.Default.CallSplit) { tool = "Dividir" },
                Triple("Velocidad", Icons.Default.Speed) { tool = "Velocidad" },
                Triple("Texto", Icons.Default.TextFields) { tool = "Texto" },
                Triple("Girar", Icons.Default.RotateRight) { c?.let { clips[sel] = it.copy(rotation = (it.rotation + 90f) % 360f) } },
                Triple("Silenciar", Icons.Default.VolumeOff) { c?.let { clips[sel] = it.copy(muted = !it.muted) } },
                Triple("Eliminar", Icons.Default.Delete) { if (c != null) { clips.removeAt(sel); sel = 0 } },
            )
            itemsIndexed(tools) { _, t ->
                Column(Modifier.padding(horizontal = 14.dp).clickable { t.third() }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(t.second, null, tint = if (tool == t.first) Accent2 else Color.White)
                    Text(t.first, color = Color.White, fontSize = 11.sp)
                }
            }
        }
    }

    if (showExport) AlertDialog(
        onDismissRequest = { showExport = false }, containerColor = Card,
        title = { Text("Exportar", color = Color.White) },
        text = { Column { Quality.values().forEach { q ->
            TextButton(onClick = {
                showExport = false; progress = 0f; status = "Exportando ${q.label}…"
                export(ctx, clips.toList(), title, q,
                    onProgress = { progress = it },
                    onDone = { path -> progress = -1f; status = ""; android.widget.Toast.makeText(ctx, "Guardado: $path", android.widget.Toast.LENGTH_LONG).show() },
                    onError = { progress = -1f; android.widget.Toast.makeText(ctx, "Error: $it", android.widget.Toast.LENGTH_LONG).show() })
            }) { Text(q.label) } } } },
        confirmButton = {})
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
fun export(ctx: android.content.Context, clips: List<Clip>, title: String, q: Quality,
           onProgress: (Float) -> Unit, onDone: (String) -> Unit, onError: (String) -> Unit) {
    val items = clips.map { c ->
        val mi = MediaItem.Builder().setUri(c.uri).setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder().setStartPositionMs(c.startMs).setEndPositionMs(c.endMs).build()).build()
        val v = mutableListOf<Effect>()
        if (c.speed != 1f) v.add(SpeedChangeEffect(c.speed))
        if (c.rotation != 0f) v.add(ScaleAndRotateTransformation.Builder().setRotationDegrees(c.rotation).build())
        val a = mutableListOf<androidx.media3.common.audio.AudioProcessor>()
        if (c.speed != 1f) a.add(SonicAudioProcessor().apply { setSpeed(c.speed); setPitch(c.speed) })
        EditedMediaItem.Builder(mi).setRemoveAudio(c.muted).setEffects(Effects(a, v)).build()
    }
    val global = mutableListOf<Effect>(Presentation.createForHeight(q.height))
    if (title.isNotBlank()) {
        val s = SpannableString(title).apply {
            setSpan(ForegroundColorSpan(android.graphics.Color.WHITE), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(RelativeSizeSpan(1f), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        global.add(OverlayEffect(ImmutableList.of(TextOverlay.createStaticTextOverlay(s))))
    }
    val composition = Composition.Builder(EditedMediaItemSequence(items))
        .setEffects(Effects(listOf(), global)).build()
    val out = File(ctx.getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES), "CapFlut_${System.currentTimeMillis()}.mp4")
    val encoder = DefaultEncoderFactory.Builder(ctx)
        .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(q.bitrate).build())
        .setEnableFallback(true).build()
    val t = Transformer.Builder(ctx)
        .setVideoMimeType(if (q == Quality.UHD) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264)
        .setEncoderFactory(encoder)
        .addListener(object : Transformer.Listener {
            override fun onCompleted(c: Composition, r: ExportResult) = onDone(out.absolutePath)
            override fun onError(c: Composition, r: ExportResult, e: ExportException) = onError(e.message ?: "desconocido")
        }).build()
    t.start(composition, out.absolutePath)
    val h = Handler(Looper.getMainLooper()); val holder = ProgressHolder()
    h.post(object : Runnable { override fun run() {
        if (t.getProgress(holder) != Transformer.PROGRESS_STATE_NOT_STARTED) onProgress(holder.progress / 100f)
        h.postDelayed(this, 300) } })
}
