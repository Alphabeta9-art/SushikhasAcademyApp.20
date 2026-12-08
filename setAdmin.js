/**
 * Admin Claim Assignment Script for Sushiksha English Academy
 * Usage: node setAdmin.js
 */

const path = require("path");
const fs = require("fs");

// Look for serviceAccountKey.json in the current working directory
const serviceAccountPath = path.join(__dirname, "serviceAccountKey.json");

if (!fs.existsSync(serviceAccountPath)) {
  console.error("\n❌ ERROR: 'serviceAccountKey.json' file not found in this folder!");
  console.error("Please download it from Firebase Console -> Project Settings -> Service Accounts -> Generate new private key");
  console.error("Save it as 'serviceAccountKey.json' in this folder and try again.\n");
  process.exit(1);
}

const serviceAccount = require(serviceAccountPath);

// Firebase Admin SDK Imports (Compatible with Node.js v24 and firebase-admin v12+)
const admin = require("firebase-admin");

try {
  if (!admin.apps.length) {
    if (admin.credential && typeof admin.credential.cert === "function") {
      admin.initializeApp({
        credential: admin.credential.cert(serviceAccount)
      });
    } else {
      admin.initializeApp({
        credential: admin.cert(serviceAccount)
      });
    }
  }
} catch (e) {
  try {
    const { initializeApp, cert } = require("firebase-admin/app");
    initializeApp({ credential: cert(serviceAccount) });
  } catch (err) {
    console.error("Initialization error:", err.message);
  }
}

const auth = admin.auth ? admin.auth() : require("firebase-admin/auth").getAuth();
const db = admin.firestore ? admin.firestore() : require("firebase-admin/firestore").getFirestore();

// Admin Account Email
const adminEmail = "sushiksha.konnagar@gmail.com";

async function setAdminClaim() {
  try {
    console.log(`Searching for Firebase Auth user with email: ${adminEmail}...`);
    const user = await auth.getUserByEmail(adminEmail);

    // Assign Firebase Auth Custom Claim: { admin: true }
    await auth.setCustomUserClaims(user.uid, { admin: true });

    // Also update Firestore role and isAdmin flags
    await db.collection("users").doc(user.uid).set(
      { role: "admin", isAdmin: true },
      { merge: true }
    );

    console.log("\n=======================================================");
    console.log(`✅ SUCCESS: Granted administrator privileges to ${adminEmail}`);
    console.log(`User UID: ${user.uid}`);
    console.log("=======================================================");
    console.log("Note: Please log out and log back in on your app for the new token claims to take effect.\n");
    process.exit(0);
  } catch (error) {
    if (error.code === "auth/user-not-found") {
      console.error(`\n❌ ERROR: User '${adminEmail}' not found in Firebase Authentication.`);
      console.error("Please create an account with this email address in your app or Firebase Console first!\n");
    } else {
      console.error("\n❌ ERROR setting admin claim:", error.message || error, "\n");
    }
    process.exit(1);
  }
}

setAdminClaim();
