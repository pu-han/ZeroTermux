package com.termux.zerocore.activity

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.example.xh_lib.utils.LogUtils
import com.example.xh_lib.utils.UUtils
import com.termux.R
import com.termux.zerocore.data.UsbFileData
import com.termux.zerocore.utils.FileIOUtils
import java.io.File
import java.io.FileOutputStream

/**
 * Single image/video picker backed by the system Photo Picker
 * (ActivityResultContracts.PickVisualMedia), replacing the unmaintained
 * support-library-era imagepicker dependency that required Jetifier.
 *
 * The picked content Uri is copied into the app cache because callers expect
 * a real File; no storage permission is needed for the Photo Picker.
 */
class ImageActivity : AppCompatActivity() {
    object ImageActivityFlgh {
        const val IMAGE_FLGH = "IMAGE"
        const val VIDEO_FLGH = "VIDEO"
        const val REQUEST_SELECT_IMAGE_CODE = 8889
        const val REQUEST_SELECT_VIDEO_CODE = 8888
    }

    private val TAG = "ImageActivity"
    private var isVideo = false

    private val pickMedia = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) {
            LogUtils.d(TAG, "pickMedia cancelled")
            finish()
            return@registerForActivityResult
        }
        // Copying can be hundreds of MB: never on the main thread, and
        // check the declared size before copying anything.
        val video = isVideo || intent?.action == ImageActivityFlgh.VIDEO_FLGH
        Thread {
            val declared = querySize(uri)
            val limit = if (video) 100L * 1024 * 1024 else 5L * 1024 * 1024
            if (declared > limit) {
                runOnUiThread {
                    UUtils.showMsg(UUtils.getString(R.string.image_size_error))
                    finish()
                }
                return@Thread
            }
            val file = copyToCache(uri)
            runOnUiThread {
                if (file == null) {
                    LogUtils.d(TAG, "pickMedia copy failed for $uri")
                    finish()
                    return@runOnUiThread
                }
                LogUtils.d(TAG, "pickMedia file=${file.absolutePath} size=${file.length()}")
                val tooLarge = if (video) FileIOUtils.isFileSize100Mb(file)
                               else FileIOUtils.isFileSize5Mb(file)
                if (tooLarge) {
                    UUtils.showMsg(UUtils.getString(R.string.image_size_error))
                    finish()
                    return@runOnUiThread
                }
                UsbFileData.get().getImageFileCheckListener()?.imageFile(file)
                finish()
            }
        }.start()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("isVideo", isVideo)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isVideo = savedInstanceState?.getBoolean("isVideo", false) ?: false
        setContentView(R.layout.activity_image)
        LogUtils.d(TAG, "onCreate intent action is:${intent?.action}")
        when (intent?.action) {
            ImageActivityFlgh.IMAGE_FLGH -> {
                isVideo = false
                pickMedia.launch(
                    PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        .build()
                )
            }
            ImageActivityFlgh.VIDEO_FLGH -> {
                isVideo = true
                pickMedia.launch(
                    PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        .build()
                )
            }
            else -> finish()
        }
    }

    private fun querySize(uri: Uri): Long {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && cursor.moveToFirst() && !cursor.isNull(index)) cursor.getLong(index) else -1L
            } ?: -1L
        } catch (e: Exception) {
            -1L
        }
    }

    private fun copyToCache(uri: Uri): File? {
        return try {
            var displayName = "picked_${System.currentTimeMillis()}"
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) {
                    cursor.getString(index)?.let { displayName = it }
                }
            }
            val dir = File(cacheDir, "picked-media").apply { mkdirs() }
            val target = File(dir, displayName.replace(Regex("[^A-Za-z0-9._-]"), "_"))
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            } ?: return null
            target
        } catch (e: Exception) {
            LogUtils.d(TAG, "copyToCache error: ${e.message}")
            null
        }
    }
}
