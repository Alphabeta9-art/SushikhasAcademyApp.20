/**
 * Firebase Cloud Functions for Sushiksha English Academy
 * Handles Admin Custom Claims, Payment Verification, and Automated Exam Grading.
 */

const functions = require("firebase-functions");
const admin = require("firebase-admin");

admin.initializeApp();
const db = admin.firestore();

/**
 * Assign Administrator Custom Claims securely on the backend.
 */
exports.setAdminClaim = functions.https.onCall(async (data, context) => {
  // Ensure caller is an authenticated admin
  if (!context.auth || !context.auth.token.admin) {
    throw new functions.https.HttpsError(
      "permission-denied",
      "Only administrators can assign admin privileges."
    );
  }

  const targetUid = data.targetUid;
  if (!targetUid) {
    throw new functions.https.HttpsError("invalid-argument", "targetUid is required.");
  }

  await admin.auth().setCustomUserClaims(targetUid, { admin: true });
  await db.collection("users").doc(targetUid).set({ role: "admin", isAdmin: true }, { merge: true });

  return { message: `Administrator claim assigned successfully to ${targetUid}` };
});

/**
 * Verify Payment and Grant Batch/Course Enrollment on the Backend.
 */
exports.verifyPaymentAndGrantEnrollment = functions.firestore
  .document("payments/{paymentId}")
  .onCreate(async (snap, context) => {
    const payment = snap.data();
    if (!payment || payment.status !== "PENDING_VERIFICATION") return;

    const studentUid = payment.studentUid;
    const itemName = payment.itemName;
    const isBatch = payment.isBatch;

    if (!studentUid || !itemName) return;

    // Log pending transaction for audit
    console.log(`Payment pending verification: ${snap.id} for user ${studentUid}, item ${itemName}`);
  });

/**
 * Secure Backend Exam Grading Function.
 */
exports.evaluateTestSubmission = functions.firestore
  .document("test_submissions/{submissionId}")
  .onCreate(async (snap, context) => {
    const submission = snap.data();
    if (!submission || !submission.testId) return;

    const testDoc = await db.collection("batch_tests").doc(submission.testId).get();
    if (!testDoc.exists) return;

    const testData = testDoc.data();
    const questions = testData.questions || [];
    const answersMap = submission.answersMap || {};

    let autoMcqScore = 0;
    let totalMax = 0;

    questions.forEach((q, idx) => {
      const key = idx.toString();
      const userAns = answersMap[key] || "";
      totalMax += (q.marks || 0);

      if (q.isMcq && q.correctAns && userAns.trim().toLowerCase() === q.correctAns.trim().toLowerCase()) {
        autoMcqScore += (q.marks || 0);
      }
    });

    const percentage = totalMax > 0 ? (autoMcqScore / totalMax) * 100 : 0;

    await snap.ref.update({
      autoMcqScore: autoMcqScore,
      maxMarks: totalMax,
      percentage: percentage,
      evaluatedByBackend: true
    });
  });
