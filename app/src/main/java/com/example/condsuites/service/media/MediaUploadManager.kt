package com.example.condsuites.service.media

import android.content.Context
import android.net.Uri
import com.example.condsuites.utils.uploadFileToCloudinary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

object MediaUploadManager {

    suspend fun saveMediaLocally(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return@withContext null
            val fileDir = File(context.filesDir, "media")
            if (!fileDir.exists()) fileDir.mkdirs()
            
            var ext = "jpg"
            val mimeType = context.contentResolver.getType(uri)
            if (mimeType != null) {
                when {
                    mimeType.contains("pdf") -> ext = "pdf"
                    mimeType.contains("png") -> ext = "png"
                    mimeType.contains("video") || mimeType.contains("mp4") -> ext = "mp4"
                }
            } else {
                val path = uri.path ?: ""
                val pathExt = path.substringAfterLast('.', "")
                if (pathExt.isNotBlank()) ext = pathExt
            }

            val fileName = "media_${System.currentTimeMillis()}.$ext"
            val localFile = File(fileDir, fileName)
            
            val outputStream = FileOutputStream(localFile)
            inputStream.copyTo(outputStream)
            
            inputStream.close()
            outputStream.close()
            
            localFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun uploadMedia(context: Context, localPath: String): String? = withContext(Dispatchers.IO) {
        try {
            val file = File(localPath)
            if (!file.exists()) return@withContext null

            val uri = Uri.fromFile(file)
            return@withContext suspendCancellableCoroutine<String?> { continuation ->
                uploadFileToCloudinary(context, uri) { url ->
                    if (continuation.isActive) {
                        continuation.resume(url)
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}