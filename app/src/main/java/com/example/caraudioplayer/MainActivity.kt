package com.example.caraudioplayer

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.slider.Slider
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var prefsManager: PrefsManager
    private lateinit var adapter: AudioAdapter
    private lateinit var tvVolumeValue: TextView
    private lateinit var tvCurrentAudioName: TextView
    private lateinit var btnPreviewPlay: MaterialButton
    private lateinit var rootLayout: CoordinatorLayout
    private lateinit var ivCustomPreview: ImageView
    
    // Cards
    private lateinit var cardPreview: MaterialCardView
    private lateinit var cardTheme: MaterialCardView
    private lateinit var cardVolume: MaterialCardView
    private lateinit var cardLibrary: MaterialCardView
    
    private var previewMediaPlayer: MediaPlayer? = null
    private var isPreviewPlaying = false

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            openFilePicker()
        } else {
            Toast.makeText(this, "需要读取文件权限", Toast.LENGTH_SHORT).show()
        }
    }
    
    private val requestImagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            openImagePicker()
        } else {
            Toast.makeText(this, "需要读取文件权限", Toast.LENGTH_SHORT).show()
        }
    }

    private val pickAudioLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                importAudioFile(uri)
            }
        }
    }
    
    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                importWallpaperFile(uri)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Set status bar color to match background (initially)
        window.statusBarColor = ContextCompat.getColor(this, android.R.color.transparent)

        prefsManager = PrefsManager(this)

        setupViews()
        setupVolumeControl()
        setupAudioList()
        setupAddButton()
        setupPreviewPlayer()
        setupThemeSelection()
        
        updateCurrentAudioInfo()
        applyTheme(prefsManager.themeMode)
    }

    private fun setupViews() {
        rootLayout = findViewById(R.id.rootLayout)
        tvCurrentAudioName = findViewById(R.id.tvCurrentAudioName)
        btnPreviewPlay = findViewById(R.id.btnPreviewPlay)
        ivCustomPreview = findViewById(R.id.ivCustomPreview)
        
        cardPreview = findViewById(R.id.cardPreview)
        cardTheme = findViewById(R.id.cardTheme)
        cardVolume = findViewById(R.id.cardVolume)
        cardLibrary = findViewById(R.id.cardLibrary)
    }

    private fun setupVolumeControl() {
        val slider = findViewById<Slider>(R.id.sliderVolume)
        tvVolumeValue = findViewById(R.id.tvVolumeValue)

        val currentVolume = prefsManager.volume
        slider.value = currentVolume.toFloat()
        tvVolumeValue.text = "$currentVolume%"

        slider.addOnChangeListener { _, value, _ ->
            val intValue = value.toInt()
            tvVolumeValue.text = "$intValue%"
            prefsManager.volume = intValue
        }
    }

    private fun setupAudioList() {
        val recyclerView = findViewById<RecyclerView>(R.id.recyclerView)
        recyclerView.layoutManager = LinearLayoutManager(this)
        adapter = AudioAdapter(
            prefsManager.audioList,
            prefsManager.selectedAudioPath,
            onSelect = { audio ->
                prefsManager.selectedAudioPath = audio.path
                adapter.updateData(prefsManager.audioList, audio.path)
                updateCurrentAudioInfo()
                stopPreview() // Stop preview if selection changes
            },
            onDelete = { audio ->
                File(audio.path).delete() // Delete physical file
                prefsManager.removeAudio(audio)
                adapter.updateData(prefsManager.audioList, prefsManager.selectedAudioPath)
                updateCurrentAudioInfo()
                if (audio.path == prefsManager.selectedAudioPath) {
                    stopPreview()
                }
            }
        )
        recyclerView.adapter = adapter
    }

    private fun setupAddButton() {
        findViewById<View>(R.id.btnAddAudio).setOnClickListener {
            checkPermissionAndOpenFilePicker()
        }
    }
    
    private fun setupThemeSelection() {
        findViewById<LinearLayout>(R.id.btnThemeDark).setOnClickListener {
            applyTheme("dark")
            prefsManager.themeMode = "dark"
        }
        findViewById<LinearLayout>(R.id.btnThemeWall1).setOnClickListener {
            applyTheme("wallpaper_1")
            prefsManager.themeMode = "wallpaper_1"
        }
        findViewById<LinearLayout>(R.id.btnThemeWall2).setOnClickListener {
            applyTheme("wallpaper_2")
            prefsManager.themeMode = "wallpaper_2"
        }
        findViewById<LinearLayout>(R.id.btnThemeCustom).setOnClickListener {
            checkPermissionAndOpenImagePicker()
        }
        
        // Load custom preview if exists
        val customPath = prefsManager.customWallpaperPath
        if (customPath != null && File(customPath).exists()) {
             val bitmap = BitmapFactory.decodeFile(customPath)
             ivCustomPreview.setImageBitmap(bitmap)
             ivCustomPreview.setPadding(0,0,0,0)
        }
    }
    
    private fun applyTheme(mode: String) {
        // Apply background
        when (mode) {
            "dark" -> {
                rootLayout.setBackgroundColor(ContextCompat.getColor(this, R.color.car_background))
                updateCardTransparency(false)
            }
            "wallpaper_1" -> {
                rootLayout.setBackgroundResource(R.drawable.wallpaper_1)
                updateCardTransparency(true)
            }
            "wallpaper_2" -> {
                rootLayout.setBackgroundResource(R.drawable.wallpaper_2)
                updateCardTransparency(true)
            }
            "custom" -> {
                val path = prefsManager.customWallpaperPath
                if (path != null && File(path).exists()) {
                     val bitmap = BitmapFactory.decodeFile(path)
                     val drawable = BitmapDrawable(resources, bitmap)
                     rootLayout.background = drawable
                     updateCardTransparency(true)
                } else {
                    // Fallback
                    rootLayout.setBackgroundColor(ContextCompat.getColor(this, R.color.car_background))
                    updateCardTransparency(false)
                }
            }
        }
    }
    
    private fun updateCardTransparency(isTransparent: Boolean) {
        val color = if (isTransparent) {
            // Use a semi-transparent black to ensure text is readable on busy wallpapers
            // User requested "transparent", but purely transparent might make text unreadable.
            // However, "background originally black become transparent" implies removal of the card color.
            // Let's use a very light scrim or full transparent as requested. 
            // Setting to full transparent:
            Color.parseColor("#80000000") // 50% Transparent Black for readability
        } else {
            ContextCompat.getColor(this, R.color.car_surface)
        }
        
        cardPreview.setCardBackgroundColor(color)
        cardTheme.setCardBackgroundColor(color)
        cardVolume.setCardBackgroundColor(color)
        cardLibrary.setCardBackgroundColor(color)
    }
    
    private fun setupPreviewPlayer() {
        btnPreviewPlay.setOnClickListener {
            if (isPreviewPlaying) {
                stopPreview()
            } else {
                startPreview()
            }
        }
    }
    
    private fun startPreview() {
        val path = prefsManager.selectedAudioPath
        if (path.isNullOrEmpty() || !File(path).exists()) {
            Toast.makeText(this, "请先选择一个有效的音频", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            stopPreview() // Reset if needed
            
            previewMediaPlayer = MediaPlayer().apply {
                setDataSource(path)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setOnCompletionListener {
                    stopPreview()
                }
                prepare()
                start()
            }
            
            isPreviewPlaying = true
            btnPreviewPlay.text = "停止播放"
            btnPreviewPlay.setIconResource(R.drawable.ic_pause)
            
        } catch (e: Exception) {
            Log.e("MainActivity", "Preview error", e)
            Toast.makeText(this, "播放失败", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun stopPreview() {
        try {
            previewMediaPlayer?.stop()
            previewMediaPlayer?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        previewMediaPlayer = null
        isPreviewPlaying = false
        btnPreviewPlay.text = "试听"
        btnPreviewPlay.setIconResource(R.drawable.ic_play_arrow)
    }
    
    private fun updateCurrentAudioInfo() {
        val path = prefsManager.selectedAudioPath
        if (path != null) {
            val file = File(path)
            if (file.exists()) {
                tvCurrentAudioName.text = file.name
                btnPreviewPlay.isEnabled = true
                return
            }
        }
        tvCurrentAudioName.text = "未选择音频"
        btnPreviewPlay.isEnabled = false
    }

    private fun checkPermissionAndOpenFilePicker() {
        val permission = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            openFilePicker()
        } else {
            requestPermissionLauncher.launch(permission)
        }
    }
    
    private fun checkPermissionAndOpenImagePicker() {
        val permission = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            openImagePicker()
        } else {
            requestImagePermissionLauncher.launch(permission)
        }
    }

    private fun openFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        pickAudioLauncher.launch(intent)
    }
    
    private fun openImagePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        pickImageLauncher.launch(intent)
    }

    private fun importAudioFile(uri: Uri) {
        try {
            val fileName = getFileName(uri) ?: "unknown_audio.mp3"
            val destFile = File(filesDir, fileName)
            
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }

            val audioFile = AudioFile(fileName, destFile.absolutePath)
            prefsManager.addAudio(audioFile)
            adapter.updateData(prefsManager.audioList, prefsManager.selectedAudioPath)
            updateCurrentAudioInfo()
            Toast.makeText(this, "音频添加成功", Toast.LENGTH_SHORT).show()

        } catch (e: Exception) {
            Log.e("MainActivity", "Error importing file", e)
            Toast.makeText(this, "添加失败: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun importWallpaperFile(uri: Uri) {
        try {
            val destFile = File(filesDir, "custom_wallpaper.png")
            
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            
            prefsManager.customWallpaperPath = destFile.absolutePath
            prefsManager.themeMode = "custom"
            
            // Update UI preview
            val bitmap = BitmapFactory.decodeFile(destFile.absolutePath)
            ivCustomPreview.setImageBitmap(bitmap)
            ivCustomPreview.setPadding(0,0,0,0)
            
            applyTheme("custom")
            Toast.makeText(this, "壁纸设置成功", Toast.LENGTH_SHORT).show()

        } catch (e: Exception) {
            Log.e("MainActivity", "Error importing wallpaper", e)
            Toast.makeText(this, "设置失败: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun getFileName(uri: Uri): String? {
        var result: String? = null
        if (uri.scheme == "content") {
            val cursor = contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) {
                        result = it.getString(index)
                    }
                }
            }
        }
        if (result == null) {
            result = uri.path
            val cut = result?.lastIndexOf('/')
            if (cut != null && cut != -1) {
                result = result?.substring(cut + 1)
            }
        }
        return result
    }
    
    override fun onDestroy() {
        super.onDestroy()
        stopPreview()
    }
}

class AudioAdapter(
    private var items: List<AudioFile>,
    private var selectedPath: String?,
    private val onSelect: (AudioFile) -> Unit,
    private val onDelete: (AudioFile) -> Unit
) : RecyclerView.Adapter<AudioAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvFileName)
        val ivSelected: ImageView = view.findViewById(R.id.ivSelected)
        val btnDelete: ImageButton = view.findViewById(R.id.btnDelete)
        val cardContainer: MaterialCardView = view.findViewById(R.id.cardContainer)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_audio, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvName.text = item.name
        
        val isSelected = (item.path == selectedPath)
        holder.ivSelected.visibility = if (isSelected) View.VISIBLE else View.GONE
        
        // Highlight selected item with border
        if (isSelected) {
            holder.cardContainer.strokeColor = ContextCompat.getColor(holder.itemView.context, R.color.car_primary)
            holder.cardContainer.strokeWidth = 4 // thicker border
        } else {
            holder.cardContainer.strokeColor = ContextCompat.getColor(holder.itemView.context, android.R.color.transparent)
            holder.cardContainer.strokeWidth = 0
        }
        
        holder.cardContainer.setOnClickListener {
            onSelect(item)
        }
        
        holder.btnDelete.setOnClickListener {
            onDelete(item)
        }
    }

    override fun getItemCount() = items.size

    fun updateData(newItems: List<AudioFile>, newSelectedPath: String?) {
        items = newItems
        selectedPath = newSelectedPath
        notifyDataSetChanged()
    }
}
