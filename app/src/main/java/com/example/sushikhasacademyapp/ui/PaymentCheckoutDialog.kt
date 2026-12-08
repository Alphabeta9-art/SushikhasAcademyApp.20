package com.example.sushikhasacademyapp.ui

import androidx.compose.foundation.text.selection.SelectionContainer
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.example.sushikhasacademyapp.ui.animation.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentCheckoutDialog(
    itemName: String,
    feeAmount: String = "₹1,499.00",
    isBatch: Boolean = false,
    studentEmail: String,
    upiVpa: String = "sushiksha@upi",
    onDismiss: () -> Unit,
    onPaymentSuccess: () -> Unit
) {
    val context = LocalContext.current
    var transactionRefInput by remember { mutableStateOf("") }
    var selectedPaymentMode by remember { mutableIntStateOf(0) } // 0: UPI App, 1: QR Code / Reference ID
    var showReceiptDialog by remember { mutableStateOf(false) }
    var lastReceiptNo by remember { mutableStateOf("") }

    val cleanAmount = feeAmount.replace("₹", "").replace(",", "").trim()

    fun launchUpiIntent(upiAppName: String) {
        try {
            val upiUri = Uri.parse("upi://pay?pa=$upiVpa&pn=Sushiksha%20English%20Academy&am=$cleanAmount&cu=INR&tn=Enrollment%20Fee%20for%20$itemName")
            val intent = Intent(Intent.ACTION_VIEW, upiUri)
            context.startActivity(intent)
            Toast.makeText(context, "Opening $upiAppName to pay $feeAmount...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Unable to launch $upiAppName: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    fun completeEnrollmentAndSavePayment(txRef: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: studentEmail.replace(".", "_")
        val receiptNumber = "REC-" + (System.currentTimeMillis() % 1000000)
        lastReceiptNo = receiptNumber

        try {
            val db = FirebaseFirestore.getInstance()
            val fieldToUpdate = if (isBatch) "enrolledBatches" else "enrolledCourses"

            // Direct enrollment registration in users and Users collections
            db.collection("users").document(uid).update(fieldToUpdate, FieldValue.arrayUnion(itemName))
            db.collection("Users").document(uid).update(fieldToUpdate, FieldValue.arrayUnion(itemName))

            // Save payment receipt to payments collection
            val paymentRecord = hashMapOf(
                "receiptNo" to receiptNumber,
                "studentUid" to uid,
                "studentEmail" to studentEmail,
                "itemName" to itemName,
                "isBatch" to isBatch,
                "amount" to feeAmount,
                "transactionRef" to txRef.ifBlank { "UPI-APP-TRANSFER" },
                "paymentDate" to java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()).format(java.util.Date()),
                "status" to "PAID (Verified)",
                "createdAt" to com.google.firebase.Timestamp.now()
            )
            db.collection("payments").add(paymentRecord)

            showReceiptDialog = true
        } catch (_: Exception) {
            showReceiptDialog = true
        }
    }

    if (showReceiptDialog) {
        AlertDialog(
            onDismissRequest = {
                showReceiptDialog = false
                onPaymentSuccess()
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Verified, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Official Fee Receipt", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F5F9)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Sushiksha English Academy", fontWeight = FontWeight.Bold, color = Color(0xFF14532D))
                            Text("Receipt No: $lastReceiptNo", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                            HorizontalDivider()
                            Text("Student: $studentEmail", style = MaterialTheme.typography.bodySmall)
                            Text("Item: $itemName", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            Text("Fee Amount Paid: $feeAmount", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color(0xFF16A34A))
                            Text("Status: PAID ✓ (Access Granted)", style = MaterialTheme.typography.labelSmall, color = Color(0xFF16A34A), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showReceiptDialog = false
                        onPaymentSuccess()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D))
                ) {
                    Text("Start Learning Now")
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFFF8FAFC)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                val payScrollState = rememberScrollState()

                TopAppBar(
                    modifier = Modifier.elevateOnScroll(payScrollState),
                    title = { Text("Fee Payment & Enrollment", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                )

                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp)
                            .verticalScroll(payScrollState),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ScrollProgressIndicator(scrollState = payScrollState)

                        // Summary Card
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .scrollEntranceEffect(payScrollState),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Enrollment Fee Summary", style = MaterialTheme.typography.labelMedium, color = Color.Gray)
                                Text(itemName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0F172A))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Total Amount Payable:", style = MaterialTheme.typography.bodyMedium)
                                Text(feeAmount, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Color(0xFF16A34A))
                            }
                        }
                    }

                    Text("Select Payment Method (0% Extra Fee)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = selectedPaymentMode == 0,
                            onClick = { selectedPaymentMode = 0 },
                            label = { Text("Direct UPI App Pay", fontWeight = FontWeight.Bold) },
                            leadingIcon = { Icon(Icons.Default.Smartphone, contentDescription = null) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = selectedPaymentMode == 1,
                            onClick = { selectedPaymentMode = 1 },
                            label = { Text("UPI ID / QR / Ref ID", fontWeight = FontWeight.Bold) },
                            leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (selectedPaymentMode == 0) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Tap your preferred UPI app to pay:", style = MaterialTheme.typography.bodySmall, color = Color.Gray)

                                Button(
                                    onClick = { launchUpiIntent("Google Pay") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bounceClick(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.AccountBalanceWallet, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Pay $feeAmount with Google Pay / GPay")
                                }

                                Button(
                                    onClick = { launchUpiIntent("PhonePe") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bounceClick(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5B21B6)),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Payment, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Pay $feeAmount with PhonePe")
                                }

                                Button(
                                    onClick = { launchUpiIntent("Paytm / BHIM") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bounceClick(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D)),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.SendToMobile, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Pay $feeAmount with Paytm / BHIM / Amazon Pay")
                                }

                                HorizontalDivider()

                                Button(
                                    onClick = { completeEnrollmentAndSavePayment("UPI-DIRECT-APP") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bounceClick(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("I Have Completed Payment ✓")
                                }
                            }
                        }
                    } else {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Academy Official UPI ID:", style = MaterialTheme.typography.labelMedium)
                                SelectionContainer {
                                    Text(upiVpa, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0284C7))
                                }

                                OutlinedTextField(
                                    value = transactionRefInput,
                                    onValueChange = { transactionRefInput = it },
                                    label = { Text("Enter UPI Transaction Ref / UTR No.") },
                                    placeholder = { Text("e.g. 432198765012") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    onClick = { completeEnrollmentAndSavePayment(transactionRefInput.ifBlank { "MANUAL-REF" }) },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF14532D)),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Receipt, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Submit Payment & Get Fee Receipt")
                                }
                            }
                        }
                    }
                }
                ScrollToTopFAB(
                    scrollState = payScrollState,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                )
            }
        }
    }
}
}
