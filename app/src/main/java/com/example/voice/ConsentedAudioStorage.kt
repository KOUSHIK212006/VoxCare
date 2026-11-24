package com.example.voice

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import java.io.File
import java.util.UUID

private const val AUDIO_TAG = "ConsentedAudioStorage"
private const val CONSENTED_AUDIO_DIR = "consented_note_audio"

/**
 * Manages optional local audio retention strictly inside app-private storage (`filesDir/consented_note_audio/`)
 * ONLY when the user explicitly opts in during recording consent.
 *
 * All files are confined cleanly, playable on demand, automatically deleted when a note/draft is discarded
 * or deleted, and wiped on Delete All Recovery Data.
 */
class ConsentedAudioStorage(context: Context) {
    private val appContext = context.applicationContext
    private var mediaPlayer: MediaPlayer? = null

    fun createConsentedSessionFile(): File? = try {
        val dir = File(appContext.filesDir, CONSENTED_AUDIO_DIR).apply { mkdirs() }
        File(dir, "note_${UUID.randomUUID()}.m4a")
    } catch (e: Exception) {
        Log.w(AUDIO_TAG, "Unable to allocate consented audio file", e)
        null
    }

    fun isConfinedAudioUri(recordingReference: String): Boolean {
        if (!recordingReference.startsWith("file://")) return false
        return try {
            val parsed = Uri.parse(recordingReference)
            val path = parsed.path ?: return false
            val baseDir = File(appContext.filesDir, CONSENTED_AUDIO_DIR).canonicalFile
            val target = File(path).canonicalFile
            target.path.startsWith(baseDir.path + File.separator) && target.exists() && target.length() > 0L
        } catch (_: Exception) {
            false
        }
    }

    fun playConfinedAudio(recordingReference: String, onFinished: () -> Unit = {}): Boolean {
        if (!isConfinedAudioUri(recordingReference)) return false
        return try {
            stopPlayback()
            val path = Uri.parse(recordingReference).path ?: return false
            val player = MediaPlayer().apply {
                setDataSource(path)
                setOnCompletionListener {
                    stopPlayback()
                    onFinished()
                }
                prepare()
                start()
            }
            mediaPlayer = player
            true
        } catch (e: Exception) {
            Log.w(AUDIO_TAG, "Audio playback failed", e)
            stopPlayback()
            false
        }
    }

    fun stopPlayback() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    fun deleteConfinedAudio(recordingReference: String) {
        if (recordingReference.isBlank() || !recordingReference.startsWith("file://")) return
        try {
            val path = Uri.parse(recordingReference).path ?: return
            val baseDir = File(appContext.filesDir, CONSENTED_AUDIO_DIR).canonicalFile
            val target = File(path).canonicalFile
            if (target.path.startsWith(baseDir.path + File.separator) && target.exists()) {
                target.delete()
            }
        } catch (e: Exception) {
            Log.w(AUDIO_TAG, "Failed cleaning up confined audio file", e)
        }
    }

    fun deleteAllConsentedAudio() {
        stopPlayback()
        try {
            val dir = File(appContext.filesDir, CONSENTED_AUDIO_DIR)
            if (dir.exists()) {
                dir.listFiles()?.forEach { it.delete() }
            }
        } catch (e: Exception) {
            Log.w(AUDIO_TAG, "Failed clearing consented audio directory", e)
        }
    }
}
