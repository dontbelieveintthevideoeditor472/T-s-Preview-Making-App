package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ExportStorageHelper(private val context: Context) {

    fun getExportsDir(): File {
        val dir = File(context.filesDir, "previews")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getTempOutputFile(): File {
        val dir = File(context.cacheDir, "previews")
        if (!dir.exists()) dir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(dir, "preview_$stamp.mp4")
    }

    suspend fun promoteTempToExport(
        tempFile: File,
        tvSimModeLabel: String,
    ): ExportedPreview = withContext(Dispatchers.IO) {
        val targetFile = File(getExportsDir(), tempFile.name)
        tempFile.copyTo(targetFile, overwrite = true)
        tempFile.delete()
        buildExportedPreviewFromFile(targetFile, savedToPreviews = false, tvSimModeLabel = tvSimModeLabel)
    }

    suspend fun listSavedExports(): List<ExportedPreview> = withContext(Dispatchers.IO) {
        val dir = getExportsDir()
        val files = dir.listFiles { file -> file.isFile && file.extension.equals("mp4", ignoreCase = true) }
            ?: emptyArray()
        files.sortedByDescending { it.lastModified() }
            .map { buildExportedPreviewFromFile(it, savedToPreviews = false, tvSimModeLabel = "TVSim") }
    }

    suspend fun saveToPublicPreviews(preview: ExportedPreview): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceFile = preview.localPath?.let(::File)
                ?: error("Export file not found on device")
            require(sourceFile.exists()) { "Export file is missing" }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, preview.fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "video/mp4")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Previews")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val destUri = resolver.insert(collection, values)
                    ?: error("Could not create destination in Downloads/Previews")
                resolver.openOutputStream(destUri)?.use { output ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(output)
                    }
                } ?: error("Could not open output stream")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(destUri, doneValues, null, null)
                destUri
            } else {
                val extDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Previews")
                if (!extDir.exists()) extDir.mkdirs()
                val destFile = File(extDir, preview.fileName)
                sourceFile.copyTo(destFile, overwrite = true)
                Uri.fromFile(destFile)
            }
        }
    }

    suspend fun copyToUri(preview: ExportedPreview, destinationUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val sourceFile = preview.localPath?.let(::File)
                    ?: error("Export file not found")
                require(sourceFile.exists()) { "Export file is missing" }
                context.contentResolver.openOutputStream(destinationUri)?.use { output ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(output)
                    }
                } ?: error("Unable to write to chosen location")
                Unit
            }
        }

    fun getShareableUri(preview: ExportedPreview): Uri? {
        preview.contentUri?.let { return it }
        val file = preview.localPath?.let(::File) ?: return null
        if (!file.exists()) return null
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }

    fun sharePreview(preview: ExportedPreview): Boolean {
        val uri = getShareableUri(preview) ?: return false
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share Preview").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        return true
    }

    suspend fun deleteExport(preview: ExportedPreview): Boolean = withContext(Dispatchers.IO) {
        val file = preview.localPath?.let(::File) ?: return@withContext false
        if (file.exists()) file.delete() else false
    }

    private fun buildExportedPreviewFromFile(
        file: File,
        savedToPreviews: Boolean,
        tvSimModeLabel: String,
    ): ExportedPreview {
        var durationMs = 0L
        var width = 0
        var height = 0
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }
        return ExportedPreview(
            id = file.name,
            fileName = file.name,
            localPath = file.absolutePath,
            contentUri = null,
            durationMs = durationMs,
            sizeBytes = file.length(),
            width = width,
            height = height,
            createdAtMs = file.lastModified(),
            savedToPreviews = savedToPreviews,
            tvSimModeLabel = tvSimModeLabel,
        )
    }
}
