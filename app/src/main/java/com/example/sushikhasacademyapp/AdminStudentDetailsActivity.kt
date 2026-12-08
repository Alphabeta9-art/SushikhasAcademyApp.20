package com.example.sushikhasacademyapp

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sushikhasacademyapp.ui.animation.*
import com.example.sushikhasacademyapp.ui.theme.SushikhasAcademyAppTheme
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class AdminStudentDetailsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val batchTitle = intent.getStringExtra("BATCH_TITLE").orEmpty()
        setContent {
            SushikhasAcademyAppTheme {
                if (LoginPrefs.isAdmin(LocalContext.current)) {
                    AdminStudentDetailsScreen(batchTitle, onBack = { finish() })
                } else {
                    LaunchedEffect(Unit) { finish() }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminStudentDetailsScreen(batchTitle: String, onBack: () -> Unit) {
    val context = LocalContext.current
    var students by remember { mutableStateOf<List<StudentUser>>(emptyList()) }
    var selected by remember { mutableStateOf<StudentUser?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }

    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var dob by remember { mutableStateOf("") }
    var studentClass by remember { mutableStateOf("") }
    var school by remember { mutableStateOf("") }
    var exam by remember { mutableStateOf("") }
    var attended by remember { mutableStateOf("") }
    var working by remember { mutableStateOf("") }
    var isVerifiedState by remember { mutableStateOf(true) }
    var loadedStudentId by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        FirebaseFirestore.getInstance().collection("users").addSnapshotListener { snapshot, _ ->
            students = snapshot?.documents?.map { doc ->
                StudentUser(
                    id = doc.id,
                    username = doc.getString("username") ?: doc.getString("email")?.substringBefore("@") ?: "Student",
                    email = doc.getString("email").orEmpty(),
                    classLevel = doc.getString("classLevel").orEmpty(),
                    school = doc.getString("school").orEmpty(),
                    dob = doc.getString("dob").orEmpty(),
                    exam = doc.getString("exam").orEmpty(),
                    attendedDays = doc.getLong("attendedDays") ?: 0L,
                    totalWorkingDays = doc.getLong("totalWorkingDays") ?: 0L
                )
            }.orEmpty()
            val nextSelected = selected?.let { current -> students.firstOrNull { it.id == current.id } } ?: students.firstOrNull()
            selected = nextSelected
            if (nextSelected != null && loadedStudentId != nextSelected.id) {
                val student = nextSelected
                loadedStudentId = student.id
                name = student.username; email = student.email; studentClass = student.classLevel
                school = student.school; dob = student.dob; exam = student.exam
                attended = student.attendedDays.toString(); working = student.totalWorkingDays.toString()

                // Check verification state (default true - admin authorization removed)
                FirebaseFirestore.getInstance().collection("users").document(student.id).get()
                    .addOnSuccessListener { doc ->
                        if (doc != null && doc.exists()) {
                            isVerifiedState = doc.getBoolean("isVerified") ?: true
                        }
                    }
            }
        }
    }

    val scrollState = rememberScrollState()

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.elevateOnScroll(scrollState),
                title = { Text("Admin • Student Details & Attendance", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } }
            )
        },
        floatingActionButton = {
            ScrollToTopFAB(scrollState = scrollState)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(18.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ScrollProgressIndicator(scrollState = scrollState)
            Text(if (batchTitle.isBlank()) "Edit student profiles and attendance" else "Batch: $batchTitle", style = MaterialTheme.typography.bodyMedium)

            ExposedDropdownMenuBox(expanded = menuExpanded, onExpandedChange = { menuExpanded = !menuExpanded }) {
                OutlinedTextField(value = selected?.let { "${it.username} (${it.email})" } ?: "No students found", onValueChange = {}, readOnly = true,
                    label = { Text("Select Student") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(menuExpanded) },
                    modifier = Modifier.menuAnchor().fillMaxWidth())
                ExposedDropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    students.forEach { student -> DropdownMenuItem(text = { Text("${student.username} (${student.email})") }, onClick = {
                        selected = student; loadedStudentId = student.id; name = student.username; email = student.email; studentClass = student.classLevel
                        school = student.school; dob = student.dob; exam = student.exam
                        attended = student.attendedDays.toString(); working = student.totalWorkingDays.toString(); menuExpanded = false

                        FirebaseFirestore.getInstance().collection("users").document(student.id).get()
                            .addOnSuccessListener { doc ->
                                if (doc != null && doc.exists()) {
                                    isVerifiedState = doc.getBoolean("isVerified") ?: true
                                }
                            }
                    }) }
                }
            }

            // Status Card
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFDCFCE7)),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = Color(0xFF15803D)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Status: Account Active & Authorized",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF15803D)
                        )
                        Text(
                            text = "Student can log in and access courses without admin authorization.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF475569)
                        )
                    }
                }
            }

            // Status Indicator Button
            OutlinedButton(
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF16A34A))
                Spacer(Modifier.width(8.dp))
                Text("Account Active & Authorized", color = Color(0xFF16A34A), fontWeight = FontWeight.SemiBold)
            }

            StudentInput("Student Name", name) { name = it }
            StudentInput("Email", email) { email = it }
            StudentInput("Date of Birth", dob) { dob = it }
            StudentInput("Class / Education Level", studentClass) { studentClass = it }
            StudentInput("School", school) { school = it }
            StudentInput("Exam / Course", exam) { exam = it }
            StudentInput("Attended Days", attended) { attended = it.filter(Char::isDigit) }
            StudentInput("Total Working Days", working) { working = it.filter(Char::isDigit) }

            Button(
                enabled = selected != null,
                onClick = {
                    val student = selected ?: return@Button
                    val attendance = attended.toLongOrNull() ?: 0L
                    val days = working.toLongOrNull() ?: 0L
                    if (attendance > days) {
                        Toast.makeText(context, "Attended days cannot exceed working days", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    FirebaseFirestore.getInstance().collection("users").document(student.id).set(mapOf(
                        "username" to name.trim(), "email" to email.trim(), "dob" to dob.trim(),
                        "classLevel" to studentClass.trim(), "school" to school.trim(), "exam" to exam.trim(),
                        "attendedDays" to attendance, "totalWorkingDays" to days
                    ), SetOptions.merge()).addOnSuccessListener {
                        Toast.makeText(context, "Student details saved", Toast.LENGTH_SHORT).show()
                    }.addOnFailureListener { e -> Toast.makeText(context, "Save failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show() }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Save Student Details")
            }
        }
    }
}

@Composable
private fun StudentInput(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}
