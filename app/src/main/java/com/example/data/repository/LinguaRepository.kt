package com.example.data.repository

import android.content.Context
import com.example.core.AdminPolicy
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AppConfig
import com.example.data.model.DailyTrafficReport
import com.example.data.model.DailyUserStats
import com.example.data.model.RoomMessage
import com.example.data.model.TranslationRecord
import com.example.data.model.TranslationRoom
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class LinguaRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(resolveFirestoreDatabaseId(context))
    )

    companion object {
        private fun resolveFirestoreDatabaseId(context: Context): String {
            val appCtx = context.applicationContext
            val resId = appCtx.resources.getIdentifier(
                "firestore_database_id",
                "string",
                appCtx.packageName
            )
            return if (resId != 0) {
                runCatching { appCtx.getString(resId) }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: "(default)"
            } else {
                "(default)"
            }
        }
    }

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun todayDateKey(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date())
    }

    fun yesterdayDateKey(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(System.currentTimeMillis() - 86_400_000L))
    }

    // --- 1. USER PROFILE & CREDIT MANAGEMENT ---

    suspend fun ensureUserProfile(): Result<UserProfile> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val today = todayDateKey()
            val isAdmin = AdminPolicy.isAdminEmail(user.email)

            if (!snap.exists()) {
                val starterLimit = if (isAdmin) 5000 else 25
                val starterTier = if (isAdmin) "ENTERPRISE" else "FREE"
                val displayName = user.displayName?.trim().orEmpty().ifBlank {
                    user.email?.substringBefore("@")?.take(30) ?: "User"
                }.take(100)
                val payload = mapOf(
                    "userId" to uid,
                    "email" to (user.email ?: "").take(200),
                    "displayName" to displayName,
                    "planTier" to starterTier,
                    "creditsRemaining" to starterLimit,
                    "dailyCreditLimit" to starterLimit,
                    "lastCreditResetDate" to today,
                    "preferredSourceLang" to "English (US)",
                    "preferredTargetLang" to "Hindi (Standard)",
                    "autoStopSeconds" to 5,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                val created = docRef.get().await().toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(
                    id = uid,
                    userId = uid,
                    email = user.email.orEmpty(),
                    displayName = displayName,
                    planTier = starterTier,
                    creditsRemaining = starterLimit,
                    dailyCreditLimit = starterLimit,
                    lastCreditResetDate = today
                )
                Result.success(created)
            } else {
                val existing = snap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(id = uid, userId = uid)
                if (existing.lastCreditResetDate != today) {
                    val resetCredits = existing.dailyCreditLimit.coerceAtLeast(1)
                    docRef.update(
                        mapOf(
                            "creditsRemaining" to resetCredits,
                            "lastCreditResetDate" to today,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    Result.success(
                        existing.copy(
                            creditsRemaining = resetCredits,
                            lastCreditResetDate = today
                        )
                    )
                } else {
                    Result.success(existing)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun spendCredits(currentRemaining: Int, cost: Int): Result<Int> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        if (cost <= 0) return Result.success(currentRemaining)
        if (currentRemaining < cost) {
            return Result.failure(IllegalStateException("Insufficient credits"))
        }
        val nextRemaining = (currentRemaining - cost).coerceAtLeast(0)
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "creditsRemaining" to nextRemaining,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(nextRemaining)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserPreferences(
        preferredSourceLang: String,
        preferredTargetLang: String,
        autoStopSeconds: Int
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "preferredSourceLang" to preferredSourceLang.take(80),
                    "preferredTargetLang" to preferredTargetLang.take(80),
                    "autoStopSeconds" to autoStopSeconds.coerceIn(2, 15),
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

    // --- 2. TRANSLATION HISTORY ---

    fun observeTranslations(): Flow<List<TranslationRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/translations"
        emitAll(
            db.collection("users").document(uid).collection("translations")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        TranslationRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveTranslation(
        sourceText: String,
        translatedText: String,
        sourceLang: String,
        targetLang: String,
        pronunciation: String?,
        speakerLabel: String,
        mode: String,
        fromCache: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val colPath = "users/$uid/translations"
        return try {
            val docRef = db.collection("users").document(uid).collection("translations").document()
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "sourceText" to sourceText.trim().take(2000),
                "translatedText" to translatedText.trim().take(4000),
                "sourceLang" to sourceLang.take(80),
                "targetLang" to targetLang.take(80),
                "pronunciation" to pronunciation?.take(1000)?.ifBlank { null },
                "speakerLabel" to speakerLabel.take(40).ifBlank { "Speaker 1" },
                "mode" to mode,
                "fromCache" to fromCache,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, colPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTranslation(translationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/translations/$translationId"
        return try {
            require(translationId.isNotBlank())
            db.collection("users").document(uid).collection("translations")
                .document(translationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- 3. DAILY USER STATS ---

    fun observeUserDailyStats(): Flow<List<DailyUserStats>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/daily_stats"
        emitAll(
            db.collection("users").document(uid).collection("daily_stats")
                .orderBy("dateKey", Query.Direction.DESCENDING)
                .limit(14)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        DailyUserStats::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun recordDailyActivity(
        viewsDelta: Int = 0,
        translationsDelta: Int = 0,
        aiToolsDelta: Int = 0,
        cacheHitsDelta: Int = 0,
        creditsUsedDelta: Int = 0
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val dateKey = todayDateKey()
        val path = "users/$uid/daily_stats/$dateKey"
        return try {
            val docRef = db.collection("users").document(uid)
                .collection("daily_stats").document(dateKey)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "dateKey" to dateKey,
                    "appName" to "LinguaSync",
                    "viewsCount" to viewsDelta.coerceAtLeast(0),
                    "translationsCount" to translationsDelta.coerceAtLeast(0),
                    "aiToolsCount" to aiToolsDelta.coerceAtLeast(0),
                    "cacheHitsCount" to cacheHitsDelta.coerceAtLeast(0),
                    "creditsUsed" to creditsUsedDelta.coerceAtLeast(0),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (viewsDelta > 0) updates["viewsCount"] = FieldValue.increment(viewsDelta.toLong())
                if (translationsDelta > 0) updates["translationsCount"] = FieldValue.increment(translationsDelta.toLong())
                if (aiToolsDelta > 0) updates["aiToolsCount"] = FieldValue.increment(aiToolsDelta.toLong())
                if (cacheHitsDelta > 0) updates["cacheHitsCount"] = FieldValue.increment(cacheHitsDelta.toLong())
                if (creditsUsedDelta > 0) updates["creditsUsed"] = FieldValue.increment(creditsUsedDelta.toLong())
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- 4. MULTI-DEVICE SYNC ROOMS ---

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    suspend fun createRoom(
        hostName: String,
        sourceLang: String,
        targetLang: String
    ): Result<String> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val code = generateRoomCode()
        val path = "rooms/$code"
        return try {
            val payload = mapOf(
                "roomCode" to code,
                "hostUid" to uid,
                "hostName" to hostName.trim().take(80).ifBlank { "Host" },
                "guestUid" to "",
                "guestName" to "",
                "memberUids" to listOf(uid),
                "hostSourceLang" to sourceLang.take(80),
                "hostTargetLang" to targetLang.take(80),
                "autoMirrorEnabled" to true,
                "status" to "OPEN",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("rooms").document(code).set(payload).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(rawCode: String, guestName: String): Result<TranslationRoom> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }
        if (code.length < 4 || code.length > 12) {
            return Result.failure(IllegalArgumentException("Enter a valid 6-character room code."))
        }
        val path = "rooms/$code"
        return try {
            val docRef = db.collection("rooms").document(code)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Room $code not found. Check the code and retry."))
            }
            val room = snap.toObject(
                TranslationRoom::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Could not read room data."))

            if (room.status == "CLOSED") {
                return Result.failure(IllegalStateException("This room has already been closed."))
            }
            if (uid in room.memberUids) {
                return Result.success(room)
            }
            if (room.guestUid.isNotBlank() && room.guestUid != uid) {
                return Result.failure(IllegalStateException("Room $code already has a connected guest."))
            }

            val updatedMembers = (room.memberUids + uid).distinct().take(4)
            val safeName = guestName.trim().take(80).ifBlank { "Guest" }
            docRef.update(
                mapOf(
                    "guestUid" to uid,
                    "guestName" to safeName,
                    "memberUids" to updatedMembers,
                    "status" to "ACTIVE",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(
                room.copy(
                    guestUid = uid,
                    guestName = safeName,
                    memberUids = updatedMembers,
                    status = "ACTIVE"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncRoomLanguages(
        roomCode: String,
        hostSourceLang: String,
        hostTargetLang: String,
        autoMirrorEnabled: Boolean
    ): Result<Unit> {
        val path = "rooms/$roomCode"
        return try {
            requireUserId()
            db.collection("rooms").document(roomCode).update(
                mapOf(
                    "hostSourceLang" to hostSourceLang.take(80),
                    "hostTargetLang" to hostTargetLang.take(80),
                    "autoMirrorEnabled" to autoMirrorEnabled,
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

    suspend fun closeRoom(roomCode: String): Result<Unit> {
        val path = "rooms/$roomCode"
        return try {
            requireUserId()
            db.collection("rooms").document(roomCode).update(
                mapOf(
                    "status" to "CLOSED",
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

    fun observeRoom(roomCode: String): Flow<TranslationRoom?> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomCode"
        emitAll(
            db.collection("rooms").document(roomCode)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            TranslationRoom::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyRooms(): Flow<List<TranslationRoom>> = flow {
        val uid = requireUserId()
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        TranslationRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRoomMessages(roomCode: String): Flow<List<RoomMessage>> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomCode/messages"
        emitAll(
            db.collection("rooms").document(roomCode).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        RoomMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun sendRoomMessage(
        room: TranslationRoom,
        senderName: String,
        originalText: String,
        translatedText: String,
        sourceLang: String,
        targetLang: String,
        pronunciation: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "rooms/${room.roomCode}/messages"
        return try {
            val docRef = db.collection("rooms").document(room.roomCode)
                .collection("messages").document()
            val members = if (uid in room.memberUids) room.memberUids else (room.memberUids + uid).distinct().take(4)
            val payload = mapOf<String, Any?>(
                "roomCode" to room.roomCode,
                "senderUid" to uid,
                "senderName" to senderName.trim().take(80).ifBlank { "Speaker" },
                "originalText" to originalText.trim().take(2000),
                "translatedText" to translatedText.trim().take(4000),
                "sourceLang" to sourceLang.take(80),
                "targetLang" to targetLang.take(80),
                "pronunciation" to pronunciation?.take(1000)?.ifBlank { null },
                "memberUids" to members,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- 5. ADMIN APP CONFIG & FEATURE FLAGS ---

    fun observeAppConfig(): Flow<AppConfig> = flow {
        val uid = requireUserId()
        val path = "app_config/main"
        emitAll(
            db.collection("app_config").document("main")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            AppConfig::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: AppConfig()
                    } else {
                        AppConfig()
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    emit(AppConfig())
                }
        )
    }

    suspend fun saveAppConfig(config: AppConfig): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!AdminPolicy.isAdminEmail(user.email)) {
            return Result.failure(SecurityException("Admin access restricted to ${AdminPolicy.ADMIN_EMAIL} only."))
        }
        val path = "app_config/main"
        return try {
            val docRef = db.collection("app_config").document("main")
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "freeDailyCredits" to config.freeDailyCredits.coerceIn(1, 500),
                    "liveTranslationEnabled" to config.liveTranslationEnabled,
                    "multiDeviceRoomsEnabled" to config.multiDeviceRoomsEnabled,
                    "bluetoothAudioEnabled" to config.bluetoothAudioEnabled,
                    "cameraScannerEnabled" to config.cameraScannerEnabled,
                    "aiAssistantEnabled" to config.aiAssistantEnabled,
                    "responseCachingEnabled" to config.responseCachingEnabled,
                    "autoStopDefaultSeconds" to config.autoStopDefaultSeconds.coerceIn(2, 15),
                    "enabledAiTools" to config.enabledAiTools.take(25),
                    "customLanguages" to config.customLanguages.take(100),
                    "customUpdateFlags" to config.customUpdateFlags.take(50),
                    "announcementBanner" to config.announcementBanner.take(300),
                    "updatedByEmail" to (user.email ?: AdminPolicy.ADMIN_EMAIL),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "freeDailyCredits" to config.freeDailyCredits.coerceIn(1, 500),
                    "liveTranslationEnabled" to config.liveTranslationEnabled,
                    "multiDeviceRoomsEnabled" to config.multiDeviceRoomsEnabled,
                    "bluetoothAudioEnabled" to config.bluetoothAudioEnabled,
                    "cameraScannerEnabled" to config.cameraScannerEnabled,
                    "aiAssistantEnabled" to config.aiAssistantEnabled,
                    "responseCachingEnabled" to config.responseCachingEnabled,
                    "autoStopDefaultSeconds" to config.autoStopDefaultSeconds.coerceIn(2, 15),
                    "enabledAiTools" to config.enabledAiTools.take(25),
                    "customLanguages" to config.customLanguages.take(100),
                    "customUpdateFlags" to config.customUpdateFlags.take(50),
                    "announcementBanner" to config.announcementBanner.take(300),
                    "updatedByEmail" to (user.email ?: AdminPolicy.ADMIN_EMAIL),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- 6. ADMIN DAILY TRAFFIC REPORTS & USER PLAN MANAGEMENT ---

    fun observeAdminTrafficReports(): Flow<List<DailyTrafficReport>> = flow {
        val user = auth.currentUser
        if (user == null || !AdminPolicy.isAdminEmail(user.email)) {
            emit(emptyList())
            return@flow
        }
        val path = "analytics_daily"
        emitAll(
            db.collection("analytics_daily")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        DailyTrafficReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.dateKey }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    emit(emptyList())
                }
        )
    }

    suspend fun saveAdminTrafficReport(report: DailyTrafficReport): Result<Unit> {
        val user = auth.currentUser
        if (user == null || !AdminPolicy.isAdminEmail(user.email)) {
            return Result.failure(SecurityException("Admin access restricted to ${AdminPolicy.ADMIN_EMAIL} only."))
        }
        val safeAppId = report.appName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "app" }
        val docId = "${safeAppId}_${report.dateKey}".take(100)
        val path = "analytics_daily/$docId"
        return try {
            val docRef = db.collection("analytics_daily").document(docId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "appName" to report.appName.trim().take(80),
                    "dateKey" to report.dateKey.take(10),
                    "dailyViews" to report.dailyViews.coerceAtLeast(0),
                    "previousDayViews" to report.previousDayViews.coerceAtLeast(-1),
                    "viewsUnavailable" to report.viewsUnavailable,
                    "activeSessions" to report.activeSessions.coerceAtLeast(0),
                    "translationsCount" to report.translationsCount.coerceAtLeast(0),
                    "aiRequestsCount" to report.aiRequestsCount.coerceAtLeast(0),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "appName" to report.appName.trim().take(80),
                    "dateKey" to report.dateKey.take(10),
                    "dailyViews" to report.dailyViews.coerceAtLeast(0),
                    "previousDayViews" to report.previousDayViews.coerceAtLeast(-1),
                    "viewsUnavailable" to report.viewsUnavailable,
                    "activeSessions" to report.activeSessions.coerceAtLeast(0),
                    "translationsCount" to report.translationsCount.coerceAtLeast(0),
                    "aiRequestsCount" to report.aiRequestsCount.coerceAtLeast(0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeAllUsersForAdmin(): Flow<List<UserProfile>> = flow {
        val user = auth.currentUser
        if (user == null || !AdminPolicy.isAdminEmail(user.email)) {
            emit(emptyList())
            return@flow
        }
        val path = "users"
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    emit(emptyList())
                }
        )
    }

    suspend fun adminUpdateUserPlan(
        targetUid: String,
        newTier: String,
        newDailyLimit: Int,
        newCreditsRemaining: Int
    ): Result<Unit> {
        val user = auth.currentUser
        if (user == null || !AdminPolicy.isAdminEmail(user.email)) {
            return Result.failure(SecurityException("Admin access restricted to ${AdminPolicy.ADMIN_EMAIL} only."))
        }
        val path = "users/$targetUid"
        return try {
            db.collection("users").document(targetUid).update(
                mapOf(
                    "planTier" to newTier,
                    "dailyCreditLimit" to newDailyLimit.coerceIn(1, 100000),
                    "creditsRemaining" to newCreditsRemaining.coerceIn(0, 100000),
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
}
