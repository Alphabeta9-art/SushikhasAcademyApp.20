package com.example.sushikhasacademyapp.data

import android.app.DownloadManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.util.Base64
import android.widget.Toast
import androidx.core.net.toUri
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * All study-material / photo storage goes through Cloudinary (unsigned upload preset).
 * Metadata (title, batch, URL) is stored in the Firestore "batch_uploads" collection.
 */
object CloudinaryStorageService {

    const val CLOUDINARY_CLOUD_NAME: String = "xjjv2y43"
    const val CLOUDINARY_UPLOAD_PRESET: String = "sushiksha_preset"

    private const val MAX_FILE_BYTES = 50 * 1024 * 1024 // 50 MB app limit; Cloudinary may enforce a lower one on your plan

    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    fun canonicalBatchKey(batchTitle: String): String =
        batchTitle.trim().substringBefore("(").trim().lowercase()

    private fun compressImageIfNeeded(context: Context, uri: Uri): Pair<ByteArray, String> {
        val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
        val inputStream = context.contentResolver.openInputStream(uri)
        val rawBytes = inputStream?.readBytes() ?: byteArrayOf()
        inputStream?.close()

        if (!mimeType.startsWith("image") || rawBytes.size < 500 * 1024) {
            return Pair(rawBytes, mimeType)
        }

        try {
            val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            if (bitmap != null) {
                val maxDim = 1400
                val width = bitmap.width
                val height = bitmap.height
                val scale = if (width > maxDim || height > maxDim) maxDim.toFloat() / maxOf(width, height) else 1.0f
                val scaled = if (scale < 1.0f) {
                    Bitmap.createScaledBitmap(bitmap, (width * scale).toInt(), (height * scale).toInt(), true)
                } else bitmap
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 75, out)
                return Pair(out.toByteArray(), "image/jpeg")
            }
        } catch (_: Exception) {}

        return Pair(rawBytes, mimeType)
    }

    /** Uploads a PDF / document / photo to Cloudinary and records it in Firestore for the batch. */
    suspend fun uploadStudyMaterial(
        context: Context,
        fileUri: Uri,
        title: String,
        batchTitle: String,
        isImage: Boolean
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser == null) {
                return@withContext Pair(false, "Authentication required to upload study materials.")
            }

            val cleanTitle = title.trim()
            val canonicalBatch = batchTitle.trim().substringBefore("(").trim()
            val cleanBatch = canonicalBatch.replace(Regex("[^a-zA-Z0-9_]"), "_")
            val fileExt = if (cleanTitle.contains(".")) "" else if (isImage) ".jpg" else ".pdf"
            val cleanFileName = cleanTitle.replace(Regex("[^a-zA-Z0-9_.-]"), "_") + fileExt

            val (bytes, mimeType) = compressImageIfNeeded(context, fileUri)
            if (bytes.isEmpty()) return@withContext Pair(false, "Could not read selected file from device.")
            if (bytes.size > MAX_FILE_BYTES) return@withContext Pair(false, "File size exceeds 50 MB limit.")

            val allowed = listOf(
                "image/", "application/pdf", "application/msword",
                "application/vnd.openxmlformats-officedocument", "text/plain"
            )
            if (!allowed.any { mimeType.lowercase().startsWith(it) }) {
                return@withContext Pair(false, "File format ($mimeType) is not allowed.")
            }

            val uploadUrl = "https://api.cloudinary.com/v1_1/$CLOUDINARY_CLOUD_NAME/auto/upload"
            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("upload_preset", CLOUDINARY_UPLOAD_PRESET)
                .addFormDataPart("folder", "sushiksha_batches/$cleanBatch")
                .addFormDataPart("file", cleanFileName, bytes.toRequestBody(mimeType.toMediaTypeOrNull()))
                .build()

            val resp = client.newCall(Request.Builder().url(uploadUrl).post(requestBody).build()).execute()
            val respStr = resp.body?.string().orEmpty()

            if (!resp.isSuccessful) {
                val msg = try {
                    JSONObject(respStr).optJSONObject("error")?.optString("message")
                } catch (_: Exception) { null }
                return@withContext Pair(false, "Cloudinary upload failed (HTTP ${resp.code}): ${msg ?: "unknown error"}")
            }

            val json = JSONObject(respStr)
            val secureUrl = json.optString("secure_url").ifBlank { json.optString("url") }
            if (secureUrl.isBlank()) {
                return@withContext Pair(false, "Cloudinary did not return a file URL.")
            }

            val uploadData = hashMapOf(
                "title" to cleanTitle,
                "meta" to if (isImage) "Cloud Photo • Image" else "Study Material • PDF Document",
                "isImage" to isImage,
                "imageUri" to secureUrl,
                "publicId" to json.optString("public_id"),
                "serverType" to "Cloudinary",
                "batchTitle" to canonicalBatch,
                "batchKey" to canonicalBatch.lowercase(),
                "createdAt" to com.google.firebase.Timestamp.now()
            )
            FirebaseFirestore.getInstance().collection("batch_uploads").add(uploadData).await()
            return@withContext Pair(true, "Uploaded to $canonicalBatch!")
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext Pair(false, "Upload error: ${e.localizedMessage ?: "Unknown error"}")
        }
    }

    /** Saves a pasted Cloudinary (or any https) file link to the batch, without uploading. */
    suspend fun attachLinkToBatch(
        title: String,
        url: String,
        batchTitle: String,
        isImage: Boolean
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val link = url.trim()
            if (!link.startsWith("https://")) {
                return@withContext Pair(false, "Please paste a valid https:// link.")
            }
            val canonicalBatch = batchTitle.trim().substringBefore("(").trim()
            val uploadData = hashMapOf(
                "title" to title.trim(),
                "meta" to if (isImage) "Cloud Photo • Image" else "Study Material • PDF Document",
                "isImage" to isImage,
                "imageUri" to link,
                "serverType" to "Link",
                "batchTitle" to canonicalBatch,
                "batchKey" to canonicalBatch.lowercase(),
                "createdAt" to com.google.firebase.Timestamp.now()
            )
            FirebaseFirestore.getInstance().collection("batch_uploads").add(uploadData).await()
            return@withContext Pair(true, "Linked to $canonicalBatch!")
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext Pair(false, "Failed to link file: ${e.localizedMessage ?: "Please try again"}")
        }
    }

    private fun saveToPublicDownloads(context: Context, fileName: String, isImage: Boolean, bytes: ByteArray): Uri? {
        return try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val mime = if (isImage || fileName.endsWith(".jpg") || fileName.endsWith(".jpeg") || fileName.endsWith(".png")) "image/jpeg" else "application/pdf"
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SushikshaAcademy")
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) resolver.openOutputStream(uri)?.use { it.write(bytes) }
                uri
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "SushikshaAcademy").apply { mkdirs() }
                val target = File(dir, fileName)
                target.writeBytes(bytes)
                androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun openSaved(context: Context, uri: Uri, fileName: String, isImage: Boolean) {
        try {
            val mime = if (isImage || fileName.endsWith(".jpg") || fileName.endsWith(".jpeg") || fileName.endsWith(".png")) "image/*" else "application/pdf"
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(android.content.Intent.createChooser(intent, "Open Study Material"))
        } catch (_: Exception) {}
    }

    /** Downloads a Cloudinary file URL (or an old embedded data: record) into Downloads/SushikshaAcademy. */
    fun downloadFile(context: Context, title: String, fileUrlOrData: String, isImage: Boolean) {
        try {
            val cleanTitle = title.trim().replace(Regex("[^a-zA-Z0-9_.-]"), "_")
            val fileName = if (cleanTitle.contains(".")) cleanTitle else if (isImage) "$cleanTitle.jpg" else "$cleanTitle.pdf"

            if (fileUrlOrData.isBlank()) {
                Toast.makeText(context, "Download link is empty.", Toast.LENGTH_SHORT).show()
                return
            }

            // Older uploads that were embedded directly in Firestore
            if (fileUrlOrData.startsWith("data:")) {
                val bytes = Base64.decode(fileUrlOrData.substringAfter("base64,"), Base64.DEFAULT)
                val saved = saveToPublicDownloads(context, fileName, isImage, bytes)
                if (saved != null) {
                    Toast.makeText(context, "Saved $fileName to Downloads/SushikshaAcademy!", Toast.LENGTH_LONG).show()
                    openSaved(context, saved, fileName, isImage)
                } else {
                    Toast.makeText(context, "Failed to save file to Downloads.", Toast.LENGTH_SHORT).show()
                }
                return
            }

            val directUrl = fileUrlOrData.replace("http://", "https://")
            Toast.makeText(context, "Downloading $fileName...", Toast.LENGTH_SHORT).show()

            CoroutineScope(Dispatchers.IO).launch {
                var saved: Uri? = null
                var error: String? = null
                try {
                    val req = Request.Builder().url(directUrl).build()
                    val response = client.newCall(req).execute()
                    if (response.isSuccessful && response.body != null) {
                        val bytes = response.body!!.bytes()
                        if (bytes.isNotEmpty()) saved = saveToPublicDownloads(context, fileName, isImage, bytes)
                        else error = "Downloaded file was empty"
                    } else {
                        val code = response.code
                        error = if (code == 401 || code == 403 || code == 404) {
                            "Cloudinary returned HTTP $code (Cloudinary → Settings → Security → untick 'Restricted media types' for PDF)"
                        } else "HTTP $code ${response.message}"
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    error = e.localizedMessage ?: "Connection error"
                }

                withContext(Dispatchers.Main) {
                    if (saved != null) {
                        Toast.makeText(context, "Saved $fileName to Downloads/SushikshaAcademy!", Toast.LENGTH_LONG).show()
                        openSaved(context, saved, fileName, isImage)
                    } else {
                        Toast.makeText(context, "Download failed: ${error ?: "unknown error"}", Toast.LENGTH_LONG).show()
                        try {
                            val request = DownloadManager.Request(directUrl.toUri()).apply {
                                setTitle("Downloading $fileName")
                                setDescription("Sushiksha English Academy Study Material")
                                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "SushikshaAcademy/$fileName")
                                setAllowedOverMetered(true)
                                setAllowedOverRoaming(true)
                            }
                            (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                        } catch (_: Exception) {}
                    }
                }
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Download error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    /** Uploads a profile picture to Cloudinary and saves the URL on the user's Firestore documents. */
    suspend fun uploadProfileImage(context: Context, fileUri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: return@withContext null
            val (bytes, mimeType) = compressImageIfNeeded(context, fileUri)
            if (bytes.isEmpty()) return@withContext null

            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("upload_preset", CLOUDINARY_UPLOAD_PRESET)
                .addFormDataPart("folder", "sushiksha_profiles")
                .addFormDataPart("file", "profile_${uid}.jpg", bytes.toRequestBody(mimeType.toMediaTypeOrNull()))
                .build()
            val req = Request.Builder()
                .url("https://api.cloudinary.com/v1_1/$CLOUDINARY_CLOUD_NAME/image/upload")
                .post(requestBody).build()
            val resp = client.newCall(req).execute()
            val respStr = resp.body?.string().orEmpty()

            if (resp.isSuccessful && respStr.isNotBlank()) {
                val json = JSONObject(respStr)
                val secureUrl = json.optString("secure_url").ifBlank { json.optString("url") }
                if (secureUrl.isNotBlank()) {
                    try {
                        val db = FirebaseFirestore.getInstance()
                        db.collection("users").document(uid).update("photoUrl", secureUrl, "photo", secureUrl)
                        db.collection("Users").document(uid).update("photoUrl", secureUrl, "photo", secureUrl)
                    } catch (_: Exception) {}
                    return@withContext secureUrl
                }
            }
            return@withContext null
        } catch (_: Exception) {
            return@withContext null
        }
    }
}
