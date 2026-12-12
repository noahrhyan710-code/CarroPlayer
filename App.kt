package com.carplayer.multimidia

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

private val Red = Color(0xFFE53935)
private val Bg = Color(0xFF0B0D10)
private val Panel = Color(0xFF161A1F)

@Composable
fun App(onMic: () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(primary = Red, background = Bg, surface = Panel)
    ) {
        Surface(Modifier.fillMaxSize(), color = Bg) { Main(onMic) }
    }
}

private fun fmt(ms: Long): String {
    val s = (ms / 1000).toInt()
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
fun Main(onMic: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var showVideo by remember { mutableStateOf(false) }
    var pos by remember { mutableStateOf(0L) }
    var dur by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            pos = Library.exo.currentPosition
            dur = Library.exo.duration.coerceAtLeast(0L)
            delay(500)
        }
    }
    LaunchedEffect(Library.current) {
        if (Library.current?.isVideo == true) showVideo = true
    }

    val list = Library.tracks.filter {
        (if (tab == 0) !it.isVideo else it.isVideo) &&
            (query.isBlank() || Library.norm(it.title).contains(Library.norm(query)))
    }

    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Painel esquerdo: tocando agora
            Column(
                Modifier.weight(0.42f).fillMaxHeight().clip(RoundedCornerShape(24.dp)).background(Panel).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    Modifier.size(150.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF222831)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (Library.current?.isVideo == true) Icons.Filled.Movie else Icons.Filled.MusicNote,
                        null, tint = Red, modifier = Modifier.size(80.dp)
                    )
                }
                Text(
                    Library.current?.title ?: "Nada tocando",
                    fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Column {
                    Slider(
                        value = pos.toFloat().coerceAtMost(maxOf(dur, 1L).toFloat()),
                        onValueChange = { Library.exo.seekTo(it.toLong()); pos = it.toLong() },
                        valueRange = 0f..maxOf(dur, 1L).toFloat(),
                        colors = SliderDefaults.colors(thumbColor = Red, activeTrackColor = Red)
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(fmt(pos), color = Color.Gray, fontSize = 14.sp)
                        Text(fmt(dur), color = Color.Gray, fontSize = 14.sp)
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BigBtn(Icons.Filled.SkipPrevious, 72) { Library.prev() }
                    BigBtn(if (Library.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, 96, Red) { Library.toggle() }
                    BigBtn(Icons.Filled.SkipNext, 72) { Library.next() }
                    BigBtn(Icons.Filled.Mic, 72, Color(0xFF2E7D32)) { onMic() }
                }
            }

            // Painel direito: lista
            Column(Modifier.weight(0.58f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    TabBtn("Música", Icons.Filled.MusicNote, tab == 0, Modifier.weight(1f)) { tab = 0 }
                    TabBtn("Vídeo", Icons.Filled.Movie, tab == 1, Modifier.weight(1f)) { tab = 1 }
                    BigBtn(Icons.Filled.Refresh, 56) { Library.scan() }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Buscar faixa...") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, null) }
                    }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = Library.videoLock, onCheckedChange = { Library.videoLock = it })
                    Spacer(Modifier.width(8.dp))
                    Text("Trava de vídeo (dirigindo)", color = Color.Gray, fontSize = 14.sp)
                }
                if (Library.scanning) Text("Procurando arquivos...", color = Color.Gray)
                else if (list.isEmpty()) Text("Nenhum arquivo encontrado. Conecte o pendrive e toque em atualizar.", color = Color.Gray)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(list) { i, t ->
                        val sel = Library.current?.path == t.path
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(if (sel) Color(0xFF3A1416) else Panel)
                                .clickable {
                                    if (t.isVideo && Library.videoLock) return@clickable
                                    Library.play(list, i)
                                    if (t.isVideo) showVideo = true
                                }
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (t.isVideo) Icons.Filled.Movie else Icons.Filled.MusicNote,
                                null, tint = if (sel) Red else Color.Gray
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                t.title, color = Color.White, fontSize = 18.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (showVideo && Library.current?.isVideo == true) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    factory = { ctx -> PlayerView(ctx).apply { player = Library.exo; useController = true } },
                    modifier = Modifier.fillMaxSize()
                )
                Box(Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                    BigBtn(Icons.Filled.Close, 60) { showVideo = false }
                }
            }
        }
    }
}

@Composable
fun BigBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, size: Int, color: Color = Color(0xFF2A3038), onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(color).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size((size * 0.5).dp))
    }
}

@Composable
fun TabBtn(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, sel: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(56.dp).clip(RoundedCornerShape(16.dp))
            .background(if (sel) Red else Panel).clickable { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color.White)
        Spacer(Modifier.width(8.dp))
        Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
