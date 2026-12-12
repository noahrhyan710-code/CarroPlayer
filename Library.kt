package com.carplayer.multimidia

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File
import java.text.Normalizer

data class Track(val path: String, val title: String, val isVideo: Boolean)

object Library {
    lateinit var exo: ExoPlayer
    val tracks = mutableStateListOf<Track>()
    var current by mutableStateOf<Track?>(null)
    var playing by mutableStateOf(false)
    var scanning by mutableStateOf(false)
    var videoLock by mutableStateOf(true)
    private var queue: List<Track> = emptyList()

    private val audioExt = setOf("mp3", "flac", "wav", "aac", "m4a", "ogg", "opus", "wma", "amr", "mid", "mka")
    private val videoExt = setOf("mp4", "mkv", "avi", "mov", "3gp", "webm", "ts", "m4v", "wmv", "flv", "mpg", "mpeg")

    fun init(ctx: Context) {
        if (::exo.isInitialized) return
        exo = ExoPlayer.Builder(ctx.applicationContext)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(), true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        exo.repeatMode = Player.REPEAT_MODE_ALL
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                current = queue.getOrNull(exo.currentMediaItemIndex)
            }
            override fun onPlayerError(error: PlaybackException) {
                if (exo.hasNextMediaItem()) { exo.seekToNextMediaItem(); exo.prepare(); exo.play() }
            }
        })
    }

    fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    fun scan() {
        if (scanning) return
        scanning = true
        Thread {
            val roots = linkedMapOf<String, File>()
            File("/storage").listFiles()?.forEach { if (it.name != "self") roots[it.path] = it }
            listOf("/mnt/media_rw", "/mnt/usb_storage", "/mnt/udisk", "/mnt/sdcard")
                .map { File(it) }.filter { it.exists() }.forEach { roots[it.path] = it }
            val ext = Environment.getExternalStorageDirectory()
            roots[ext.path] = ext
            val seen = HashSet<String>()
            val found = ArrayList<Track>()
            for (r in roots.values) {
                try {
                    r.walkTopDown()
                        .maxDepth(8)
                        .onEnter { !it.name.startsWith(".") && it.name != "Android" }
                        .forEach { f ->
                            if (f.isFile) {
                                val e = f.extension.lowercase()
                                val isA = e in audioExt
                                val isV = e in videoExt
                                if ((isA || isV) && seen.add(f.canonicalPath)) {
                                    found.add(Track(f.path, f.nameWithoutExtension, isV))
                                }
                            }
                        }
                } catch (_: Exception) { }
            }
            found.sortBy { norm(it.title) }
            Handler(Looper.getMainLooper()).post {
                tracks.clear(); tracks.addAll(found); scanning = false
            }
        }.start()
    }

    fun play(list: List<Track>, index: Int) {
        if (index !in list.indices) return
        queue = list
        exo.setMediaItems(list.map { MediaItem.fromUri(Uri.fromFile(File(it.path))) }, index, 0L)
        exo.prepare()
        exo.play()
        current = list[index]
    }

    fun toggle() { if (exo.isPlaying) exo.pause() else exo.play() }
    fun next() { if (exo.hasNextMediaItem()) exo.seekToNextMediaItem() }
    fun prev() { exo.seekToPreviousMediaItem() }

    fun search(query: String): List<Track> {
        val words = norm(query).split(" ").filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return tracks.filter { t -> val n = norm(t.title); words.all { n.contains(it) } }
    }

    fun handleVoice(raw: String): String {
        val t = norm(raw).trim()
        return when {
            t.contains("proxim") || t.contains("avanc") || t.contains("pular") -> { next(); "Próxima" }
            t.contains("anterior") || t.contains("voltar") -> { prev(); "Anterior" }
            t.contains("paus") || t.contains("parar") || t.contains("pare") -> { exo.pause(); "Pausado" }
            t.contains("continu") || t.contains("retom") || t == "play" -> { exo.play(); "Tocando" }
            else -> {
                val q = t.replace(Regex("^(tocar|toque|toca|procurar|procure|buscar|busque|play|colocar|coloque)\\s+"), "")
                val res = search(q)
                if (res.isEmpty()) "Não encontrei: $q"
                else {
                    val first = res.first()
                    if (first.isVideo && videoLock) "Vídeo bloqueado (trava ativa)"
                    else { play(res, 0); "Tocando: ${first.title}" }
                }
            }
        }
    }
}
