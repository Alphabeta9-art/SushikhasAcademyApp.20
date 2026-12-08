package com.example.sushikhasacademyapp.utils

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.sushikhasacademyapp.BatchDetailActivity
import com.example.sushikhasacademyapp.R

object BatchNotificationHelper {
    private const val CHANNEL_ID = "batch_announcements_channel"
    private const val CHANNEL_NAME = "Batch Announcements & Notices"
    private const val CHANNEL_DESC = "Notifications for new notices in your enrolled batches"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = CHANNEL_DESC
                enableVibration(true)
            }
            val notificationManager: NotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    @SuppressLint("MissingPermission")
    fun showBatchAnnouncementNotification(
        context: Context,
        batchTitle: String,
        noticeTitle: String,
        noticeMessage: String,
        isAdmin: Boolean = false
    ) {
        try {
            createNotificationChannel(context)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ActivityCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    return
                }
            }

            val intent = Intent(context, BatchDetailActivity::class.java).apply {
                putExtra("BATCH_TITLE", batchTitle)
                putExtra("IS_ADMIN", isAdmin)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }

            val pendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val notificationId = (System.currentTimeMillis() % 10000).toInt()
            val pendingIntent = PendingIntent.getActivity(context, notificationId, intent, pendingIntentFlags)

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.c0fc0e51858631fdfa94da6791808372)
                .setContentTitle("📢 Notice: $noticeTitle")
                .setContentText("[$batchTitle] $noticeMessage")
                .setStyle(NotificationCompat.BigTextStyle().bigText("[$batchTitle]\n$noticeMessage"))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            val notificationManager = NotificationManagerCompat.from(context)
            notificationManager.notify(notificationId, builder.build())
        } catch (_: Exception) {}
    }

    fun generateGoogleMeetUrl(): String {
        val charPool = "abcdefghijklmnopqrstuvwxyz"
        fun randomPart(length: Int) = (1..length)
            .map { charPool.random() }
            .joinToString("")
        return "https://meet.google.com/${randomPart(3)}-${randomPart(4)}-${randomPart(3)}"
    }

    fun launchGoogleMeetClass(context: Context, rawMeetUrl: String) {
        val cleanUrl = if (rawMeetUrl.startsWith("http://") || rawMeetUrl.startsWith("https://")) {
            rawMeetUrl
        } else {
            "https://$rawMeetUrl"
        }

        try {
            val uri = android.net.Uri.parse(cleanUrl)
            val pm = context.packageManager

            // Try 1: Dedicated Google Meet App package
            val meetAppIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.google.android.apps.meetings")
            }
            if (meetAppIntent.resolveActivity(pm) != null) {
                context.startActivity(meetAppIntent)
                return
            }

            // Try 2: Google Meet (original Duo / Tachyon) package
            val tachyonIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.google.android.apps.tachyon")
            }
            if (tachyonIntent.resolveActivity(pm) != null) {
                context.startActivity(tachyonIntent)
                return
            }

            // Try 3: General View intent (system presents app picker or default browser)
            val viewIntent = Intent(Intent.ACTION_VIEW, uri)
            context.startActivity(viewIntent)
        } catch (_: Exception) {
            try {
                val browserIntent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(cleanUrl))
                context.startActivity(browserIntent)
            } catch (_: Exception) {
                android.widget.Toast.makeText(context, "Opening link: $cleanUrl", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun launchUpiPaymentApp(
        context: Context,
        upiVpa: String,
        payeeName: String,
        amountStr: String,
        transactionNote: String
    ) {
        val cleanAmount = amountStr.replace("₹", "").replace(",", "").trim()
        val upiUri = android.net.Uri.parse("upi://pay?pa=$upiVpa&pn=${android.net.Uri.encode(payeeName)}&am=$cleanAmount&cu=INR&tn=${android.net.Uri.encode(transactionNote)}")

        try {
            val upiIntent = Intent(Intent.ACTION_VIEW, upiUri)
            val chooser = Intent.createChooser(upiIntent, "Pay ₹$cleanAmount via UPI App")
            context.startActivity(chooser)
        } catch (_: Exception) {
            try {
                val upiIntent = Intent(Intent.ACTION_VIEW, upiUri)
                context.startActivity(upiIntent)
            } catch (e: Exception) {
                android.widget.Toast.makeText(context, "No UPI payment app (GPay/PhonePe/Paytm) found on device.", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
}
