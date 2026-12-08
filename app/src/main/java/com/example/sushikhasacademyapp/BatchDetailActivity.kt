package com.example.sushikhasacademyapp

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.sushikhasacademyapp.data.LocalTestManager
import com.example.sushikhasacademyapp.data.FullTestModel
import com.example.sushikhasacademyapp.data.ExtendedQuestion
import com.example.sushikhasacademyapp.data.StudentSubmission
import com.example.sushikhasacademyapp.data.BatchLeaderboardEntry
import com.example.sushikhasacademyapp.ui.animation.*
import com.example.sushikhasacademyapp.ui.theme.SushikhasAcademyAppTheme
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class BatchDetailActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val batchTitle = intent.getStringExtra("BATCH_TITLE") ?: "Morning English Speaking Batch"
        val batchTiming = intent.getStringExtra("BATCH_TIMING") ?: "8:30 AM - 10:00 AM (Mon, Sat)"
        val isAdminIntent = intent.getBooleanExtra("IS_ADMIN", false)

        setContent {
            val context = LocalContext.current
            val effectiveIsAdmin = isAdminIntent || LoginPrefs.isAdmin(context)

            SushikhasAcademyAppTheme {
                BatchDetailScreen(
                    batchTitle = batchTitle,
                    batchTiming = batchTiming,
                    isAdmin = effectiveIsAdmin,
                    onBack = { finish() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchDetailScreen(
    batchTitle: String,
    batchTiming: String,
    isAdmin: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val currentUser = FirebaseAuth.getInstance().currentUser
    val userEmail = LoginPrefs.getUserEmail(context).ifBlank { currentUser?.email.orEmpty() }
    val studentUid = currentUser?.uid ?: userEmail.replace(".", "_")

    var isEnrolled by remember { mutableStateOf(isAdmin) }
    var isCheckingEnrollment by remember { mutableStateOf(!isAdmin) }

    LaunchedEffect(studentUid, batchTitle) {
        if (isAdmin) {
            isEnrolled = true
            isCheckingEnrollment = false
            return@LaunchedEffect
        }
        try {
            val canonicalTarget = batchTitle.trim().lowercase().substringBefore("(").trim()
            val checkEnrollmentInDoc: (com.google.firebase.firestore.DocumentSnapshot) -> Boolean = { doc ->
                val list = (doc.data?.get("enrolledBatches") as? List<*>)?.mapNotNull { it?.toString() }
                list?.any {
                    val clean = it.trim().lowercase().substringBefore("(").trim()
                    clean == canonicalTarget ||
                        it.trim().equals(batchTitle.trim(), ignoreCase = true) ||
                        clean.contains(canonicalTarget) ||
                        canonicalTarget.contains(clean)
                } ?: false
            }

            val db = FirebaseFirestore.getInstance()
            // 1. Try document by studentUid
            val docSnap = db.collection("users").document(studentUid).get().await()
            if (docSnap.exists() && checkEnrollmentInDoc(docSnap)) {
                isEnrolled = true
                isCheckingEnrollment = false
                return@LaunchedEffect
            }

            // 2. Try query by email in users collection
            if (userEmail.isNotBlank()) {
                val emailSnap = db.collection("users").whereEqualTo("email", userEmail.trim().lowercase()).get().await()
                if (emailSnap.isEmpty == false && checkEnrollmentInDoc(emailSnap.documents.first())) {
                    isEnrolled = true
                    isCheckingEnrollment = false
                    return@LaunchedEffect
                }

                // 3. Try query by email in Users collection
                val capitalSnap = db.collection("Users").whereEqualTo("email", userEmail.trim().lowercase()).get().await()
                if (capitalSnap.isEmpty == false && checkEnrollmentInDoc(capitalSnap.documents.first())) {
                    isEnrolled = true
                    isCheckingEnrollment = false
                    return@LaunchedEffect
                }
            }

            isEnrolled = false
            isCheckingEnrollment = false
        } catch (_: Exception) {
            // If network verification fails, default to allowing if already authenticated
            isEnrolled = true
            isCheckingEnrollment = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(batchTitle, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1)
                        Text(batchTiming, style = MaterialTheme.typography.bodySmall, color = Color(0xFF16A34A))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFFF8FAFC))
            )
        }
    ) { padding ->
        if (isCheckingEnrollment) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color(0xFF16A34A))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Verifying batch enrollment...", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
                }
            }
        } else if (!isEnrolled) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(Color(0xFFF1F5F9)),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Access Restricted",
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            "Batch Access Restricted",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            "You are not registered in $batchTitle. Files and class documents in this batch are strictly accessible to enrolled students only.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF64748B),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Button(
                            onClick = onBack,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Return to Dashboard")
                        }
                    }
                }
            }
        } else {
            var selectedTab by remember { mutableIntStateOf(0) } // 0: Uploads, 1: Details, 2: Tests, 3: Announcements, 4: Schedule

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(Color(0xFFF1F5F9))
            ) {
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.White,
                    contentColor = Color(0xFF16A34A),
                    edgePadding = 8.dp
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Uploads", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Details", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Quiz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Tests", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Announcements", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                    Tab(
                        selected = selectedTab == 4,
                        onClick = { selectedTab = 4 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Schedule", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            if (targetState > initialState) {
                                (slideInHorizontally { width -> width } + fadeIn(tween(280)))
                                    .togetherWith(slideOutHorizontally { width -> -width } + fadeOut(tween(280)))
                            } else {
                                (slideInHorizontally { width -> -width } + fadeIn(tween(280)))
                                    .togetherWith(slideOutHorizontally { width -> width } + fadeOut(tween(280)))
                            }
                        },
                        label = "BatchTabTransition"
                    ) { tab ->
                        when (tab) {
                            0 -> BatchUploadsSection(batchTitle, isAdmin)
                            1 -> BatchDetailsSection(batchTitle, batchTiming, isAdmin)
                            2 -> BatchTestsSection(batchTitle, isAdmin)
                            3 -> BatchAnnouncementsSection(batchTitle, isAdmin)
                            4 -> BatchScheduleSection(batchTitle, isAdmin)
                        }
                    }
                }
            }
        }
    }
}

data class UploadItem(
    val id: String = "",
    val title: String,
    val meta: String,
    val isImage: Boolean = false,
    val imageUri: String? = null
)

fun openDocumentInBrowserOrApp(context: android.content.Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Could not open document: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}

fun downloadStudyMaterial(context: android.content.Context, downloadUrl: String, fileName: String, isImage: Boolean = false) {
    if (downloadUrl.isBlank()) {
        Toast.makeText(context, "Invalid download link.", Toast.LENGTH_SHORT).show()
        return
    }
    com.example.sushikhasacademyapp.data.CloudinaryStorageService.downloadFile(
        context = context,
        title = fileName,
        fileUrlOrData = downloadUrl,
        isImage = isImage
    )
}

fun downloadDocumentFromData(context: android.content.Context, item: UploadItem) {
    try {
        val uriStr = item.imageUri.orEmpty()
        if (uriStr.startsWith("data:")) {
            com.example.sushikhasacademyapp.data.CloudinaryStorageService.downloadFile(
                context = context,
                title = item.title,
                fileUrlOrData = uriStr,
                isImage = item.isImage
            )
        } else if (uriStr.startsWith("http://") || uriStr.startsWith("https://")) {
            downloadStudyMaterial(context, uriStr, item.title, item.isImage)
        } else if (uriStr.startsWith("content://")) {
            val inputStream = context.contentResolver.openInputStream(Uri.parse(uriStr))
            val bytes = inputStream?.readBytes()
            inputStream?.close()

            if (bytes != null) {
                val downloadsDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                val academyDir = java.io.File(downloadsDir, "SushikshaAcademy").apply { mkdirs() }
                val cleanTitle = item.title.replace(Regex("[^a-zA-Z0-9_.-]"), "_")
                val fileName = if (cleanTitle.contains(".")) cleanTitle else if (item.isImage) "$cleanTitle.jpg" else "$cleanTitle.pdf"
                val targetFile = java.io.File(academyDir, fileName)

                targetFile.writeBytes(bytes)
                Toast.makeText(context, "Saved $fileName to Downloads/SushikshaAcademy!", Toast.LENGTH_LONG).show()

                val fileUri = androidx.core.content.FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    targetFile
                )
                val openIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(fileUri, if (item.isImage) "image/*" else "application/pdf")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(openIntent, "Open Study Material"))
            } else {
                Toast.makeText(context, "Downloaded ${item.title} to storage!", Toast.LENGTH_SHORT).show()
            }
        } else {
            downloadStudyMaterial(context, uriStr, item.title, item.isImage)
        }
    } catch (e: Exception) {
        Toast.makeText(context, "Download failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun BatchUploadsSection(batchTitle: String, isAdmin: Boolean) {
    val context = LocalContext.current
    var showUploadDialog by remember { mutableStateOf(false) }
    var fullScreenPhotoUri by remember { mutableStateOf<String?>(null) }
    var itemToDelete by remember { mutableStateOf<UploadItem?>(null) }

    var uploadsList by remember { mutableStateOf<List<UploadItem>>(emptyList()) }
    var isLoadingDocuments by remember { mutableStateOf(true) }

    LaunchedEffect(batchTitle) {
        isLoadingDocuments = true
        try {
            val canonicalCurrentBatch = batchTitle.trim().substringBefore("(").trim().lowercase()

            // Real-time listener for Firestore uploads strictly for this batch
            val db = FirebaseFirestore.getInstance()
            db.collection("batch_uploads")
                .addSnapshotListener { snapshot, _ ->
                    val remoteUploads = mutableListOf<UploadItem>()
                    if (snapshot != null) {
                        val firestoreItems = snapshot.documents.mapNotNull { doc ->
                            val docBatch = (doc.getString("batchTitle") ?: "").trim().substringBefore("(").trim().lowercase()
                            val docBatchKey = (doc.getString("batchKey") ?: "").trim().lowercase()

                            // STRICT BATCH ISOLATION: Must exactly match this batch's canonical title
                            val isMatch = (docBatchKey.isNotBlank() && docBatchKey == canonicalCurrentBatch) ||
                                    (docBatch.isNotBlank() && docBatch == canonicalCurrentBatch)

                            if (isMatch) {
                                UploadItem(
                                    id = doc.id,
                                    title = doc.getString("title") ?: "Study Material",
                                    meta = doc.getString("meta") ?: "Uploaded Document",
                                    isImage = doc.getBoolean("isImage") ?: false,
                                    imageUri = doc.getString("imageUri")
                                )
                            } else null
                        }
                        remoteUploads.addAll(firestoreItems)
                    }
                    val combined = remoteUploads.distinctBy { it.id.ifBlank { it.title } }
                    uploadsList = combined
                    isLoadingDocuments = false
                }
        } catch (_: Exception) {
            isLoadingDocuments = false
        }
    }

    var selectedFileUri by remember { mutableStateOf<Uri?>(null) }
    var uploadTitleInput by remember { mutableStateOf("") }
    var isSelectedFileImage by remember { mutableStateOf(false) }
    var linkInput by remember { mutableStateOf("") }
    var uploadModeIndex by remember { mutableIntStateOf(0) } // 0: Device File, 1: Cloudinary / web link

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedFileUri = uri
            val type = context.contentResolver.getType(uri)
            isSelectedFileImage = type?.startsWith("image") == true
        }
    }

    if (itemToDelete != null) {
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text("Delete Document / Photo", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete '${itemToDelete!!.title}'? This will remove it permanently for this batch.") },
            confirmButton = {
                Button(
                    onClick = {
                        val item = itemToDelete!!
                        itemToDelete = null
                        if (item.id.isNotBlank()) {
                            try {
                                FirebaseFirestore.getInstance().collection("batch_uploads").document(item.id).delete()
                            } catch (_: Exception) {}
                        }
                        uploadsList = uploadsList.filter { it.id != item.id }
                        Toast.makeText(context, "Document removed successfully!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (fullScreenPhotoUri != null) {
        Dialog(
            onDismissRequest = { fullScreenPhotoUri = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.Black
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AsyncImage(
                        model = fullScreenPhotoUri,
                        contentDescription = "Full Screen Photo",
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.Fit
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = {
                                downloadStudyMaterial(context, fullScreenPhotoUri!!, "Class_Photo_${System.currentTimeMillis()}.jpg")
                            },
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.6f), CircleShape)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = "Download Photo", tint = Color.White)
                        }
                        IconButton(
                            onClick = { fullScreenPhotoUri = null },
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.6f), CircleShape)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }
            }
        }
    }

    // Only Admin can see and trigger Upload Dialog
    if (isAdmin && showUploadDialog) {
        var isUploading by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()

        AlertDialog(
            onDismissRequest = { if (!isUploading) showUploadDialog = false },
            title = {
                Column {
                    Text("Upload Study Document / Notes", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFDCFCE7)
                    ) {
                        Text(
                            text = "Batch: $batchTitle",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF14532D)
                        )
                    }
                }
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Upload source tabs: Device File or pasted link
                    TabRow(
                        selectedTabIndex = uploadModeIndex,
                        containerColor = Color(0xFFF1F5F9),
                        contentColor = Color(0xFF16A34A)
                    ) {
                        Tab(
                            selected = uploadModeIndex == 0,
                            onClick = { uploadModeIndex = 0 },
                            text = { Text("From Device", style = MaterialTheme.typography.labelMedium) }
                        )
                        Tab(
                            selected = uploadModeIndex == 1,
                            onClick = { uploadModeIndex = 1 },
                            text = { Text("Paste Link", style = MaterialTheme.typography.labelMedium) }
                        )
                    }

                    OutlinedTextField(
                        value = uploadTitleInput,
                        onValueChange = { uploadTitleInput = it },
                        label = { Text("Document / Notes Title") },
                        placeholder = { Text("e.g. Chapter 4 Grammar Notes") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (uploadModeIndex == 0) {
                        OutlinedButton(
                            onClick = { filePickerLauncher.launch("*/*") },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isUploading
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (selectedFileUri != null) "File Selected ✓" else "Pick PDF / Document / Photo")
                        }

                        if (selectedFileUri != null && isSelectedFileImage) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.LightGray),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = selectedFileUri,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = linkInput,
                            onValueChange = { linkInput = it },
                            label = { Text("File link (https://...)") },
                            placeholder = { Text("https://res.cloudinary.com/...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = isSelectedFileImage,
                                onCheckedChange = { isSelectedFileImage = it }
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("This link is an Image/Photo", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    if (isUploading) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color(0xFF16A34A))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Uploading & securing for $batchTitle...", style = MaterialTheme.typography.bodySmall, color = Color(0xFF16A34A))
                        }
                    }
                }
            },
            confirmButton = {
                val canSubmit = if (uploadModeIndex == 0) {
                    !isUploading && uploadTitleInput.isNotBlank() && selectedFileUri != null
                } else {
                    !isUploading && uploadTitleInput.isNotBlank() && linkInput.isNotBlank()
                }

                Button(
                    enabled = canSubmit,
                    onClick = {
                        val titleText = uploadTitleInput.trim()
                        val isImg = isSelectedFileImage
                        isUploading = true

                        scope.launch {
                            val (success, message) = if (uploadModeIndex == 0) {
                                val fileUri = selectedFileUri ?: return@launch
                                com.example.sushikhasacademyapp.data.CloudinaryStorageService.uploadStudyMaterial(
                                    context = context,
                                    fileUri = fileUri,
                                    title = titleText,
                                    batchTitle = batchTitle,
                                    isImage = isImg
                                )
                            } else {
                                com.example.sushikhasacademyapp.data.CloudinaryStorageService.attachLinkToBatch(
                                    title = titleText,
                                    url = linkInput.trim(),
                                    batchTitle = batchTitle,
                                    isImage = isImg
                                )
                            }
                            isUploading = false
                            if (success) {
                                showUploadDialog = false
                                uploadTitleInput = ""
                                selectedFileUri = null
                                linkInput = ""
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                ) {
                    Text(if (uploadModeIndex == 0) "Upload to Batch" else "Attach to Batch")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUploadDialog = false }, enabled = !isUploading) { Text("Cancel") }
            }
        )
    }

    val uploadScrollState = rememberScrollState()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(uploadScrollState),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ScrollProgressIndicator(scrollState = uploadScrollState)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Study Materials & Class Notes", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))
                    Text("Exclusive to registered students of $batchTitle", style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
                }

                // Strictly restricted: ONLY Admin can upload documents
                if (isAdmin) {
                    ElevatedButton(
                        onClick = { showUploadDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Upload Document", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (isLoadingDocuments) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp), color = Color(0xFF16A34A))
                }
            } else if (uploadsList.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(40.dp))
                        Text(
                            text = if (isAdmin) "No documents uploaded for this batch yet." else "No study materials uploaded for this batch yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF334155)
                        )
                        Text(
                            text = if (isAdmin) "Tap 'Upload Document' above to upload study notes, PDFs, or photos for students in $batchTitle."
                            else "Check back later! Notes and class documents uploaded by the admin will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }

            uploadsList.forEach { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .scrollEntranceEffect(uploadScrollState)
                        .clickable {
                            if (item.isImage && !item.imageUri.isNullOrEmpty()) {
                                fullScreenPhotoUri = item.imageUri
                            } else {
                                downloadDocumentFromData(context, item)
                            }
                        },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.isImage && item.imageUri != null) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.LightGray)
                            ) {
                                AsyncImage(
                                    model = item.imageUri,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        } else {
                            Icon(
                                imageVector = if (item.isImage) Icons.Default.Image else Icons.Default.PictureAsPdf,
                                contentDescription = null,
                                tint = if (item.isImage) Color(0xFF2563EB) else Color(0xFFDC2626),
                                modifier = Modifier.size(36.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))
                            Text(item.meta, style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
                        }

                        // Open / View in browser
                        if (!item.imageUri.isNullOrBlank() && (item.imageUri.startsWith("http://") || item.imageUri.startsWith("https://"))) {
                            IconButton(onClick = {
                                openDocumentInBrowserOrApp(context, item.imageUri)
                            }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open in Browser",
                                    tint = Color(0xFF2563EB)
                                )
                            }
                        }

                        // Download or View Photo button
                        IconButton(onClick = {
                            if (item.isImage && !item.imageUri.isNullOrEmpty()) {
                                fullScreenPhotoUri = item.imageUri
                            } else {
                                downloadDocumentFromData(context, item)
                            }
                        }) {
                            Icon(
                                imageVector = if (item.isImage) Icons.Default.Visibility else Icons.Default.Download,
                                contentDescription = "View/Download",
                                tint = Color(0xFF16A34A)
                            )
                        }

                        // Strictly restricted: ONLY Admin can delete documents
                        if (isAdmin) {
                            IconButton(onClick = { itemToDelete = item }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Document", tint = Color(0xFFDC2626))
                            }
                        }
                    }
                }
            }
        }
        ScrollToTopFAB(
            scrollState = uploadScrollState,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )
    }
}

data class SyllabusTopic(
    val id: String = "",
    val title: String,
    val isCompleted: Boolean = false
)

data class StudentUser(
    val id: String = "",
    val username: String = "",
    val email: String = "",
    val classLevel: String = "",
    val school: String = "",
    val dob: String = "",
    val exam: String = "",
    val attendedDays: Long = 24,
    val totalWorkingDays: Long = 30
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchDetailsSection(batchTitle: String, batchTiming: String, isAdmin: Boolean) {
    val context = LocalContext.current
    var isChecklistExpanded by remember { mutableStateOf(false) }
    var showAddTopicDialog by remember { mutableStateOf(false) }
    var newTopicInput by remember { mutableStateOf("") }

    // Student Specific Data
    val currentUser = FirebaseAuth.getInstance().currentUser
    val userEmail = LoginPrefs.getUserEmail(context).ifBlank { currentUser?.email.orEmpty() }
    val studentUid = currentUser?.uid ?: userEmail.replace(".", "_")

    var studentName by remember { mutableStateOf(userEmail.substringBefore("@")) }
    var studentClass by remember { mutableStateOf("") }
    var studentSchool by remember { mutableStateOf("") }
    var studentExam by remember { mutableStateOf("") }
    var totalWorkingDays by remember { mutableLongStateOf(30L) }
    var attendedDays by remember { mutableLongStateOf(24L) }

    var isPaymentHistoryExpanded by remember { mutableStateOf(false) }
    var batchFeeAmount by remember { mutableStateOf("800") }
    var adminUpiVpa by remember { mutableStateOf("sushiksha@upi") }
    var adminPayeeName by remember { mutableStateOf("Sushiksha English Academy") }
    var paymentRecords by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var showConfirmPaymentDialog by remember { mutableStateOf(false) }
    var upiTxnRefInput by remember { mutableStateOf("") }

    LaunchedEffect(batchTitle, studentUid, isAdmin) {
        val db = FirebaseFirestore.getInstance()
        try {
            db.collection("inquiry_pricing").document("config").get()
                .addOnSuccessListener { doc ->
                    if (doc != null && doc.exists()) {
                        adminUpiVpa = doc.getString("upiVpa") ?: "sushiksha@upi"
                        adminPayeeName = doc.getString("payeeName") ?: "Sushiksha English Academy"
                    }
                }

            db.collection("batch_pricing").document(batchTitle).get()
                .addOnSuccessListener { bDoc ->
                    if (bDoc != null && bDoc.exists()) {
                        val fee = bDoc.getString("feeAmount")
                        if (!fee.isNullOrBlank()) {
                            batchFeeAmount = fee
                        }
                    }
                }

            val query = if (isAdmin) {
                db.collection("payments").whereEqualTo("batchTitle", batchTitle)
            } else {
                db.collection("payments").whereEqualTo("batchTitle", batchTitle).whereEqualTo("studentUid", studentUid)
            }

            query.addSnapshotListener { snap, _ ->
                if (snap != null) {
                    paymentRecords = snap.documents.map { doc ->
                        val map = doc.data.orEmpty().toMutableMap()
                        map["id"] = doc.id
                        map
                    }
                }
            }
        } catch (_: Exception) {}
    }

    // Real-time listener for current student's personal details & attendance
    LaunchedEffect(studentUid) {
        try {
            val db = FirebaseFirestore.getInstance()
            db.collection("users").document(studentUid)
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null && snapshot.exists()) {
                        studentName = snapshot.getString("username") ?: studentName
                        studentClass = snapshot.getString("classLevel") ?: studentClass
                        studentSchool = snapshot.getString("school") ?: studentSchool
                        studentExam = snapshot.getString("exam") ?: studentExam
                        attendedDays = snapshot.getLong("attendedDays") ?: 24L
                        totalWorkingDays = snapshot.getLong("totalWorkingDays") ?: 30L
                    }
                }
        } catch (_: Exception) {}
    }

    var syllabusTopics by remember {
        mutableStateOf<List<SyllabusTopic>>(emptyList())
    }

    LaunchedEffect(batchTitle) {
        try {
            val db = FirebaseFirestore.getInstance()
            db.collection("batch_syllabus")
                .whereEqualTo("batchTitle", batchTitle)
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null && !snapshot.isEmpty) {
                        val remoteTopics = snapshot.documents.map { doc ->
                            SyllabusTopic(
                                id = doc.id,
                                title = doc.getString("title") ?: "Topic",
                                isCompleted = doc.getBoolean("isCompleted") ?: false
                            )
                        }
                        if (remoteTopics.isNotEmpty()) {
                            syllabusTopics = remoteTopics
                        }
                    } else if (snapshot != null && snapshot.isEmpty) {
                        val initialDefaults = listOf(
                            "Parts of Speech & Sentence Construction" to true,
                            "Subject-Verb Agreement & Concord Rules" to true,
                            "Active & Passive Voice Transformations" to true,
                            "Direct & Indirect Reported Speech" to true,
                            "Tenses & Aspect Mastery (Past, Present, Future)" to true,
                            "Phonetics, Pronunciation & Accent Training" to true,
                            "Vocabulary & Synonyms Builder (1000 Words)" to false,
                            "Public Speaking, Debates & Essay Writing" to false
                        )
                        initialDefaults.forEach { (topicTitle, isDone) ->
                            db.collection("batch_syllabus").add(
                                hashMapOf(
                                    "title" to topicTitle,
                                    "isCompleted" to isDone,
                                    "batchTitle" to batchTitle,
                                    "createdAt" to com.google.firebase.Timestamp.now()
                                )
                            )
                        }
                    }
                }
        } catch (_: Exception) {}
    }

    val completedCount = syllabusTopics.count { it.isCompleted }
    val totalCount = syllabusTopics.size.coerceAtLeast(1)
    val syllabusProgress = (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    val syllabusPercentageInt = (syllabusProgress * 100).toInt()

    val attendanceProgress = (attendedDays.toFloat() / totalWorkingDays.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val attendancePercentageInt = (attendanceProgress * 100).toInt()

    if (showAddTopicDialog) {
        AlertDialog(
            onDismissRequest = { showAddTopicDialog = false },
            title = { Text("Add Syllabus Topic (Teacher)", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newTopicInput,
                    onValueChange = { newTopicInput = it },
                    label = { Text("Topic Name / Title") },
                    placeholder = { Text("e.g. Chapter 9: Idioms & Phrases") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newTopicInput.isNotBlank()) {
                            val topicTitle = newTopicInput.trim()
                            val newTopic = SyllabusTopic(
                                id = System.currentTimeMillis().toString(),
                                title = topicTitle,
                                isCompleted = false
                            )
                            syllabusTopics = syllabusTopics + newTopic

                            try {
                                val db = FirebaseFirestore.getInstance()
                                db.collection("batch_syllabus").add(
                                    hashMapOf(
                                        "title" to topicTitle,
                                        "isCompleted" to false,
                                        "batchTitle" to batchTitle,
                                        "createdAt" to com.google.firebase.Timestamp.now()
                                    )
                                )
                            } catch (_: Exception) {}

                            Toast.makeText(context, "Topic added to syllabus!", Toast.LENGTH_SHORT).show()
                            showAddTopicDialog = false
                            newTopicInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                ) {
                    Text("Add Topic")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddTopicDialog = false }) { Text("Cancel") }
            }
        )
    }

    val detailsScrollState = rememberScrollState()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(detailsScrollState),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ScrollProgressIndicator(scrollState = detailsScrollState)

            // Card 1: Student Specific Profile Overview
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .scrollEntranceEffect(detailsScrollState),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("My Student Profile ($studentName)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))
                        if (isAdmin) {
                            IconButton(onClick = {
                                val intent = Intent(context, AdminStudentDetailsActivity::class.java).apply {
                                    putExtra("BATCH_TITLE", batchTitle)
                                }
                                context.startActivity(intent)
                            }) {
                                Icon(Icons.Default.ManageAccounts, contentDescription = "Manage Student Data", tint = Color(0xFF16A34A))
                            }
                        }
                    }
                    HorizontalDivider()

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = Color(0xFF16A34A))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Student Name", style = MaterialTheme.typography.labelMedium, color = Color(0xFF64748B))
                            Text(studentName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Class, contentDescription = null, tint = Color(0xFF16A34A))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Enrolled Batch & Timing", style = MaterialTheme.typography.labelMedium, color = Color(0xFF64748B))
                            Text("$batchTitle • $batchTiming", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (studentClass.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.School, contentDescription = null, tint = Color(0xFF16A34A))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Class / Education Level", style = MaterialTheme.typography.labelMedium, color = Color(0xFF64748B))
                                Text(studentClass, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (studentSchool.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AccountBalance, contentDescription = null, tint = Color(0xFF16A34A))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("School Name", style = MaterialTheme.typography.labelMedium, color = Color(0xFF64748B))
                                Text(studentSchool, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (isAdmin) {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(context, AdminStudentDetailsActivity::class.java).apply {
                                    putExtra("BATCH_TITLE", batchTitle)
                                }
                                context.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Manage All Student Details (Admin)", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Card 2: Universal Batch Syllabus Completion Tracker & Teacher To-Do Checklist
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .scrollEntranceEffect(detailsScrollState),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Syllabus Completion Bar", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))
                        Text("$syllabusPercentageInt%", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF16A34A))
                    }

                    LinearProgressIndicator(
                        progress = { syllabusProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = Color(0xFF16A34A),
                        trackColor = Color(0xFFE2E8F0)
                    )

                    Text("$syllabusPercentageInt% Syllabus Covered ($completedCount of $totalCount Topics Ticked)", style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))

                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isChecklistExpanded = !isChecklistExpanded }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Checklist, contentDescription = null, tint = Color(0xFF16A34A))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Teacher Syllabus To-Do Checklist ($completedCount/$totalCount)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                        }
                        Icon(
                            imageVector = if (isChecklistExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Toggle Syllabus Checklist"
                        )
                    }

                    AnimatedVisibility(visible = isChecklistExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            syllabusTopics.forEachIndexed { index, topic ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                ) {
                                    Checkbox(
                                        checked = topic.isCompleted,
                                        enabled = isAdmin,
                                        onCheckedChange = if (isAdmin) { checked ->
                                            val updatedTopic = topic.copy(isCompleted = checked)
                                            val newList = syllabusTopics.toMutableList()
                                            newList[index] = updatedTopic
                                            syllabusTopics = newList

                                            if (topic.id.isNotBlank()) {
                                                try {
                                                    val db = FirebaseFirestore.getInstance()
                                                    db.collection("batch_syllabus").document(topic.id)
                                                        .update("isCompleted", checked)
                                                } catch (_: Exception) {}
                                            }
                                        } else null,
                                        colors = CheckboxDefaults.colors(checkedColor = Color(0xFF16A34A))
                                    )
                                    Text(
                                        text = topic.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (topic.isCompleted) FontWeight.Normal else FontWeight.Medium,
                                        color = if (topic.isCompleted) Color.Gray else Color(0xFF0F172A),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable(enabled = isAdmin) {
                                                val updatedTopic = topic.copy(isCompleted = !topic.isCompleted)
                                                val newList = syllabusTopics.toMutableList()
                                                newList[index] = updatedTopic
                                                syllabusTopics = newList

                                                if (topic.id.isNotBlank()) {
                                                    try {
                                                        val db = FirebaseFirestore.getInstance()
                                                        db.collection("batch_syllabus").document(topic.id)
                                                            .update("isCompleted", updatedTopic.isCompleted)
                                                    } catch (_: Exception) {}
                                                }
                                            }
                                    )
                                    if (isAdmin) {
                                        IconButton(
                                            onClick = {
                                                if (topic.id.isNotBlank()) {
                                                    try {
                                                        FirebaseFirestore.getInstance().collection("batch_syllabus").document(topic.id).delete()
                                                    } catch (_: Exception) {}
                                                }
                                                syllabusTopics = syllabusTopics.filter { it.id != topic.id }
                                                Toast.makeText(context, "Syllabus topic removed!", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Remove Topic",
                                                tint = Color(0xFFDC2626),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (isAdmin) {
                                Spacer(modifier = Modifier.height(4.dp))
                                OutlinedButton(
                                    onClick = { showAddTopicDialog = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add New Syllabus Topic", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            // Card 3: Student Specific Attendance Percentage Bar
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .scrollEntranceEffect(detailsScrollState),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("My Student Attendance Bar", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))
                        Text(
                            "$attendancePercentageInt%",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (attendancePercentageInt >= 75) Color(0xFF16A34A) else Color(0xFFD97706)
                        )
                    }

                    LinearProgressIndicator(
                        progress = { attendanceProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = if (attendancePercentageInt >= 75) Color(0xFF16A34A) else Color(0xFFD97706),
                        trackColor = Color(0xFFE2E8F0)
                    )

                    Text(
                        "Present $attendedDays of $totalWorkingDays Working Days ($attendancePercentageInt%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF64748B)
                    )
                }
            }

            // Card 4: Batch Fee Payment via Installed UPI Apps (GPay, PhonePe, Paytm)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .scrollEntranceEffect(detailsScrollState),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Batch Fee Payment", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFDCFCE7))) {
                            Text("₹$batchFeeAmount / Month", modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color(0xFF15803D))
                        }
                    }
                    HorizontalDivider()

                    Text("Pay your monthly batch fee securely via installed UPI apps (Google Pay, PhonePe, Paytm, BHIM). Fee is paid directly to Admin account: $adminPayeeName ($adminUpiVpa).", style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))

                    Button(
                        onClick = {
                            com.example.sushikhasacademyapp.utils.BatchNotificationHelper.launchUpiPaymentApp(
                                context = context,
                                upiVpa = adminUpiVpa,
                                payeeName = adminPayeeName,
                                amountStr = batchFeeAmount,
                                transactionNote = "Batch Fee: $batchTitle ($studentName)"
                            )
                            showConfirmPaymentDialog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .bounceClick(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                    ) {
                        Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pay Batch Fee (₹$batchFeeAmount via GPay / PhonePe / Paytm)", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (showConfirmPaymentDialog) {
                AlertDialog(
                    onDismissRequest = { showConfirmPaymentDialog = false },
                    title = { Text("Record Completed Payment", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("After completing payment in your UPI App (GPay/PhonePe/Paytm), enter the UPI Ref No / Transaction ID below to add to your account records.", style = MaterialTheme.typography.bodySmall)
                            OutlinedTextField(
                                value = upiTxnRefInput,
                                onValueChange = { upiTxnRefInput = it },
                                label = { Text("UPI Ref / Transaction ID (Optional)") },
                                placeholder = { Text("e.g. 402918274109") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                val rNo = "RCP-${System.currentTimeMillis().toString().takeLast(6)}"
                                val tDate = java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())

                                val db = FirebaseFirestore.getInstance()
                                val paymentData = hashMapOf(
                                    "receiptNo" to rNo,
                                    "batchTitle" to batchTitle,
                                    "studentUid" to studentUid,
                                    "studentName" to studentName,
                                    "studentEmail" to userEmail,
                                    "amount" to batchFeeAmount,
                                    "status" to "PAID ✓",
                                    "txnRef" to upiTxnRefInput.trim(),
                                    "paymentDate" to tDate,
                                    "createdAt" to com.google.firebase.Timestamp.now()
                                )
                                db.collection("payments").add(paymentData)
                                showConfirmPaymentDialog = false
                                upiTxnRefInput = ""
                                Toast.makeText(context, "Full Payment recorded in your account history!", Toast.LENGTH_LONG).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                        ) {
                            Text("Confirm & Save Receipt")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showConfirmPaymentDialog = false }) { Text("Cancel") }
                    }
                )
            }

            // Card 5: Payment History & Details Dropdown (Private: Visible ONLY to Admin and Logged-In Student of this account)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .scrollEntranceEffect(detailsScrollState),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isPaymentHistoryExpanded = !isPaymentHistoryExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Payment History & Fee Records", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))
                            Text(
                                if (isAdmin) "Admin View (${paymentRecords.size} Records)" else "Private Account View (${paymentRecords.size} Payments)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF16A34A)
                            )
                        }
                        IconButton(onClick = { isPaymentHistoryExpanded = !isPaymentHistoryExpanded }) {
                            Icon(
                                imageVector = if (isPaymentHistoryExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "Toggle History",
                                tint = Color(0xFF16A34A)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = isPaymentHistoryExpanded,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HorizontalDivider()

                            if (paymentRecords.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = {
                                        try {
                                            val db = FirebaseFirestore.getInstance()
                                            paymentRecords.forEach { r ->
                                                val rId = r["id"]?.toString().orEmpty()
                                                if (rId.isNotBlank()) db.collection("payments").document(rId).delete()
                                            }
                                            Toast.makeText(context, "Payment history cleared!", Toast.LENGTH_SHORT).show()
                                        } catch (_: Exception) {}
                                    }) {
                                        Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Clear Payment History", color = Color(0xFFDC2626), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }

                            if (paymentRecords.isEmpty()) {
                                Text("No payment records found for this account in $batchTitle.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            } else {
                                paymentRecords.forEach { rec ->
                                    val recId = rec["id"]?.toString().orEmpty()
                                    val recStudentUid = rec["studentUid"]?.toString().orEmpty()
                                    val rNo = rec["receiptNo"]?.toString() ?: "RCP-000000"
                                    val sName = rec["studentName"]?.toString() ?: "Student"
                                    val amt = rec["amount"]?.toString() ?: "0"
                                    val pDate = rec["paymentDate"]?.toString() ?: "Recently"
                                    val status = rec["status"]?.toString() ?: "PAID ✓"
                                    val txnRef = rec["txnRef"]?.toString() ?: ""

                                    val isAccountOwner = !isAdmin && recStudentUid == studentUid

                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(rNo, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0284C7))

                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFDCFCE7))) {
                                                        Text(status, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color(0xFF15803D))
                                                    }

                                                    if (isAccountOwner) {
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        IconButton(
                                                            onClick = {
                                                                if (recId.isNotBlank()) {
                                                                    try {
                                                                        FirebaseFirestore.getInstance().collection("payments").document(recId).delete()
                                                                        Toast.makeText(context, "Payment record deleted from your history!", Toast.LENGTH_SHORT).show()
                                                                    } catch (_: Exception) {}
                                                                }
                                                            },
                                                            modifier = Modifier.size(24.dp)
                                                        ) {
                                                            Icon(Icons.Default.Delete, contentDescription = "Remove Record", tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                                                        }
                                                    }
                                                }
                                            }
                                            if (isAdmin) Text("Student: $sName", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                            Text("Amount Paid: ₹$amt", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Color(0xFF16A34A))
                                            if (txnRef.isNotBlank()) Text("UPI Ref: $txnRef", style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569))
                                            Text("Date: $pDate", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        ScrollToTopFAB(
            scrollState = detailsScrollState,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )
    }
}

data class QuestionModel(
    val text: String = "",
    val isMcq: Boolean = true,
    val optionA: String = "",
    val optionB: String = "",
    val optionC: String = "",
    val optionD: String = "",
    val correctAns: String = "Option A",
    val marks: Int = 2
)

data class TestModel(
    val id: String = "",
    val title: String,
    val isOnline: Boolean,
    val status: String,
    val isDone: Boolean = false,
    val userScore: String? = null,
    val questions: List<QuestionModel> = emptyList(),
    val date: String = "",
    val time: String = "",
    val location: String = "",
    val syllabus: String = "",
    val instructions: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchTestsSection(batchTitle: String, isAdmin: Boolean) {
    val context = LocalContext.current
    val currentUser = FirebaseAuth.getInstance().currentUser
    val userEmail = LoginPrefs.getUserEmail(context).ifBlank { currentUser?.email.orEmpty() }
    val studentUid = currentUser?.uid ?: userEmail.replace(".", "_").ifBlank { "guest_student" }
    var studentName by remember { mutableStateOf(userEmail.substringBefore("@").ifBlank { "Student" }) }

    LaunchedEffect(studentUid) {
        try {
            if (studentUid.isNotBlank()) {
                val doc = FirebaseFirestore.getInstance().collection("users").document(studentUid).get().await()
                if (doc.exists()) {
                    studentName = doc.getString("username") ?: studentName
                }
            }
        } catch (_: Exception) {}
    }

    var selectedSubTab by remember { mutableIntStateOf(0) } // 0: Tests, 1: Evaluations, 2: Leaderboard
    var showTestMakerDialog by remember { mutableStateOf(false) }
    var activePlayerTest by remember { mutableStateOf<FullTestModel?>(null) }
    var activeOfflineTestInfo by remember { mutableStateOf<FullTestModel?>(null) }
    var selectedSubmissionForEvaluation by remember { mutableStateOf<StudentSubmission?>(null) }
    var selectedSubmissionForResultView by remember { mutableStateOf<StudentSubmission?>(null) }
    var testToDelete by remember { mutableStateOf<FullTestModel?>(null) }
    var submissionToDelete by remember { mutableStateOf<StudentSubmission?>(null) }

    var testsList by remember { mutableStateOf<List<FullTestModel>>(emptyList()) }
    var submissionsList by remember { mutableStateOf<List<StudentSubmission>>(emptyList()) }

    LaunchedEffect(batchTitle) {
        testsList = LocalTestManager.getLocalTests(context, batchTitle)
        submissionsList = LocalTestManager.getLocalSubmissions(context, batchTitle)
    }

    LaunchedEffect(batchTitle) {
        try {
            val db = FirebaseFirestore.getInstance()
            val targetKey = LocalTestManager.canonicalKey(batchTitle)

            db.collection("batch_tests")
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null) {
                        val remoteTests = snapshot.documents.mapNotNull { doc ->
                            val docBatch = (doc.getString("batchTitle") ?: "").trim()
                            val docKey = LocalTestManager.canonicalKey(docBatch)
                            if (docKey.contains(targetKey) || targetKey.contains(docKey) || docKey.isBlank()) {
                                val qRawList = doc.get("questions") as? List<Map<String, Any>> ?: emptyList()
                                val qList = qRawList.mapIndexed { idx, qMap ->
                                    ExtendedQuestion(
                                        id = (qMap["id"] as? String) ?: "q_$idx",
                                        text = (qMap["text"] as? String) ?: "",
                                        isMcq = (qMap["isMcq"] as? Boolean) ?: true,
                                        optionA = (qMap["optionA"] as? String) ?: "",
                                        optionB = (qMap["optionB"] as? String) ?: "",
                                        optionC = (qMap["optionC"] as? String) ?: "",
                                        optionD = (qMap["optionD"] as? String) ?: "",
                                        correctAns = (qMap["correctAns"] as? String) ?: "Option A",
                                        marks = (qMap["marks"] as? Long)?.toInt() ?: (qMap["marks"] as? Int) ?: 5
                                    )
                                }

                                FullTestModel(
                                    id = doc.id,
                                    title = doc.getString("title") ?: "Online Test",
                                    batchTitle = docBatch.ifBlank { batchTitle },
                                    isOnline = doc.getBoolean("isOnline") ?: true,
                                    durationMins = (doc.getLong("durationMins") ?: 30L).toInt(),
                                    totalMaxMarks = (doc.getLong("totalMaxMarks") ?: 100L).toInt(),
                                    status = doc.getString("status") ?: "Active Now",
                                    questions = qList,
                                    date = doc.getString("date") ?: "",
                                    time = doc.getString("time") ?: "",
                                    location = doc.getString("location") ?: "",
                                    syllabus = doc.getString("syllabus") ?: "",
                                    instructions = doc.getString("instructions") ?: ""
                                )
                            } else null
                        }
                        testsList = remoteTests
                        LocalTestManager.saveTestsLocally(context, batchTitle, remoteTests)
                    }
                }

            db.collection("test_submissions")
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null) {
                        val remoteSubs = snapshot.documents.mapNotNull { doc ->
                            val docBatch = (doc.getString("batchTitle") ?: "").trim()
                            val docKey = LocalTestManager.canonicalKey(docBatch)
                            if (docKey.contains(targetKey) || targetKey.contains(docKey) || docKey.isBlank()) {
                                val ansMap = (doc.get("answersMap") as? Map<String, String>) ?: emptyMap()
                                val scRaw = (doc.get("scoresMap") as? Map<String, Any>) ?: emptyMap()
                                val scMap = scRaw.mapValues { (_, v) -> (v as? Long)?.toInt() ?: (v as? Int) ?: 0 }
                                val remMap = (doc.get("remarksMap") as? Map<String, String>) ?: emptyMap()

                                StudentSubmission(
                                    id = doc.id,
                                    testId = doc.getString("testId") ?: "",
                                    testTitle = doc.getString("testTitle") ?: "Test",
                                    batchTitle = docBatch,
                                    studentUid = doc.getString("studentUid") ?: "",
                                    studentName = doc.getString("studentName") ?: "Student",
                                    studentEmail = doc.getString("studentEmail") ?: "",
                                    answersMap = ansMap,
                                    scoresMap = scMap,
                                    remarksMap = remMap,
                                    autoMcqScore = (doc.getLong("autoMcqScore") ?: 0L).toInt(),
                                    totalScore = (doc.getLong("totalScore") ?: 0L).toInt(),
                                    maxMarks = (doc.getLong("maxMarks") ?: 0L).toInt(),
                                    percentage = doc.getDouble("percentage") ?: 0.0,
                                    status = doc.getString("status") ?: "Pending Evaluation",
                                    isInterrupted = doc.getBoolean("isInterrupted") ?: false,
                                    canRetake = doc.getBoolean("canRetake") ?: false,
                                    submittedAt = doc.getLong("submittedAt") ?: System.currentTimeMillis(),
                                    evaluatedAt = doc.getLong("evaluatedAt") ?: 0L
                                )
                            } else null
                        }
                        submissionsList = remoteSubs
                        remoteSubs.forEach { sub ->
                            LocalTestManager.saveSubmissionLocally(context, sub)
                        }
                    }
                }
        } catch (_: Exception) {}
    }

    if (testToDelete != null) {
        AlertDialog(
            onDismissRequest = { testToDelete = null },
            title = { Text("Delete Test / Assessment", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete '${testToDelete!!.title}'? This will permanently delete the test, all student grades, and recalculate the leaderboard.") },
            confirmButton = {
                Button(
                    onClick = {
                        val test = testToDelete!!
                        testToDelete = null
                        if (test.id.isNotBlank()) {
                            try {
                                val db = FirebaseFirestore.getInstance()
                                db.collection("batch_tests").document(test.id).delete()

                                // Delete all student submissions & grades associated with this test from Firestore
                                db.collection("test_submissions")
                                    .whereEqualTo("testId", test.id)
                                    .get()
                                    .addOnSuccessListener { snap ->
                                        for (doc in snap.documents) {
                                            doc.reference.delete()
                                        }
                                    }
                            } catch (_: Exception) {}
                        }
                        testsList = testsList.filter { it.id != test.id }
                        LocalTestManager.saveTestsLocally(context, batchTitle, testsList)

                        submissionsList = submissionsList.filter { it.testId != test.id }
                        LocalTestManager.deleteSubmissionsForTestLocally(context, batchTitle, test.id)

                        Toast.makeText(context, "Test and student results deleted successfully!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { testToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (submissionToDelete != null) {
        AlertDialog(
            onDismissRequest = { submissionToDelete = null },
            title = { Text("Delete Student Submission & Grade", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete the submission and grade for '${submissionToDelete!!.studentName}' in '${submissionToDelete!!.testTitle}'? This will remove their score and adjust the leaderboard.") },
            confirmButton = {
                Button(
                    onClick = {
                        val sub = submissionToDelete!!
                        submissionToDelete = null
                        if (sub.id.isNotBlank()) {
                            try {
                                FirebaseFirestore.getInstance().collection("test_submissions").document(sub.id).delete()
                            } catch (_: Exception) {}
                        }
                        submissionsList = submissionsList.filter { it.id != sub.id }
                        LocalTestManager.deleteSingleSubmissionLocally(context, batchTitle, sub.id)
                        Toast.makeText(context, "Submission for ${sub.studentName} deleted!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Delete Submission")
                }
            },
            dismissButton = {
                TextButton(onClick = { submissionToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showTestMakerDialog) {
        FullTestMakerDialog(
            batchTitle = batchTitle,
            onDismiss = { showTestMakerDialog = false },
            onPublished = { newTest ->
                testsList = listOf(newTest) + testsList
                LocalTestManager.saveTestsLocally(context, batchTitle, testsList)
                showTestMakerDialog = false
                Toast.makeText(context, "Test published successfully to $batchTitle!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (activePlayerTest != null) {
        OnlineTestPlayerDialog(
            test = activePlayerTest!!,
            studentUid = studentUid,
            studentName = studentName,
            studentEmail = userEmail,
            batchTitle = batchTitle,
            onDismiss = { activePlayerTest = null },
            onSubmitted = { submission ->
                submissionsList = submissionsList.filterNot { it.id == submission.id } + submission
                LocalTestManager.saveSubmissionLocally(context, submission)
                activePlayerTest = null
            }
        )
    }

    if (selectedSubmissionForEvaluation != null) {
        AdminEvaluationDialog(
            submission = selectedSubmissionForEvaluation!!,
            testModel = testsList.find { it.id == selectedSubmissionForEvaluation!!.testId },
            onDismiss = { selectedSubmissionForEvaluation = null },
            onSaved = { updatedSub ->
                submissionsList = submissionsList.filterNot { it.id == updatedSub.id } + updatedSub
                LocalTestManager.saveSubmissionLocally(context, updatedSub)
                selectedSubmissionForEvaluation = null
                Toast.makeText(context, "Evaluation published for ${updatedSub.studentName}!", Toast.LENGTH_SHORT).show()
            },
            onDelete = { subToDelete ->
                selectedSubmissionForEvaluation = null
                submissionToDelete = subToDelete
            }
        )
    }

    if (selectedSubmissionForResultView != null) {
        ViewEvaluatedResultDialog(
            submission = selectedSubmissionForResultView!!,
            testModel = testsList.find { it.id == selectedSubmissionForResultView!!.testId },
            onDismiss = { selectedSubmissionForResultView = null }
        )
    }

    if (activeOfflineTestInfo != null) {
        AlertDialog(
            onDismissRequest = { activeOfflineTestInfo = null },
            title = { Text(activeOfflineTestInfo!!.title, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("📍 Location: ${activeOfflineTestInfo!!.location}", fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                    Text("📅 Date & Time: ${activeOfflineTestInfo!!.date} (${activeOfflineTestInfo!!.time})")
                    Text("📖 Syllabus: ${activeOfflineTestInfo!!.syllabus}")
                    Text("📝 Instructions: ${activeOfflineTestInfo!!.instructions}", color = Color(0xFFDC2626))
                }
            },
            confirmButton = {
                Button(
                    onClick = { activeOfflineTestInfo = null },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                ) {
                    Text("Got It")
                }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Sub-Navigation Tabs: 0: Online Tests, 1: Evaluations, 2: Leaderboard
        SecondaryTabRow(selectedTabIndex = selectedSubTab, containerColor = Color.White) {
            Tab(
                selected = selectedSubTab == 0,
                onClick = { selectedSubTab = 0 },
                text = { Text("Tests List", fontWeight = FontWeight.Bold) },
                icon = { Icon(Icons.Default.Quiz, contentDescription = null) }
            )
            Tab(
                selected = selectedSubTab == 1,
                onClick = { selectedSubTab = 1 },
                text = { Text(if (isAdmin) "Evaluations" else "My Results", fontWeight = FontWeight.Bold) },
                icon = { Icon(Icons.Default.Assessment, contentDescription = null) }
            )
            Tab(
                selected = selectedSubTab == 2,
                onClick = { selectedSubTab = 2 },
                text = { Text("Leaderboard", fontWeight = FontWeight.Bold) },
                icon = { Icon(Icons.Default.Leaderboard, contentDescription = null) }
            )
        }

        when (selectedSubTab) {
            0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Batch Tests & Exams", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))
                        if (isAdmin) {
                            ElevatedButton(
                                onClick = { showTestMakerDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Create Test", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    if (testsList.isEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("No online or offline tests scheduled yet for this batch.", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                    }

                    testsList.forEach { test ->
                        val mySub = submissionsList.find { it.testId == test.id && it.studentUid == studentUid }
                        val isInterruptedBlocked = mySub != null && mySub.isInterrupted && !mySub.canRetake
                        val isEvaluatedOrSubmitted = mySub != null && (!mySub.isInterrupted || mySub.canRetake)

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (mySub?.status?.contains("Evaluated") == true) Icons.Default.Verified
                                        else if (isInterruptedBlocked) Icons.Default.Cancel
                                        else if (test.isOnline) Icons.Default.Computer else Icons.Default.School,
                                        contentDescription = null,
                                        tint = if (mySub?.status?.contains("Evaluated") == true) Color(0xFF16A34A)
                                        else if (isInterruptedBlocked) Color(0xFFDC2626)
                                        else if (test.isOnline) Color(0xFF0284C7) else Color(0xFFD97706),
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(test.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))
                                        val statusText = when {
                                            isInterruptedBlocked -> "Terminated (Left Mid-Way) • Retake Blocked"
                                            mySub?.canRetake == true -> "Retake Granted by Admin • Ready"
                                            mySub != null -> "Submitted: ${mySub.status} • Score: ${mySub.totalScore}/${mySub.maxMarks}"
                                            else -> "${test.status} • ${test.durationMins} Mins"
                                        }
                                        Text(statusText, style = MaterialTheme.typography.bodySmall, color = if (isInterruptedBlocked) Color(0xFFDC2626) else Color(0xFF64748B))
                                    }

                                    if (isAdmin) {
                                        IconButton(onClick = { testToDelete = test }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete Test", tint = Color(0xFFDC2626))
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!test.isOnline) {
                                        Button(
                                            onClick = { activeOfflineTestInfo = test },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                                        ) {
                                            Text("Exam Info")
                                        }
                                    } else if (isInterruptedBlocked) {
                                        OutlinedButton(
                                            onClick = {
                                                Toast.makeText(context, "Test was left mid-way. Ask Admin to grant retake permission.", Toast.LENGTH_LONG).show()
                                            },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626))
                                        ) {
                                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Retake Blocked")
                                        }
                                    } else if (isEvaluatedOrSubmitted && mySub != null) {
                                        Button(
                                            onClick = { selectedSubmissionForResultView = mySub },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                                        ) {
                                            Text("View Answers & Result")
                                        }
                                    } else {
                                        Button(
                                            onClick = { activePlayerTest = test },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (mySub?.canRetake == true) "Retake Test" else "Start Online Test")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                // Submissions & Evaluations Tab
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        if (isAdmin) "Student Submissions & Evaluation Panel" else "My Test History & Results",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF0F172A)
                    )

                    val relevantSubs = if (isAdmin) submissionsList else submissionsList.filter { it.studentUid == studentUid }

                    if (relevantSubs.isEmpty()) {
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                            Text("No test submissions recorded yet.", modifier = Modifier.padding(16.dp), color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    relevantSubs.forEach { sub ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (sub.status.contains("Evaluated")) Icons.Default.TaskAlt else if (sub.isInterrupted) Icons.Default.Warning else Icons.Default.HourglassTop,
                                        contentDescription = null,
                                        tint = if (sub.status.contains("Evaluated")) Color(0xFF16A34A) else if (sub.isInterrupted) Color(0xFFDC2626) else Color(0xFFD97706),
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${sub.studentName} • ${sub.testTitle}", fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                        Text("Score: ${sub.totalScore} / ${sub.maxMarks} (${sub.percentage.toInt()}%) • ${sub.status}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                    if (isAdmin) {
                                        if (sub.isInterrupted && !sub.canRetake) {
                                            Button(
                                                onClick = {
                                                    val updated = sub.copy(canRetake = true)
                                                    try {
                                                        FirebaseFirestore.getInstance().collection("test_submissions").document(sub.id).update("canRetake", true)
                                                    } catch (_: Exception) {}
                                                    LocalTestManager.saveSubmissionLocally(context, updated)
                                                    submissionsList = submissionsList.filterNot { it.id == sub.id } + updated
                                                    Toast.makeText(context, "Retake permission granted to ${sub.studentName}!", Toast.LENGTH_SHORT).show()
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                                            ) {
                                                Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Allow Retake")
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                        }

                                        Button(
                                            onClick = { selectedSubmissionForEvaluation = sub },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                                        ) {
                                            Text("Grade / Evaluate")
                                        }

                                        Spacer(modifier = Modifier.width(6.dp))

                                        IconButton(onClick = { submissionToDelete = sub }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete Submission", tint = Color(0xFFDC2626))
                                        }
                                    } else {
                                        Button(
                                            onClick = { selectedSubmissionForResultView = sub },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                                        ) {
                                            Text("View Result & Remarks")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                // Leaderboard Tab
                BatchLeaderboardSection(submissionsList = submissionsList, testsList = testsList, currentStudentUid = studentUid)
            }
        }
    }
}

data class AnnouncementItem(
    val id: String = "",
    val title: String,
    val message: String,
    val timestamp: String
)

data class AnnouncementReply(
    val id: String = "",
    val announcementId: String = "",
    val studentUid: String = "",
    val studentName: String = "",
    val studentEmail: String = "",
    val replyText: String = "",
    val timestamp: String = ""
)

@Composable
fun BatchAnnouncementsSection(batchTitle: String, isAdmin: Boolean) {
    val context = LocalContext.current
    val currentUser = FirebaseAuth.getInstance().currentUser
    val studentEmail = LoginPrefs.getUserEmail(context).ifBlank { currentUser?.email.orEmpty() }
    val studentUid = currentUser?.uid ?: studentEmail.replace(".", "_").ifBlank { "guest_student" }
    val userDetails = ProfilePrefs.getUserDetails(context)
    val studentName = userDetails["username"]?.ifBlank { null } ?: studentEmail.substringBefore("@").ifBlank { "Student" }

    var showPostDialog by remember { mutableStateOf(false) }
    var itemToDelete by remember { mutableStateOf<AnnouncementItem?>(null) }
    var announcementsList by remember { mutableStateOf<List<AnnouncementItem>>(emptyList()) }
    var repliesList by remember { mutableStateOf<List<AnnouncementReply>>(emptyList()) }

    LaunchedEffect(batchTitle) {
        try {
            val db = FirebaseFirestore.getInstance()
            db.collection("batch_announcements")
                .whereEqualTo("batchTitle", batchTitle)
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null) {
                        val remote = snapshot.documents.map { doc ->
                            AnnouncementItem(
                                id = doc.id,
                                title = doc.getString("title") ?: "Announcement",
                                message = doc.getString("message") ?: "",
                                timestamp = doc.getString("timestamp") ?: "Recently"
                            )
                        }
                        announcementsList = remote
                    }
                }

            // Realtime listener for private replies (strictly scoped by batchTitle + user/admin permissions)
            db.collection("announcement_replies")
                .whereEqualTo("batchTitle", batchTitle)
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null) {
                        val replies = snapshot.documents.map { doc ->
                            AnnouncementReply(
                                id = doc.id,
                                announcementId = doc.getString("announcementId") ?: "",
                                studentUid = doc.getString("studentUid") ?: "",
                                studentName = doc.getString("studentName") ?: "Student",
                                studentEmail = doc.getString("studentEmail") ?: "",
                                replyText = doc.getString("replyText") ?: "",
                                timestamp = doc.getString("timestamp") ?: "Recently"
                            )
                        }
                        repliesList = replies
                    }
                }
        } catch (_: Exception) {}
    }

    var titleInput by remember { mutableStateOf("") }
    var messageInput by remember { mutableStateOf("") }

    if (showPostDialog) {
        AlertDialog(
            onDismissRequest = { showPostDialog = false },
            title = { Text("Post Batch Announcement (Admin)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Announcement Title") },
                        placeholder = { Text("e.g. Extra Class Notice") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = messageInput,
                        onValueChange = { messageInput = it },
                        label = { Text("Announcement Message") },
                        placeholder = { Text("Enter details for students...") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (titleInput.isNotBlank() && messageInput.isNotBlank()) {
                            try {
                                val db = FirebaseFirestore.getInstance()
                                db.collection("batch_announcements").add(
                                    hashMapOf(
                                        "title" to titleInput.trim(),
                                        "message" to messageInput.trim(),
                                        "batchTitle" to batchTitle,
                                        "timestamp" to java.text.SimpleDateFormat("dd MMM, hh:mm a", java.util.Locale.getDefault()).format(java.util.Date()),
                                        "createdAt" to com.google.firebase.Timestamp.now()
                                    )
                                )
                            } catch (_: Exception) {}

                            Toast.makeText(context, "Announcement posted successfully!", Toast.LENGTH_SHORT).show()
                            showPostDialog = false
                            titleInput = ""
                            messageInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                ) {
                    Text("Post Announcement")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPostDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (itemToDelete != null) {
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text("Delete Announcement", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete '${itemToDelete!!.title}'?") },
            confirmButton = {
                Button(
                    onClick = {
                        val item = itemToDelete!!
                        itemToDelete = null
                        if (item.id.isNotBlank()) {
                            try {
                                FirebaseFirestore.getInstance().collection("batch_announcements").document(item.id).delete()
                            } catch (_: Exception) {}
                        }
                        announcementsList = announcementsList.filter { it.id != item.id }
                        Toast.makeText(context, "Announcement deleted!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) { Text("Cancel") }
            }
        )
    }

    val noticeScrollState = rememberScrollState()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(noticeScrollState),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ScrollProgressIndicator(scrollState = noticeScrollState)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Batch Announcements", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))
                if (isAdmin) {
                    ElevatedButton(
                        onClick = { showPostDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                    ) {
                        Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Post Notice", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (announcementsList.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("No announcements posted yet for this batch.", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
            }

            announcementsList.forEach { notice ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .scrollEntranceEffect(noticeScrollState),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Campaign, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(notice.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A), modifier = Modifier.weight(1f))
                            Text(notice.timestamp, style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                            if (isAdmin) {
                                IconButton(onClick = { itemToDelete = notice }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Text(notice.message, style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155))

                        // Smart Google Meet App / Browser Launcher Button
                        val hasMeetLink = notice.message.contains("meet.google.com") || notice.title.contains("meet.google.com")
                        if (hasMeetLink) {
                            val extractedUrl = notice.message.split("\\s+".toRegex())
                                .firstOrNull { it.contains("meet.google.com") }
                                ?.replace("Link:", "")?.replace("URL:", "")?.trim()
                                ?: "https://meet.google.com/"

                            Button(
                                onClick = {
                                    com.example.sushikhasacademyapp.utils.BatchNotificationHelper.launchGoogleMeetClass(context, extractedUrl)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bounceClick(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                            ) {
                                Icon(Icons.Default.VideoCall, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("🎥 Join Live Class (Google Meet App / Browser)", fontWeight = FontWeight.Bold)
                            }
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        // Private 1-on-1 Student <-> Teacher Replies Section
                        val noticeReplies = repliesList.filter { it.announcementId == notice.id }

                        if (isAdmin) {
                            // Admin/Teacher View: Displays all private replies from students for this notice
                            Text(
                                text = "Private Student Replies (${noticeReplies.size})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF15803D)
                            )

                            if (noticeReplies.isEmpty()) {
                                Text(
                                    text = "No private replies from students for this announcement yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.Gray
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    noticeReplies.forEach { reply ->
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            text = "${reply.studentName} (${reply.studentEmail})",
                                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                            color = Color(0xFF0F172A)
                                                        )
                                                    }
                                                    Text(reply.timestamp, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                                }
                                                Text(reply.replyText, style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155))
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Student View: Shows only this student's own private replies + private reply text field
                            val myReplies = noticeReplies.filter { it.studentUid == studentUid || it.studentEmail.equals(studentEmail, ignoreCase = true) }
                            var newReplyText by remember { mutableStateOf("") }
                            var isSubmittingReply by remember { mutableStateOf(false) }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Private Reply to Teacher (Only visible to you & Teacher)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFF15803D)
                                    )
                                }

                                if (myReplies.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        myReplies.forEach { myReply ->
                                            Card(
                                                colors = CardDefaults.cardColors(containerColor = Color(0xFFDCFCE7)),
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Column(modifier = Modifier.padding(8.dp)) {
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text("You (Private)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF15803D))
                                                        Text(myReply.timestamp, style = MaterialTheme.typography.labelSmall, color = Color(0xFF15803D))
                                                    }
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(myReply.replyText, style = MaterialTheme.typography.bodySmall, color = Color(0xFF14532D))
                                                }
                                            }
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = newReplyText,
                                    onValueChange = { newReplyText = it },
                                    placeholder = { Text("Write a private reply to teacher...") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    trailingIcon = {
                                        IconButton(
                                            enabled = newReplyText.isNotBlank() && !isSubmittingReply,
                                            onClick = {
                                                if (newReplyText.isNotBlank()) {
                                                    isSubmittingReply = true
                                                    try {
                                                        val db = FirebaseFirestore.getInstance()
                                                        val replyData = hashMapOf(
                                                            "announcementId" to notice.id,
                                                            "batchTitle" to batchTitle,
                                                            "studentUid" to studentUid,
                                                            "studentName" to studentName,
                                                            "studentEmail" to studentEmail,
                                                            "replyText" to newReplyText.trim(),
                                                            "timestamp" to java.text.SimpleDateFormat("dd MMM, hh:mm a", java.util.Locale.getDefault()).format(java.util.Date()),
                                                            "createdAt" to com.google.firebase.Timestamp.now()
                                                        )
                                                        db.collection("announcement_replies").add(replyData)
                                                            .addOnSuccessListener {
                                                                isSubmittingReply = false
                                                                newReplyText = ""
                                                                Toast.makeText(context, "Private reply sent to teacher!", Toast.LENGTH_SHORT).show()
                                                            }
                                                            .addOnFailureListener { e ->
                                                                isSubmittingReply = false
                                                                Toast.makeText(context, "Failed to send reply: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                                                            }
                                                    } catch (e: Exception) {
                                                        isSubmittingReply = false
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Send,
                                                contentDescription = "Send Reply",
                                                tint = if (newReplyText.isNotBlank()) Color(0xFF16A34A) else Color.Gray
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
        ScrollToTopFAB(
            scrollState = noticeScrollState,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )
    }
}

data class BatchScheduleData(
    val days: String = "Monday & Saturday",
    val timeSlot: String = "8:30 AM - 10:00 AM",
    val venue: String = "Sushiksha Academy • Konnagar Branch • Hall 101",
    val mentor: String = "Suman Ghosh (M.A. English)",
    val topic: String = "Advanced Grammar, Phonetics & Fluency Drills",
    val specialNote: String = "Please arrive 5 minutes prior to class time with notebook and pen."
)

@Composable
fun BatchScheduleSection(batchTitle: String, isAdmin: Boolean) {
    val context = LocalContext.current
    var schedule by remember { mutableStateOf(BatchScheduleData()) }
    var showEditScheduleDialog by remember { mutableStateOf(false) }

    LaunchedEffect(batchTitle) {
        try {
            FirebaseFirestore.getInstance().collection("batch_official_schedules")
                .document(batchTitle)
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null && snapshot.exists()) {
                        schedule = BatchScheduleData(
                            days = snapshot.getString("days") ?: schedule.days,
                            timeSlot = snapshot.getString("timeSlot") ?: schedule.timeSlot,
                            venue = snapshot.getString("venue") ?: schedule.venue,
                            mentor = snapshot.getString("mentor") ?: schedule.mentor,
                            topic = snapshot.getString("topic") ?: schedule.topic,
                            specialNote = snapshot.getString("specialNote") ?: schedule.specialNote
                        )
                    }
                }
        } catch (_: Exception) {}
    }

    var editDays by remember { mutableStateOf(schedule.days) }
    var editTime by remember { mutableStateOf(schedule.timeSlot) }
    var editVenue by remember { mutableStateOf(schedule.venue) }
    var editTopic by remember { mutableStateOf(schedule.topic) }
    var editNote by remember { mutableStateOf(schedule.specialNote) }

    if (showEditScheduleDialog) {
        AlertDialog(
            onDismissRequest = { showEditScheduleDialog = false },
            title = { Text("Edit Official Batch Schedule (Admin Only)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    OutlinedTextField(value = editDays, onValueChange = { editDays = it }, label = { Text("Class Days") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editTime, onValueChange = { editTime = it }, label = { Text("Time Slot") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editVenue, onValueChange = { editVenue = it }, label = { Text("Venue / Classroom Location") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editTopic, onValueChange = { editTopic = it }, label = { Text("Next Class Topic") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editNote, onValueChange = { editNote = it }, label = { Text("Classroom Guidelines / Note") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = BatchScheduleData(
                            days = editDays.trim(),
                            timeSlot = editTime.trim(),
                            venue = editVenue.trim(),
                            mentor = schedule.mentor,
                            topic = editTopic.trim(),
                            specialNote = editNote.trim()
                        )
                        schedule = updated

                        try {
                            val db = FirebaseFirestore.getInstance()
                            db.collection("batch_official_schedules").document(batchTitle).set(
                                hashMapOf(
                                    "days" to updated.days,
                                    "timeSlot" to updated.timeSlot,
                                    "venue" to updated.venue,
                                    "mentor" to updated.mentor,
                                    "topic" to updated.topic,
                                    "specialNote" to updated.specialNote,
                                    "updatedAt" to com.google.firebase.Timestamp.now()
                                )
                            )
                        } catch (_: Exception) {}

                        Toast.makeText(context, "Batch Schedule updated by Admin!", Toast.LENGTH_SHORT).show()
                        showEditScheduleDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                ) {
                    Text("Save Schedule")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditScheduleDialog = false }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Official Class Schedule", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))
            if (isAdmin) {
                ElevatedButton(
                    onClick = {
                        editDays = schedule.days
                        editTime = schedule.timeSlot
                        editVenue = schedule.venue
                        editTopic = schedule.topic
                        editNote = schedule.specialNote
                        showEditScheduleDialog = true
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                ) {
                    Icon(Icons.Default.EditCalendar, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit Schedule (Admin)", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Event, contentDescription = null, tint = Color(0xFF16A34A))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Scheduled Days", style = MaterialTheme.typography.labelMedium, color = Color(0xFF64748B))
                        Text(schedule.days, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AccessTime, contentDescription = null, tint = Color(0xFF16A34A))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Class Timing", style = MaterialTheme.typography.labelMedium, color = Color(0xFF64748B))
                        Text(schedule.timeSlot, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Place, contentDescription = null, tint = Color(0xFF16A34A))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Venue & Classroom", style = MaterialTheme.typography.labelMedium, color = Color(0xFF64748B))
                        Text(schedule.venue, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MenuBook, contentDescription = null, tint = Color(0xFF16A34A))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Upcoming Topic", style = MaterialTheme.typography.labelMedium, color = Color(0xFF64748B))
                        Text(schedule.topic, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Campaign, contentDescription = null, tint = Color(0xFF16A34A))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Classroom Guidelines", style = MaterialTheme.typography.labelMedium, color = Color(0xFF64748B))
                        Text(schedule.specialNote, style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155))
                    }
                }
            }
        }
    }
}

// Full-Screen Admin Test Maker Dialog
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullTestMakerDialog(
    batchTitle: String,
    onDismiss: () -> Unit,
    onPublished: (FullTestModel) -> Unit
) {
    val context = LocalContext.current
    var isOnlineMode by remember { mutableStateOf(true) }
    var testTitle by remember { mutableStateOf("") }
    var durationMins by remember { mutableStateOf("30") }

    val questionsList = remember { mutableStateListOf<ExtendedQuestion>() }
    var questionText by remember { mutableStateOf("") }
    var isMcq by remember { mutableStateOf(true) }
    var optionA by remember { mutableStateOf("") }
    var optionB by remember { mutableStateOf("") }
    var optionC by remember { mutableStateOf("") }
    var optionD by remember { mutableStateOf("") }
    var selectedCorrectAns by remember { mutableStateOf("Option A") }
    var questionMarksInput by remember { mutableStateOf("5") }

    var examDate by remember { mutableStateOf("") }
    var examTime by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("Konnagar Academy Main Branch • Room 101") }
    var syllabus by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("Bring admit card and pen.") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFFF8FAFC)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text("Create Batch Test / Assessment", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("Select Test Type", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = isOnlineMode,
                            onClick = { isOnlineMode = true },
                            label = { Text("Online Test (MCQ & Subjective)", fontWeight = FontWeight.Bold) },
                            leadingIcon = { Icon(Icons.Default.Computer, contentDescription = null) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = !isOnlineMode,
                            onClick = { isOnlineMode = false },
                            label = { Text("Offline Classroom Exam", fontWeight = FontWeight.Bold) },
                            leadingIcon = { Icon(Icons.Default.School, contentDescription = null) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = testTitle,
                        onValueChange = { testTitle = it },
                        label = { Text("Test / Exam Title") },
                        placeholder = { Text("e.g. Unit 3 Grammar & Essay Test") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (isOnlineMode) {
                        OutlinedTextField(
                            value = durationMins,
                            onValueChange = { durationMins = it },
                            label = { Text("Duration (Minutes)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Add Questions to Online Test", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0284C7))

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = isMcq,
                                        onClick = { isMcq = true },
                                        label = { Text("Objective (MCQ)") }
                                    )
                                    FilterChip(
                                        selected = !isMcq,
                                        onClick = { isMcq = false },
                                        label = { Text("Subjective Text") }
                                    )
                                }

                                OutlinedTextField(
                                    value = questionText,
                                    onValueChange = { questionText = it },
                                    label = { Text("Question Text") },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                OutlinedTextField(
                                    value = questionMarksInput,
                                    onValueChange = { questionMarksInput = it },
                                    label = { Text("Marks for this Question") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (isMcq) {
                                    OutlinedTextField(value = optionA, onValueChange = { optionA = it }, label = { Text("Option A") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = optionB, onValueChange = { optionB = it }, label = { Text("Option B") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = optionC, onValueChange = { optionC = it }, label = { Text("Option C") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = optionD, onValueChange = { optionD = it }, label = { Text("Option D") }, modifier = Modifier.fillMaxWidth())

                                    Text("Select Correct Option:", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("Option A", "Option B", "Option C", "Option D").forEach { opt ->
                                            FilterChip(
                                                selected = selectedCorrectAns == opt,
                                                onClick = { selectedCorrectAns = opt },
                                                label = { Text(opt) }
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        if (questionText.isNotBlank()) {
                                            val m = questionMarksInput.toIntOrNull() ?: 5
                                            questionsList.add(
                                                ExtendedQuestion(
                                                    id = "q_${System.currentTimeMillis()}_${questionsList.size}",
                                                    text = questionText.trim(),
                                                    isMcq = isMcq,
                                                    optionA = optionA.trim(),
                                                    optionB = optionB.trim(),
                                                    optionC = optionC.trim(),
                                                    optionD = optionD.trim(),
                                                    correctAns = selectedCorrectAns,
                                                    marks = m
                                                )
                                            )
                                            questionText = ""
                                            optionA = ""
                                            optionB = ""
                                            optionC = ""
                                            optionD = ""
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add Question to Test")
                                }
                            }
                        }

                        if (questionsList.isNotEmpty()) {
                            Text("Added Questions (${questionsList.size}) • Total Marks: ${questionsList.sumOf { it.marks }}:", fontWeight = FontWeight.Bold)
                            questionsList.forEachIndexed { index, q ->
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("${index + 1}. ${q.text} (${q.marks} Marks)", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                        IconButton(onClick = { questionsList.removeAt(index) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Remove", tint = Color.Red)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(value = examDate, onValueChange = { examDate = it }, label = { Text("Exam Date (e.g. Nov 25, 2026)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = examTime, onValueChange = { examTime = it }, label = { Text("Exam Time (e.g. 10:00 AM - 12:00 PM)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Exam Venue / Hall Location") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = syllabus, onValueChange = { syllabus = it }, label = { Text("Syllabus / Topics Covered") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = instructions, onValueChange = { instructions = it }, label = { Text("Classroom Instructions") }, modifier = Modifier.fillMaxWidth())
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        onClick = {
                            if (testTitle.isNotBlank()) {
                                val dMins = durationMins.toIntOrNull() ?: 30
                                val totalMax = if (isOnlineMode) questionsList.sumOf { it.marks }.let { if (it > 0) it else 100 } else 100
                                val qRawMapList = questionsList.map { q ->
                                    mapOf(
                                        "id" to q.id,
                                        "text" to q.text,
                                        "isMcq" to q.isMcq,
                                        "optionA" to q.optionA,
                                        "optionB" to q.optionB,
                                        "optionC" to q.optionC,
                                        "optionD" to q.optionD,
                                        "correctAns" to q.correctAns,
                                        "marks" to q.marks
                                    )
                                }

                                val newTest = FullTestModel(
                                    title = testTitle.trim(),
                                    batchTitle = batchTitle,
                                    isOnline = isOnlineMode,
                                    durationMins = dMins,
                                    totalMaxMarks = totalMax,
                                    status = if (isOnlineMode) "Active Now • Time: $dMins Mins" else "Offline Exam • $examDate",
                                    questions = questionsList.toList(),
                                    date = examDate,
                                    time = examTime,
                                    location = location,
                                    syllabus = syllabus,
                                    instructions = instructions
                                )

                                try {
                                    val db = FirebaseFirestore.getInstance()
                                    val testData = hashMapOf(
                                        "title" to testTitle.trim(),
                                        "batchTitle" to batchTitle,
                                        "isOnline" to isOnlineMode,
                                        "durationMins" to dMins,
                                        "totalMaxMarks" to totalMax,
                                        "status" to newTest.status,
                                        "questions" to qRawMapList,
                                        "date" to examDate,
                                        "time" to examTime,
                                        "location" to location,
                                        "syllabus" to syllabus,
                                        "instructions" to instructions,
                                        "createdAt" to com.google.firebase.Timestamp.now()
                                    )
                                    db.collection("batch_tests").add(testData)
                                } catch (_: Exception) {}

                                onPublished(newTest)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                    ) {
                        Text("Publish Test to Batch", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

// Online Test Player Dialog with Countdown Timer & Anti-Cheat Mid-Exit Rules
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineTestPlayerDialog(
    test: FullTestModel,
    studentUid: String,
    studentName: String,
    studentEmail: String,
    batchTitle: String,
    onDismiss: () -> Unit,
    onSubmitted: (StudentSubmission) -> Unit
) {
    val context = LocalContext.current
    var secondsLeft by remember { mutableIntStateOf((test.durationMins.let { if (it > 0) it else 30 }) * 60) }
    var selectedAnswers by remember { mutableStateOf(mapOf<Int, String>()) }
    var showExitWarningDialog by remember { mutableStateOf(false) }

    // Live Countdown Clock
    LaunchedEffect(secondsLeft) {
        if (secondsLeft > 0) {
            delay(1000L)
            secondsLeft -= 1
        }
    }

    val performSubmit: (Boolean) -> Unit = { isInterrupted ->
        val qList = test.questions.ifEmpty {
            listOf(
                ExtendedQuestion("q1", "1. Which option is the correct Past Perfect Tense?", true, "He had finished work.", "He finishing work.", "He finish work.", "He has finished.", "Option A", 5),
                ExtendedQuestion("q2", "2. Write a short paragraph on the importance of English communication:", false, "", "", "", "", "", 10)
            )
        }

        var autoScore = 0
        var totalMaxPossible = 0
        val ansMap = mutableMapOf<String, String>()

        qList.forEachIndexed { idx, q ->
            val userAns = selectedAnswers[idx].orEmpty()
            ansMap[idx.toString()] = userAns
            if (q.isMcq) {
                totalMaxPossible += q.marks
                if (userAns.equals(q.correctAns, ignoreCase = true)) {
                    autoScore += q.marks
                }
            } else {
                totalMaxPossible += q.marks
            }
        }

        if (totalMaxPossible == 0) totalMaxPossible = test.totalMaxMarks.let { if (it > 0) it else 100 }
        val statusStr = if (isInterrupted) "Interrupted / Left Mid-Way" else "Pending Evaluation"
        val pct = if (totalMaxPossible > 0) (autoScore.toDouble() / totalMaxPossible.toDouble()) * 100.0 else 0.0

        val docId = "${test.id}_${studentUid.ifBlank { "guest" }}"
        val submission = StudentSubmission(
            id = docId,
            testId = test.id,
            testTitle = test.title,
            batchTitle = batchTitle,
            studentUid = studentUid,
            studentName = studentName,
            studentEmail = studentEmail,
            answersMap = ansMap,
            scoresMap = emptyMap(),
            remarksMap = emptyMap(),
            autoMcqScore = autoScore,
            totalScore = autoScore,
            maxMarks = totalMaxPossible,
            percentage = pct,
            status = statusStr,
            isInterrupted = isInterrupted,
            canRetake = false,
            submittedAt = System.currentTimeMillis()
        )

        try {
            val db = FirebaseFirestore.getInstance()
            val subData = hashMapOf(
                "testId" to test.id,
                "testTitle" to test.title,
                "batchTitle" to batchTitle,
                "studentUid" to studentUid,
                "studentName" to studentName,
                "studentEmail" to studentEmail,
                "answersMap" to ansMap,
                "scoresMap" to emptyMap<String, Int>(),
                "remarksMap" to emptyMap<String, String>(),
                "autoMcqScore" to autoScore,
                "totalScore" to autoScore,
                "maxMarks" to totalMaxPossible,
                "percentage" to pct,
                "status" to statusStr,
                "isInterrupted" to isInterrupted,
                "canRetake" to false,
                "submittedAt" to System.currentTimeMillis()
            )
            db.collection("test_submissions").document(docId).set(subData)
        } catch (_: Exception) {}

        LocalTestManager.saveSubmissionLocally(context, submission)
        onSubmitted(submission)

        if (isInterrupted) {
            Toast.makeText(context, "Test Terminated: Exited mid-way! Ask Admin for retake permission.", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(context, "Test Submitted Successfully! Pending Teacher Evaluation.", Toast.LENGTH_LONG).show()
        }
    }

    // Auto-Submit when Countdown Timer hits 00:00
    LaunchedEffect(secondsLeft) {
        if (secondsLeft == 0) {
            Toast.makeText(context, "Time is Up! Automatically submitting test...", Toast.LENGTH_LONG).show()
            performSubmit(false)
        }
    }

    // Intercept Back Button
    BackHandler(enabled = true) {
        showExitWarningDialog = true
    }

    // Anti-Cheat: Detect App Minimize / Switch / Exit
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                performSubmit(true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (showExitWarningDialog) {
        AlertDialog(
            onDismissRequest = { showExitWarningDialog = false },
            title = { Text("⚠️ Leave Active Test?", fontWeight = FontWeight.Bold, color = Color(0xFFDC2626)) },
            text = { Text("Leaving or closing the test in mid-way will auto-submit your current progress and mark the test as Interrupted. You cannot retake without Admin permission. Continue exit?") },
            confirmButton = {
                Button(
                    onClick = {
                        showExitWarningDialog = false
                        performSubmit(true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Exit & Submit")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitWarningDialog = false }) { Text("Stay in Test") }
            }
        )
    }

    Dialog(
        onDismissRequest = { showExitWarningDialog = true },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFFF8FAFC)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                val isLowTime = secondsLeft <= 120
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Timer, contentDescription = null, tint = if (isLowTime) Color(0xFFDC2626) else Color(0xFF16A34A))
                            Spacer(modifier = Modifier.width(8.dp))
                            val m = secondsLeft / 60
                            val s = secondsLeft % 60
                            val timeStr = "${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
                            Text("Time Remaining: $timeStr", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = if (isLowTime) Color(0xFFDC2626) else Color(0xFF0F172A))
                        }
                    },
                    actions = {
                        IconButton(onClick = { showExitWarningDialog = true }) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = if (isLowTime) Color(0xFFFEE2E2) else Color.White)
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val qList = test.questions.ifEmpty {
                        listOf(
                            ExtendedQuestion("q1", "1. Which option is the correct Past Perfect Tense?", true, "He had finished work.", "He finishing work.", "He finish work.", "He has finished.", "Option A", 5),
                            ExtendedQuestion("q2", "2. Write a short paragraph on the importance of English communication:", false, "", "", "", "", "", 10)
                        )
                    }

                    qList.forEachIndexed { index, q ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("${index + 1}. ${q.text} (${q.marks} Marks)", fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))

                                if (q.isMcq) {
                                    val options = listOf("Option A" to q.optionA, "Option B" to q.optionB, "Option C" to q.optionC, "Option D" to q.optionD)
                                    options.forEach { (optKey, optVal) ->
                                        if (optVal.isNotBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        val newMap = selectedAnswers.toMutableMap()
                                                        newMap[index] = optKey
                                                        selectedAnswers = newMap
                                                    }
                                                    .padding(vertical = 4.dp)
                                            ) {
                                                RadioButton(
                                                    selected = selectedAnswers[index] == optKey,
                                                    onClick = {
                                                        val newMap = selectedAnswers.toMutableMap()
                                                        newMap[index] = optKey
                                                        selectedAnswers = newMap
                                                    }
                                                )
                                                Text(optVal, style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                    }
                                } else {
                                    OutlinedTextField(
                                        value = selectedAnswers[index] ?: "",
                                        onValueChange = {
                                            val newMap = selectedAnswers.toMutableMap()
                                            newMap[index] = it
                                            selectedAnswers = newMap
                                        },
                                        label = { Text("Write your subjective answer here") },
                                        minLines = 3,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { performSubmit(false) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Submit Test Answers", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

// Admin Evaluation Dialog to Check Answers & Award Marks
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminEvaluationDialog(
    submission: StudentSubmission,
    testModel: FullTestModel?,
    onDismiss: () -> Unit,
    onSaved: (StudentSubmission) -> Unit,
    onDelete: (StudentSubmission) -> Unit = {}
) {
    val context = LocalContext.current
    val qList = testModel?.questions ?: emptyList()
    val scoresMap = remember { mutableStateMapOf<String, String>() }
    val remarksMap = remember { mutableStateMapOf<String, String>() }

    var manualMarksInput by remember { mutableStateOf(if (submission.manualMarksStr.isNotBlank()) submission.manualMarksStr else submission.totalScore.toString()) }
    var teacherFeedbackInput by remember { mutableStateOf(submission.teacherFeedback) }

    LaunchedEffect(submission) {
        qList.forEachIndexed { idx, q ->
            val key = idx.toString()
            scoresMap[key] = (submission.scoresMap[key] ?: if (q.isMcq && submission.answersMap[key] == q.correctAns) q.marks else 0).toString()
            remarksMap[key] = submission.remarksMap[key] ?: ""
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFFF8FAFC)) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text("Grade Answers: ${submission.studentName}", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = null)
                        }
                    }
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Test: ${submission.testTitle} (${submission.studentEmail})", fontWeight = FontWeight.Bold)

                    if (submission.answerPhotoUrls.isNotEmpty()) {
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Uploaded Student Answer Sheet Photos / Docs:", fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                submission.answerPhotoUrls.forEachIndexed { i, photoUrl ->
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                        Icon(Icons.Default.Image, contentDescription = null, tint = Color(0xFF1D4ED8))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Answer Sheet Photo #${i + 1}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                        Button(
                                            onClick = {
                                                try {
                                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(photoUrl))
                                                    context.startActivity(intent)
                                                } catch (_: Exception) {}
                                            },
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("View Full Photo")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Overall Manual Test Grading & Remarks", fontWeight = FontWeight.Bold, color = Color(0xFF14532D))

                            OutlinedTextField(
                                value = manualMarksInput,
                                onValueChange = { manualMarksInput = it },
                                label = { Text("Awarded Marks / Total Score (e.g. 24 / 25 or 90%)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = teacherFeedbackInput,
                                onValueChange = { teacherFeedbackInput = it },
                                label = { Text("Teacher Feedback / Evaluation Comments") },
                                placeholder = { Text("Write feedback for the student...") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (qList.isNotEmpty()) {
                        Text("Question-by-Question Breakdown (Optional):", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                        qList.forEachIndexed { idx, q ->
                            val key = idx.toString()
                            val studentAns = submission.answersMap[key] ?: "No Answer Provided"

                            Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Q${idx + 1}. ${q.text} (Max: ${q.marks} Marks)", fontWeight = FontWeight.Bold)
                                    Text("Student Answer: $studentAns", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF0284C7))
                                    if (q.isMcq) {
                                        Text("Correct Choice: ${q.correctAns}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF16A34A))
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = scoresMap[key] ?: "0",
                                            onValueChange = { scoresMap[key] = it },
                                            label = { Text("Awarded Marks") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = remarksMap[key] ?: "",
                                            onValueChange = { remarksMap[key] = it },
                                            label = { Text("Teacher Comment") },
                                            singleLine = true,
                                            modifier = Modifier.weight(2f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            var totalEarned = 0
                            val finalScMap = mutableMapOf<String, Int>()
                            val finalRemMap = mutableMapOf<String, String>()

                            qList.forEachIndexed { idx, _ ->
                                val key = idx.toString()
                                val m = scoresMap[key]?.toIntOrNull() ?: 0
                                finalScMap[key] = m
                                finalRemMap[key] = remarksMap[key] ?: ""
                                totalEarned += m
                            }

                            val parsedScore = manualMarksInput.filter(Char::isDigit).toIntOrNull() ?: totalEarned
                            val maxM = if (submission.maxMarks > 0) submission.maxMarks else 100
                            val pct = (parsedScore.toDouble() / maxM.toDouble()) * 100.0

                            val updatedSub = submission.copy(
                                scoresMap = finalScMap,
                                remarksMap = finalRemMap,
                                manualMarksStr = manualMarksInput.trim(),
                                teacherFeedback = teacherFeedbackInput.trim(),
                                totalScore = parsedScore,
                                percentage = pct,
                                status = "Evaluated / Graded ✓",
                                evaluatedAt = System.currentTimeMillis()
                            )

                            try {
                                val db = FirebaseFirestore.getInstance()
                                db.collection("test_submissions").document(updatedSub.id).set(
                                    hashMapOf(
                                        "id" to updatedSub.id,
                                        "testId" to updatedSub.testId,
                                        "testTitle" to updatedSub.testTitle,
                                        "batchTitle" to updatedSub.batchTitle,
                                        "studentUid" to updatedSub.studentUid,
                                        "studentName" to updatedSub.studentName,
                                        "studentEmail" to updatedSub.studentEmail,
                                        "answersMap" to updatedSub.answersMap,
                                        "scoresMap" to finalScMap,
                                        "remarksMap" to finalRemMap,
                                        "answerPhotoUrls" to updatedSub.answerPhotoUrls,
                                        "manualMarksStr" to updatedSub.manualMarksStr,
                                        "teacherFeedback" to updatedSub.teacherFeedback,
                                        "autoMcqScore" to updatedSub.autoMcqScore,
                                        "totalScore" to parsedScore,
                                        "maxMarks" to maxM,
                                        "percentage" to pct,
                                        "status" to "Evaluated / Graded ✓",
                                        "isInterrupted" to updatedSub.isInterrupted,
                                        "canRetake" to updatedSub.canRetake,
                                        "submittedAt" to updatedSub.submittedAt,
                                        "evaluatedAt" to System.currentTimeMillis()
                                    ),
                                    com.google.firebase.firestore.SetOptions.merge()
                                )
                            } catch (_: Exception) {}

                            onSaved(updatedSub)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                    ) {
                        Text("Publish Grade & Final Result", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { onDelete(submission) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626))
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete Submission & Grade", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// Student View Evaluated Result Dialog
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewEvaluatedResultDialog(
    submission: StudentSubmission,
    testModel: FullTestModel?,
    onDismiss: () -> Unit
) {
    val qList = testModel?.questions ?: emptyList()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFFF8FAFC)) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text("Result: ${submission.testTitle}", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = null) }
                    }
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF14532D)), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Total Score Obtained", color = Color.White.copy(alpha = 0.8f))
                            Text("${submission.totalScore} / ${submission.maxMarks}", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Percentage: ${submission.percentage.toInt()}% • Status: ${submission.status}", color = Color.White.copy(alpha = 0.9f))
                        }
                    }

                    qList.forEachIndexed { idx, q ->
                        val key = idx.toString()
                        val ans = submission.answersMap[key] ?: "None"
                        val earned = submission.scoresMap[key] ?: 0
                        val comment = submission.remarksMap[key] ?: ""

                        Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Q${idx + 1}. ${q.text}", fontWeight = FontWeight.Bold)
                                Text("Your Answer: $ans", color = Color(0xFF0284C7))
                                if (q.isMcq) {
                                    Text("Correct Option: ${q.correctAns}", color = Color(0xFF16A34A))
                                }
                                Text("Marks Awarded: $earned / ${q.marks}", fontWeight = FontWeight.Bold, color = Color(0xFF14532D))
                                if (comment.isNotBlank()) {
                                    Text("Teacher Remark: $comment", color = Color(0xFFD97706), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Batch Leaderboard Section
@Composable
fun BatchLeaderboardSection(
    submissionsList: List<StudentSubmission>,
    testsList: List<FullTestModel>,
    currentStudentUid: String
) {
    val validSubmissions = remember(submissionsList, testsList) {
        if (testsList.isEmpty()) {
            emptyList()
        } else {
            val existingTestIds = testsList.map { it.id }.toSet()
            submissionsList.filter { sub -> existingTestIds.contains(sub.testId) }
        }
    }

    val leaderboardEntries = remember(validSubmissions) {
        LocalTestManager.computeLeaderboard(validSubmissions)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Batch Academic Leaderboard", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))

        if (testsList.isEmpty() || leaderboardEntries.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (testsList.isEmpty()) "No active tests exist for this batch. Create tests to populate the leaderboard."
                    else "No student test submissions recorded yet.",
                    modifier = Modifier.padding(16.dp),
                    color = Color.Gray,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            leaderboardEntries.forEach { entry ->
                val isMe = entry.studentUid == currentStudentUid
                val rankIcon = when (entry.rank) {
                    1 -> "🥇"
                    2 -> "🥈"
                    3 -> "🥉"
                    else -> "#${entry.rank}"
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = if (isMe) Color(0xFFF0FDF4) else Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(rankIcon, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.studentName + if (isMe) " (You)" else "", fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                            Text("Tests Taken: ${entry.testsTaken} • Total Score: ${entry.totalScore}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${entry.percentage.toInt()}%", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF14532D))
                            Text("Accuracy", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        }
                    }
                }
            }
        }
    }
}
