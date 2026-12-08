package com.example.sushikhasacademyapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.sushikhasacademyapp.ui.animation.*
import com.example.sushikhasacademyapp.ui.theme.SushikhasAcademyAppTheme
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.io.File
import java.io.FileOutputStream

object LoginPrefs {
    private const val PREF_NAME = "sushiksha_login_prefs"
    private const val KEY_IS_LOGGED_IN = "is_logged_in"
    private const val KEY_IS_ADMIN = "is_admin"
    private const val KEY_USER_EMAIL = "user_email"

    fun saveLoginState(context: Context, isLoggedIn: Boolean, isAdmin: Boolean, email: String) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_IS_LOGGED_IN, isLoggedIn)
            .putBoolean(KEY_IS_ADMIN, isAdmin)
            .putString(KEY_USER_EMAIL, email)
            .apply()
    }

    fun isLoggedIn(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_IS_LOGGED_IN, false)
    }

    fun isAdmin(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_IS_ADMIN, false)
    }

    fun getUserEmail(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_USER_EMAIL, "") ?: ""
    }

    fun clearLoginState(context: Context) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
    }
}

object ProfilePrefs {
    private const val PREF_NAME = "sushiksha_profile_prefs"
    private const val KEY_PROFILE_PATH = "profile_image_path"
    private const val KEY_USERNAME = "profile_username"
    private const val KEY_DOB = "profile_dob"
    private const val KEY_CLASS = "profile_class"
    private const val KEY_SCHOOL = "profile_school"
    private const val KEY_EXAM = "profile_exam"

    fun saveUserDetails(context: Context, username: String, dob: String, studentClass: String, school: String, exam: String) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_USERNAME, username)
            .putString(KEY_DOB, dob)
            .putString(KEY_CLASS, studentClass)
            .putString(KEY_SCHOOL, school)
            .putString(KEY_EXAM, exam)
            .apply()
    }

    fun getUserDetails(context: Context): Map<String, String> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return mapOf(
            "username" to (prefs.getString(KEY_USERNAME, "") ?: ""),
            "dob" to (prefs.getString(KEY_DOB, "") ?: ""),
            "class" to (prefs.getString(KEY_CLASS, "") ?: ""),
            "school" to (prefs.getString(KEY_SCHOOL, "") ?: ""),
            "exam" to (prefs.getString(KEY_EXAM, "") ?: "")
        )
    }

    fun saveProfileImage(context: Context, sourceUri: Uri): String? {
        try {
            val inputStream = context.contentResolver.openInputStream(sourceUri)
            val file = File(context.filesDir, "profile_pic.jpg")
            val outputStream = FileOutputStream(file)
            inputStream?.copyTo(outputStream)
            inputStream?.close()
            outputStream.close()
            val path = file.absolutePath
            val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_PROFILE_PATH, path).apply()
            return path
        } catch (_: Exception) {
            return null
        }
    }

    fun getProfileImagePath(context: Context): String? {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val path = prefs.getString(KEY_PROFILE_PATH, null)
        if (path != null && File(path).exists()) {
            return path
        }
        return null
    }
}

class ProfileActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val userEmail = intent.getStringExtra("USER_EMAIL") ?: LoginPrefs.getUserEmail(this)
        val isAdmin = intent.getBooleanExtra("IS_ADMIN", LoginPrefs.isAdmin(this))

        setContent {
            SushikhasAcademyAppTheme {
                ProfileScreen(
                    userEmail = userEmail,
                    isAdmin = isAdmin,
                    onBack = { finish() },
                    onSignOut = {
                        LoginPrefs.clearLoginState(this)
                        FirebaseAuth.getInstance().signOut()
                        val mainIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        }
                        startActivity(mainIntent)
                        finish()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileDialog(
    initialDetails: Map<String, String>,
    onDismiss: () -> Unit,
    onSave: (username: String, dob: String, studentClass: String, school: String, exam: String, newPass: String) -> Unit
) {
    var username by remember { mutableStateOf(initialDetails["username"] ?: "") }
    var dob by remember { mutableStateOf(initialDetails["dob"] ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }

    val classOptions = listOf(
        "Class 1", "Class 2", "Class 3", "Class 4", "Class 5",
        "Class 6", "Class 7", "Class 8", "Class 9", "Class 10",
        "Class 11", "Class 12", "Undergraduate / College", "Post Graduate",
        "Spoken English & Fluency Program", "Advanced Professional English"
    )
    var expandedClass by remember { mutableStateOf(false) }
    var studentClass by remember { mutableStateOf(initialDetails["class"] ?: "") }

    val examOptions = listOf(
        "None / General English",
        "IELTS Preparation",
        "TOEFL Preparation",
        "WBCS / UPSC English",
        "Banking & SSC English",
        "GRE / GMAT Verbal"
    )
    var expandedExam by remember { mutableStateOf(false) }
    var selectedExam by remember { mutableStateOf(initialDetails["exam"]?.ifBlank { "None / General English" } ?: "None / General English") }

    var school by remember { mutableStateOf(initialDetails["school"] ?: "") }
    var newPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    datePickerState.selectedDateMillis?.let { millis ->
                        val formatter = java.text.SimpleDateFormat("dd / MM / yyyy", java.util.Locale.getDefault())
                        dob = formatter.format(java.util.Date(millis))
                    }
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Edit, contentDescription = null, tint = Color(0xFF16A34A))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Edit Account Details", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = dob,
                    onValueChange = { },
                    readOnly = true,
                    label = { Text("Date of Birth") },
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(Icons.Default.DateRange, contentDescription = "Select DOB", tint = Color(0xFF16A34A))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker = true }
                )

                ExposedDropdownMenuBox(
                    expanded = expandedClass,
                    onExpandedChange = { expandedClass = !expandedClass },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = studentClass,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Class / Education Level") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedClass) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = expandedClass,
                        onDismissRequest = { expandedClass = false }
                    ) {
                        classOptions.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    studentClass = option
                                    expandedClass = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = expandedExam,
                    onExpandedChange = { expandedExam = !expandedExam },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = selectedExam,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Competitive Exam Prep") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedExam) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = expandedExam,
                        onDismissRequest = { expandedExam = false }
                    ) {
                        examOptions.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    selectedExam = option
                                    expandedExam = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = school,
                    onValueChange = { school = it },
                    label = { Text("School Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = { Text("New Password (Optional)") },
                    placeholder = { Text("Enter new password to change") },
                    visualTransformation = if (passwordVisible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = null
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(username, dob, studentClass, school, selectedExam, newPassword)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    userEmail: String,
    isAdmin: Boolean,
    onBack: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var profileImagePath by remember {
        mutableStateOf(ProfilePrefs.getProfileImagePath(context))
    }
    var userDetails by remember { mutableStateOf(ProfilePrefs.getUserDetails(context)) }
    var showEditDialog by remember { mutableStateOf(false) }

    var enrolledCourses by remember {
        mutableStateOf<List<String>>(emptyList())
    }
    var enrolledBatches by remember {
        mutableStateOf<List<String>>(emptyList())
    }
    var myInquiriesList by remember {
        mutableStateOf<List<Map<String, Any>>>(emptyList())
    }

    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(userEmail) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: userEmail.replace(".", "_")
        val db = FirebaseFirestore.getInstance()
        try {
            db.collection("users").document(uid)
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null && snapshot.exists()) {
                        val courses = snapshot.get("enrolledCourses") as? List<String>
                        enrolledCourses = courses ?: emptyList()

                        val batches = snapshot.get("enrolledBatches") as? List<String>
                        enrolledBatches = batches ?: emptyList()

                        val cUrl = snapshot.getString("photoUrl") ?: snapshot.getString("photo")
                        if (!cUrl.isNullOrBlank()) {
                            profileImagePath = cUrl
                        }
                    }
                }

            // Realtime listener for student's own submitted inquiries and admin replies
            db.collection("inquiries")
                .whereEqualTo("email", userEmail.trim().lowercase())
                .addSnapshotListener { snap, _ ->
                    if (snap != null) {
                        myInquiriesList = snap.documents.map { doc ->
                            val map = doc.data.orEmpty().toMutableMap()
                            map["id"] = doc.id
                            map
                        }
                    }
                }
        } catch (_: Exception) {}
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val savedPath = ProfilePrefs.saveProfileImage(context, uri)
            if (savedPath != null) {
                profileImagePath = savedPath
            }
            coroutineScope.launch {
                val cloudUrl = com.example.sushikhasacademyapp.data.CloudinaryStorageService.uploadProfileImage(context, uri)
                if (cloudUrl != null) {
                    profileImagePath = cloudUrl
                    Toast.makeText(context, "Profile picture updated in Cloudinary!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    if (showEditDialog) {
        EditProfileDialog(
            initialDetails = userDetails,
            onDismiss = { showEditDialog = false },
            onSave = { newUsername, newDob, newClass, newSchool, newExam, newPass ->
                showEditDialog = false
                ProfilePrefs.saveUserDetails(context, newUsername, newDob, newClass, newSchool, newExam)
                userDetails = ProfilePrefs.getUserDetails(context)

                try {
                    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: userEmail.replace(".", "_")
                    val userData = hashMapOf<String, Any>(
                        "username" to newUsername,
                        "email" to userEmail,
                        "dob" to newDob,
                        "classLevel" to newClass,
                        "school" to newSchool,
                        "exam" to newExam
                    )
                    if (newPass.isNotBlank()) {
                        try {
                            FirebaseAuth.getInstance().currentUser?.updatePassword(newPass)
                                ?.addOnSuccessListener {
                                    Toast.makeText(context, "Password updated successfully in Firebase Auth!", Toast.LENGTH_SHORT).show()
                                }
                                ?.addOnFailureListener { e ->
                                    Toast.makeText(context, "Password update failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                                }
                        } catch (_: Exception) {}
                    }
                    FirebaseFirestore.getInstance().collection("users").document(uid)
                        .set(userData, SetOptions.merge())
                } catch (_: Exception) {}

                Toast.makeText(context, "Profile details updated successfully!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    val profileScrollState = rememberScrollState()

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.elevateOnScroll(profileScrollState),
                title = { Text("My Profile", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFFF1F5F9))
            )
        },
        floatingActionButton = {
            ScrollToTopFAB(scrollState = profileScrollState)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFF1F5F9),
                            Color(0xFFE2E8F0)
                        )
                    )
                )
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .verticalScroll(profileScrollState),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            ScrollProgressIndicator(scrollState = profileScrollState)

            Box(modifier = Modifier.parallaxScroll(profileScrollState, rate = 0.25f)) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clickable { galleryLauncher.launch("image/*") },
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFF16A34A), Color(0xFF22C55E))
                                    ),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(90.dp)
                                    .background(Color.White, shape = CircleShape)
                                    .clip(CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                val path = profileImagePath
                                if (path != null) {
                                    AsyncImage(
                                        model = File(path),
                                        contentDescription = "Profile Picture",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.AccountCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF16A34A),
                                        modifier = Modifier.size(82.dp)
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .background(Color(0xFF14532D), shape = CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "Change Photo",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    val displayName = userDetails["username"]?.ifBlank { null } ?: userEmail.substringBefore("@")
                    Text(
                        text = if (isAdmin) "@sumanghosh_admin" else "@$displayName",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = if (isAdmin) "Lead English Trainer & Administrator" else "Sushiksha English Academy Student",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF64748B)
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    if (!isAdmin) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Email: $userEmail", style = MaterialTheme.typography.bodySmall)
                                if (!userDetails["dob"].isNullOrBlank()) Text("Date of Birth: ${userDetails["dob"]}", style = MaterialTheme.typography.bodySmall)
                                if (!userDetails["class"].isNullOrBlank()) Text("Class: ${userDetails["class"]}", style = MaterialTheme.typography.bodySmall)
                                if (!userDetails["school"].isNullOrBlank()) Text("School: ${userDetails["school"]}", style = MaterialTheme.typography.bodySmall)
                                if (!userDetails["exam"].isNullOrBlank()) Text("Exam Prep: ${userDetails["exam"]}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF16A34A), fontWeight = FontWeight.Bold)
                            }
                        }

                        // Button to allow user to edit their details
                        OutlinedButton(
                            onClick = { showEditDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .bounceClick(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Edit Account Details", fontWeight = FontWeight.Bold)
                        }
                    }

                    Button(
                        onClick = { /* Contact action */ },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .bounceClick(),
                        shape = RoundedCornerShape(25.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                    ) {
                        Text("Contact Academy", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
            }

            // My Enrolled Courses Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("My Enrolled Courses", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))

                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    if (enrolledCourses.isEmpty()) {
                        Text("You are not enrolled in any courses yet. Please contact Admin to get enrolled.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    } else {
                        enrolledCourses.forEach { course ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(course, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }

            // My Enrolled Batches Section (Clickable -> redirects to BatchDetailActivity)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("My Enrolled Batches", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))

                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    if (enrolledBatches.isEmpty()) {
                        Text("You are not enrolled in any batches yet. Please contact Admin to get enrolled.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    } else {
                        enrolledBatches.forEach { batch ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val intent = Intent(context, BatchDetailActivity::class.java).apply {
                                            putExtra("BATCH_TITLE", batch)
                                            putExtra("BATCH_TIMING", "8:30 AM - 10:00 AM (Mon, Sat)")
                                            putExtra("IS_ADMIN", isAdmin)
                                        }
                                        context.startActivity(intent)
                                    }
                                    .padding(vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Schedule, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(batch, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    Text("Tap to view Uploads, Details & Tests →", style = MaterialTheme.typography.labelSmall, color = Color(0xFF16A34A))
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.Gray)
                            }
                        }
                    }
                }
            }

            // My Submitted Inquiries & Admin Replies Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("My Inquiries & Admin Replies (${myInquiriesList.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))

                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    if (myInquiriesList.isEmpty()) {
                        Text("You have not submitted any inquiries or feedback yet.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    } else {
                        myInquiriesList.forEach { inq ->
                            val iType = inq["inquiryType"]?.toString() ?: "Inquiry"
                            val cName = inq["courseName"]?.toString() ?: "General"
                            val msg = inq["message"]?.toString() ?: ""
                            val status = inq["status"]?.toString() ?: "UNSEEN"
                            val adminReply = inq["adminReply"]?.toString() ?: ""

                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(iType, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0284C7))
                                        Text(
                                            text = if (adminReply.isNotBlank()) "REPLIED ✓" else status,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (adminReply.isNotBlank()) Color(0xFF16A34A) else Color(0xFFD97706)
                                        )
                                    }
                                    Text("Item: $cName", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                    if (msg.isNotBlank()) Text("Note: $msg", style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))

                                    if (adminReply.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFFDCFCE7)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text("Teacher/Admin Reply:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF15803D))
                                                Text(adminReply, style = MaterialTheme.typography.bodySmall, color = Color(0xFF14532D))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .bounceClick(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
            ) {
                Text("Sign Out", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold, color = Color.White))
            }
        }
    }
}
