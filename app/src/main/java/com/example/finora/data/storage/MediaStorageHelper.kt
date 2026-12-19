package com.example.finora.data.storage

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Manages receipt and asset photos inside app-private internal storage.
 * Zero broad storage permissions are needed (uses Photo Picker / Camera FileProvider).
 */
class MediaStorageHelper(private val context: Context) {

    fun receiptsDir(): File = File(context.filesDir, "receipts").apply { mkdirs() }
    fun assetsDir(): File = File(context.filesDir, "assets").apply { mkdirs() }
    fun cameraCacheDir(): File = File(context.cacheDir, "camera").apply { mkdirs() }
    fun exportsCacheDir(): File = File(context.cacheDir, "exports").apply { mkdirs() }

    /**
     * Copies a selected gallery or camera URI into app-private internal storage.
     * Returns the absolute file path saved inside filesDir.
     */
    fun saveImageFromUri(sourceUri: Uri, folder: String = "receipts"): String? {
        return runCatching {
            val targetDir = if (folder == "assets") assetsDir() else receiptsDir()
            val fileName = "${folder}_${UUID.randomUUID()}.jpg"
            val destFile = File(targetDir, fileName)
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            if (destFile.length() == 0L) {
                destFile.delete()
                return null
            }
            destFile.absolutePath
        }.getOrNull()
    }

    /**
     * Saves raw bytes (e.g., when restoring from backup ZIP) into the appropriate private folder.
     */
    fun saveAttachmentBytes(relativeName: String, bytes: ByteArray, folder: String = "receipts"): String {
        val targetDir = if (folder == "assets") assetsDir() else receiptsDir()
        val safeName = File(relativeName).name.ifBlank { "${folder}_${UUID.randomUUID()}.jpg" }
        val destFile = File(targetDir, safeName)
        destFile.writeBytes(bytes)
        return destFile.absolutePath
    }

    fun createCameraCaptureUri(): Pair<Uri, File> {
        val tempFile = File(cameraCacheDir(), "capture_${System.currentTimeMillis()}.jpg")
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, tempFile)
        return uri to tempFile
    }

    fun deleteFileIfExists(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return runCatching {
            val file = File(path)
            if (file.exists() && isInsidePrivateStorage(file)) {
                file.delete()
            } else {
                false
            }
        }.getOrDefault(false)
    }

    private fun isInsidePrivateStorage(file: File): Boolean {
        val canonical = file.canonicalPath
        val filesRoot = context.filesDir.canonicalPath
        val cacheRoot = context.cacheDir.canonicalPath
        return canonical.startsWith(filesRoot) || canonical.startsWith(cacheRoot)
    }

    fun listAllAttachmentFiles(): List<File> {
        val r = receiptsDir().listFiles()?.filter { it.isFile }.orEmpty()
        val a = assetsDir().listFiles()?.filter { it.isFile }.orEmpty()
        return r + a
    }

    fun getFileProviderUri(file: File): Uri {
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}
