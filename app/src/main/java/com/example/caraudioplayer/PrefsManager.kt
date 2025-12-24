package com.example.caraudioplayer

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class AudioFile(val name: String, val path: String)

class PrefsManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("car_audio_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    var volume: Int
        get() = prefs.getInt("volume", 50)
        set(value) = prefs.edit().putInt("volume", value).apply()

    var selectedAudioPath: String?
        get() = prefs.getString("selected_audio_path", null)
        set(value) = prefs.edit().putString("selected_audio_path", value).apply()
        
    // Theme: "dark", "wallpaper_1", "wallpaper_2", "custom"
    var themeMode: String
        get() = prefs.getString("theme_mode", "dark") ?: "dark"
        set(value) = prefs.edit().putString("theme_mode", value).apply()
        
    var customWallpaperPath: String?
        get() = prefs.getString("custom_wallpaper_path", null)
        set(value) = prefs.edit().putString("custom_wallpaper_path", value).apply()

    var audioList: List<AudioFile>
        get() {
            val json = prefs.getString("audio_list", null) ?: return emptyList()
            val type = object : TypeToken<List<AudioFile>>() {}.type
            return gson.fromJson(json, type)
        }
        set(value) {
            val json = gson.toJson(value)
            prefs.edit().putString("audio_list", json).apply()
        }
    
    fun addAudio(audio: AudioFile) {
        val list = audioList.toMutableList()
        list.add(audio)
        audioList = list
        // If it's the first one, select it by default
        if (list.size == 1) {
            selectedAudioPath = audio.path
        }
    }

    fun removeAudio(audio: AudioFile) {
        val list = audioList.toMutableList()
        list.remove(audio)
        audioList = list
        if (selectedAudioPath == audio.path) {
            selectedAudioPath = null
        }
    }
}
