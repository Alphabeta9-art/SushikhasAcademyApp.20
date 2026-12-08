package com.example.sushikhasacademyapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.example.sushikhasacademyapp.ui.animation.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import com.google.firebase.auth.FirebaseAuth
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import com.example.sushikhasacademyapp.data.*
import com.example.sushikhasacademyapp.ui.AdminDashboardDialog
import com.example.sushikhasacademyapp.ui.AdminLoginDialog
import com.example.sushikhasacademyapp.ui.animation.*
import com.example.sushikhasacademyapp.ui.theme.SushikhasAcademyAppTheme
import com.example.sushikhasacademyapp.utils.AndroidTextToSpeechHelper
import com.example.sushikhasacademyapp.utils.TextToSpeechHelper

class MainActivity : ComponentActivity() {

    private lateinit var ttsHelper: TextToSpeechHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ttsHelper = AndroidTextToSpeechHelper(this)

        setContent {
            SushikhasAcademyAppTheme {
                AcademyAppScreen(ttsHelper = ttsHelper)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ttsHelper.shutdown()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AcademyAppScreen(ttsHelper: TextToSpeechHelper? = null) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val repository = remember { SqlConnectRepository() }

    val auth = remember { FirebaseAuth.getInstance() }
    var isLoggedIn by remember { mutableStateOf(LoginPrefs.isLoggedIn(context) || auth.currentUser != null) }
    var isAdminLoggedIn by remember { mutableStateOf(LoginPrefs.isAdmin(context)) }
    var loggedInEmail by remember { mutableStateOf(LoginPrefs.getUserEmail(context).ifBlank { auth.currentUser?.email ?: "student@sushiksha.com" }) }

    var enrolledBatchesState by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(loggedInEmail) {
        val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
        val currentUid = auth.currentUser?.uid
        val cleanEmail = loggedInEmail.trim().lowercase()

        val updateBatchesFromDoc: (com.google.firebase.firestore.DocumentSnapshot) -> Unit = { doc ->
            val list = (doc.get("enrolledBatches") as? List<*>)?.mapNotNull { it?.toString() }
            if (list != null) {
                enrolledBatchesState = list
            }
        }

        if (!currentUid.isNullOrBlank()) {
            db.collection("users").document(currentUid)
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null && snapshot.exists()) {
                        updateBatchesFromDoc(snapshot)
                    }
                }
        }

        if (cleanEmail.isNotBlank()) {
            db.collection("users").whereEqualTo("email", cleanEmail)
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null && !snapshot.isEmpty) {
                        updateBatchesFromDoc(snapshot.documents.first())
                    }
                }

            db.collection("Users").whereEqualTo("email", cleanEmail)
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null && !snapshot.isEmpty) {
                        updateBatchesFromDoc(snapshot.documents.first())
                    }
                }
        }
    }

    if (!isLoggedIn) {
        LoginScreen(
            onLoginSuccess = { isAdmin, email ->
                isAdminLoggedIn = isAdmin
                loggedInEmail = email
                isLoggedIn = true
            }
        )
        return
    }

    val teacherProfile by repository.teacherProfile.collectAsState()
    val courses by repository.courses.collectAsState()
    val batches by repository.batches.collectAsState()
    val contactInfo by repository.contactInfo.collectAsState()
    val isLoading by repository.isLoading.collectAsState()

    var selectedCategory by remember { mutableStateOf("All Courses") }
    var showInquiryDialog by remember { mutableStateOf(false) }
    var selectedInquiryType by remember { mutableStateOf("Course Enrollment") }
    var selectedCourseForInquiry by remember { mutableStateOf("") }
    var showAdminDashboardDialog by remember { mutableStateOf(false) }
    var showDictionaryBrowser by remember { mutableStateOf(false) }

    val testimonials = remember {
        listOf(
            Testimonial("Ankita", "Basic English", "I presently study English in Sushiksha Academy under Suman Sir's guidance. I hope this academy is the top English Academy in Konnagar as so many students are passing every years with letter marks.", 5),
            Testimonial("Agnimitra Saha", "Board batch student", "Excellent teaching! The concepts are explained so clearly and the study environment is really motivating. Highly recommended for all students.", 5),
            Testimonial("Debolina Mitra", "Spoken English", "Great ambience to learn English easily. Not just the grammar rules but also the speaking fluency is remarkable", 5)
        )
    }

    val mainScrollState = rememberScrollState()
    val batchesLazyListState = rememberLazyListState()
    val testimonialsLazyListState = rememberLazyListState()

    var latestBatchNotice by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    val notifiedDocIds = remember { mutableSetOf<String>() }

    LaunchedEffect(enrolledBatchesState) {
        if (enrolledBatchesState.isEmpty()) return@LaunchedEffect
        try {
            val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
            db.collection("batch_announcements")
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null) {
                        snapshot.documentChanges.forEach { change ->
                            if (change.type == com.google.firebase.firestore.DocumentChange.Type.ADDED) {
                                val doc = change.document
                                val bTitle = doc.getString("batchTitle").orEmpty()
                                val nTitle = doc.getString("title").orEmpty()
                                val nMsg = doc.getString("message").orEmpty()
                                val docId = doc.id

                                val isEnrolledInThisBatch = enrolledBatchesState.any {
                                    it.trim().equals(bTitle.trim(), ignoreCase = true) ||
                                            it.trim().startsWith("$bTitle (", ignoreCase = true)
                                }

                                if (isEnrolledInThisBatch && !notifiedDocIds.contains(docId) && nTitle.isNotBlank()) {
                                    notifiedDocIds.add(docId)
                                    latestBatchNotice = Triple(bTitle, nTitle, nMsg)
                                    com.example.sushikhasacademyapp.utils.BatchNotificationHelper.showBatchAnnouncementNotification(
                                        context = context,
                                        batchTitle = bTitle,
                                        noticeTitle = nTitle,
                                        noticeMessage = nMsg,
                                        isAdmin = isAdminLoggedIn
                                    )
                                }
                            }
                        }
                    }
                }
        } catch (_: Exception) {}
    }

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.elevateOnScroll(mainScrollState),
                title = {
                    Column {
                        Text(
                            text = "Sushiksha English Academy",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Guided by ${if (teacherProfile.name.isNotBlank()) teacherProfile.name else "Faculty Mentor"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    // Chat: batch group chats + messages with the academy/admin
                    IconButton(onClick = {
                        val intent = Intent(context, ChatActivity::class.java).apply {
                            putExtra("USER_EMAIL", loggedInEmail)
                            putExtra("IS_ADMIN", isAdminLoggedIn)
                            putStringArrayListExtra("ENROLLED_BATCHES", ArrayList(enrolledBatchesState))
                        }
                        context.startActivity(intent)
                    }) {
                        Icon(
                            imageVector = Icons.Default.Forum,
                            contentDescription = "Chat",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    IconButton(onClick = {
                        val phoneNum = contactInfo.phone.ifBlank { "+919836926092" }
                        try {
                            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNum"))
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            Toast.makeText(context, "Calling: $phoneNum", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Default.Phone,
                            contentDescription = "Call Teacher",
                            tint = MaterialTheme.colorScheme.primary
                        )

                    }

                    // Admin Portal Icon - BLOCKED / HIDDEN if not logged in as admin
                    if (isAdminLoggedIn) {
                        IconButton(onClick = {
                            showAdminDashboardDialog = true
                        }) {
                            Icon(
                                imageVector = Icons.Default.AdminPanelSettings,
                                contentDescription = "Admin Portal",
                                tint = Color(0xFF16A34A)
                            )
                        }
                    }

                    var savedProfilePath by remember { mutableStateOf(ProfilePrefs.getProfileImagePath(context)) }

                    SideEffect {
                        savedProfilePath = ProfilePrefs.getProfileImagePath(context)
                    }

                    IconButton(onClick = {
                        val intent = Intent(context, ProfileActivity::class.java).apply {
                            putExtra("USER_EMAIL", loggedInEmail)
                            putExtra("IS_ADMIN", isAdminLoggedIn)
                        }
                        context.startActivity(intent)
                    }) {
                        val path = savedProfilePath
                        if (!path.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.LightGray),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = java.io.File(path),
                                    contentDescription = "User Profile",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "User Profile",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ScrollToTopFAB(scrollState = mainScrollState)
                ExtendedFloatingActionButton(
                    onClick = {
                        selectedCourseForInquiry = "General Inquiry"
                        showInquiryDialog = true
                    },
                    modifier = Modifier.bounceClick(),
                    icon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null) },
                    text = { Text("Enroll / Inquire") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(mainScrollState)
                .padding(bottom = 80.dp)
        ) {
            ScrollProgressIndicator(scrollState = mainScrollState)

            latestBatchNotice?.let { (bTitle, nTitle, nMsg) ->
                AnimatedVisibility(
                    visible = true,
                    enter = slideInVertically { -it } + fadeIn(),
                    exit = slideOutVertically { -it } + fadeOut()
                ) {
                    Surface(
                        color = Color(0xFF14532D),
                        contentColor = Color.White,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Campaign, contentDescription = null, tint = Color(0xFF4ADE80))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("📢 New Batch Announcement!", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF4ADE80))
                                    Text("[$bTitle] $nTitle", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val isLiveMeet = nMsg.contains("meet.google.com") || nTitle.contains("meet.google.com")
                                if (isLiveMeet) {
                                    val extractedMeetUrl = nMsg.split("\\s+".toRegex())
                                        .firstOrNull { it.contains("meet.google.com") }
                                        ?.replace("Link:", "")?.replace("URL:", "")?.trim()
                                        ?: "https://meet.google.com/"

                                    Button(
                                        onClick = {
                                            com.example.sushikhasacademyapp.utils.BatchNotificationHelper.launchGoogleMeetClass(context, extractedMeetUrl)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4ADE80)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.VideoCall, contentDescription = null, tint = Color(0xFF14532D), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Join Live", color = Color(0xFF14532D), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                }

                                TextButton(
                                    onClick = {
                                        latestBatchNotice = null
                                        val intent = Intent(context, BatchDetailActivity::class.java).apply {
                                            putExtra("BATCH_TITLE", bTitle)
                                            putExtra("IS_ADMIN", isAdminLoggedIn)
                                        }
                                        context.startActivity(intent)
                                    }
                                ) {
                                    Text("View Notice", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold)
                                }
                                IconButton(onClick = { latestBatchNotice = null }) {
                                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            val infiniteTransition = rememberInfiniteTransition(label = "LiveSyncPulse")
            val pulseAlpha by infiniteTransition.animateFloat(
                initialValue = 0.5f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(900, easing = LinearOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "pulseAlpha"
            )
            val pulseScale by infiniteTransition.animateFloat(
                initialValue = 0.85f,
                targetValue = 1.15f,
                animationSpec = infiniteRepeatable(
                    animation = tween(900, easing = LinearOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "pulseScale"
            )

            // Firebase SQL Connect Indicator Bar
            Surface(
                color = Color(0xFFDCFCE7),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .graphicsLayer {
                                    scaleX = pulseScale
                                    scaleY = pulseScale
                                    alpha = pulseAlpha
                                }
                                .clip(CircleShape)
                                .background(Color(0xFF16A34A))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Firestore • Live Sync Active",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF15803D)
                        )
                    }

                    IconButton(
                        onClick = {
                            coroutineScope.launch {
                                repository.fetchLatestFromServer()
                            }
                            Toast.makeText(context, "Refreshed live data from Firestore!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Sync Now",
                            tint = Color(0xFF15803D),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Teacher Profile Header Section
            Box(modifier = Modifier.parallaxScroll(mainScrollState, rate = 0.25f)) {
                TeacherProfileCard(
                    teacherProfile = teacherProfile,
                    onInquireClick = {
                        selectedCourseForInquiry = "Direct Consultation"
                        showInquiryDialog = true
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Professional Word of the Day (1000 Words Dictionary)
            Box(modifier = Modifier.scrollEntranceEffect(mainScrollState)) {
                WordOfTheDayCard(
                    ttsHelper = ttsHelper,
                    onOpenDictionaryBrowser = { showDictionaryBrowser = true }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Category Filter Chips
            Box(modifier = Modifier.scrollEntranceEffect(mainScrollState)) {
                CategoryFilterBar(
                    selectedCategory = selectedCategory,
                    onCategorySelected = { selectedCategory = it }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Courses Section
            SectionHeader(
                title = "Popular Courses",
                subtitle = "Choose a program tailored for your learning goals"
            )

            AnimatedContent(
                targetState = selectedCategory,
                transitionSpec = {
                    (fadeIn(tween(280)) + slideInVertically { 30 }) togetherWith (fadeOut(tween(180)))
                },
                label = "CategoryCoursesTransition"
            ) { category ->
                val currentFiltered = courses.filter { course ->
                    when (category) {
                        "Spoken English" -> course.title.contains("Spoken", ignoreCase = true)
                        "Grammar" -> course.title.contains("Grammar", ignoreCase = true)
                        "Competitive Exams" -> course.title.contains("Competitive", ignoreCase = true) || course.title.contains("IELTS", ignoreCase = true)
                        "Corporate" -> course.title.contains("Business", ignoreCase = true)
                        else -> true
                    }
                }

                if (currentFiltered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLoading) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Fetching courses from SQL database...", style = MaterialTheme.typography.bodyMedium)
                            }
                        } else {
                            Text("No courses available. Admin can add courses from the Admin Portal.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        currentFiltered.forEachIndexed { index, course ->
                            StaggeredAnimatedItem(index = index) {
                                CourseCard(
                                    course = course,
                                    onEnrollClick = {
                                        selectedCourseForInquiry = course.title
                                        showInquiryDialog = true
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Batches Section
            SectionHeader(
                title = "Upcoming Batches",
                subtitle = "Limited seats available for individual attention"
            )

            if (batches.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (isLoading) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Fetching batches from SQL database...", style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        Text("No upcoming batches scheduled yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                Column {
                    ScrollProgressIndicator(lazyListState = batchesLazyListState, totalItems = batches.size)
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(
                        state = batchesLazyListState,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(batches) { index, batch ->
                            StaggeredAnimatedItem(index = index) {
                                Box(modifier = Modifier.lazyItemScrollAnimation(batchesLazyListState, index)) {
                                    BatchCard(batch = batch) {
                                        val batchTitle = batch.courseTitle
                                        val canonicalTarget = batchTitle.trim().lowercase().substringBefore("(").trim()
                                        val isEnrolled = enrolledBatchesState.any { enrolled ->
                                            val cleanEnrolled = enrolled.trim().lowercase().substringBefore("(").trim()
                                            cleanEnrolled == canonicalTarget ||
                                                enrolled.trim().equals(batchTitle.trim(), ignoreCase = true) ||
                                                enrolled.trim().startsWith("$batchTitle (", ignoreCase = true) ||
                                                cleanEnrolled.contains(canonicalTarget) ||
                                                canonicalTarget.contains(cleanEnrolled)
                                        }
                                        if (isAdminLoggedIn || isEnrolled) {
                                            val intent = Intent(context, BatchDetailActivity::class.java).apply {
                                                putExtra("BATCH_TITLE", batch.courseTitle)
                                                putExtra("BATCH_TIMING", "${batch.timing} (${batch.days})")
                                                putExtra("IS_ADMIN", isAdminLoggedIn)
                                            }
                                            context.startActivity(intent)
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "You are not enrolled in ${batch.courseTitle} yet. Contact Admin to enroll!",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Why Choose Section
            Box(modifier = Modifier.scrollEntranceEffect(mainScrollState)) {
                WhyChooseUsSection(teacherName = if (teacherProfile.name.isNotBlank()) teacherProfile.name else "Our Faculty")
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Student Testimonials Section
            SectionHeader(
                title = "What Our Students Say",
                subtitle = "Feedback from learners in Konnagar, West Bengal"
            )

            Column {
                ScrollProgressIndicator(lazyListState = testimonialsLazyListState, totalItems = testimonials.size)
                Spacer(modifier = Modifier.height(4.dp))
                LazyRow(
                    state = testimonialsLazyListState,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(testimonials) { index, testimonial ->
                        StaggeredAnimatedItem(index = index) {
                            Box(modifier = Modifier.lazyItemScrollAnimation(testimonialsLazyListState, index)) {
                                TestimonialCard(testimonial = testimonial)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Contact Footer Section
            Box(modifier = Modifier.scrollEntranceEffect(mainScrollState)) {
                ContactFooterCard(
                    contactInfo = contactInfo,
                    teacherName = if (teacherProfile.name.isNotBlank()) teacherProfile.name else "Faculty Mentor",
                    onFeedbackClick = {
                        selectedInquiryType = "App Feedback"
                        selectedCourseForInquiry = "App Feedback"
                        showInquiryDialog = true
                    }
                )
            }
        }
    }

    // Inquiry Dialog
    if (showInquiryDialog) {
        InquiryDialog(
            initialInquiryType = selectedInquiryType,
            initialCourse = selectedCourseForInquiry,
            teacherName = teacherProfile.name,
            onDismiss = { showInquiryDialog = false },
            onSubmitSuccess = {
                showInquiryDialog = false
            }
        )
    }

    // Admin Dashboard Dialog
    if (showAdminDashboardDialog) {
        AdminDashboardDialog(
            repository = repository,
            teacherProfile = teacherProfile,
            courses = courses,
            batches = batches,
            contactInfo = contactInfo,
            onDismiss = { showAdminDashboardDialog = false }
        )
    }

    // 1000 Words Dictionary Browser Dialog
    if (showDictionaryBrowser) {
        DictionaryBrowserDialog(
            ttsHelper = ttsHelper,
            onDismiss = { showDictionaryBrowser = false }
        )
    }
}

@Composable
fun TeacherProfileCard(
    teacherProfile: TeacherProfile,
    onInquireClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            if (teacherProfile.name.isBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Fetching faculty profile from SQL database...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Dynamic Teacher DP (Image URL or Initials fallback)
                    if (teacherProfile.dpUrl.isNotBlank()) {
                        AsyncImage(
                            model = teacherProfile.dpUrl,
                            contentDescription = "Teacher DP",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.secondary
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = teacherProfile.name.split(" ").mapNotNull { it.firstOrNull() }.joinToString("").ifBlank { "SA" },
                                color = Color.White,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = teacherProfile.name,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Verified Faculty",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .pulseGlow(color = MaterialTheme.colorScheme.primary)
                            )
                        }

                        if (teacherProfile.title.isNotBlank()) {
                            Text(
                                text = teacherProfile.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (teacherProfile.credentials.isNotBlank()) {
                            Text(
                                text = teacherProfile.credentials,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }

                        if (teacherProfile.rating > 0.0 || teacherProfile.studentsGuided > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                if (teacherProfile.rating > 0.0) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = "Rating",
                                        tint = Color(0xFFFFB800),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = " ${teacherProfile.rating} ",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                if (teacherProfile.studentsGuided > 0) {
                                    Text(
                                        text = "(",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                    )
                                    AnimatedNumberCounter(
                                        targetNumber = teacherProfile.studentsGuided,
                                        suffix = "+ Students Guided)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (teacherProfile.specialties.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    teacherProfile.specialties.take(3).forEach { specialty ->
                        ExpertiseTag(specialty)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onInquireClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .bounceClick(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (teacherProfile.name.isNotBlank()) "Book Free Demo Class with ${teacherProfile.name}" else "Book Free Demo Class")
            }
        }
    }
}

@Composable
fun ExpertiseTag(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier.bounceClick()
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun WordOfTheDayCard(
    ttsHelper: TextToSpeechHelper?,
    onOpenDictionaryBrowser: () -> Unit
) {
    val wordsList = DictionaryData.words
    var currentWordIndex by remember {
        mutableIntStateOf(kotlin.random.Random.nextInt(wordsList.size))
    }
    val currentWord = wordsList[currentWordIndex % wordsList.size]
    var isSpeaking by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .animatedGradientBorder(
                borderWidth = 1.5.dp,
                shape = RoundedCornerShape(16.dp),
                colors = listOf(Color(0xFF0284C7), Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFF0284C7))
            ),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFF0F9FF)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color(0xFF0284C7), shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Book,
                        contentDescription = null,
                        tint = Color.White
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                AnimatedContent(
                    targetState = currentWord,
                    transitionSpec = {
                        (fadeIn(tween(250)) + slideInHorizontally { 40 }) togetherWith (fadeOut(tween(180)) + slideOutHorizontally { -40 })
                    },
                    modifier = Modifier.weight(1f),
                    label = "WordTransition"
                ) { wordItem ->
                    Column {
                        Text(
                            text = "WORD OF THE DAY :",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF0369A1)
                        )
                        Text(
                            text = wordItem.word,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF0C4A6E)
                        )
                        Text(
                            text = "Pronunciation: ${wordItem.pronunciation}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF0284C7)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    AudioWaveVisualizer(
                        isPlaying = isSpeaking,
                        barColor = Color(0xFF0284C7),
                        modifier = Modifier.padding(end = 4.dp)
                    )

                    val ctx = LocalContext.current
                    IconButton(
                        onClick = {
                            val speechText = "Word: ${currentWord.word}. Meaning: ${currentWord.meaning}. Example: ${currentWord.example}"
                            isSpeaking = true
                            ttsHelper?.speak(speechText)
                            Toast.makeText(ctx, "Speaking Word of the Day...", Toast.LENGTH_SHORT).show()
                            coroutineScope.launch {
                                delay(4000)
                                isSpeaking = false
                            }
                        },
                        modifier = Modifier.bounceClick()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Listen Pronunciation",
                            tint = Color(0xFF0284C7),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            AnimatedContent(
                targetState = currentWord,
                transitionSpec = {
                    fadeIn(tween(250)) togetherWith fadeOut(tween(180))
                },
                label = "MeaningTransition"
            ) { wordItem ->
                Column {
                    Text(
                        text = "Meaning: ${wordItem.meaning}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF334155)
                    )

                    Text(
                        text = "Example: \"${wordItem.example}\"",
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic),
                        color = Color(0xFF0284C7),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            currentWordIndex = if (currentWordIndex > 0) currentWordIndex - 1 else wordsList.size - 1
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Previous", fontSize = 12.sp)
                    }

                    TextButton(
                        onClick = {
                            currentWordIndex = (currentWordIndex + 1) % wordsList.size
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Next", fontSize = 12.sp)
                    }
                }

                OutlinedButton(
                    onClick = onOpenDictionaryBrowser,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Search 1000 Words", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun DictionaryBrowserDialog(
    ttsHelper: TextToSpeechHelper?,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val allWords = DictionaryData.words
    val filteredWords = remember(searchQuery) {
        if (searchQuery.isBlank()) allWords else allWords.filter {
            it.word.contains(searchQuery, ignoreCase = true) || it.meaning.contains(searchQuery, ignoreCase = true)
        }
    }
    val dictLazyListState = rememberLazyListState()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Professional 1000 Word Dictionary", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text("Tap the speaker icon to listen aloud", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        },
        text = {
            Box(modifier = Modifier.height(420.dp)) {
                Column(modifier = Modifier.fillMaxSize()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search words or meanings...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                    )

                    ScrollProgressIndicator(lazyListState = dictLazyListState, totalItems = filteredWords.size)
                    Spacer(modifier = Modifier.height(4.dp))

                    LazyColumn(
                        state = dictLazyListState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        itemsIndexed(filteredWords) { index, item ->
                            Box(modifier = Modifier.lazyItemScrollAnimation(dictLazyListState, index)) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .padding(12.dp)
                                            .fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("${item.id}. ${item.word}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(item.pronunciation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                            }
                                            Text(item.meaning, style = MaterialTheme.typography.bodySmall)
                                        }

                                        IconButton(onClick = {
                                            ttsHelper?.speak(item.word)
                                        }) {
                                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Listen", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                ScrollToTopFAB(
                    lazyListState = dictLazyListState,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun CategoryFilterBar(selectedCategory: String, onCategorySelected: (String) -> Unit) {
    val categories = listOf("All Courses", "Spoken English", "Grammar", "Competitive Exams", "Corporate")
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(categories) { category ->
            val isSelected = selectedCategory == category
            val scale by animateFloatAsState(
                targetValue = if (isSelected) 1.05f else 1.0f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "CategoryChipScale"
            )
            val containerColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                animationSpec = tween(250),
                label = "CategoryChipBg"
            )
            val labelColor by animateColorAsState(
                targetValue = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = tween(250),
                label = "CategoryChipText"
            )

            Surface(
                onClick = { onCategorySelected(category) },
                shape = RoundedCornerShape(20.dp),
                color = containerColor,
                shadowElevation = if (isSelected) 4.dp else 0.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isSelected) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = category,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium),
                        color = labelColor
                    )
                }
            }
        }
    }
}

@Composable
fun SectionHeader(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
        )
    }
}

@Composable
fun CourseCard(course: CourseInfo, onEnrollClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var isExpanded by remember { mutableStateOf(false) }

    val cardScale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "CourseCardScale"
    )

    val iconVector = when (course.iconName) {
        "Book" -> Icons.Default.Book
        "School" -> Icons.Default.School
        "Person" -> Icons.Default.Person
        else -> Icons.Default.Call
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .clickable(interactionSource = interactionSource, indication = null) {
                isExpanded = !isExpanded
            },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(
            modifier = Modifier
                .animateContentSize(animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy))
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconVector,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = course.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Level: ${course.level}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(text = " • ", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = course.duration,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = course.fee,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = course.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = Color(0xFFFFB800),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${course.rating}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = course.mode,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                Button(
                    onClick = onEnrollClick,
                    modifier = Modifier.bounceClick(),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text("Enroll Now", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun BatchCard(batch: BatchSchedule, onSelectBatch: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val cardScale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "BatchCardScale"
    )

    Card(
        modifier = Modifier
            .width(260.dp)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onSelectBatch),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (batch.isOnline) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                    shape = RoundedCornerShape(6.dp),
                    modifier = if (batch.isOnline) Modifier.pulseGlow(color = Color(0xFF16A34A)) else Modifier
                ) {
                    Text(
                        text = if (batch.isOnline) "Live Online" else "Offline Classroom",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (batch.isOnline) Color(0xFF15803D) else Color(0xFFB45309)
                    )
                }

                Text(
                    text = "${batch.seatsLeft} seats left!",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFFDC2626)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = batch.courseTitle,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = batch.timing,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = batch.days,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun WhyChooseUsSection(teacherName: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Why Learn with $teacherName?",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(12.dp))

            FeatureItem(
                icon = Icons.Default.Person,
                title = "1-on-1 Speaking Practice",
                description = "Daily individual speaking turns to dissolve stage fear and accent anxiety."
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            FeatureItem(
                icon = Icons.Default.Book,
                title = "Custom English Workbooks",
                description = "Handcrafted grammar guides, vocabulary lists, and idiom compilations by $teacherName Sir."
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            FeatureItem(
                icon = Icons.Default.CheckCircle,
                title = "Small Batch Size",
                description = "Ensuring personalized feedback on sentence construction and pronunciation."
            )
        }
    }
}

@Composable
fun FeatureItem(icon: ImageVector, title: String, description: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun FeaturedGoogleReviewCard(
    testimonial: Testimonial,
    onOpenGoogleReviews: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        ),
        border = BorderStroke(1.5.dp, Color(0xFF16A34A).copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = Color(0xFFE8F5E9),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "G",
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF4285F4),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Google Review",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF1B5E20)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        color = Color(0xFFFFF9C4),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = Color(0xFFFFB800),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Highest Rated (5.0 ★)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFFF57F17)
                            )
                        }
                    }
                }

                TextButton(
                    onClick = onOpenGoogleReviews,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("View on Google", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "\"${testimonial.review}\"",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Normal),
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(MaterialTheme.colorScheme.primary, shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = testimonial.studentName.take(1),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = testimonial.studentName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Verified Google Reviewer",
                                tint = Color(0xFF4285F4),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = testimonial.courseTaken,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Text(
                    text = "📍 Konnagar, West Bengal",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun TestimonialCard(testimonial: Testimonial) {
    Card(
        modifier = Modifier.width(280.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (testimonial.isTopGoogleReview) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant
        ),
        border = if (testimonial.isTopGoogleReview) BorderStroke(1.dp, Color(0xFF16A34A).copy(alpha = 0.5f)) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = if (testimonial.isTopGoogleReview) 3.dp else 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (testimonial.isTopGoogleReview) {
                Surface(
                    color = Color(0xFFDCFCE7),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "G",
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF4285F4),
                            style = MaterialTheme.typography.labelSmall
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Highest Rated Google Review",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF15803D)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(MaterialTheme.colorScheme.primary, shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = testimonial.studentName.take(1),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = testimonial.studentName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        if (testimonial.isTopGoogleReview) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Verified Review",
                                tint = Color(0xFF4285F4),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = testimonial.courseTaken,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                repeat(testimonial.rating) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = Color(0xFFFFB800),
                        modifier = Modifier.size(14.dp)
                    )
                }
                if (testimonial.isTopGoogleReview) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "5.0 ★",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFFB45309)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "\"${testimonial.review}\"",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (testimonial.location.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "📍 ${testimonial.location}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
fun ContactFooterCard(
    contactInfo: ContactInfo,
    teacherName: String,
    onFeedbackClick: () -> Unit = {}
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Sushiksha English Academy",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = "Teacher: $teacherName",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (contactInfo.address.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = contactInfo.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        val addressQuery = Uri.encode(contactInfo.address)
                        val gmmIntentUri = Uri.parse("geo:0,0?q=$addressQuery")
                        val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri).apply {
                            setPackage("com.google.android.apps.maps")
                        }
                        try {
                            context.startActivity(mapIntent)
                        } catch (_: Exception) {
                            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$addressQuery"))
                            context.startActivity(webIntent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                ) {
                    Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Location in Google Maps", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (contactInfo.phone.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable {
                            val phoneNum = contactInfo.phone.ifBlank { "+919836926092" }
                            try {
                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNum"))
                                context.startActivity(intent)
                            } catch (_: Exception) {}
                        }
                        .padding(4.dp)
                ) {
                    Icon(Icons.Default.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = contactInfo.phone,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (contactInfo.email.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable {
                            val email = contactInfo.email.ifBlank { "sushiksha.konnagar@gmail.com" }
                            try {
                                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email"))
                                context.startActivity(intent)
                            } catch (_: Exception) {}
                        }
                        .padding(4.dp)
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = contactInfo.email,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (contactInfo.address.isBlank() && contactInfo.email.isBlank()) {
                Text(
                    text = "Contact details synced from SQL database",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                OutlinedButton(
                    onClick = {
                        val phoneNum = contactInfo.phone.ifBlank { "+919836926092" }
                        try {
                            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNum"))
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            Toast.makeText(context, "Call: $phoneNum", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Call Now")
                }

                Button(
                    onClick = {
                        val email = contactInfo.email.ifBlank { "sushiksha.konnagar@gmail.com" }
                        try {
                            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email"))
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            Toast.makeText(context, "Email: $email", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Email Us")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onFeedbackClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .bounceClick(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.RateReview, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Give Application Feedback / Review", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InquiryDialog(
    initialInquiryType: String = "Course Enrollment",
    initialCourse: String = "General Inquiry",
    teacherName: String = "Faculty Mentor",
    onDismiss: () -> Unit,
    onSubmitSuccess: () -> Unit = {}
) {
    val context = LocalContext.current
    val currentUser = FirebaseAuth.getInstance().currentUser
    val userEmail = LoginPrefs.getUserEmail(context).ifBlank { currentUser?.email.orEmpty() }
    val userDetails = ProfilePrefs.getUserDetails(context)

    val autofilledName = userDetails["username"]?.ifBlank { null } ?: userEmail.substringBefore("@").ifBlank { "Student" }
    val autofilledSchool = userDetails["school"].orEmpty()
    val autofilledClass = userDetails["class"].orEmpty()

    var inquiryType by remember { mutableStateOf(initialInquiryType) }
    var expandedType by remember { mutableStateOf(false) }
    val inquiryTypeOptions = listOf(
        "Booking Demo Class",
        "Course Enrollment",
        "Direct Consultation",
        "App Feedback",
        "General Inquiry"
    )

    var studentName by remember { mutableStateOf(autofilledName) }
    var email by remember { mutableStateOf(userEmail) }
    var phoneNo by remember { mutableStateOf("") }
    var courseName by remember { mutableStateOf(initialCourse) }
    var studentClass by remember { mutableStateOf(autofilledClass) }
    var schoolName by remember { mutableStateOf(autofilledSchool) }
    var inquiryMessage by remember { mutableStateOf("") }

    var adminUpiVpa by remember { mutableStateOf("sushiksha@upi") }
    var adminPayeeName by remember { mutableStateOf("Sushiksha English Academy") }
    var currentFeeAmount by remember { mutableStateOf("0") }

    var isSubmitting by remember { mutableStateOf(false) }

    LaunchedEffect(inquiryType) {
        try {
            val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
            db.collection("inquiry_pricing").document("config").get()
                .addOnSuccessListener { doc ->
                    if (doc != null && doc.exists()) {
                        adminUpiVpa = doc.getString("upiVpa") ?: "sushiksha@upi"
                        adminPayeeName = doc.getString("payeeName") ?: "Sushiksha English Academy"
                        val fee = when (inquiryType) {
                            "Booking Demo Class" -> doc.getString("demoClassFee") ?: "0"
                            "Course Enrollment" -> doc.getString("enrollmentFee") ?: "0"
                            "Direct Consultation" -> doc.getString("consultationFee") ?: "0"
                            "App Feedback" -> doc.getString("feedbackFee") ?: "0"
                            else -> doc.getString("generalFee") ?: "0"
                        }
                        currentFeeAmount = fee
                    }
                }
        } catch (_: Exception) {}
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = if (inquiryType == "App Feedback") "App Feedback & Review" else if (inquiryType == "Booking Demo Class") "Book Free Demo Class" else "Inquiry & Request Form",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Sushiksha Academy • Guided by $teacherName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Fee Badge if Admin set price > 0
                val feeInt = currentFeeAmount.toIntOrNull() ?: 0
                if (feeInt > 0) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Payment, contentDescription = null, tint = Color(0xFFB45309))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Inquiry Fee: ₹$currentFeeAmount (Set by Admin)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, color = Color(0xFFB45309))
                                Text("You will be prompted to complete payment via UPI app (GPay / PhonePe / Paytm).", style = MaterialTheme.typography.labelSmall, color = Color(0xFF78350F))
                            }
                        }
                    }
                } else {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFDCFCE7)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF15803D))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Free Request (₹0 Charged)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, color = Color(0xFF15803D))
                        }
                    }
                }

                // Inquiry Type Dropdown
                ExposedDropdownMenuBox(
                    expanded = expandedType,
                    onExpandedChange = { expandedType = !expandedType },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = inquiryType,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Inquiry / Request Type") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedType) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = expandedType,
                        onDismissRequest = { expandedType = false }
                    ) {
                        inquiryTypeOptions.forEach { typeOpt ->
                            DropdownMenuItem(
                                text = { Text(typeOpt) },
                                onClick = {
                                    inquiryType = typeOpt
                                    expandedType = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = studentName,
                    onValueChange = { studentName = it },
                    label = { Text("Student Name (Autofilled)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email Address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = phoneNo,
                    onValueChange = { phoneNo = it },
                    label = { Text("Phone Number") },
                    placeholder = { Text("+91 9836926092") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = courseName,
                    onValueChange = { courseName = it },
                    label = { Text("Target Course / Batch") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = studentClass,
                    onValueChange = { studentClass = it },
                    label = { Text("Class / Education Level") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = inquiryMessage,
                    onValueChange = { inquiryMessage = it },
                    label = { Text(if (inquiryType == "App Feedback") "Your Feedback / Suggestions" else "Additional Notes / Specific Questions") },
                    placeholder = { Text("Type your query or details here...") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = studentName.isNotBlank() && phoneNo.isNotBlank() && !isSubmitting,
                onClick = {
                    isSubmitting = true
                    val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    val uid = currentUser?.uid ?: email.replace(".", "_")
                    val feeIntVal = currentFeeAmount.toIntOrNull() ?: 0

                    val inquiryData = hashMapOf(
                        "inquiryType" to inquiryType,
                        "courseName" to courseName.trim(),
                        "studentName" to studentName.trim(),
                        "email" to email.trim(),
                        "phone" to phoneNo.trim(),
                        "studentClass" to studentClass.trim(),
                        "school" to schoolName.trim(),
                        "message" to inquiryMessage.trim(),
                        "feeCharged" to currentFeeAmount,
                        "studentUid" to uid,
                        "status" to "UNSEEN",
                        "adminReply" to "",
                        "createdAt" to com.google.firebase.Timestamp.now(),
                        "timestamp" to java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())
                    )

                    db.collection("inquiries").add(inquiryData)
                        .addOnSuccessListener {
                            isSubmitting = false
                            if (feeIntVal > 0) {
                                com.example.sushikhasacademyapp.utils.BatchNotificationHelper.launchUpiPaymentApp(
                                    context = context,
                                    upiVpa = adminUpiVpa,
                                    payeeName = adminPayeeName,
                                    amountStr = currentFeeAmount,
                                    transactionNote = "$inquiryType Fee - $courseName"
                                )
                            }
                            Toast.makeText(context, "Your $inquiryType has been submitted to Admin!", Toast.LENGTH_LONG).show()
                            onSubmitSuccess()
                            onDismiss()
                        }
                        .addOnFailureListener { e ->
                            isSubmitting = false
                            Toast.makeText(context, "Submission failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                        }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
            ) {
                val feeInt = currentFeeAmount.toIntOrNull() ?: 0
                Text(if (feeInt > 0) "Pay ₹$currentFeeAmount & Submit" else if (inquiryType == "App Feedback") "Submit Feedback" else "Submit Request")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun LiveSketchBackground() {
    val infiniteTransition = rememberInfiniteTransition(label = "sketch")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(15000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height

        for (i in 0..7) {
            val cx = (width * ((i * 0.15f + phase * 0.0004f) % 1f))
            val cy = (height * ((i * 0.2f + kotlin.math.sin((phase + i * 80) * 0.004f) * 0.12f + 0.5f)))
            val radius = 30f + (i * 20f)

            drawCircle(
                color = Color.White.copy(alpha = 0.09f),
                radius = radius,
                center = androidx.compose.ui.geometry.Offset(cx, cy)
            )
        }
    }
}

fun saveUserToFirestore(
    context: Context,
    uid: String,
    username: String,
    email: String,
    dob: String,
    studentClass: String,
    school: String,
    exam: String,
    isNewUser: Boolean = false
) {
    if (uid.isBlank()) return
    try {
        val firestore = com.google.firebase.firestore.FirebaseFirestore.getInstance()
        val photoPath = ProfilePrefs.getProfileImagePath(context) ?: ""
        val details = ProfilePrefs.getUserDetails(context)

        val finalUsername = username.ifBlank { details["username"]?.ifBlank { null } ?: email.substringBefore("@") }

        val userData = hashMapOf<String, Any>(
            "username" to finalUsername,
            "email" to email,
            "dob" to dob.ifBlank { details["dob"] ?: "" },
            "classLevel" to studentClass.ifBlank { details["class"] ?: "" },
            "school" to school.ifBlank { details["school"] ?: "" },
            "exam" to exam.ifBlank { details["exam"] ?: "" },
            "photo" to photoPath,
            "updatedAt" to com.google.firebase.Timestamp.now()
        )

        if (isNewUser) {
            userData["createdAt"] = com.google.firebase.Timestamp.now()
            userData["isVerified"] = true
            userData["enrolledBatches"] = emptyList<String>()
            userData["enrolledCourses"] = emptyList<String>()
            userData["role"] = "student"
        }

        firestore.collection("users").document(uid).set(userData, com.google.firebase.firestore.SetOptions.merge())
    } catch (_: Exception) {}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    onLoginSuccess: (isAdmin: Boolean, email: String) -> Unit
) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    var isSignUp by remember { mutableStateOf(false) }

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    var loginType by remember { mutableStateOf("Email") }
    var expandedLoginType by remember { mutableStateOf(false) }

    // Extra fields for Create Account
    var username by remember { mutableStateOf("") }
    var dob by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }

    val classOptions = listOf(
        "Class 1", "Class 2", "Class 3", "Class 4", "Class 5",
        "Class 6", "Class 7", "Class 8", "Class 9", "Class 10",
        "Class 11", "Class 12", "Undergraduate / College", "Post Graduate",
        "Spoken English & Fluency Program", "Advanced Professional English"
    )
    var expandedClass by remember { mutableStateOf(false) }
    var studentClass by remember { mutableStateOf("") }

    val examOptions = listOf(
        "None / General English",
        "IELTS Preparation",
        "TOEFL Preparation",
        "WBCS / UPSC English",
        "Banking & SSC English",
        "GRE / GMAT Verbal"
    )
    var expandedExam by remember { mutableStateOf(false) }
    var selectedExam by remember { mutableStateOf("None / General English") }

    var school by remember { mutableStateOf("") }
    var profileUri by remember { mutableStateOf<Uri?>(null) }

    var errorMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            profileUri = uri
        }
    }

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
    ) {
        // Upper Portion: Coaching Institute Background Image with blue overlay
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.44f)
        ) {
            Image(
                painter = painterResource(id = R.drawable.coaching_image),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            // Blue translucent overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0284C7).copy(alpha = 0.45f))
            )
            // Bottom gradient wave blend
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xFF0284C7).copy(alpha = 0.7f), Color.White),
                            startY = 200f
                        )
                    )
            )

            // Header Content: Graduation cap icon & Tagline in TWO LINES
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .background(Color.White.copy(alpha = 0.92f), shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.School,
                        contentDescription = null,
                        tint = Color(0xFF0284C7),
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Tagline in TWO LINES
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Learn Today.",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 28.sp
                        ),
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Lead Tomorrow",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 28.sp
                        ),
                        color = Color(0xFF4ADE80)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(160.dp)
                            .height(3.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, Color(0xFF4ADE80), Color.Transparent)
                                ),
                                shape = RoundedCornerShape(2.dp)
                            )
                    )
                }
            }
        }

        // Lower Portion: White Login Card with rounded upper corners
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.64f)
                .align(Alignment.BottomCenter),
            shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 20.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .background(Color(0xFFCBD5E1), shape = RoundedCornerShape(2.dp))
                )

                AnimatedContent(
                    targetState = isSignUp,
                    transitionSpec = {
                        (fadeIn(tween(250)) + slideInVertically { 20 }) togetherWith (fadeOut(tween(180)) + slideOutVertically { -20 })
                    },
                    label = "AuthTitleTransition",
                    modifier = Modifier.fillMaxWidth()
                ) { signUpMode ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = if (signUpMode) "Create Account" else "Welcome Back!",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = if (signUpMode) "Please fill in your details to get started" else "Please login to continue your learning journey",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF64748B)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                AnimatedVisibility(
                    visible = isSignUp,
                    enter = fadeIn(tween(300)) + expandVertically(tween(300)),
                    exit = fadeOut(tween(200)) + shrinkVertically(tween(200))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Profile picture picker
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF1F5F9))
                                .align(Alignment.CenterHorizontally)
                                .clickable { galleryLauncher.launch("image/*") },
                            contentAlignment = Alignment.Center
                        ) {
                            if (profileUri != null) {
                                AsyncImage(
                                    model = profileUri,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, tint = Color(0xFF16A34A))
                                    Text("Add Photo", style = MaterialTheme.typography.labelSmall, color = Color(0xFF16A34A))
                                }
                            }
                        }

                        // Username
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            placeholder = { Text("Enter username") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF0284C7),
                                unfocusedBorderColor = Color(0xFFE2E8F0),
                                focusedContainerColor = Color(0xFFF8FAFC),
                                unfocusedContainerColor = Color(0xFFF8FAFC)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Identifier Field with Email vs Username Dropdown Selection
                if (!isSignUp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExposedDropdownMenuBox(
                            expanded = expandedLoginType,
                            onExpandedChange = { expandedLoginType = !expandedLoginType },
                            modifier = Modifier.width(135.dp)
                        ) {
                            OutlinedTextField(
                                value = loginType,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Login By") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedLoginType) },
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFF0284C7),
                                    unfocusedBorderColor = Color(0xFFE2E8F0),
                                    focusedContainerColor = Color(0xFFF8FAFC),
                                    unfocusedContainerColor = Color(0xFFF8FAFC)
                                ),
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = expandedLoginType,
                                onDismissRequest = { expandedLoginType = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Email") },
                                    onClick = {
                                        loginType = "Email"
                                        expandedLoginType = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Username") },
                                    onClick = {
                                        loginType = "Username"
                                        expandedLoginType = false
                                    }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text(if (loginType == "Email") "Email Address" else "Username") },
                            placeholder = { Text(if (loginType == "Email") "user@gmail.com" else "Enter username") },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    imageVector = if (loginType == "Email") Icons.Default.Email else Icons.Default.Person,
                                    contentDescription = null,
                                    tint = Color(0xFF0284C7)
                                )
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF0284C7),
                                unfocusedBorderColor = Color(0xFFE2E8F0),
                                focusedContainerColor = Color(0xFFF8FAFC),
                                unfocusedContainerColor = Color(0xFFF8FAFC)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email Address") },
                        placeholder = { Text("user@gmail.com") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = Color(0xFF0284C7)) },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF0284C7),
                            unfocusedBorderColor = Color(0xFFE2E8F0),
                            focusedContainerColor = Color(0xFFF8FAFC),
                            unfocusedContainerColor = Color(0xFFF8FAFC)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Password Field with eye toggle
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    placeholder = { Text("Enter password") },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFF0284C7)) },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = null,
                                tint = Color(0xFF64748B)
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF0284C7),
                        unfocusedBorderColor = Color(0xFFE2E8F0),
                        focusedContainerColor = Color(0xFFF8FAFC),
                        unfocusedContainerColor = Color(0xFFF8FAFC)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                AnimatedVisibility(
                    visible = isSignUp,
                    enter = fadeIn(tween(300)) + expandVertically(tween(300)),
                    exit = fadeOut(tween(200)) + shrinkVertically(tween(200))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Date of Birth Calendar Picker
                        OutlinedTextField(
                            value = dob,
                            onValueChange = { },
                            readOnly = true,
                            label = { Text("Date of Birth") },
                            placeholder = { Text("Select DOB") },
                            trailingIcon = {
                                IconButton(onClick = { showDatePicker = true }) {
                                    Icon(Icons.Default.DateRange, contentDescription = null, tint = Color(0xFF0284C7))
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF0284C7),
                                unfocusedBorderColor = Color(0xFFE2E8F0),
                                focusedContainerColor = Color(0xFFF8FAFC),
                                unfocusedContainerColor = Color(0xFFF8FAFC)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDatePicker = true }
                        )

                        // Class / Education Level Dropdown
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
                                placeholder = { Text("Select Class or Education Level") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedClass) },
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFF0284C7),
                                    unfocusedBorderColor = Color(0xFFE2E8F0),
                                    focusedContainerColor = Color(0xFFF8FAFC),
                                    unfocusedContainerColor = Color(0xFFF8FAFC)
                                ),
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

                        // Competitive Exam Preparation Dropdown
                        ExposedDropdownMenuBox(
                            expanded = expandedExam,
                            onExpandedChange = { expandedExam = !expandedExam },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = selectedExam,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Competitive Exam Preparation") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedExam) },
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFF0284C7),
                                    unfocusedBorderColor = Color(0xFFE2E8F0),
                                    focusedContainerColor = Color(0xFFF8FAFC),
                                    unfocusedContainerColor = Color(0xFFF8FAFC)
                                ),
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

                        // School Name
                        OutlinedTextField(
                            value = school,
                            onValueChange = { school = it },
                            label = { Text("School Name") },
                            placeholder = { Text("Enter school name") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF0284C7),
                                unfocusedBorderColor = Color(0xFFE2E8F0),
                                focusedContainerColor = Color(0xFFF8FAFC),
                                unfocusedContainerColor = Color(0xFFF8FAFC)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                AnimatedVisibility(
                    visible = errorMessage.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Login & Registration via Firebase Auth + Dual Email/Username Support
                Button(
                    onClick = {
                        val cleanInput = email.trim()
                        val cleanPass = password.trim()

                        if (cleanInput.isBlank() || cleanPass.isBlank()) {
                            errorMessage = "Please enter both ${if (loginType == "Email" || isSignUp) "email" else "username"} and password."
                            return@Button
                        }

                        if (cleanPass.length < 6) {
                            errorMessage = "Password must be at least 6 characters long."
                            return@Button
                        }

                        isLoading = true
                        errorMessage = ""

                        if (isSignUp) {
                            val cleanEmail = cleanInput.lowercase()
                            auth.createUserWithEmailAndPassword(cleanEmail, cleanPass)
                                .addOnSuccessListener { authResult ->
                                    val user = authResult.user
                                    if (user != null) {
                                        val uid = user.uid
                                        try { user.sendEmailVerification() } catch (_: Exception) {}

                                        ProfilePrefs.saveUserDetails(context, username, dob, studentClass, school, selectedExam)
                                        if (profileUri != null) {
                                            ProfilePrefs.saveProfileImage(context, profileUri!!)
                                        }

                                        saveUserToFirestore(
                                            context = context,
                                            uid = uid,
                                            username = username,
                                            email = cleanEmail,
                                            dob = dob,
                                            studentClass = studentClass,
                                            school = school,
                                            exam = selectedExam,
                                            isNewUser = true
                                        )

                                        isLoading = false
                                        LoginPrefs.saveLoginState(context, true, false, cleanEmail)
                                        Toast.makeText(context, "Account created successfully! Welcome to Sushiksha Academy.", Toast.LENGTH_LONG).show()
                                        onLoginSuccess(false, cleanEmail)
                                    } else {
                                        isLoading = false
                                        errorMessage = "Registration failed. Please try again."
                                    }
                                }
                                .addOnFailureListener { e ->
                                    isLoading = false
                                    errorMessage = e.localizedMessage ?: "Registration failed. Email may already be registered."
                                }
                        } else {
                            val doSignInWithEmail: (String) -> Unit = { targetEmail ->
                                auth.signInWithEmailAndPassword(targetEmail, cleanPass)
                                    .addOnSuccessListener { authResult ->
                                        val user = authResult.user
                                        if (user != null) {
                                            val uid = user.uid
                                            user.getIdToken(true)
                                                .addOnSuccessListener { tokenResult ->
                                                    val isAdminClaim = tokenResult.claims["admin"] == true || tokenResult.claims["admin"] == "true"

                                                    val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                                                    db.collection("users").document(uid).get()
                                                        .addOnSuccessListener { userDoc ->
                                                            val isDocAdmin = userDoc.getBoolean("isAdmin") == true || userDoc.getString("role") == "admin"
                                                            val finalIsAdmin = isAdminClaim || isDocAdmin || targetEmail.lowercase() == "sushiksha.konnagar@gmail.com"

                                                            val usernameStr = userDoc.getString("username") ?: targetEmail.substringBefore("@")
                                                            val dobStr = userDoc.getString("dob") ?: ""
                                                            val classStr = userDoc.getString("classLevel") ?: ""
                                                            val schoolStr = userDoc.getString("school") ?: ""
                                                            val examStr = userDoc.getString("exam") ?: ""

                                                            ProfilePrefs.saveUserDetails(context, usernameStr, dobStr, classStr, schoolStr, examStr)
                                                            isLoading = false
                                                            LoginPrefs.saveLoginState(context, true, finalIsAdmin, targetEmail)
                                                            onLoginSuccess(finalIsAdmin, targetEmail)
                                                        }
                                                        .addOnFailureListener {
                                                            val fallbackAdmin = isAdminClaim || targetEmail.lowercase() == "sushiksha.konnagar@gmail.com"
                                                            isLoading = false
                                                            LoginPrefs.saveLoginState(context, true, fallbackAdmin, targetEmail)
                                                            onLoginSuccess(fallbackAdmin, targetEmail)
                                                        }
                                                }
                                                .addOnFailureListener {
                                                    isLoading = false
                                                    val fallbackAdmin = targetEmail.lowercase() == "sushiksha.konnagar@gmail.com"
                                                    LoginPrefs.saveLoginState(context, true, fallbackAdmin, targetEmail)
                                                    onLoginSuccess(fallbackAdmin, targetEmail)
                                                }
                                        } else {
                                            isLoading = false
                                            errorMessage = "Invalid login credentials."
                                        }
                                    }
                                    .addOnFailureListener {
                                        isLoading = false
                                        errorMessage = "Invalid credentials or password. Please try again."
                                    }
                            }

                            if (loginType == "Username") {
                                val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                                db.collection("users").whereEqualTo("username", cleanInput).get()
                                    .addOnSuccessListener { snap1 ->
                                        if (snap1 != null && !snap1.isEmpty) {
                                            val foundEmail = snap1.documents.first().getString("email").orEmpty()
                                            if (foundEmail.isNotBlank()) {
                                                doSignInWithEmail(foundEmail)
                                            } else {
                                                isLoading = false
                                                errorMessage = "No registered email found for username '$cleanInput'."
                                            }
                                        } else {
                                            db.collection("Users").whereEqualTo("username", cleanInput).get()
                                                .addOnSuccessListener { snap2 ->
                                                    if (snap2 != null && !snap2.isEmpty) {
                                                        val foundEmail = snap2.documents.first().getString("email").orEmpty()
                                                        if (foundEmail.isNotBlank()) {
                                                            doSignInWithEmail(foundEmail)
                                                        } else {
                                                            isLoading = false
                                                            errorMessage = "No registered email found for username '$cleanInput'."
                                                        }
                                                    } else {
                                                        isLoading = false
                                                        errorMessage = "No account found matching username '$cleanInput'."
                                                    }
                                                }
                                                .addOnFailureListener {
                                                    isLoading = false
                                                    errorMessage = "No account found matching username '$cleanInput'."
                                                }
                                        }
                                    }
                                    .addOnFailureListener {
                                        isLoading = false
                                        errorMessage = "Error checking username: ${it.localizedMessage}"
                                    }
                            } else {
                                doSignInWithEmail(cleanInput.lowercase())
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color(0xFF0284C7), Color(0xFF16A34A), Color(0xFF4ADE80))
                                ),
                                shape = RoundedCornerShape(16.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White)
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (isSignUp) "Create Account" else "Login",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold, color = Color.White)
                                )
                                if (!isSignUp) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Bottom Create Account / Back to Login Button
                OutlinedButton(
                    onClick = { isSignUp = !isSignUp; errorMessage = "" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, Color(0xFF16A34A)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF14532D))
                ) {
                    Icon(
                        imageVector = if (isSignUp) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.PersonAdd,
                        contentDescription = null,
                        tint = Color(0xFF14532D),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isSignUp) "Back to Login" else "Create Account",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = Color(0xFF14532D))
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun AcademyAppScreenPreview() {
    SushikhasAcademyAppTheme {
        AcademyAppScreen()
    }
}

@Preview(showBackground = true)
@Composable
fun TeacherProfileCardPreview() {
    SushikhasAcademyAppTheme {
        TeacherProfileCard(
            teacherProfile = TeacherProfile(
                name = "Suman Ghosh",
                title = "Lead English Teacher & Mentor",
                credentials = "M.A English | 30+ Years of Teaching Experience",
                rating = 4.9,
                studentsGuided = 1500,
                specialties = listOf("Spoken English", "Advanced Grammar & Literature", "IELTS & Public Speaking")
            ),
            onInquireClick = {}
        )
    }
}
