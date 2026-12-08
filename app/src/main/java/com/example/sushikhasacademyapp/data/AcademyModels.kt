package com.example.sushikhasacademyapp.data

data class TeacherProfile(
    var name: String = "",
    var title: String = "",
    var credentials: String = "",
    var rating: Double = 0.0,
    var studentsGuided: Int = 0,
    var dpUrl: String = "",
    var bio: String = "",
    var specialties: List<String> = emptyList()
)

data class CourseInfo(
    var id: String = "",
    var title: String = "",
    var description: String = "",
    var duration: String = "",
    var mode: String = "",
    var level: String = "",
    var fee: String = "",
    var rating: Double = 0.0,
    var iconName: String = ""
)

data class BatchSchedule(
    var id: String = "",
    var courseTitle: String = "",
    var timing: String = "",
    var days: String = "",
    var seatsLeft: Int = 0,
    var isOnline: Boolean = true,
    var mode: String = "Offline Classroom"
)

data class ContactInfo(
    var address: String = "3, Vivekananda Road, Nabagram, Konnagar, Hooghly - 712246 (Near Holy Mission School)",
    var phone: String = "+91 9836926092",
    var email: String = "sushiksha.konnagar@gmail.com"
)

data class Testimonial(
    val studentName: String,
    val courseTaken: String,
    val review: String,
    val rating: Int,
    val source: String = "Student",
    val isTopGoogleReview: Boolean = false,
    val location: String = ""
)
