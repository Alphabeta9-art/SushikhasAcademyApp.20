package com.example.sushikhasacademyapp.data

/**
 * Replaced Firebase Cloud Database (Firestore / Realtime Database) with Firebase SQL Connect.
 * All operations now execute against Firebase SQL Connect with real-time sync across devices.
 */
typealias FirestoreRepository = SqlConnectRepository
