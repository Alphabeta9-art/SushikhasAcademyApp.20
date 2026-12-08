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
import com.example.sushikhasacademyapp.UploadItem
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

object GoogleDriveStorageService {

    // --- CLOUDINARY CONFIGURATION (100% Free - 25GB Storage & Fast CDN) ---
    // Change these values with your Cloudinary credentials:
    var CLOUDINARY_CLOUD_NAME: String = "xjjv2y43" // Replace with your Cloud Name
    var CLOUDINARY_UPLOAD_PRESET: String = "sushiksha_preset" // Replace with your Unsigned Preset Name

    const val GOOGLE_DRIVE_FOLDER_ID = "1NON-AjsYRC9-cfd3f8W-aXKRJrYESKs6"
    const val GOOGLE_DRIVE_API_KEY = "AIzaSyBMfiNv7mNpRcOspusVUii2XjKPiBIRsx4"
    const val GOOGLE_OAUTH_CLIENT_ID = "719401769275-h3uchtrptbnsfsps5fgptk04ngj5k63h.apps.googleusercontent.com"

    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    fun getGoogleDriveDirectDownloadUrl(driveFileId: String): String {
        return "https://drive.google.com/uc?export=download&id=$driveFileId"
    }

    fun getGoogleDriveThumbnailUrl(driveFileId: String): String {
        return "https://lh3.googleusercontent.com/d/$driveFileId"
    }

    fun getGoogleDriveViewUrl(driveFileId: String): String {
        return "https://drive.google.com/file/d/$driveFileId/view"
    }

    fun extractDriveFileId(urlOrId: String): String? {
        val trimmed = urlOrId.trim()
        return when {
            trimmed.contains("/file/d/") -> trimmed.substringAfter("/file/d/").substringBefore("/").substringBefore("?")
            trimmed.contains("id=") -> trimmed.substringAfter("id=").substringBefore("&")
            trimmed.contains("/folders/") -> trimmed.substringAfter("/folders/").substringBefore("/").substringBefore("?")
            trimmed.matches(Regex("^[a-zA-Z0-9_-]{20,}$")) -> trimmed
            else -> null
        }
    }

    fun canonicalBatchKey(batchTitle: String): String {
        return batchTitle.trim().substringBefore("(").trim().lowercase()
    }

    suspend fun getOrCreateBatchSubfolderId(batchTitle: String): String? = withContext(Dispatchers.IO) {
        try {
            val cleanBatch = batchTitle.trim().substringBefore("(").trim()
            val cleanKey = cleanBatch.lowercase()

            val queryUrl = "https://www.googleapis.com/drive/v3/files?q='$GOOGLE_DRIVE_FOLDER_ID'+in+parents+and+mimeType='application/vnd.google-apps.folder'+and+trashed=false&key=$GOOGLE_DRIVE_API_KEY&fields=files(id,name)"
            val req = Request.Builder().url(queryUrl).get().build()
            val resp = client.newCall(req).execute()
            val body = resp.body?.string().orEmpty()

            if (resp.isSuccessful && body.isNotBlank()) {
                val json = JSONObject(body)
                val files = json.optJSONArray("files")
                if (files != null) {
                    var bestMatchId: String? = null
                    for (i in 0 until files.length()) {
                        val folder = files.getJSONObject(i)
                        val folderName = folder.optString("name").trim()
                        val folderKey = folderName.lowercase()
                        if (folderKey == cleanKey) {
                            return@withContext folder.optString("id")
                        }
                        if (cleanKey.contains(folderKey) || folderKey.contains(cleanKey)) {
                            bestMatchId = folder.optString("id")
                        }
                    }
                    if (bestMatchId != null) {
                        return@withContext bestMatchId
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return@withContext null
    }

    suspend fun fetchFilesForBatch(batchTitle: String): List<UploadItem> = withContext(Dispatchers.IO) {
        val list = mutableListOf<UploadItem>()
        try {
            val subfolderId = getOrCreateBatchSubfolderId(batchTitle)
            if (subfolderId.isNullOrBlank()) {
                return@withContext emptyList()
            }
            val url = "https://www.googleapis.com/drive/v3/files?q='$subfolderId'+in+parents+and+mimeType!='application/vnd.google-apps.folder'+and+trashed=false&key=$GOOGLE_DRIVE_API_KEY&fields=files(id,name,mimeType)"
            val request = Request.Builder().url(url).get().build()
            val response = client.newCall(request).execute()
            val body = response.body?.string().orEmpty()

            if (response.isSuccessful && body.isNotBlank()) {
                val json = JSONObject(body)
                val files = json.optJSONArray("files")
                if (files != null) {
                    for (i in 0 until files.length()) {
                        val file = files.getJSONObject(i)
                        val id = file.optString("id")
                        val name = file.optString("name") ?: "Study Document"
                        val mime = file.optString("mimeType") ?: ""
                        val isImg = mime.startsWith("image/")
                        val directUrl = if (isImg) getGoogleDriveThumbnailUrl(id) else getGoogleDriveDirectDownloadUrl(id)

                        list.add(
                            UploadItem(
                                id = id,
                                title = name,
                                meta = if (isImg) "Google Drive Photo • Image" else "Google Drive PDF • Document",
                                isImage = isImg,
                                imageUri = directUrl
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return@withContext list
    }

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
                val scale = if (width > maxDim || height > maxDim) {
                    maxDim.toFloat() / maxOf(width, height)
                } else 1.0f

                val scaledBitmap = if (scale < 1.0f) {
                    Bitmap.createScaledBitmap(
                        bitmap,
                        (width * scale).toInt(),
                        (height * scale).toInt(),
                        true
                    )
                } else bitmap

                val outStream = ByteArrayOutputStream()
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 75, outStream)
                val compressedBytes = outStream.toByteArray()
                return Pair(compressedBytes, "image/jpeg")
            }
        } catch (_: Exception) {}

        return Pair(rawBytes, mimeType)
    }

    /**
     * Uploads the selected file directly to Cloudinary (Free Cloud Storage) and logs it in Firestore for the batch.
     */
    suspend fun uploadToGoogleDriveServer(
        context: Context,
        fileUri: Uri,
        title: String,
        batchTitle: String,
        isImage: Boolean
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            // Require authenticated user for file uploads
            val currentUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
            if (currentUser == null) {
                return@withContext Pair(false, "Authentication required to upload study materials.")
            }

            val cleanTitle = title.trim()
            val canonicalBatch = batchTitle.trim().substringBefore("(").trim()
            val cleanBatch = canonicalBatch.replace(Regex("[^a-zA-Z0-9_]"), "_")
            val fileExt = if (cleanTitle.contains(".")) "" else if (isImage) ".jpg" else ".pdf"
            val cleanFileName = cleanTitle.replace(Regex("[^a-zA-Z0-9_.-]"), "_") + fileExt

            val (bytes, mimeType) = compressImageIfNeeded(context, fileUri)

            if (bytes.isEmpty()) {
                return@withContext Pair(false, "Could not read selected file from device.")
            }

            // Validate file size limit (50 MB)
            val maxSizeBytes = 50 * 1024 * 1024
            if (bytes.size > maxSizeBytes) {
                return@withContext Pair(false, "File size exceeds 50 MB limit.")
            }

            // Validate file extension/MIME type
            val allowedMimeTypes = listOf(
                "image/", "application/pdf", "application/msword",
                "application/vnd.openxmlformats-officedocument",
                "text/plain"
            )
            if (!allowedMimeTypes.any { mimeType.lowercase().startsWith(it) }) {
                return@withContext Pair(false, "File format ($mimeType) is not allowed.")
            }

            // 1. PRIMARY: Direct Cloudinary Upload
            if (CLOUDINARY_CLOUD_NAME.isNotBlank() && CLOUDINARY_UPLOAD_PRESET.isNotBlank() && CLOUDINARY_CLOUD_NAME != "dqx123abc") {
                try {
                    val uploadUrl = "https://api.cloudinary.com/v1_1/$CLOUDINARY_CLOUD_NAME/auto/upload"
                    val requestBody = MultipartBody.Builder()
                        .setType(MultipartBody.FORM)
                        .addFormDataPart("upload_preset", CLOUDINARY_UPLOAD_PRESET)
                        .addFormDataPart("folder", "sushiksha_batches/$cleanBatch")
                        .addFormDataPart(
                            "file",
                            cleanFileName,
                            bytes.toRequestBody(mimeType.toMediaTypeOrNull())
                        )
                        .build()

                    val req = Request.Builder().url(uploadUrl).post(requestBody).build()
                    val resp = client.newCall(req).execute()
                    val respStr = resp.body?.string().orEmpty()

                    if (resp.isSuccessful && respStr.isNotBlank()) {
                        val json = JSONObject(respStr)
                        val secureUrl = json.optString("secure_url").ifBlank { json.optString("url") }
                        if (secureUrl.isNotBlank()) {
                            val uploadData = hashMapOf(
                                "title" to cleanTitle,
                                "meta" to if (isImage) "Cloud Photo • Image" else "Study Material • PDF Document",
                                "isImage" to isImage,
                                "imageUri" to secureUrl,
                                "serverType" to "Cloudinary",
                                "batchTitle" to canonicalBatch,
                                "batchKey" to canonicalBatch.lowercase(),
                                "createdAt" to com.google.firebase.Timestamp.now()
                            )
                            FirebaseFirestore.getInstance().collection("batch_uploads").add(uploadData).await()
                            return@withContext Pair(true, "Document uploaded exclusively to $canonicalBatch!")
                        }
                    } else if (respStr.isNotBlank()) {
                        val errorObj = JSONObject(respStr).optJSONObject("error")
                        val errMsg = errorObj?.optString("message") ?: "Cloudinary error: ${resp.code}"
                        return@withContext Pair(false, errMsg)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            // 2. Direct embedded storage for notes, photos, and files under 900 KB
            // Guarantees immediate upload without third-party setup
            if (bytes.size <= 900 * 1024) {
                val base64Data = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val dataUri = "data:$mimeType;base64,$base64Data"

                val uploadData = hashMapOf(
                    "title" to cleanTitle,
                    "meta" to if (isImage) "Class Photo • Image" else "Class Notes • PDF Document",
                    "isImage" to isImage,
                    "imageUri" to dataUri,
                    "serverType" to "DirectDocument",
                    "batchTitle" to canonicalBatch,
                    "batchKey" to canonicalBatch.lowercase(),
                    "createdAt" to com.google.firebase.Timestamp.now()
                )

                FirebaseFirestore.getInstance().collection("batch_uploads").add(uploadData).await()
                return@withContext Pair(true, "Document uploaded exclusively to $canonicalBatch!")
            }

            // 3. Fallback instructions for large files
            val sizeKb = bytes.size / 1024
            return@withContext Pair(
                false,
                "File is ${sizeKb} KB. Please add your Cloudinary Cloud Name & Upload Preset in GoogleDriveStorageService.kt to upload files of any size!"
            )
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext Pair(false, "Upload error: ${e.localizedMessage ?: "Unknown error"}")
        }
    }

    suspend fun registerGoogleDriveLinkForBatch(
        title: String,
        driveUrlOrId: String,
        batchTitle: String,
        isImage: Boolean
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val cleanTitle = title.trim()
            val canonicalBatch = batchTitle.trim().substringBefore("(").trim()
            val driveFileId = extractDriveFileId(driveUrlOrId)

            val downloadUrl = if (!driveFileId.isNullOrBlank()) {
                if (isImage) getGoogleDriveThumbnailUrl(driveFileId) else getGoogleDriveDirectDownloadUrl(driveFileId)
            } else {
                driveUrlOrId.trim()
            }

            val uploadData = hashMapOf(
                "title" to cleanTitle,
                "meta" to if (isImage) "Google Drive Photo • Image" else "Google Drive Document • PDF",
                "isImage" to isImage,
                "imageUri" to downloadUrl,
                "driveFileId" to (driveFileId ?: ""),
                "serverType" to "GoogleDriveLink",
                "batchTitle" to canonicalBatch,
                "batchKey" to canonicalBatch.lowercase(),
                "createdAt" to com.google.firebase.Timestamp.now()
            )

            FirebaseFirestore.getInstance().collection("batch_uploads").add(uploadData).await()
            return@withContext Pair(true, "Document linked to $canonicalBatch successfully!")
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext Pair(false, "Failed to link file: ${e.localizedMessage ?: "Please try again"}")
        }
    }

    private fun saveToPublicDownloads(
        context: Context,
        fileName: String,
        isImage: Boolean,
        bytes: ByteArray
    ): Uri? {
        return try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val mime = if (isImage || fileName.endsWith(".jpg") || fileName.endsWith(".jpeg") || fileName.endsWith(".png")) "image/jpeg" else "application/pdf"
                val contentValues = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SushikshaAcademy")
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { it.write(bytes) }
                }
                uri
            } else {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val academyDir = File(downloadsDir, "SushikshaAcademy").apply { mkdirs() }
                val targetFile = File(academyDir, fileName)
                targetFile.writeBytes(bytes)
                androidx.core.content.FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    targetFile
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun downloadFromGoogleDriveServer(
        context: Context,
        title: String,
        fileUrlOrData: String,
        isImage: Boolean
    ) {
        try {
            val cleanTitle = title.trim().replace(Regex("[^a-zA-Z0-9_.-]"), "_")
            val fileName = if (cleanTitle.contains(".")) cleanTitle else if (isImage) "$cleanTitle.jpg" else "$cleanTitle.pdf"

            if (fileUrlOrData.isBlank()) {
                Toast.makeText(context, "Download link is empty.", Toast.LENGTH_SHORT).show()
                return
            }

            if (fileUrlOrData.startsWith("data:")) {
                val base64Data = fileUrlOrData.substringAfter("base64,")
                val bytes = Base64.decode(base64Data, Base64.DEFAULT)

                val savedUri = saveToPublicDownloads(context, fileName, isImage, bytes)
                if (savedUri != null) {
                    Toast.makeText(context, "Saved $fileName to Downloads/SushikshaAcademy!", Toast.LENGTH_LONG).show()
                    val mime = if (isImage || fileName.endsWith(".jpg") || fileName.endsWith(".jpeg") || fileName.endsWith(".png")) "image/*" else "application/pdf"
                    val openIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                        setDataAndType(savedUri, mime)
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(android.content.Intent.createChooser(openIntent, "Open Study Material"))
                } else {
                    Toast.makeText(context, "Failed to save file to Downloads.", Toast.LENGTH_SHORT).show()
                }
            } else {
                var directUrl = if (fileUrlOrData.contains("drive.google.com")) {
                    val fileId = extractDriveFileId(fileUrlOrData)
                    if (fileId != null) getGoogleDriveDirectDownloadUrl(fileId) else fileUrlOrData
                } else fileUrlOrData

                if (directUrl.startsWith("http://")) {
                    directUrl = directUrl.replace("http://", "https://")
                }

                Toast.makeText(context, "Downloading $fileName...", Toast.LENGTH_SHORT).show()

                CoroutineScope(Dispatchers.IO).launch {
                    var savedUri: Uri? = null
                    var errorDetail: String? = null

                    try {
                        val req = Request.Builder()
                            .url(directUrl)
                            .header("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                            .build()

                        val response = client.newCall(req).execute()
                        if (response.isSuccessful && response.body != null) {
                            val bytes = response.body!!.bytes()
                            if (bytes.isNotEmpty()) {
                                savedUri = saveToPublicDownloads(context, fileName, isImage, bytes)
                            } else {
                                errorDetail = "Downloaded file was empty"
                            }
                        } else {
                            val code = response.code
                            errorDetail = if (code == 404 || code == 403) {
                                "Cloudinary returned HTTP $code (Check Cloudinary -> Settings -> Security -> uncheck 'PDF and ZIP delivery restriction')"
                            } else {
                                "HTTP $code ${response.message}"
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        errorDetail = e.localizedMessage ?: "Connection error"
                    }

                    if (savedUri != null) {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, "Saved $fileName to Downloads/SushikshaAcademy!", Toast.LENGTH_LONG).show()
                            try {
                                val mime = if (isImage || fileName.endsWith(".jpg") || fileName.endsWith(".jpeg") || fileName.endsWith(".png")) "image/*" else "application/pdf"
                                val openIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                                    setDataAndType(savedUri, mime)
                                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(android.content.Intent.createChooser(openIntent, "Open Study Material"))
                            } catch (_: Exception) {}
                        }
                    } else {
                        val finalErr = errorDetail ?: "Download failed"
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, "Download failed: $finalErr", Toast.LENGTH_LONG).show()
                            try {
                                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                                File(downloadsDir, "SushikshaAcademy").mkdirs()

                                val request = DownloadManager.Request(directUrl.toUri()).apply {
                                    setTitle("Downloading $fileName")
                                    setDescription("Sushiksha English Academy Study Material")
                                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                    setDestinationInExternalPublicDir(
                                        Environment.DIRECTORY_DOWNLOADS,
                                        "SushikshaAcademy/$fileName"
                                    )
                                    addRequestHeader("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                                    val mime = if (isImage || fileName.endsWith(".jpg") || fileName.endsWith(".jpeg") || fileName.endsWith(".png")) "image/*" else if (fileName.endsWith(".pdf")) "application/pdf" else "application/octet-stream"
                                    setMimeType(mime)
                                    setAllowedOverMetered(true)
                                    setAllowedOverRoaming(true)
                                }
                                val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                                manager.enqueue(request)
                            } catch (_: Exception) {}
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Download error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun uploadProfileImageToCloudinary(
        context: Context,
        fileUri: Uri
    ): String? = withContext(Dispatchers.IO) {
        try {
            val currentUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
            val uid = currentUser?.uid ?: return@withContext null
            val (bytes, mimeType) = compressImageIfNeeded(context, fileUri)
            if (bytes.isEmpty()) return@withContext null

            if (CLOUDINARY_CLOUD_NAME.isNotBlank() && CLOUDINARY_UPLOAD_PRESET.isNotBlank()) {
                val uploadUrl = "https://api.cloudinary.com/v1_1/$CLOUDINARY_CLOUD_NAME/image/upload"
                val requestBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("upload_preset", CLOUDINARY_UPLOAD_PRESET)
                    .addFormDataPart("folder", "sushiksha_profiles")
                    .addFormDataPart(
                        "file",
                        "profile_${uid}.jpg",
                        bytes.toRequestBody(mimeType.toMediaTypeOrNull())
                    )
                    .build()

                val req = Request.Builder().url(uploadUrl).post(requestBody).build()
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
            }
            return@withContext null
        } catch (_: Exception) {
            return@withContext null
        }
    }
}
