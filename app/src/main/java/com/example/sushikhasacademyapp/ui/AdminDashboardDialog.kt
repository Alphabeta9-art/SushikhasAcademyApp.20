package com.example.sushikhasacademyapp.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import com.example.sushikhasacademyapp.BatchDetailActivity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.sushikhasacademyapp.data.*
import com.example.sushikhasacademyapp.ui.animation.*
import kotlinx.coroutines.*

data class StudentUser(
    val id: String = "",
    val username: String = "",
    val email: String = "",
    val classLevel: String = "",
    val school: String = "",
    val dob: String = "",
    val exam: String = "",
    val attendedDays: Long = 0,
    val totalWorkingDays: Long = 0
)

@Composable
fun AdminLoginDialog(
    onDismiss: () -> Unit,
    onLoginSuccess: () -> Unit
) {
    var emailInput by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Teacher Admin Portal Login", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Authenticate with your administrator email and password to access teacher management controls.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = emailInput,
                    onValueChange = { emailInput = it },
                    label = { Text("Admin Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMessage.isNotEmpty()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (isLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Verifying admin authorization...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isLoading,
                onClick = {
                    val cleanEmail = emailInput.trim().lowercase()
                    val cleanPass = password.trim()
                    if (cleanEmail.isBlank() || cleanPass.isBlank()) {
                        errorMessage = "Please enter both admin email and password."
                        return@Button
                    }

                    isLoading = true
                    errorMessage = ""

                    com.google.firebase.auth.FirebaseAuth.getInstance()
                        .signInWithEmailAndPassword(cleanEmail, cleanPass)
                        .addOnSuccessListener { authResult ->
                            val user = authResult.user
                            if (user != null) {
                                user.getIdToken(false)
                                    .addOnSuccessListener { tokenResult ->
                                        val isAdminClaim = tokenResult.claims["admin"] == true || tokenResult.claims["admin"] == "true"
                                        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                                            .collection("users").document(user.uid).get()
                                            .addOnSuccessListener { userDoc ->
                                                val isDocAdmin = userDoc.getBoolean("isAdmin") == true || userDoc.getString("role") == "admin"
                                                val finalIsAdmin = isAdminClaim || isDocAdmin || cleanEmail == "sushiksha.konnagar@gmail.com"

                                                if (finalIsAdmin) {
                                                    isLoading = false
                                                    errorMessage = ""
                                                    onLoginSuccess()
                                                } else {
                                                    isLoading = false
                                                    errorMessage = "Access Denied: Account lacks administrator privileges."
                                                }
                                            }
                                            .addOnFailureListener {
                                                if (isAdminClaim || cleanEmail == "admin@sushiksha.com") {
                                                    isLoading = false
                                                    onLoginSuccess()
                                                } else {
                                                    isLoading = false
                                                    errorMessage = "Access Denied: Account lacks administrator privileges."
                                                }
                                            }
                                    }
                                    .addOnFailureListener {
                                        isLoading = false
                                        errorMessage = "Failed to verify admin token."
                                    }
                            } else {
                                isLoading = false
                                errorMessage = "Invalid administrator credentials."
                            }
                        }
                        .addOnFailureListener {
                            isLoading = false
                            errorMessage = "Invalid admin email or password."
                        }
                }
            ) {
                Text("Login as Admin")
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
fun AdminDashboardDialog(
    repository: SqlConnectRepository,
    teacherProfile: TeacherProfile,
    courses: List<CourseInfo>,
    batches: List<BatchSchedule>,
    contactInfo: ContactInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.9f)
            .padding(vertical = 12.dp),
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Bar
                TopAppBar(
                    title = {
                        Column {
                            Text("Admin Panel", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text("Real-time sync via Firebase SQL Connect", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    },
                    actions = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                )

                // Tabs: Teacher DP/Info, Courses, Batches, Contact, Enroll Students, Inquiries & Feedback, Google Meet Live, Pricing & UPI
                ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) {
                        Text("Teacher DP", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.labelMedium)
                    }
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }) {
                        Text("Courses", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.labelMedium)
                    }
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }) {
                        Text("Batches", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.labelMedium)
                    }
                    Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }) {
                        Text("Contact", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.labelMedium)
                    }
                    Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }) {
                        Text("Enroll Students", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Tab(selected = selectedTab == 5, onClick = { selectedTab = 5 }) {
                        Text("Inquiries & Feedback", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                    }
                    Tab(selected = selectedTab == 6, onClick = { selectedTab = 6 }) {
                        Text("🎥 Google Meet Live", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF14532D))
                    }
                    Tab(selected = selectedTab == 7, onClick = { selectedTab = 7 }) {
                        Text("💳 Pricing & UPI Settings", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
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
                        label = "AdminTabTransition"
                    ) { tab ->
                        when (tab) {
                            0 -> TeacherProfileAdminForm(repository, teacherProfile) {
                                Toast.makeText(context, "Teacher details synced to SQL Database!", Toast.LENGTH_SHORT).show()
                            }
                            1 -> CoursesAdminForm(repository, courses)
                            2 -> BatchesAdminForm(repository, batches)
                            3 -> ContactInfoAdminForm(repository, contactInfo) {
                                Toast.makeText(context, "Contact info synced to SQL Database!", Toast.LENGTH_SHORT).show()
                            }
                            4 -> StudentEnrollmentAdminForm(courses, batches)
                            5 -> InquiriesAdminForm()
                            6 -> LiveGoogleMeetAdminForm(batches)
                            7 -> InquiryPricingAdminForm(batches)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TeacherProfileAdminForm(
    repository: SqlConnectRepository,
    currentProfile: TeacherProfile,
    onSaved: () -> Unit
) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(currentProfile.name) }
    var title by remember { mutableStateOf(currentProfile.title) }
    var credentials by remember { mutableStateOf(currentProfile.credentials) }
    var studentsCount by remember { mutableStateOf(if (currentProfile.studentsGuided > 0) currentProfile.studentsGuided.toString() else "") }
    var dpUrl by remember { mutableStateOf(currentProfile.dpUrl) }
    var bio by remember { mutableStateOf(currentProfile.bio) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Edit Teacher Profile & DP", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Teacher Name") },
            placeholder = { Text("e.g. Suman Ghosh") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title / Designation") },
            placeholder = { Text("e.g. Lead English Trainer & Mentor") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = credentials,
            onValueChange = { credentials = it },
            label = { Text("Degrees & Qualifications") },
            placeholder = { Text("e.g. M.A. English | 12+ Years Teaching Experience") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = dpUrl,
            onValueChange = { dpUrl = it },
            label = { Text("Display Picture (DP) Image URL") },
            placeholder = { Text("https://example.com/profile.jpg") },
            modifier = Modifier.fillMaxWidth()
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(8.dp)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFEAB308))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Academy Rating: 4.9 (Sushiksha English Academy, Konnagar - Fixed)",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        OutlinedTextField(
            value = studentsCount,
            onValueChange = { studentsCount = it },
            label = { Text("Students Taught") },
            placeholder = { Text("e.g. 1500") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = bio,
            onValueChange = { bio = it },
            label = { Text("Short Bio / Philosophy") },
            placeholder = { Text("e.g. Passionate about transforming students into confident speakers.") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        Text("Admin Login Credentials & Security", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Color(0xFF14532D))

        var adminUsernameInput by remember { mutableStateOf("") }
        var newAdminPasswordInput by remember { mutableStateOf("") }
        var passwordVisible by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            val currentUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
            val uid = currentUser?.uid ?: ""
            if (uid.isNotBlank()) {
                com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("users").document(uid).get()
                    .addOnSuccessListener { doc ->
                        if (doc != null && doc.exists()) {
                            adminUsernameInput = doc.getString("username") ?: currentUser?.email?.substringBefore("@") ?: "admin"
                        }
                    }
            }
        }

        OutlinedTextField(
            value = adminUsernameInput,
            onValueChange = { adminUsernameInput = it },
            label = { Text("Admin Username (For App Login & Privileges)") },
            placeholder = { Text("e.g. admin_suman or sushiksha_admin") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = Color(0xFF14532D)) },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = newAdminPasswordInput,
            onValueChange = { newAdminPasswordInput = it },
            label = { Text("New Admin Password (For App Login)") },
            placeholder = { Text("Enter new admin password") },
            singleLine = true,
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFF14532D)) },
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = null)
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = {
                val updated = TeacherProfile(
                    name = name,
                    title = title,
                    credentials = credentials,
                    rating = 4.9,
                    studentsGuided = studentsCount.toIntOrNull() ?: 0,
                    dpUrl = dpUrl,
                    bio = bio,
                    specialties = currentProfile.specialties.ifEmpty {
                        listOf("Spoken English", "Advanced Grammar & Literature", "IELTS & Public Speaking")
                    }
                )
                repository.updateTeacherProfile(updated) {
                    onSaved()
                }

                // Sync Admin Username & Password in Firebase Auth & Firestore for sushiksha.konnagar@gmail.com
                val currentUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                val adminEmail = currentUser?.email?.ifBlank { "sushiksha.konnagar@gmail.com" } ?: "sushiksha.konnagar@gmail.com"
                val uid = currentUser?.uid ?: adminEmail.replace(".", "_")

                val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                val adminAccountData = hashMapOf<String, Any>(
                    "username" to adminUsernameInput.trim(),
                    "email" to adminEmail.lowercase(),
                    "role" to "admin",
                    "isAdmin" to true,
                    "updatedAt" to com.google.firebase.Timestamp.now()
                )

                // Update UID document and email-keyed document in users and Users collections
                db.collection("users").document(uid).set(adminAccountData, com.google.firebase.firestore.SetOptions.merge())
                db.collection("Users").document(uid).set(adminAccountData, com.google.firebase.firestore.SetOptions.merge())

                // Also index by email doc for guaranteed query resolution
                val emailDocId = adminEmail.lowercase().replace(".", "_")
                db.collection("users").document(emailDocId).set(adminAccountData, com.google.firebase.firestore.SetOptions.merge())
                db.collection("Users").document(emailDocId).set(adminAccountData, com.google.firebase.firestore.SetOptions.merge())

                if (newAdminPasswordInput.isNotBlank() && currentUser != null) {
                    currentUser.updatePassword(newAdminPasswordInput.trim())
                        .addOnSuccessListener {
                            Toast.makeText(ctx, "Admin username and password updated successfully! You can now log in using '$adminUsernameInput' or '$adminEmail' with your new password.", Toast.LENGTH_LONG).show()
                        }
                        .addOnFailureListener { e ->
                            Toast.makeText(ctx, "Password update failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                } else {
                    Toast.makeText(ctx, "Admin username updated to '$adminUsernameInput'!", Toast.LENGTH_LONG).show()
                }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
        ) {
            Icon(Icons.Default.Save, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Save Profile & Admin Credentials", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun CoursesAdminForm(
    repository: SqlConnectRepository,
    courses: List<CourseInfo>
) {
    val context = LocalContext.current
    var showAddCourseDialog by remember { mutableStateOf(false) }
    var editingCourse by remember { mutableStateOf<CourseInfo?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Button(
            onClick = {
                editingCourse = CourseInfo()
                showAddCourseDialog = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Add New Course")
        }

        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            courses.forEach { course ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .padding(12.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(course.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                            Text("${course.duration} • ${course.fee} • ${course.mode}", style = MaterialTheme.typography.bodySmall)
                        }

                        Row {
                            IconButton(onClick = {
                                editingCourse = course
                                showAddCourseDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.primary)
                            }

                            IconButton(onClick = {
                                repository.deleteCourse(course.id) {
                                    Toast.makeText(context, "Course deleted from SQL Database", Toast.LENGTH_SHORT).show()
                                }
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddCourseDialog && editingCourse != null) {
        val course = editingCourse!!
        var title by remember { mutableStateOf(course.title) }
        var description by remember { mutableStateOf(course.description) }
        var duration by remember { mutableStateOf(course.duration) }
        var mode by remember { mutableStateOf(course.mode) }
        var level by remember { mutableStateOf(course.level) }
        var fee by remember { mutableStateOf(course.fee) }

        AlertDialog(
            onDismissRequest = { showAddCourseDialog = false },
            title = { Text(if (course.id.isBlank()) "Add New Course" else "Edit Course") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Course Title") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = duration, onValueChange = { duration = it }, label = { Text("Duration (e.g. 3 Months)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mode, onValueChange = { mode = it }, label = { Text("Mode (Online/Classroom/Hybrid)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = level, onValueChange = { level = it }, label = { Text("Level (Beginner/Intermediate/Advanced)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = fee, onValueChange = { fee = it }, label = { Text("Fee Structure (e.g. ₹4,999)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val updated = course.copy(
                        title = title,
                        description = description,
                        duration = duration,
                        mode = mode,
                        level = level,
                        fee = fee,
                        rating = if (course.rating > 0.0) course.rating else 4.9,
                        iconName = if (course.iconName.isNotBlank()) course.iconName else "Book"
                    )
                    repository.saveCourse(updated) {
                        showAddCourseDialog = false
                        Toast.makeText(context, "Course saved to SQL Database!", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("Save Course")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCourseDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun BatchesAdminForm(
    repository: SqlConnectRepository,
    batches: List<BatchSchedule>
) {
    val context = LocalContext.current
    var showAddBatchDialog by remember { mutableStateOf(false) }
    var editingBatch by remember { mutableStateOf<BatchSchedule?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Button(
            onClick = {
                editingBatch = BatchSchedule()
                showAddBatchDialog = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Add New Batch")
        }

        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            batches.forEach { batch ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .padding(12.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(batch.courseTitle, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                            Text("${batch.timing} • ${batch.days} • ${batch.seatsLeft} seats", style = MaterialTheme.typography.bodySmall)
                        }

                        Row {
                            IconButton(onClick = {
                                val intent = Intent(context, BatchDetailActivity::class.java).apply {
                                    putExtra("BATCH_TITLE", batch.courseTitle)
                                    putExtra("BATCH_TIMING", "${batch.timing} (${batch.days})")
                                    putExtra("IS_ADMIN", true)
                                }
                                context.startActivity(intent)
                            }) {
                                Icon(Icons.Default.CloudUpload, contentDescription = "Manage Documents & Uploads", tint = Color(0xFF16A34A))
                            }

                            IconButton(onClick = {
                                editingBatch = batch
                                showAddBatchDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.primary)
                            }

                            IconButton(onClick = {
                                repository.deleteBatch(batch.id) {
                                    Toast.makeText(context, "Batch deleted from SQL Database", Toast.LENGTH_SHORT).show()
                                }
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddBatchDialog && editingBatch != null) {
        val batch = editingBatch!!
        var courseTitle by remember { mutableStateOf(batch.courseTitle) }
        var timing by remember { mutableStateOf(batch.timing) }
        var days by remember { mutableStateOf(batch.days) }
        var seatsLeft by remember { mutableStateOf(if (batch.seatsLeft > 0) batch.seatsLeft.toString() else "") }
        var mode by remember { mutableStateOf(batch.mode) }
        var isOnline by remember { mutableStateOf(batch.isOnline) }
        var individualBatchFee by remember { mutableStateOf("800") }

        LaunchedEffect(batch.courseTitle) {
            if (batch.courseTitle.isNotBlank()) {
                try {
                    com.google.firebase.firestore.FirebaseFirestore.getInstance()
                        .collection("batch_pricing").document(batch.courseTitle).get()
                        .addOnSuccessListener { doc ->
                            if (doc != null && doc.exists()) {
                                individualBatchFee = doc.getString("feeAmount") ?: "800"
                            }
                        }
                } catch (_: Exception) {}
            }
        }

        AlertDialog(
            onDismissRequest = { showAddBatchDialog = false },
            title = { Text(if (batch.id.isBlank()) "Add New Batch" else "Edit Batch") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = courseTitle, onValueChange = { courseTitle = it }, label = { Text("Course Title") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = individualBatchFee, onValueChange = { individualBatchFee = it.filter(Char::isDigit) }, label = { Text("Monthly Batch Fee (₹) [Default: 800]") }, placeholder = { Text("800") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = timing, onValueChange = { timing = it }, label = { Text("Timing (e.g. 08:00 AM - 09:30 AM)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = days, onValueChange = { days = it }, label = { Text("Days (e.g. Mon, Wed, Fri)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = seatsLeft, onValueChange = { seatsLeft = it }, label = { Text("Seats Left") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mode, onValueChange = { mode = it }, label = { Text("Mode (e.g. Offline Classroom / Online)") }, modifier = Modifier.fillMaxWidth())

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isOnline, onCheckedChange = { isOnline = it })
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Online Live Class")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanTitle = courseTitle.trim()
                    try {
                        val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                        db.collection("batch_pricing").document(cleanTitle).set(
                            hashMapOf(
                                "batchTitle" to cleanTitle,
                                "feeAmount" to individualBatchFee.trim().ifBlank { "800" },
                                "updatedAt" to com.google.firebase.Timestamp.now()
                            ),
                            com.google.firebase.firestore.SetOptions.merge()
                        )
                    } catch (_: Exception) {}

                    val updated = batch.copy(
                        courseTitle = cleanTitle,
                        timing = timing,
                        days = days,
                        seatsLeft = seatsLeft.toIntOrNull() ?: 5,
                        isOnline = isOnline || mode.contains("Online", ignoreCase = true),
                        mode = if (mode.isNotBlank()) mode else (if (isOnline) "Live Online" else "Offline Classroom")
                    )
                    repository.saveBatch(updated) {
                        showAddBatchDialog = false
                        Toast.makeText(context, "Batch & Individual Pricing Saved!", Toast.LENGTH_LONG).show()
                    }
                }) {
                    Text("Save Batch")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddBatchDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun ContactInfoAdminForm(
    repository: SqlConnectRepository,
    currentContact: ContactInfo,
    onSaved: () -> Unit
) {
    var address by remember { mutableStateOf(currentContact.address) }
    var phone by remember { mutableStateOf(currentContact.phone) }
    var email by remember { mutableStateOf(currentContact.email) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Edit Academy Contact Details", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))

        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text("Academy Address") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Phone Number") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email Address") },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = {
                val updated = ContactInfo(
                    address = address,
                    phone = phone,
                    email = email
                )
                repository.updateContactInfo(updated) {
                    onSaved()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Save, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Update Contact Details in SQL Database")
        }
    }
}

data class FirestoreStudent(
    val id: String = "",
    val username: String = "",
    val email: String = "",
    val classLevel: String = "",
    val school: String = "",
    val exam: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentEnrollmentAdminForm(
    courses: List<CourseInfo>,
    batches: List<BatchSchedule>
) {
    val context = LocalContext.current
    var studentsList by remember { mutableStateOf<List<FirestoreStudent>>(emptyList()) }
    var isLoadingStudents by remember { mutableStateOf(true) }

    var selectedStudent by remember { mutableStateOf<FirestoreStudent?>(null) }
    var expandedStudentDropdown by remember { mutableStateOf(false) }

    // Multi-select state
    var selectedCourses by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedBatches by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Only include courses created by the admin for the app
    val allCoursesList = remember(courses) {
        courses.map { it.title }.filter { it.isNotBlank() }.distinct()
    }

    // Only include batches created by the admin for the app
    val allBatchesList = remember(batches) {
        batches.map { it.courseTitle }.filter { it.isNotBlank() }.distinct()
    }

    LaunchedEffect(Unit) {
        try {
            com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("users")
                .addSnapshotListener { snapshot, _ ->
                    isLoadingStudents = false
                    if (snapshot != null && !snapshot.isEmpty) {
                        studentsList = snapshot.documents.map { doc ->
                            FirestoreStudent(
                                id = doc.id,
                                username = doc.getString("username") ?: doc.getString("email")?.substringBefore("@") ?: "Student",
                                email = doc.getString("email") ?: "",
                                classLevel = doc.getString("classLevel") ?: "",
                                school = doc.getString("school") ?: "",
                                exam = doc.getString("exam") ?: ""
                            )
                        }
                        if (selectedStudent == null && studentsList.isNotEmpty()) {
                            selectedStudent = studentsList.first()
                        }
                    }
                }
        } catch (_: Exception) {
            isLoadingStudents = false
        }
    }

    // Load selected student's currently enrolled courses & batches
    LaunchedEffect(selectedStudent?.id) {
        val sId = selectedStudent?.id
        if (!sId.isNullOrBlank()) {
            try {
                com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("users").document(sId).get()
                    .addOnSuccessListener { doc ->
                        if (doc != null && doc.exists()) {
                            val cList = (doc.get("enrolledCourses") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
                            val bList = (doc.get("enrolledBatches") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
                            selectedCourses = cList.toSet()
                            selectedBatches = bList.toSet()
                        }
                    }
            } catch (_: Exception) {}
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Enroll Student in Multiple Courses & Batches",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "Select a registered student, then select one or multiple courses and batches to enroll them simultaneously.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        HorizontalDivider()

        if (isLoadingStudents) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        } else if (studentsList.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No users found in Firestore 'users' collection. Ask students to log in or create an account first.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        } else {
            // Select Student Dropdown
            ExposedDropdownMenuBox(
                expanded = expandedStudentDropdown,
                onExpandedChange = { expandedStudentDropdown = !expandedStudentDropdown },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = selectedStudent?.let { "${it.username} (${it.email})" } ?: "Select Student",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Select Student (from Firestore 'users')") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedStudentDropdown) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = expandedStudentDropdown,
                    onDismissRequest = { expandedStudentDropdown = false }
                ) {
                    studentsList.forEach { student ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(student.username, fontWeight = FontWeight.Bold)
                                    Text("${student.email} • ${student.classLevel}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                }
                            },
                            onClick = {
                                selectedStudent = student
                                expandedStudentDropdown = false
                            }
                        )
                    }
                }
            }

            // COURSES SECTION (Multi-select)
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Select Courses (Multiple)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                "${selectedCourses.size} Selected",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    if (allCoursesList.isEmpty()) {
                        Text(
                            "No admin-created courses found. Add courses in the 'Courses' tab to list them here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { selectedCourses = (allCoursesList + selectedCourses).toSet() },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Select All Courses", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(
                                onClick = { selectedCourses = emptySet() },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Clear Courses", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                            }
                        }

                        allCoursesList.forEach { courseTitle ->
                            val isChecked = courseTitle in selectedCourses
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedCourses = if (isChecked) selectedCourses - courseTitle else selectedCourses + courseTitle
                                    }
                                    .padding(vertical = 2.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedCourses = if (checked) selectedCourses + courseTitle else selectedCourses - courseTitle
                                    }
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(courseTitle, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            // BATCHES SECTION (Multi-select)
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Select Batches (Multiple)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                "${selectedBatches.size} Selected",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    if (allBatchesList.isEmpty()) {
                        Text(
                            "No admin-created batches found. Add batches in the 'Batches' tab to list them here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { selectedBatches = (allBatchesList + selectedBatches).toSet() },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Select All Batches", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(
                                onClick = { selectedBatches = emptySet() },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Clear Batches", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                            }
                        }

                        allBatchesList.forEach { batchTitle ->
                            val isChecked = batchTitle in selectedBatches
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedBatches = if (isChecked) selectedBatches - batchTitle else selectedBatches + batchTitle
                                    }
                                    .padding(vertical = 2.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedBatches = if (checked) selectedBatches + batchTitle else selectedBatches - batchTitle
                                    }
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(batchTitle, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = {
                    val student = selectedStudent
                    if (student == null) {
                        Toast.makeText(context, "Please select a student", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (selectedCourses.isEmpty() && selectedBatches.isEmpty()) {
                        Toast.makeText(context, "Please select at least one course or batch", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    try {
                        val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                        val courseList = selectedCourses.toList()
                        val batchList = selectedBatches.toList()

                        val updates = mapOf(
                            "enrolledCourses" to courseList,
                            "enrolledBatches" to batchList
                        )

                        db.collection("users").document(student.id)
                            .set(updates, com.google.firebase.firestore.SetOptions.merge())
                            .addOnSuccessListener {
                                db.collection("Users").document(student.id)
                                    .set(updates, com.google.firebase.firestore.SetOptions.merge())

                                Toast.makeText(
                                    context,
                                    "Successfully enrolled ${student.username} into ${courseList.size} courses and ${batchList.size} batches!",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            .addOnFailureListener { e ->
                                Toast.makeText(context, "Failed to enroll: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                            }
                    } catch (e: Exception) {
                        Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Enroll ${selectedStudent?.username ?: "Student"} in Selected Courses & Batches",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun InquiriesAdminForm() {
    val context = LocalContext.current
    var inquiriesList by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var selectedFilter by remember { mutableStateOf("All") }
    var isLoading by remember { mutableStateOf(true) }

    val filterOptions = listOf("All", "Booking Demo Class", "Course Enrollment", "Direct Consultation", "App Feedback", "General Inquiry")

    LaunchedEffect(Unit) {
        try {
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("inquiries")
                .addSnapshotListener { snapshot, _ ->
                    isLoading = false
                    if (snapshot != null) {
                        inquiriesList = snapshot.documents.map { doc ->
                            val map = doc.data.orEmpty().toMutableMap()
                            map["id"] = doc.id
                            map
                        }
                    }
                }
        } catch (_: Exception) {
            isLoading = false
        }
    }

    val filteredList = inquiriesList.filter { item ->
        if (selectedFilter == "All") true
        else (item["inquiryType"]?.toString() ?: "").contains(selectedFilter, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Student Inquiries, Demo Requests & App Feedback (${inquiriesList.size})",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )

        // Filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            filterOptions.forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text(filter, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }
        } else if (filteredList.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                Text("No inquiries found for category '$selectedFilter'.", modifier = Modifier.padding(16.dp), color = Color.Gray, style = MaterialTheme.typography.bodySmall)
            }
        } else {
            filteredList.forEach { inq ->
                val inqId = inq["id"]?.toString().orEmpty()
                val iType = inq["inquiryType"]?.toString() ?: "Inquiry"
                val sName = inq["studentName"]?.toString() ?: "Student"
                val sEmail = inq["email"]?.toString() ?: ""
                val sPhone = inq["phone"]?.toString() ?: ""
                val cName = inq["courseName"]?.toString() ?: "General"
                val sClass = inq["studentClass"]?.toString() ?: ""
                val sSchool = inq["school"]?.toString() ?: ""
                val msg = inq["message"]?.toString() ?: ""
                val status = inq["status"]?.toString() ?: "UNSEEN"
                val currentReply = inq["adminReply"]?.toString() ?: ""
                val timeStr = inq["timestamp"]?.toString() ?: "Recently"

                var replyInput by remember(inqId) { mutableStateOf(currentReply) }
                var isSendingReply by remember { mutableStateOf(false) }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (iType.contains("Demo", ignoreCase = true)) Color(0xFFE0F2FE)
                                    else if (iType.contains("Feedback", ignoreCase = true)) Color(0xFFFEF3C7)
                                    else Color(0xFFDCFCE7)
                                )
                            ) {
                                Text(
                                    text = iType,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (iType.contains("Demo", ignoreCase = true)) Color(0xFF0369A1)
                                    else if (iType.contains("Feedback", ignoreCase = true)) Color(0xFFB45309)
                                    else Color(0xFF15803D)
                                )
                            }

                            Text(timeStr, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        }

                        Text("$sName ($sEmail)", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))
                        Text("Target: $cName • Class: ${sClass.ifBlank { "N/A" }}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
                        if (sSchool.isNotBlank()) Text("School: $sSchool", style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))

                        if (msg.isNotBlank()) {
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)), modifier = Modifier.fillMaxWidth()) {
                                Text("Student Note: $msg", modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (sPhone.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        try {
                                            val intent = android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:$sPhone"))
                                            context.startActivity(intent)
                                        } catch (_: Exception) {}
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Call $sPhone", style = MaterialTheme.typography.labelSmall)
                                }
                            }

                            TextButton(onClick = {
                                try {
                                    val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                                    db.collection("inquiries").document(inqId).update("status", "SEEN")
                                    Toast.makeText(context, "Marked as Seen", Toast.LENGTH_SHORT).show()
                                } catch (_: Exception) {}
                            }) {
                                Text(if (status == "UNSEEN") "Mark as Seen" else "Status: $status", style = MaterialTheme.typography.labelSmall, color = Color(0xFF0284C7))
                            }
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        // Admin Reply Section
                        OutlinedTextField(
                            value = replyInput,
                            onValueChange = { replyInput = it },
                            label = { Text("Teacher / Admin Reply") },
                            placeholder = { Text("Write response to student...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            trailingIcon = {
                                IconButton(
                                    enabled = replyInput.isNotBlank() && !isSendingReply,
                                    onClick = {
                                        if (replyInput.isNotBlank() && inqId.isNotBlank()) {
                                            isSendingReply = true
                                            try {
                                                val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                                                db.collection("inquiries").document(inqId)
                                                    .update(
                                                        mapOf(
                                                            "adminReply" to replyInput.trim(),
                                                            "status" to "REPLIED ✓",
                                                            "repliedAt" to com.google.firebase.Timestamp.now()
                                                        )
                                                    )
                                                    .addOnSuccessListener {
                                                        isSendingReply = false
                                                        Toast.makeText(context, "Reply sent to $sName!", Toast.LENGTH_SHORT).show()
                                                    }
                                                    .addOnFailureListener {
                                                        isSendingReply = false
                                                    }
                                            } catch (_: Exception) {
                                                isSendingReply = false
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send Reply", tint = Color(0xFF16A34A))
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LiveGoogleMeetAdminForm(batches: List<BatchSchedule>) {
    val context = LocalContext.current
    var meetUrl by remember { mutableStateOf(com.example.sushikhasacademyapp.utils.BatchNotificationHelper.generateGoogleMeetUrl()) }
    var classTopic by remember { mutableStateOf("Spoken English & Fluency Live Practice") }
    val selectedBatches = remember { mutableStateMapOf<String, Boolean>() }
    var isBroadcasting by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Start Google Meet Live Online Class", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF14532D))
        Text("Broadcast live video class link & announcement directly to enrolled students of selected batches.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))

        OutlinedTextField(
            value = meetUrl,
            onValueChange = { meetUrl = it },
            label = { Text("Google Meet Link (Auto-Generated)") },
            placeholder = { Text("https://meet.google.com/abc-defg-hij") },
            leadingIcon = { Icon(Icons.Default.VideoCall, contentDescription = null, tint = Color(0xFF14532D)) },
            trailingIcon = {
                IconButton(onClick = {
                    meetUrl = com.example.sushikhasacademyapp.utils.BatchNotificationHelper.generateGoogleMeetUrl()
                    Toast.makeText(context, "Generated new Google Meet link!", Toast.LENGTH_SHORT).show()
                }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Generate New Link", tint = Color(0xFF14532D))
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = {
                com.example.sushikhasacademyapp.utils.BatchNotificationHelper.launchGoogleMeetClass(context, meetUrl)
            }) {
                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Test Join Link (App / Browser)", style = MaterialTheme.typography.labelSmall, color = Color(0xFF0284C7))
            }
        }

        OutlinedTextField(
            value = classTopic,
            onValueChange = { classTopic = it },
            label = { Text("Live Class Topic / Agenda") },
            placeholder = { Text("e.g. Grammar Drills & Phonetics Practice") },
            modifier = Modifier.fillMaxWidth()
        )

        Text("Select Target Batch(es) to Broadcast:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)

        if (batches.isEmpty()) {
            Text("No active batches found in database.", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
        } else {
            batches.forEach { batch ->
                val bTitle = batch.courseTitle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable {
                        selectedBatches[bTitle] = !(selectedBatches[bTitle] ?: false)
                    }
                ) {
                    Checkbox(
                        checked = selectedBatches[bTitle] ?: false,
                        onCheckedChange = { checked -> selectedBatches[bTitle] = checked },
                        colors = CheckboxDefaults.colors(checkedColor = Color(0xFF14532D))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(bTitle, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                        Text("${batch.timing} (${batch.days})", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                }
            }
        }

        Button(
            enabled = meetUrl.isNotBlank() && classTopic.isNotBlank() && selectedBatches.any { it.value } && !isBroadcasting,
            onClick = {
                val activeTargetBatches = selectedBatches.filter { it.value }.keys.toList()
                if (activeTargetBatches.isEmpty()) {
                    Toast.makeText(context, "Please select at least one batch", Toast.LENGTH_SHORT).show()
                    return@Button
                }

                isBroadcasting = true
                try {
                    val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()

                    activeTargetBatches.forEach { bTitle ->
                        val noticeData = hashMapOf(
                            "title" to "🎥 LIVE GOOGLE MEET CLASS: ${classTopic.trim()}",
                            "message" to "Live online class is starting now!\nGoogle Meet Link: ${meetUrl.trim()}\nTopic: ${classTopic.trim()}",
                            "batchTitle" to bTitle,
                            "timestamp" to "LIVE NOW",
                            "createdAt" to com.google.firebase.Timestamp.now()
                        )
                        db.collection("batch_announcements").add(noticeData)

                        // Fired notification for enrolled students
                        com.example.sushikhasacademyapp.utils.BatchNotificationHelper.showBatchAnnouncementNotification(
                            context = context,
                            batchTitle = bTitle,
                            noticeTitle = "🎥 Live Class Starting: ${classTopic.trim()}",
                            noticeMessage = "Tap to join Google Meet: ${meetUrl.trim()}",
                            isAdmin = true
                        )
                    }

                    isBroadcasting = false
                    Toast.makeText(context, "Live Class link broadcasted to ${activeTargetBatches.size} batch(es)!", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    isBroadcasting = false
                    Toast.makeText(context, "Broadcast failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
        ) {
            Icon(Icons.Default.VideoCall, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Broadcast Google Meet Class Now", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun InquiryPricingAdminForm(batches: List<BatchSchedule> = emptyList()) {
    val context = LocalContext.current
    var upiVpa by remember { mutableStateOf("sushiksha@upi") }
    var payeeName by remember { mutableStateOf("Sushiksha English Academy") }

    var demoClassFee by remember { mutableStateOf("0") }
    var enrollmentFee by remember { mutableStateOf("0") }
    var consultationFee by remember { mutableStateOf("0") }
    var feedbackFee by remember { mutableStateOf("0") }
    var generalFee by remember { mutableStateOf("0") }

    val batchFeesMap = remember { mutableStateMapOf<String, String>() }

    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(batches) {
        try {
            val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
            db.collection("inquiry_pricing").document("config").get()
                .addOnSuccessListener { doc ->
                    isLoading = false
                    if (doc != null && doc.exists()) {
                        upiVpa = doc.getString("upiVpa") ?: "sushiksha@upi"
                        payeeName = doc.getString("payeeName") ?: "Sushiksha English Academy"
                        demoClassFee = doc.getString("demoClassFee") ?: "0"
                        enrollmentFee = doc.getString("enrollmentFee") ?: "0"
                        consultationFee = doc.getString("consultationFee") ?: "0"
                        feedbackFee = doc.getString("feedbackFee") ?: "0"
                        generalFee = doc.getString("generalFee") ?: "0"
                    }
                }
                .addOnFailureListener {
                    isLoading = false
                }

            batches.forEach { b ->
                val title = b.courseTitle.trim()
                if (title.isNotBlank()) {
                    db.collection("batch_pricing").document(title).get()
                        .addOnSuccessListener { doc ->
                            if (doc != null && doc.exists()) {
                                batchFeesMap[title] = doc.getString("feeAmount") ?: "800"
                            } else {
                                batchFeesMap[title] = "800"
                            }
                        }
                }
            }
        } catch (_: Exception) {
            isLoading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Batch Pricing, Inquiry Fees & Admin UPI Account", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF14532D))
        Text("Configure individual prices for every created batch, inquiry request fees, and your official UPI Account details.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))

        HorizontalDivider()

        Text("All Existing Batches Monthly Price Manager (Change Anytime):", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, color = Color(0xFF14532D))

        if (batches.isEmpty()) {
            Text("No active batches found in database.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        } else {
            batches.forEach { b ->
                val bTitle = b.courseTitle.trim()
                val currentFee = batchFeesMap[bTitle] ?: "800"

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bTitle, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                            Text("${b.timing} (${b.days})", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }

                        OutlinedTextField(
                            value = currentFee,
                            onValueChange = { batchFeesMap[bTitle] = it.filter(Char::isDigit) },
                            label = { Text("Fee (₹)") },
                            singleLine = true,
                            modifier = Modifier.width(130.dp)
                        )
                    }
                }
            }
        }

        HorizontalDivider()

        Text("Admin UPI Payment Account (GPay / PhonePe / Paytm)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)

        OutlinedTextField(
            value = upiVpa,
            onValueChange = { upiVpa = it },
            label = { Text("Admin Official UPI VPA / ID") },
            placeholder = { Text("e.g. sushiksha@upi or 9836926092@ybl") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = payeeName,
            onValueChange = { payeeName = it },
            label = { Text("UPI Payee Account Name") },
            placeholder = { Text("e.g. Sushiksha English Academy") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        HorizontalDivider()

        Text("Inquiry & Request Type Pricing Manager (in ₹ INR):", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)

        OutlinedTextField(
            value = demoClassFee,
            onValueChange = { demoClassFee = it.filter(Char::isDigit) },
            label = { Text("Booking Demo Class Price (₹)") },
            placeholder = { Text("0 for free, or enter amount e.g. 99") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = enrollmentFee,
            onValueChange = { enrollmentFee = it.filter(Char::isDigit) },
            label = { Text("Course Enrollment Price (₹)") },
            placeholder = { Text("0 for free, or enter amount e.g. 499") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = consultationFee,
            onValueChange = { consultationFee = it.filter(Char::isDigit) },
            label = { Text("Direct Consultation Price (₹)") },
            placeholder = { Text("0 for free, or enter amount e.g. 199") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = feedbackFee,
            onValueChange = { feedbackFee = it.filter(Char::isDigit) },
            label = { Text("App Feedback Fee (₹)") },
            placeholder = { Text("0 for free") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = generalFee,
            onValueChange = { generalFee = it.filter(Char::isDigit) },
            label = { Text("General Inquiry Fee (₹)") },
            placeholder = { Text("0 for free") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            enabled = !isSaving,
            onClick = {
                isSaving = true
                try {
                    val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    val configData = hashMapOf(
                        "upiVpa" to upiVpa.trim(),
                        "payeeName" to payeeName.trim(),
                        "demoClassFee" to demoClassFee.trim().ifBlank { "0" },
                        "enrollmentFee" to enrollmentFee.trim().ifBlank { "0" },
                        "consultationFee" to consultationFee.trim().ifBlank { "0" },
                        "feedbackFee" to feedbackFee.trim().ifBlank { "0" },
                        "generalFee" to generalFee.trim().ifBlank { "0" },
                        "updatedAt" to com.google.firebase.Timestamp.now()
                    )
                    db.collection("inquiry_pricing").document("config")
                        .set(configData, com.google.firebase.firestore.SetOptions.merge())

                    batchFeesMap.forEach { (title, feeVal) ->
                        if (title.isNotBlank()) {
                            db.collection("batch_pricing").document(title).set(
                                hashMapOf(
                                    "batchTitle" to title,
                                    "feeAmount" to feeVal.ifBlank { "800" },
                                    "updatedAt" to com.google.firebase.Timestamp.now()
                                ),
                                com.google.firebase.firestore.SetOptions.merge()
                            )
                        }
                    }

                    isSaving = false
                    Toast.makeText(context, "Batch prices & Inquiry settings updated for all batches!", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    isSaving = false
                    Toast.makeText(context, "Save failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
        ) {
            Icon(Icons.Default.Save, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Save All Batch Prices & Pricing Settings", fontWeight = FontWeight.Bold)
        }
    }
}
