package com.example.sushikhasacademyapp.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

class SqlConnectRepository {

    private val db: FirebaseFirestore? by lazy {
        try {
            Firebase.firestore
        } catch (e: Exception) {
            Log.w("SqlConnectRepository", "Firebase not initialized: ${e.message}")
            null
        }
    }
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val defaultSpecialties = listOf(
        "Spoken English",
        "Advanced Grammar & Literature",
        "IELTS & Public Speaking"
    )

    private val defaultContactInfo = ContactInfo(
        address = "3, Vivekananda Road, Nabagram, Konnagar, Hooghly - 712246 (Near Holy Mission School)",
        phone = "+91 9836926092",
        email = "sushiksha.konnagar@gmail.com"
    )

    val teacherProfile = MutableStateFlow(
        TeacherProfile(
            specialties = defaultSpecialties
        )
    )
    val courses = MutableStateFlow<List<CourseInfo>>(emptyList())
    val batches = MutableStateFlow<List<BatchSchedule>>(emptyList())
    val contactInfo = MutableStateFlow<ContactInfo>(defaultContactInfo)

    private val _isLoading = MutableStateFlow(true)
    val isLoading = _isLoading.asStateFlow()

    private val _lastSyncTimestamp = MutableStateFlow(0L)
    val lastSyncTimestamp = _lastSyncTimestamp.asStateFlow()

    init {
        startFirestoreListeners()
    }

    private fun startFirestoreListeners() {
        val firestore = db
        if (firestore == null) {
            _isLoading.value = false
            return
        }

        // 1. Listen to teacher_profile collection
        firestore.collection("teacher_profile")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("FirestoreRepo", "Listen teacher_profile failed.", error)
                    return@addSnapshotListener
                }

                if (snapshot != null && !snapshot.isEmpty) {
                    val doc = snapshot.documents.firstOrNull()
                    if (doc != null) {
                        val name = doc.getString("name") ?: doc.getString("Name") ?: "Suman Ghosh"
                        val designation = doc.getString("designation") ?: doc.getString("Title") ?: "Lead English Teacher & Mentor"
                        val qualification = doc.getString("Qualification") ?: doc.getString("qualification") ?: "M.A English | 30+ Years of Teaching Experience"
                        val ratingStr = doc.getString("Rating") ?: doc.get("Rating")?.toString() ?: "4.9"
                        val rating = ratingStr.toDoubleOrNull() ?: 5.0
                        val studentsStr = doc.getString("Student Taught") ?: doc.get("Student Taught")?.toString() ?: "1500"
                        val studentsGuided = studentsStr.toIntOrNull() ?: 1500
                        val bio = doc.getString("Philosophy") ?: doc.getString("bio") ?: ""
                        val dpUrl = doc.getString("Image") ?: doc.getString("dpUrl") ?: ""
                        val specialtiesFromDoc = (doc.get("specialties") as? List<*>)?.mapNotNull { it?.toString() }
                        val specialties = if (!specialtiesFromDoc.isNullOrEmpty()) specialtiesFromDoc else defaultSpecialties

                        teacherProfile.value = TeacherProfile(
                            name = name,
                            title = designation,
                            credentials = qualification,
                            rating = rating,
                            studentsGuided = studentsGuided,
                            dpUrl = dpUrl,
                            bio = bio,
                            specialties = specialties
                        )
                    }
                }
                _isLoading.value = false
                _lastSyncTimestamp.value = System.currentTimeMillis()
            }

        // 2. Listen to courses collection
        firestore.collection("courses")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("FirestoreRepo", "Listen courses failed.", error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val loadedCourses = snapshot.documents.map { doc ->
                        val title = doc.getString("Title") ?: doc.getString("title") ?: doc.getString("Course Title") ?: doc.id
                        val duration = doc.getString("Duration") ?: doc.getString("duration") ?: ""
                        val description = doc.getString("Description") ?: doc.getString("description") ?: ""
                        val mode = doc.getString("Mode") ?: doc.getString("mode") ?: ""
                        val level = doc.getString("Level") ?: doc.getString("level") ?: ""
                        val fee = doc.getString("Fee Structure") ?: doc.getString("fee") ?: doc.getString("Fee") ?: ""
                        val rating = doc.getDouble("rating") ?: doc.get("Rating")?.toString()?.toDoubleOrNull() ?: 5.0

                        CourseInfo(
                            id = doc.id,
                            title = title,
                            description = description,
                            duration = duration,
                            mode = mode,
                            level = level,
                            fee = fee,
                            rating = rating
                        )
                    }
                    courses.value = loadedCourses
                }
            }

        // 3. Listen to batches collection (supporting "Title", "Timing", "Days", "Seats Left", "Mode")
        firestore.collection("batches")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("FirestoreRepo", "Listen batches failed.", error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val loadedBatches = snapshot.documents.map { doc ->
                        val title = doc.getString("Title") ?: doc.getString("title") ?: doc.getString("courseTitle") ?: doc.id
                        val timing = doc.getString("Timing") ?: doc.getString("timing") ?: ""
                        val days = doc.getString("Days") ?: doc.getString("days") ?: ""
                        val seatsLeft = doc.getLong("Seats Left")?.toInt()
                            ?: doc.getLong("seatsLeft")?.toInt()
                            ?: doc.getString("Seats Left")?.toIntOrNull()
                            ?: doc.get("Seats Left")?.toString()?.toIntOrNull()
                            ?: doc.get("seatsLeft")?.toString()?.toIntOrNull()
                            ?: 0
                        val mode = doc.getString("Mode") ?: doc.getString("mode") ?: "Offline"
                        val isOnline = mode.contains("Online", ignoreCase = true) || doc.getBoolean("isOnline") == true

                        BatchSchedule(
                            id = doc.id,
                            courseTitle = title,
                            timing = timing,
                            days = days,
                            seatsLeft = seatsLeft,
                            isOnline = isOnline,
                            mode = mode
                        )
                    }
                    batches.value = loadedBatches
                }
            }

        // 4. Listen to contact_info collection
        firestore.collection("contact_info")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("FirestoreRepo", "Listen contact_info failed.", error)
                    return@addSnapshotListener
                }
                if (snapshot != null && !snapshot.isEmpty) {
                    val doc = snapshot.documents.firstOrNull()
                    if (doc != null) {
                        val address = doc.getString("address") ?: doc.getString("Address") ?: "3, Vivekananda Road, Nabagram, Konnagar, Hooghly - 712246 (Near Holy Mission School)"
                        val email = doc.getString("email") ?: doc.getString("Email") ?: "sushiksha.konnagar@gmail.com"
                        val phone = doc.getString("phone_number") ?: doc.getString("phone") ?: doc.getString("Phone") ?: doc.getString("phone_Number") ?: "+91 9836926092"

                        contactInfo.value = ContactInfo(
                            address = address,
                            phone = phone,
                            email = email
                        )
                    }
                }
            }

        scope.launch {
            fetchLatestFromServer()
        }
    }

    suspend fun fetchLatestFromServer() = withContext(Dispatchers.IO) {
        val firestore = db ?: run {
            _isLoading.value = false
            return@withContext
        }
        try {
            // Fetch Teacher Profile
            val teacherSnapshot = firestore.collection("teacher_profile").get().await()
            val doc = teacherSnapshot.documents.firstOrNull()
            if (doc != null) {
                val name = doc.getString("name") ?: doc.getString("Name") ?: "Suman Ghosh"
                val designation = doc.getString("designation") ?: doc.getString("Title") ?: "Lead English Teacher & Mentor"
                val qualification = doc.getString("Qualification") ?: doc.getString("qualification") ?: "M.A English | 30+ Years of Teaching Experience"
                val ratingStr = doc.getString("Rating") ?: doc.get("Rating")?.toString() ?: "4.9"
                val rating = ratingStr.toDoubleOrNull() ?: 4.9
                val studentsStr = doc.getString("Student Taught") ?: doc.get("Student Taught")?.toString() ?: "1500"
                val studentsGuided = studentsStr.toIntOrNull() ?: 1500
                val bio = doc.getString("Philosophy") ?: doc.getString("bio") ?: ""
                val dpUrl = doc.getString("Image") ?: doc.getString("dpUrl") ?: ""
                val specialtiesFromDoc = (doc.get("specialties") as? List<*>)?.mapNotNull { it?.toString() }
                val specialties = if (!specialtiesFromDoc.isNullOrEmpty()) specialtiesFromDoc else defaultSpecialties

                teacherProfile.value = TeacherProfile(
                    name = name,
                    title = designation,
                    credentials = qualification,
                    rating = rating,
                    studentsGuided = studentsGuided,
                    dpUrl = dpUrl,
                    bio = bio,
                    specialties = specialties
                )
            }

            // Fetch Courses
            val courseSnapshot = firestore.collection("courses").get().await()
            val loadedCourses = courseSnapshot.documents.map { cDoc ->
                val title = cDoc.getString("Title") ?: cDoc.getString("title") ?: cDoc.getString("Course Title") ?: cDoc.id
                val duration = cDoc.getString("Duration") ?: cDoc.getString("duration") ?: ""
                val description = cDoc.getString("Description") ?: cDoc.getString("description") ?: ""
                val mode = cDoc.getString("Mode") ?: cDoc.getString("mode") ?: ""
                val level = cDoc.getString("Level") ?: cDoc.getString("level") ?: ""
                val fee = cDoc.getString("Fee Structure") ?: cDoc.getString("fee") ?: cDoc.getString("Fee") ?: ""
                val rating = cDoc.getDouble("rating") ?: cDoc.get("Rating")?.toString()?.toDoubleOrNull() ?: 5.0

                CourseInfo(
                    id = cDoc.id,
                    title = title,
                    description = description,
                    duration = duration,
                    mode = mode,
                    level = level,
                    fee = fee,
                    rating = rating
                )
            }
            courses.value = loadedCourses

            // Fetch Batches
            val batchSnapshot = firestore.collection("batches").get().await()
            val loadedBatches = batchSnapshot.documents.map { bDoc ->
                val title = bDoc.getString("Title") ?: bDoc.getString("title") ?: bDoc.getString("courseTitle") ?: bDoc.id
                val timing = bDoc.getString("Timing") ?: bDoc.getString("timing") ?: ""
                val days = bDoc.getString("Days") ?: bDoc.getString("days") ?: ""
                val seatsLeft = bDoc.getLong("Seats Left")?.toInt()
                    ?: bDoc.getLong("seatsLeft")?.toInt()
                    ?: bDoc.getString("Seats Left")?.toIntOrNull()
                    ?: bDoc.get("Seats Left")?.toString()?.toIntOrNull()
                    ?: bDoc.get("seatsLeft")?.toString()?.toIntOrNull()
                    ?: 0
                val mode = bDoc.getString("Mode") ?: bDoc.getString("mode") ?: "Offline"
                val isOnline = mode.contains("Online", ignoreCase = true) || bDoc.getBoolean("isOnline") == true

                BatchSchedule(
                    id = bDoc.id,
                    courseTitle = title,
                    timing = timing,
                    days = days,
                    seatsLeft = seatsLeft,
                    isOnline = isOnline,
                    mode = mode
                )
            }
            batches.value = loadedBatches

            // Fetch Contact Info
            val contactSnapshot = firestore.collection("contact_info").get().await()
            val contactDoc = contactSnapshot.documents.firstOrNull()
            if (contactDoc != null) {
                val address = contactDoc.getString("address") ?: contactDoc.getString("Address") ?: "3, Vivekananda Road, Nabagram, Konnagar, Hooghly - 712246 (Near Holy Mission School)"
                val email = contactDoc.getString("email") ?: contactDoc.getString("Email") ?: "sushiksha.konnagar@gmail.com"
                val phone = contactDoc.getString("phone_number") ?: contactDoc.getString("phone") ?: contactDoc.getString("Phone") ?: contactDoc.getString("phone_Number") ?: "+91 9836926092"

                contactInfo.value = ContactInfo(
                    address = address,
                    phone = phone,
                    email = email
                )
            }

            _isLoading.value = false
            _lastSyncTimestamp.value = System.currentTimeMillis()
        } catch (e: Exception) {
            Log.w("FirestoreRepo", "fetchLatestFromServer error: ${e.message}")
        }
    }

    fun updateTeacherProfile(profile: TeacherProfile, onComplete: (Boolean) -> Unit) {
        teacherProfile.value = profile
        val firestore = db
        if (firestore == null) {
            onComplete(false)
            return
        }
        scope.launch {
            try {
                val data = mapOf(
                    "name" to profile.name,
                    "designation" to profile.title,
                    "Qualification" to profile.credentials,
                    "Rating" to profile.rating.toString(),
                    "Student Taught" to profile.studentsGuided.toString(),
                    "Philosophy" to profile.bio,
                    "Image" to profile.dpUrl
                )
                val snapshot = firestore.collection("teacher_profile").get().await()
                val docId = snapshot.documents.firstOrNull()?.id
                if (docId != null) {
                    firestore.collection("teacher_profile").document(docId).set(data).await()
                } else {
                    firestore.collection("teacher_profile").add(data).await()
                }
                withContext(Dispatchers.Main) { onComplete(true) }
            } catch (e: Exception) {
                Log.e("FirestoreRepo", "Error updating teacher profile: ${e.message}")
                withContext(Dispatchers.Main) { onComplete(false) }
            }
        }
    }

    fun saveCourse(course: CourseInfo, onComplete: (Boolean) -> Unit) {
        val firestore = db
        if (firestore == null) {
            onComplete(false)
            return
        }
        scope.launch {
            try {
                val data = mapOf(
                    "Title" to course.title,
                    "Duration" to course.duration,
                    "Description" to course.description,
                    "Mode" to course.mode,
                    "Level" to course.level,
                    "Fee Structure" to course.fee
                )
                if (course.id.isNotBlank()) {
                    firestore.collection("courses").document(course.id).set(data).await()
                } else {
                    firestore.collection("courses").add(data).await()
                }
                withContext(Dispatchers.Main) { onComplete(true) }
            } catch (e: Exception) {
                Log.e("FirestoreRepo", "Error saving course: ${e.message}")
                withContext(Dispatchers.Main) { onComplete(false) }
            }
        }
    }

    fun deleteCourse(courseId: String, onComplete: (Boolean) -> Unit) {
        val firestore = db
        if (firestore == null) {
            onComplete(false)
            return
        }
        scope.launch {
            try {
                firestore.collection("courses").document(courseId).delete().await()
                withContext(Dispatchers.Main) { onComplete(true) }
            } catch (e: Exception) {
                Log.e("FirestoreRepo", "Error deleting course: ${e.message}")
                withContext(Dispatchers.Main) { onComplete(false) }
            }
        }
    }

    fun saveBatch(batch: BatchSchedule, onComplete: (Boolean) -> Unit) {
        val firestore = db
        if (firestore == null) {
            onComplete(false)
            return
        }
        scope.launch {
            try {
                val data = mapOf(
                    "Title" to batch.courseTitle,
                    "Timing" to batch.timing,
                    "Days" to batch.days,
                    "Seats Left" to batch.seatsLeft,
                    "Mode" to batch.mode
                )
                if (batch.id.isNotBlank()) {
                    firestore.collection("batches").document(batch.id).set(data).await()
                } else {
                    firestore.collection("batches").add(data).await()
                }
                withContext(Dispatchers.Main) { onComplete(true) }
            } catch (e: Exception) {
                Log.e("FirestoreRepo", "Error saving batch: ${e.message}")
                withContext(Dispatchers.Main) { onComplete(false) }
            }
        }
    }

    fun deleteBatch(batchId: String, onComplete: (Boolean) -> Unit) {
        val firestore = db
        if (firestore == null) {
            onComplete(false)
            return
        }
        scope.launch {
            try {
                firestore.collection("batches").document(batchId).delete().await()
                withContext(Dispatchers.Main) { onComplete(true) }
            } catch (e: Exception) {
                Log.e("FirestoreRepo", "Error deleting batch: ${e.message}")
                withContext(Dispatchers.Main) { onComplete(false) }
            }
        }
    }

    fun updateContactInfo(contact: ContactInfo, onComplete: (Boolean) -> Unit) {
        contactInfo.value = contact
        val firestore = db
        if (firestore == null) {
            onComplete(false)
            return
        }
        scope.launch {
            try {
                val data = mapOf(
                    "address" to contact.address,
                    "email" to contact.email,
                    "phone_number" to contact.phone
                )
                val snapshot = firestore.collection("contact_info").get().await()
                val docId = snapshot.documents.firstOrNull()?.id
                if (docId != null) {
                    firestore.collection("contact_info").document(docId).set(data).await()
                } else {
                    firestore.collection("contact_info").add(data).await()
                }
                withContext(Dispatchers.Main) { onComplete(true) }
            } catch (e: Exception) {
                Log.e("FirestoreRepo", "Error updating contact info: ${e.message}")
                withContext(Dispatchers.Main) { onComplete(false) }
            }
        }
    }
}
