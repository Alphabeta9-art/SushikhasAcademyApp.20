package com.example.sushikhasacademyapp.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class ExtendedQuestion(
    val id: String = "",
    val text: String = "",
    val isMcq: Boolean = true,
    val optionA: String = "",
    val optionB: String = "",
    val optionC: String = "",
    val optionD: String = "",
    val correctAns: String = "Option A",
    val marks: Int = 5,
    var studentAns: String = "",
    var teacherMarks: Int = 0,
    var teacherRemarks: String = ""
)

data class FullTestModel(
    val id: String = "",
    val title: String = "",
    val batchTitle: String = "",
    val isOnline: Boolean = true,
    val durationMins: Int = 30,
    val totalMaxMarks: Int = 100,
    val status: String = "Active Now",
    val questions: List<ExtendedQuestion> = emptyList(),
    val questionPhotoUrl: String = "",
    val date: String = "",
    val time: String = "",
    val location: String = "",
    val syllabus: String = "",
    val instructions: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class StudentSubmission(
    val id: String = "",
    val testId: String = "",
    val testTitle: String = "",
    val batchTitle: String = "",
    val studentUid: String = "",
    val studentName: String = "",
    val studentEmail: String = "",
    val answersMap: Map<String, String> = emptyMap(),
    val scoresMap: Map<String, Int> = emptyMap(),
    val remarksMap: Map<String, String> = emptyMap(),
    val answerPhotoUrls: List<String> = emptyList(),
    val manualMarksStr: String = "",
    val teacherFeedback: String = "",
    val autoMcqScore: Int = 0,
    val totalScore: Int = 0,
    val maxMarks: Int = 0,
    val percentage: Double = 0.0,
    val status: String = "Pending Evaluation", // "Pending Evaluation", "Evaluated / Graded", "Interrupted / Left Mid-Way"
    val isInterrupted: Boolean = false,
    val canRetake: Boolean = false,
    val submittedAt: Long = System.currentTimeMillis(),
    val evaluatedAt: Long = 0L
)

data class BatchLeaderboardEntry(
    val studentUid: String = "",
    val studentName: String = "",
    val studentEmail: String = "",
    val batchTitle: String = "",
    val testsTaken: Int = 0,
    val totalScore: Int = 0,
    val totalMaxMarks: Int = 0,
    val percentage: Double = 0.0,
    var rank: Int = 0
)

object LocalTestManager {
    private const val PREF_NAME = "sushiksha_local_tests_v2"
    private const val KEY_TESTS = "cached_tests_"
    private const val KEY_SUBMISSIONS = "cached_submissions_"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    fun canonicalKey(batchTitle: String): String {
        return batchTitle.trim().lowercase().substringBefore("(").trim().replace(Regex("[^a-zA-Z0-9_]"), "_")
    }

    // Save test list locally
    fun saveTestsLocally(context: Context, batchTitle: String, tests: List<FullTestModel>) {
        try {
            val key = KEY_TESTS + canonicalKey(batchTitle)
            val jsonArray = JSONArray()
            tests.forEach { test ->
                val obj = JSONObject().apply {
                    put("id", test.id)
                    put("title", test.title)
                    put("batchTitle", test.batchTitle)
                    put("isOnline", test.isOnline)
                    put("durationMins", test.durationMins)
                    put("totalMaxMarks", test.totalMaxMarks)
                    put("status", test.status)
                    put("date", test.date)
                    put("time", test.time)
                    put("location", test.location)
                    put("syllabus", test.syllabus)
                    put("instructions", test.instructions)
                    put("createdAt", test.createdAt)

                    val qArr = JSONArray()
                    test.questions.forEach { q ->
                        qArr.put(JSONObject().apply {
                            put("id", q.id)
                            put("text", q.text)
                            put("isMcq", q.isMcq)
                            put("optionA", q.optionA)
                            put("optionB", q.optionB)
                            put("optionC", q.optionC)
                            put("optionD", q.optionD)
                            put("correctAns", q.correctAns)
                            put("marks", q.marks)
                        })
                    }
                    put("questions", qArr)
                }
                jsonArray.put(obj)
            }
            getPrefs(context).edit().putString(key, jsonArray.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // Load tests from local storage
    fun getLocalTests(context: Context, batchTitle: String): List<FullTestModel> {
        val list = mutableListOf<FullTestModel>()
        try {
            val key = KEY_TESTS + canonicalKey(batchTitle)
            val jsonStr = getPrefs(context).getString(key, null) ?: return emptyList()
            val jsonArray = JSONArray(jsonStr)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val qArr = obj.optJSONArray("questions")
                val qList = mutableListOf<ExtendedQuestion>()
                if (qArr != null) {
                    for (j in 0 until qArr.length()) {
                        val qObj = qArr.getJSONObject(j)
                        qList.add(
                            ExtendedQuestion(
                                id = qObj.optString("id"),
                                text = qObj.optString("text"),
                                isMcq = qObj.optBoolean("isMcq", true),
                                optionA = qObj.optString("optionA"),
                                optionB = qObj.optString("optionB"),
                                optionC = qObj.optString("optionC"),
                                optionD = qObj.optString("optionD"),
                                correctAns = qObj.optString("correctAns", "Option A"),
                                marks = qObj.optInt("marks", 5)
                            )
                        )
                    }
                }
                list.add(
                    FullTestModel(
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        batchTitle = obj.optString("batchTitle"),
                        isOnline = obj.optBoolean("isOnline", true),
                        durationMins = obj.optInt("durationMins", 30),
                        totalMaxMarks = obj.optInt("totalMaxMarks", 100),
                        status = obj.optString("status", "Active Now"),
                        questions = qList,
                        date = obj.optString("date"),
                        time = obj.optString("time"),
                        location = obj.optString("location"),
                        syllabus = obj.optString("syllabus"),
                        instructions = obj.optString("instructions"),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    // Save submission locally
    fun saveSubmissionLocally(context: Context, submission: StudentSubmission) {
        try {
            val key = KEY_SUBMISSIONS + canonicalKey(submission.batchTitle)
            val existing = getLocalSubmissions(context, submission.batchTitle).toMutableList()
            val index = existing.indexOfFirst { it.id == submission.id || (it.testId == submission.testId && it.studentUid == submission.studentUid) }
            if (index != -1) {
                existing[index] = submission
            } else {
                existing.add(submission)
            }

            val jsonArray = JSONArray()
            existing.forEach { sub ->
                val obj = JSONObject().apply {
                    put("id", sub.id)
                    put("testId", sub.testId)
                    put("testTitle", sub.testTitle)
                    put("batchTitle", sub.batchTitle)
                    put("studentUid", sub.studentUid)
                    put("studentName", sub.studentName)
                    put("studentEmail", sub.studentEmail)
                    put("autoMcqScore", sub.autoMcqScore)
                    put("totalScore", sub.totalScore)
                    put("maxMarks", sub.maxMarks)
                    put("percentage", sub.percentage)
                    put("status", sub.status)
                    put("isInterrupted", sub.isInterrupted)
                    put("canRetake", sub.canRetake)
                    put("submittedAt", sub.submittedAt)
                    put("evaluatedAt", sub.evaluatedAt)

                    put("answersMap", JSONObject(sub.answersMap as Map<*, *>))
                    put("scoresMap", JSONObject(sub.scoresMap as Map<*, *>))
                    put("remarksMap", JSONObject(sub.remarksMap as Map<*, *>))
                }
                jsonArray.put(obj)
            }
            getPrefs(context).edit().putString(key, jsonArray.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // Delete submissions for a test locally
    fun deleteSubmissionsForTestLocally(context: Context, batchTitle: String, testId: String) {
        try {
            val existing = getLocalSubmissions(context, batchTitle).filterNot { it.testId == testId }
            val key = KEY_SUBMISSIONS + canonicalKey(batchTitle)
            val jsonArray = JSONArray()
            existing.forEach { sub ->
                val obj = JSONObject().apply {
                    put("id", sub.id)
                    put("testId", sub.testId)
                    put("testTitle", sub.testTitle)
                    put("batchTitle", sub.batchTitle)
                    put("studentUid", sub.studentUid)
                    put("studentName", sub.studentName)
                    put("studentEmail", sub.studentEmail)
                    put("autoMcqScore", sub.autoMcqScore)
                    put("totalScore", sub.totalScore)
                    put("maxMarks", sub.maxMarks)
                    put("percentage", sub.percentage)
                    put("status", sub.status)
                    put("isInterrupted", sub.isInterrupted)
                    put("canRetake", sub.canRetake)
                    put("submittedAt", sub.submittedAt)
                    put("evaluatedAt", sub.evaluatedAt)

                    put("answersMap", JSONObject(sub.answersMap as Map<*, *>))
                    put("scoresMap", JSONObject(sub.scoresMap as Map<*, *>))
                    put("remarksMap", JSONObject(sub.remarksMap as Map<*, *>))
                }
                jsonArray.put(obj)
            }
            getPrefs(context).edit().putString(key, jsonArray.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // Delete a single submission locally by submission ID
    fun deleteSingleSubmissionLocally(context: Context, batchTitle: String, submissionId: String) {
        try {
            val existing = getLocalSubmissions(context, batchTitle).filterNot { it.id == submissionId }
            val key = KEY_SUBMISSIONS + canonicalKey(batchTitle)
            val jsonArray = JSONArray()
            existing.forEach { sub ->
                val obj = JSONObject().apply {
                    put("id", sub.id)
                    put("testId", sub.testId)
                    put("testTitle", sub.testTitle)
                    put("batchTitle", sub.batchTitle)
                    put("studentUid", sub.studentUid)
                    put("studentName", sub.studentName)
                    put("studentEmail", sub.studentEmail)
                    put("autoMcqScore", sub.autoMcqScore)
                    put("totalScore", sub.totalScore)
                    put("maxMarks", sub.maxMarks)
                    put("percentage", sub.percentage)
                    put("status", sub.status)
                    put("isInterrupted", sub.isInterrupted)
                    put("canRetake", sub.canRetake)
                    put("submittedAt", sub.submittedAt)
                    put("evaluatedAt", sub.evaluatedAt)

                    put("answersMap", JSONObject(sub.answersMap as Map<*, *>))
                    put("scoresMap", JSONObject(sub.scoresMap as Map<*, *>))
                    put("remarksMap", JSONObject(sub.remarksMap as Map<*, *>))
                }
                jsonArray.put(obj)
            }
            getPrefs(context).edit().putString(key, jsonArray.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // Load submissions locally
    fun getLocalSubmissions(context: Context, batchTitle: String): List<StudentSubmission> {
        val list = mutableListOf<StudentSubmission>()
        try {
            val key = KEY_SUBMISSIONS + canonicalKey(batchTitle)
            val jsonStr = getPrefs(context).getString(key, null) ?: return emptyList()
            val jsonArray = JSONArray(jsonStr)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)

                val ansObj = obj.optJSONObject("answersMap")
                val ansMap = mutableMapOf<String, String>()
                ansObj?.keys()?.forEach { k -> ansMap[k] = ansObj.optString(k) }

                val scObj = obj.optJSONObject("scoresMap")
                val scMap = mutableMapOf<String, Int>()
                scObj?.keys()?.forEach { k -> scMap[k] = scObj.optInt(k) }

                val remObj = obj.optJSONObject("remarksMap")
                val remMap = mutableMapOf<String, String>()
                remObj?.keys()?.forEach { k -> remMap[k] = remObj.optString(k) }

                list.add(
                    StudentSubmission(
                        id = obj.optString("id"),
                        testId = obj.optString("testId"),
                        testTitle = obj.optString("testTitle"),
                        batchTitle = obj.optString("batchTitle"),
                        studentUid = obj.optString("studentUid"),
                        studentName = obj.optString("studentName"),
                        studentEmail = obj.optString("studentEmail"),
                        answersMap = ansMap,
                        scoresMap = scMap,
                        remarksMap = remMap,
                        autoMcqScore = obj.optInt("autoMcqScore"),
                        totalScore = obj.optInt("totalScore"),
                        maxMarks = obj.optInt("maxMarks"),
                        percentage = obj.optDouble("percentage", 0.0),
                        status = obj.optString("status", "Pending Evaluation"),
                        isInterrupted = obj.optBoolean("isInterrupted", false),
                        canRetake = obj.optBoolean("canRetake", false),
                        submittedAt = obj.optLong("submittedAt"),
                        evaluatedAt = obj.optLong("evaluatedAt")
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    // Compute Leaderboard for a batch from submissions
    fun computeLeaderboard(submissions: List<StudentSubmission>): List<BatchLeaderboardEntry> {
        val studentMap = mutableMapOf<String, MutableList<StudentSubmission>>()
        submissions.forEach { sub ->
            if (sub.studentUid.isNotBlank()) {
                studentMap.getOrPut(sub.studentUid) { mutableListOf() }.add(sub)
            }
        }

        val entries = studentMap.map { (uid, subs) ->
            val first = subs.first()
            val totalTaken = subs.size
            val totalEarned = subs.sumOf { it.totalScore }
            val totalMax = subs.sumOf { if (it.maxMarks > 0) it.maxMarks else 100 }
            val pct = if (totalMax > 0) (totalEarned.toDouble() / totalMax.toDouble()) * 100.0 else 0.0

            BatchLeaderboardEntry(
                studentUid = uid,
                studentName = first.studentName.ifBlank { "Student" },
                studentEmail = first.studentEmail,
                batchTitle = first.batchTitle,
                testsTaken = totalTaken,
                totalScore = totalEarned,
                totalMaxMarks = totalMax,
                percentage = pct
            )
        }.sortedByDescending { it.totalScore }.toMutableList()

        entries.forEachIndexed { idx, entry ->
            entry.rank = idx + 1
        }
        return entries
    }
}
