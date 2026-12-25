package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AiMode
import com.example.data.model.AppThemeMode
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.ToolResult
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

private const val TAG = "ZiyoRepository"
private const val PREFS_NAME = "ziyo_ai_prefs"
private const val KEY_THEME_MODE = "theme_mode"
private const val KEY_DEFAULT_MODE = "default_ai_mode"
private const val MAX_IMAGE_DIMENSION = 1280

class ZiyoRepository(
    private val context: Context,
    private val dbProvider: () -> FirebaseFirestore
) {
    constructor(context: Context, db: FirebaseFirestore) : this(
        context = context.applicationContext,
        dbProvider = { db }
    )

    constructor(context: Context) : this(
        context = context.applicationContext,
        dbProvider = {
            FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
        }
    )

    private val db: FirebaseFirestore by lazy { dbProvider() }
    private val auth by lazy { Firebase.auth }
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(
        AppThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, null))
    )
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _defaultAiMode = MutableStateFlow(
        AiMode.fromKey(prefs.getString(KEY_DEFAULT_MODE, null))
    )
    val defaultAiMode: StateFlow<AiMode> = _defaultAiMode.asStateFlow()

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Firestore bilan ishlash uchun Google orqali kiring.")
        }
        return uid
    }

    private fun sessionsCollection(uid: String) =
        db.collection("users").document(uid).collection("chatSessions")

    private fun messagesCollection(uid: String, sessionId: String) =
        sessionsCollection(uid).document(sessionId).collection("messages")

    private fun toolResultsCollection(uid: String) =
        db.collection("users").document(uid).collection("toolResults")

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.key).apply()
        _themeMode.value = mode
    }

    fun setDefaultAiMode(mode: AiMode) {
        prefs.edit().putString(KEY_DEFAULT_MODE, mode.key).apply()
        _defaultAiMode.value = mode
    }

    fun observeSessions(userId: String): Flow<List<ChatSession>> = flow {
        require(userId.isNotBlank()) { "User ID bo'sh bo'lmasligi kerak" }
        val path = "users/$userId/chatSessions"
        emitAll(
            sessionsCollection(userId)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>> = flow {
        require(userId.isNotBlank() && sessionId.isNotBlank()) { "Session ID bo'sh bo'lmasligi kerak" }
        val path = "users/$userId/chatSessions/$sessionId/messages"
        emitAll(
            messagesCollection(userId, sessionId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getSessionById(sessionId: String): Result<ChatSession?> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatSessions/$sessionId"
        return try {
            val uid = requireUserId()
            val ref = sessionsCollection(uid).document(sessionId)
            path = ref.path
            val snap = ref.get().await()
            val session = snap.toObject(
                ChatSession::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun getMessagesOnce(sessionId: String): Result<List<ChatMessage>> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatSessions/$sessionId/messages"
        return try {
            val uid = requireUserId()
            val col = messagesCollection(uid, sessionId)
            path = col.path
            val snap = col.orderBy("createdAt", Query.Direction.ASCENDING).get().await()
            Result.success(
                snap.toObjects(
                    ChatMessage::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun createSession(title: String, mode: AiMode): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatSessions"
        return try {
            val uid = requireUserId()
            val docRef = sessionsCollection(uid).document()
            path = docRef.path
            val safeTitle = title.replace("\n", " ").trim().take(100).ifBlank { "Yangi suhbat" }
            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "modeKey" to mode.key,
                "lastMessagePreview" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSessionSummary(
        sessionId: String,
        title: String,
        mode: AiMode,
        preview: String
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatSessions/$sessionId"
        return try {
            val uid = requireUserId()
            require(sessionId.isNotBlank()) { "Session ID bo'sh" }
            val docRef = sessionsCollection(uid).document(sessionId)
            path = docRef.path
            val safeTitle = title.replace("\n", " ").trim().take(100).ifBlank { "Yangi suhbat" }
            val safePreview = preview.replace("\n", " ").trim().take(200)
            docRef.update(
                mapOf(
                    "title" to safeTitle,
                    "modeKey" to mode.key,
                    "lastMessagePreview" to safePreview,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSessionMode(sessionId: String, mode: AiMode): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatSessions/$sessionId"
        return try {
            val uid = requireUserId()
            require(sessionId.isNotBlank()) { "Session ID bo'sh" }
            val docRef = sessionsCollection(uid).document(sessionId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "modeKey" to mode.key,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        sessionId: String,
        role: String,
        text: String,
        hasError: Boolean = false,
        localImageUri: String? = null
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatSessions/$sessionId/messages"
        return try {
            val uid = requireUserId()
            require(sessionId.isNotBlank()) { "Session ID bo'sh" }
            val safeRole = if (role == "model") "model" else "user"
            val safeText = text.trim().take(20000).ifBlank { " " }
            val docRef = messagesCollection(uid, sessionId).document()
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "role" to safeRole,
                "text" to safeText,
                "hasError" to hasError,
                "localImageUri" to localImageUri?.take(500),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(sessionId: String, messageId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatSessions/$sessionId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val ref = messagesCollection(uid, sessionId).document(messageId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSession(sessionId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatSessions/$sessionId"
        return try {
            val uid = requireUserId()
            val messagesSnap = messagesCollection(uid, sessionId).get().await()
            val batch = db.batch()
            for (doc in messagesSnap.documents) {
                batch.delete(doc.reference)
            }
            val sessionRef = sessionsCollection(uid).document(sessionId)
            path = sessionRef.path
            batch.delete(sessionRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllSessions(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatSessions"
        return try {
            val uid = requireUserId()
            val sessions = sessionsCollection(uid).get().await()
            for (sessionDoc in sessions.documents) {
                path = sessionDoc.reference.path
                val msgs = sessionDoc.reference.collection("messages").get().await()
                val batch = db.batch()
                for (msgDoc in msgs.documents) {
                    batch.delete(msgDoc.reference)
                }
                batch.delete(sessionDoc.reference)
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeToolResults(userId: String, toolKey: String): Flow<List<ToolResult>> = flow {
        require(userId.isNotBlank()) { "User ID bo'sh" }
        val path = "users/$userId/toolResults"
        emitAll(
            toolResultsCollection(userId)
                .whereEqualTo("toolKey", toolKey)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(10)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ToolResult::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveToolResult(
        toolKey: String,
        input: String,
        output: String
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/toolResults"
        return try {
            val uid = requireUserId()
            val docRef = toolResultsCollection(uid).document()
            path = docRef.path
            val safeInput = input.replace("\n", " ").trim().take(200).ifBlank { "So‘rov" }
            val safeOutput = output.trim().take(20000).ifBlank { " " }
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "toolKey" to toolKey,
                    "inputPreview" to safeInput,
                    "outputText" to safeOutput,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearToolResults(toolKey: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/toolResults"
        return try {
            val uid = requireUserId()
            val snap = toolResultsCollection(uid)
                .whereEqualTo("toolKey", toolKey)
                .get()
                .await()
            val batch = db.batch()
            for (doc in snap.documents) {
                batch.delete(doc.reference)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun loadAndCacheImage(uri: Uri): Pair<Bitmap, String>? = withContext(Dispatchers.IO) {
        try {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            var sampleSize = 1
            val largest = max(bounds.outWidth, bounds.outHeight)
            while (largest / sampleSize > MAX_IMAGE_DIMENSION * 2) {
                sampleSize *= 2
            }

            val decoded = BitmapFactory.decodeByteArray(
                rawBytes,
                0,
                rawBytes.size,
                BitmapFactory.Options().apply { inSampleSize = sampleSize }
            ) ?: return@withContext null

            val scaled = downscaleIfNeeded(decoded, MAX_IMAGE_DIMENSION)

            val imagesDir = File(context.filesDir, "chat_images").apply { mkdirs() }
            val outFile = File(imagesDir, "img_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            scaled to outFile.toURI().toString()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load and cache selected image", e)
            null
        }
    }

    private fun downscaleIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val matrix = Matrix().apply { postScale(ratio, ratio) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            .also {
                if (it !== bitmap) bitmap.recycle()
            }
    }

    suspend fun loadBitmapFromCachedUri(uriString: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(uriString)
            val stream = if (uri.scheme == "file") {
                File(uri.path ?: return@withContext null).inputStream()
            } else {
                context.contentResolver.openInputStream(uri)
            } ?: return@withContext null

            stream.use { input ->
                val baos = ByteArrayOutputStream()
                input.copyTo(baos)
                val bytes = baos.toByteArray()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to reload cached bitmap", e)
            null
        }
    }
}
