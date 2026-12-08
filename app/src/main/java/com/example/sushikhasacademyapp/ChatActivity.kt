package com.example.sushikhasacademyapp

// ============================================================
// CHAT — batch group chats + admin <-> student direct chats.
// Uses the SAME Firestore data as the website, so both stay in sync:
//   collection "chat_messages", fields:
//     roomId, text, senderUid, senderName, senderRole ("admin"/"student"),
//     createdAt (server timestamp), createdAtMs (number)
//   roomId:  "batch:<batch title>"  -> students in that batch + admin
//            "dm:<student uid>"     -> that student + any admin
// ============================================================

import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sushikhasacademyapp.ui.theme.SushikhasAcademyAppTheme
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val CHAT_TAG = "ChatActivity"
private const val MESSAGES = "chat_messages"

class ChatActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val isAdmin = intent.getBooleanExtra("IS_ADMIN", false)
        val email = intent.getStringExtra("USER_EMAIL").orEmpty()
        val enrolled = intent.getStringArrayListExtra("ENROLLED_BATCHES")?.toList() ?: emptyList()

        setContent {
            SushikhasAcademyAppTheme {
                ChatScreen(
                    isAdmin = isAdmin,
                    email = email,
                    enrolled = enrolled,
                    onClose = { finish() }
                )
            }
        }
    }
}

/* ------------------------------ models ------------------------------ */

private data class ChatIdentity(val uid: String, val name: String, val isAdmin: Boolean)

private data class ChatRoom(
    val id: String,
    val title: String,
    val subtitle: String,
    val isBatch: Boolean
)

private data class ChatMessage(
    val id: String,
    val text: String,
    val senderUid: String,
    val senderName: String,
    val senderRole: String,
    val timeMs: Long
)

private sealed interface ChatRow {
    data class Day(val key: String, val label: String) : ChatRow
    data class Msg(val message: ChatMessage) : ChatRow
}

/* ------------------------------ loading ------------------------------ */

private fun looksLikeUid(id: String) = id.isNotBlank() && !id.contains('@')

private suspend fun loadBatchTitles(db: FirebaseFirestore): List<String> {
    return try {
        db.collection("batches").get().await().documents.mapNotNull { d ->
            (d.getString("Title") ?: d.getString("title") ?: d.getString("courseTitle"))
                ?.trim()?.takeIf { it.isNotBlank() }
        }.distinct()
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Log.w(CHAT_TAG, "batches load failed: ${e.message}")
        emptyList()
    }
}

/** Works out who is logged in and which chats they can open. Never throws except on cancellation. */
private suspend fun loadChatSetup(
    isAdmin: Boolean,
    email: String,
    enrolled: List<String>
): Pair<ChatIdentity?, List<ChatRoom>> {
    val db = FirebaseFirestore.getInstance()
    val cleanEmail = email.trim().lowercase()
    val authUid: String? = FirebaseAuth.getInstance().currentUser?.uid?.takeIf { it.isNotBlank() }
    var userDoc: DocumentSnapshot? = null

    if (authUid != null) {
        userDoc = try {
            db.collection("users").document(authUid).get().await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }
    var foundByEmail: DocumentSnapshot? = null
    if ((userDoc == null || !userDoc.exists()) && cleanEmail.isNotBlank()) {
        foundByEmail = try {
            db.collection("users").whereEqualTo("email", cleanEmail).get().await().documents.firstOrNull()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
        if (foundByEmail != null) userDoc = foundByEmail
    }
    val myUid: String = authUid ?: foundByEmail?.id ?: return Pair(null, emptyList())

    val displayName = if (isAdmin) "Admin"
    else userDoc?.getString("username")?.takeIf { it.isNotBlank() }
        ?: cleanEmail.substringBefore("@").ifBlank { "Student" }
    val me = ChatIdentity(uid = myUid, name = displayName, isAdmin = isAdmin)

    val batchTitles = loadBatchTitles(db)
    val rooms = mutableListOf<ChatRoom>()

    if (isAdmin) {
        batchTitles.forEach { rooms += ChatRoom("batch:$it", it, "Batch group chat", true) }

        val users = try {
            db.collection("users").get().await().documents
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(CHAT_TAG, "users load failed: ${e.message}")
            emptyList()
        }
        val students = users
            .filter { it.id != myUid && it.getString("role") != "admin" && it.getBoolean("isAdmin") != true }
            // the app sometimes mirrors a user under an email-based doc id: keep the real uid doc
            .groupBy { it.getString("email").orEmpty().trim().lowercase().ifBlank { it.id } }
            .map { (_, docs) -> docs.firstOrNull { looksLikeUid(it.id) } ?: docs.first() }
            .map { d ->
                val mail = d.getString("email").orEmpty()
                ChatRoom(
                    id = "dm:${d.id}",
                    title = d.getString("username")?.takeIf { it.isNotBlank() } ?: mail.substringBefore("@").ifBlank { "Student" },
                    subtitle = mail,
                    isBatch = false
                )
            }
            .sortedBy { it.title.lowercase() }
        rooms += students
    } else {
        rooms += ChatRoom("dm:$myUid", "Academy (Admin)", "Private chat with your teacher", false)
        // Match enrolled entries to real batch titles so students and admin share one room per batch.
        val mapped = enrolled.map { e ->
            val t = e.trim()
            batchTitles.firstOrNull { it.equals(t, ignoreCase = true) || t.startsWith("$it (", ignoreCase = true) } ?: t
        }.filter { it.isNotBlank() }.distinct()
        mapped.forEach { rooms += ChatRoom("batch:$it", it, "Batch group chat", true) }
    }
    return Pair(me, rooms)
}

/* ------------------------------ screens ------------------------------ */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatScreen(
    isAdmin: Boolean,
    email: String,
    enrolled: List<String>,
    onClose: () -> Unit
) {
    var loading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var me by remember { mutableStateOf<ChatIdentity?>(null) }
    var rooms by remember { mutableStateOf<List<ChatRoom>>(emptyList()) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            val (identity, list) = loadChatSetup(isAdmin, email, enrolled)
            me = identity
            rooms = list
            if (identity == null) errorText = "Couldn't identify your account. Please log in again."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(CHAT_TAG, "setup failed: ${e.message}")
            errorText = "Couldn't load chats. Check your connection and try again."
        }
        loading = false
    }

    val selected = rooms.firstOrNull { it.id == selectedId }
    BackHandler(enabled = selected != null) { selectedId = null }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = selected?.title ?: "Chat",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (selected != null) {
                            Text(
                                text = if (selected.isBatch) "Batch group" else if (isAdmin) selected.subtitle else "Private chat",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (selected != null) selectedId = null else onClose() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }
    ) { inner ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .consumeWindowInsets(inner)
                .imePadding()
        ) {
            val identity = me
            when {
                loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                errorText != null || identity == null -> Text(
                    text = errorText ?: "Something went wrong.",
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                selected == null -> RoomList(rooms = rooms, isAdmin = isAdmin, onOpen = { selectedId = it.id })
                else -> ChatThread(room = selected, me = identity)
            }
        }
    }
}

@Composable
private fun Avatar(letter: String, isGroup: Boolean) {
    Surface(
        modifier = Modifier.size(42.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = CircleShape
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isGroup) {
                Icon(Icons.Default.Group, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            } else if (letter.isBlank()) {
                Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            } else {
                Text(letter, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

@Composable
private fun RoomList(rooms: List<ChatRoom>, isAdmin: Boolean, onOpen: (ChatRoom) -> Unit) {
    var query by remember { mutableStateOf("") }
    val q = query.trim().lowercase()
    val shown = rooms.filter { q.isBlank() || it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q) }
    val batches = shown.filter { it.isBatch }
    val directs = shown.filter { !it.isBatch }

    Column(Modifier.fillMaxSize()) {
        if (rooms.size > 5) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                placeholder = { Text("Search chats…") },
                singleLine = true,
                shape = RoundedCornerShape(24.dp)
            )
        }
        if (rooms.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (isAdmin) "No students or batches yet." else "No chats available yet.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (batches.isNotEmpty()) {
                item(key = "h-batches") { SectionLabel("Batch groups") }
                items(batches, key = { it.id }) { RoomRow(it, onOpen) }
            }
            if (directs.isNotEmpty()) {
                item(key = "h-direct") { SectionLabel(if (isAdmin) "Students" else "Direct") }
                items(directs, key = { it.id }) { RoomRow(it, onOpen) }
            }
            if (batches.isEmpty() && directs.isEmpty()) {
                item(key = "none") {
                    Text(
                        "No matches.",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun RoomRow(room: ChatRoom, onOpen: (ChatRoom) -> Unit) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpen(room) }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(letter = room.title.take(1).uppercase(), isGroup = room.isBatch)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(room.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (room.subtitle.isNotBlank()) {
                    Text(
                        room.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(start = 70.dp), thickness = 0.5.dp)
    }
}

private fun parseMessage(doc: DocumentSnapshot): ChatMessage? {
    return try {
        val text = doc.getString("text") ?: return null
        val ms = (doc.get("createdAtMs") as? Number)?.toLong()
            ?: doc.getTimestamp("createdAt")?.toDate()?.time
            ?: System.currentTimeMillis()
        ChatMessage(
            id = doc.id,
            text = text,
            senderUid = doc.getString("senderUid").orEmpty(),
            senderName = doc.getString("senderName").orEmpty(),
            senderRole = doc.getString("senderRole").orEmpty(),
            timeMs = ms
        )
    } catch (e: Exception) {
        null
    }
}

private fun buildRows(messages: List<ChatMessage>): List<ChatRow> {
    val dayFmt = SimpleDateFormat("EEE, d MMM", Locale.getDefault())
    val keyFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
    val rows = mutableListOf<ChatRow>()
    var lastKey = ""
    for (m in messages) {
        val d = Date(m.timeMs)
        val key = keyFmt.format(d)
        if (key != lastKey) {
            lastKey = key
            rows += ChatRow.Day(key, dayFmt.format(d))
        }
        rows += ChatRow.Msg(m)
    }
    return rows
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatThread(room: ChatRoom, me: ChatIdentity) {
    val context = LocalContext.current
    val db = remember { FirebaseFirestore.getInstance() }

    var messages by remember(room.id) { mutableStateOf<List<ChatMessage>?>(null) }
    var loadFailed by remember(room.id) { mutableStateOf(false) }
    var input by remember(room.id) { mutableStateOf("") }
    var toDelete by remember(room.id) { mutableStateOf<ChatMessage?>(null) }
    val listState = rememberLazyListState()
    var firstLoad by remember(room.id) { mutableStateOf(true) }

    // Live updates; the listener is removed when the room is closed or the screen leaves.
    DisposableEffect(room.id) {
        var registration: ListenerRegistration? = null
        try {
            registration = db.collection(MESSAGES)
                .whereEqualTo("roomId", room.id)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(CHAT_TAG, "listen failed: ${error.message}")
                        loadFailed = true
                        return@addSnapshotListener
                    }
                    loadFailed = false
                    messages = snapshot?.documents
                        ?.mapNotNull { parseMessage(it) }
                        ?.sortedBy { it.timeMs }
                        ?.takeLast(300)
                        ?: emptyList()
                }
        } catch (e: Exception) {
            Log.w(CHAT_TAG, "listen setup failed: ${e.message}")
            loadFailed = true
        }
        onDispose { registration?.remove() }
    }

    val rows = remember(messages) { buildRows(messages.orEmpty()) }

    // Stay pinned to the newest message unless the user scrolled up to read older ones.
    LaunchedEffect(rows.size) {
        if (rows.isEmpty()) return@LaunchedEffect
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        val total = listState.layoutInfo.totalItemsCount
        if (firstLoad) {
            listState.scrollToItem(rows.lastIndex)
            firstLoad = false
        } else if (lastVisible >= total - 3) {
            listState.animateScrollToItem(rows.lastIndex)
        }
    }

    fun send() {
        val t = input.trim()
        if (t.isEmpty()) return
        input = ""
        try {
            db.collection(MESSAGES).add(
                hashMapOf<String, Any>(
                    "roomId" to room.id,
                    "text" to t.take(1000),
                    "senderUid" to me.uid,
                    "senderName" to me.name,
                    "senderRole" to if (me.isAdmin) "admin" else "student",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "createdAtMs" to System.currentTimeMillis()
                )
            ).addOnFailureListener {
                Toast.makeText(context, "Message not sent. Check your connection.", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Message not sent.", Toast.LENGTH_SHORT).show()
        }
    }

    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when {
                loadFailed && messages == null -> Text(
                    "Couldn't load messages. Check your connection and try again.",
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                messages == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                rows.isEmpty() -> Text(
                    "No messages yet — say hello!",
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)
                ) {
                    items(
                        items = rows,
                        key = { row -> when (row) { is ChatRow.Day -> "d${row.key}"; is ChatRow.Msg -> "m${row.message.id}" } }
                    ) { row ->
                        when (row) {
                            is ChatRow.Day -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text(
                                    row.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                            is ChatRow.Msg -> {
                                val m = row.message
                                val mine = m.senderUid == me.uid
                                val showName = !mine && (room.isBatch || me.isAdmin)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
                                ) {
                                    Column(
                                        modifier = Modifier.widthIn(max = 300.dp),
                                        horizontalAlignment = if (mine) Alignment.End else Alignment.Start
                                    ) {
                                        if (showName) {
                                            Text(
                                                text = (m.senderName.ifBlank { "Student" }) + if (m.senderRole == "admin") "  • Admin" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                                            )
                                        }
                                        Surface(
                                            color = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            shape = RoundedCornerShape(
                                                topStart = 16.dp, topEnd = 16.dp,
                                                bottomStart = if (mine) 16.dp else 4.dp,
                                                bottomEnd = if (mine) 4.dp else 16.dp
                                            ),
                                            modifier = if (me.isAdmin) {
                                                Modifier
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .combinedClickable(onClick = {}, onLongClick = { toDelete = m })
                                            } else Modifier
                                        ) {
                                            Text(
                                                text = m.text,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                fontSize = 15.sp
                                            )
                                        }
                                        Text(
                                            text = timeFmt.format(Date(m.timeMs)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { if (it.length <= 1000) input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Type a message…") },
                maxLines = 4,
                shape = RoundedCornerShape(24.dp)
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = { send() },
                enabled = input.isNotBlank(),
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .size(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
            }
        }
    }

    val pending = toDelete
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete message?") },
            text = { Text("This removes the message for everyone in this chat.") },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        db.collection(MESSAGES).document(pending.id).delete()
                            .addOnFailureListener {
                                Toast.makeText(context, "Could not delete the message.", Toast.LENGTH_SHORT).show()
                            }
                    } catch (e: Exception) {
                        Toast.makeText(context, "Could not delete the message.", Toast.LENGTH_SHORT).show()
                    }
                    toDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } }
        )
    }
}
