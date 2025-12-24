package com.example.caraudioplayer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import java.io.File

class AudioPlayerService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private val CHANNEL_ID = "CarAudioChannel"
    private var originalVolume: Int = -1
    private lateinit var audioManager: AudioManager

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, createNotification())

        val prefs = PrefsManager(this)
        val audioPath = prefs.selectedAudioPath
        val targetVolume = prefs.volume

        if (audioPath.isNullOrEmpty()) {
            Log.e("AudioPlayerService", "No audio selected")
            stopSelf()
            return START_NOT_STICKY
        }

        val file = File(audioPath)
        if (!file.exists()) {
            Log.e("AudioPlayerService", "Audio file not found: $audioPath")
            stopSelf()
            return START_NOT_STICKY
        }

        // Set Volume
        try {
             // Save current volume
             originalVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
             
             val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
             val volumeToSet = (maxVolume * targetVolume / 100.0).toInt()
             
             audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volumeToSet, 0)
        } catch (e: SecurityException) {
            Log.e("AudioPlayerService", "Cannot set volume due to DND or permission", e)
        }

        // Play Audio
        playAudio(audioPath)

        return START_NOT_STICKY
    }

    private fun playAudio(path: String) {
        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(path)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setOnCompletionListener {
                    Log.d("AudioPlayerService", "Playback completed")
                    stopSelf()
                }
                setOnErrorListener { _, what, extra ->
                    Log.e("AudioPlayerService", "MediaPlayer error: $what, $extra")
                    stopSelf()
                    true
                }
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.e("AudioPlayerService", "Error playing audio", e)
            stopSelf()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mediaPlayer?.release()
        mediaPlayer = null
        
        // Restore volume
        if (originalVolume != -1) {
            try {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, originalVolume, 0)
                Log.d("AudioPlayerService", "Restored volume to $originalVolume")
            } catch (e: SecurityException) {
                Log.e("AudioPlayerService", "Cannot restore volume", e)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "Car Audio Player Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("正在播放开机音乐")
            .setContentText("播放完成后将自动关闭")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build()
    }
}
