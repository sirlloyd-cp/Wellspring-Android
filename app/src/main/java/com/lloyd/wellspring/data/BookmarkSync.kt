package com.lloyd.wellspring.data

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.room.withTransaction
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

internal data class BookmarkAccount(val uid: String, val email: String, val verified: Boolean)

internal fun BookmarkAccount?.localBookmarkOwner(retainedUid: String?): String? =
    if (this == null) retainedUid else uid.takeIf { verified }

internal enum class BookmarkSyncStatus { CONNECTING, SYNCING, UP_TO_DATE, OFFLINE, ERROR }

@OptIn(ExperimentalCoroutinesApi::class)
internal class BookmarkSync(context: Context, scope: CoroutineScope) {
    private val database = BookmarkDatabase.getDatabase(context)
    private val preferences = bookmarkPreferences(context)
    private val local = database.bookmarkDao()
    private val synced = database.syncDao()
    private val firebase = firebaseApp(context)
    private val auth = firebase?.let(FirebaseAuth::getInstance)
    private val firestore by lazy { firebase?.let(::firestoreClient) }

    val available = auth != null
    private val _account = MutableStateFlow(auth?.currentUser.toBookmarkAccount())
    val account = _account.asStateFlow()
    private val deleting = MutableStateFlow(false)
    private val deletionAccount = MutableStateFlow<String?>(null)
    private val retainedUid = MutableStateFlow(preferences.getString(RETAINED_UID, null))
    private val verifiedUid = account.map { user -> user?.uid?.takeIf { user.verified } }.distinctUntilChanged()
    private val activeAccount = combine(verifiedUid, deleting, deletionAccount) { uid, isDeleting, lockedUid ->
        uid?.takeUnless { it == lockedUid || isDeleting }
    }.distinctUntilChanged()
    private val remoteStatus = MutableStateFlow(BookmarkSyncStatus.CONNECTING)

    val deletionPending = combine(verifiedUid, deletionAccount) { uid, lockedUid -> uid != null && uid == lockedUid }

    val bookmarkedIds = combine(account, retainedUid) { user, uid ->
        user.localBookmarkOwner(uid)
    }.distinctUntilChanged().flatMapLatest { uid ->
        if (uid == null) local.getBookmarkedVerseIds() else synced.observeSavedIds(uid)
    }

    val status = activeAccount.flatMapLatest { uid ->
        if (uid == null) {
            flowOf(BookmarkSyncStatus.CONNECTING)
        } else {
            combine(remoteStatus, synced.observePending(uid)) { status, pending ->
                if (status == BookmarkSyncStatus.UP_TO_DATE && pending.isNotEmpty()) {
                    BookmarkSyncStatus.SYNCING
                } else {
                    status
                }
            }
        }
    }

    init {
        auth?.let { client ->
            scope.launch {
                callbackFlow {
                    val listener = FirebaseAuth.IdTokenListener { trySend(Unit) }
                    client.addIdTokenListener(listener)
                    awaitClose { client.removeIdTokenListener(listener) }
                }.collect { _account.value = client.currentUser.toBookmarkAccount() }
            }
        }

        scope.launch {
            verifiedUid.collectLatest { uid ->
                if (uid != null) observeDeletionAndImport(uid)
            }
        }

        scope.launch {
            activeAccount.collectLatest { uid ->
                remoteStatus.value = BookmarkSyncStatus.CONNECTING
                if (uid != null) {
                    coroutineScope {
                        launch { listenForCloudChanges(uid) }
                        launch { uploadPendingChanges(uid) }
                    }
                }
            }
        }
    }

    suspend fun toggle(verseId: Int) {
        val uid = _account.value.localBookmarkOwner(retainedUid.value)
        database.withTransaction {
            if (deleting.value || (uid != null && uid == deletionAccount.value)) return@withTransaction
            if (uid == null) {
                val bookmark = Bookmark(verseId)
                if (local.contains(verseId)) local.deleteBookmark(bookmark) else local.insertBookmark(bookmark)
            } else {
                val current = synced.get(uid, verseId)
                synced.save(
                    newEdit(
                        uid,
                        verseId,
                        saved = current?.saved != true,
                        editedAt = maxOf(System.currentTimeMillis(), (current?.editedAt ?: 0) + 1)
                    )
                )
            }
        }
    }

    suspend fun signIn(email: String, password: String) {
        requireNotNull(auth).signInWithEmailAndPassword(email, password).await()
        _account.value = auth.currentUser.toBookmarkAccount()
    }

    suspend fun createAccount(email: String, password: String) {
        val user = requireNotNull(auth).createUserWithEmailAndPassword(email, password).await().user
        _account.value = user.toBookmarkAccount()
        requireNotNull(user).sendEmailVerification().await()
    }

    suspend fun resendVerification() {
        requireNotNull(auth?.currentUser).sendEmailVerification().await()
    }

    suspend fun checkVerification(): Boolean {
        val user = requireNotNull(auth?.currentUser)
        user.reload().await()
        if (user.isEmailVerified && _account.value?.verified != true) user.getIdToken(true).await()
        _account.value = user.toBookmarkAccount()
        return user.isEmailVerified
    }

    suspend fun resetPassword(email: String) {
        requireNotNull(auth).sendPasswordResetEmail(email).await()
    }

    fun signOut() {
        val uid = _account.value.localBookmarkOwner(null)
        if (uid != null && !deleting.value && uid != deletionAccount.value) {
            // The Room rows stay scoped to this account. The retained UID only selects them on this device.
            setRetainedUid(uid)
        }
        auth?.signOut()
        _account.value = null
    }

    private fun setRetainedUid(uid: String?) {
        preferences.edit { putString(RETAINED_UID, uid) }
        retainedUid.value = uid
    }

    suspend fun deleteAccount(password: String) {
        val user = requireNotNull(auth?.currentUser)
        val email = requireNotNull(user.email)
        deleting.value = true
        try {
            user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
            if (user.isEmailVerified) {
                val cloud = requireNotNull(firestore)
                val profile = cloud.collection("users").document(user.uid)
                // Block writes from other devices before removing the account's bookmark records.
                cloud.runTransaction { transaction ->
                    if (!transaction.get(profile).exists()) transaction.set(profile, mapOf("deleting" to true))
                }.await()
                val bookmarks = bookmarks(user.uid)
                while (true) {
                    val page = bookmarks.limit(200).get(Source.SERVER).await()
                    if (page.isEmpty) break
                    cloud.batch().apply {
                        page.documents.forEach { delete(it.reference) }
                    }.commit().await()
                }
            }
            synced.clear(user.uid)
            if (retainedUid.value == user.uid) setRetainedUid(null)
            user.delete().await()
            _account.value = null
        } finally {
            deleting.value = false
        }
    }

    private suspend fun observeDeletionAndImport(uid: String) {
        val profile = requireNotNull(firestore).collection("users").document(uid)
        callbackFlow {
            val registration = profile.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                when {
                    error != null -> close(error)
                    snapshot != null && !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites() ->
                        trySend(snapshot.exists())
                }
            }
            awaitClose { registration.remove() }
        }.retryWhen { error, attempt ->
            retryLater(error, attempt)
            true
        }.distinctUntilChanged().collect { locked ->
            if (locked) {
                deletionAccount.value = uid
                synced.clear(uid)
                if (retainedUid.value == uid) setRetainedUid(null)
            } else {
                importLocalBookmarks(uid)
            }
        }
    }

    private suspend fun importLocalBookmarks(uid: String) {
        database.withTransaction {
            val ids = local.getBookmarkedVerseIds().first()
            if (ids.isEmpty()) return@withTransaction

            val knownIds = synced.getAll(uid).mapTo(hashSetOf()) { it.verseId }
            val now = System.currentTimeMillis()
            synced.save(ids.filterNot(knownIds::contains).map { id ->
                newEdit(uid, id, saved = true, editedAt = now).copy(importOnly = true)
            })
            local.clear()
        }
    }

    private suspend fun listenForCloudChanges(uid: String) {
        callbackFlow {
            val registration = bookmarks(uid).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                when {
                    error != null -> close(error)
                    snapshot == null -> Unit
                    snapshot.metadata.isFromCache -> trySend(null)
                    !snapshot.metadata.hasPendingWrites() -> trySend(snapshot.documents)
                }
            }
            awaitClose { registration.remove() }
        }.conflate().retryWhen { error, attempt ->
            remoteStatus.value = statusFor(error)
            retryLater(error, attempt)
            true
        }.combine(synced.observePending(uid).distinctUntilChanged()) { documents, _ ->
            // Reapply the most recent snapshot after acknowledging an edit it previously skipped.
            documents
        }.collect { documents ->
            if (documents == null) {
                remoteStatus.value = BookmarkSyncStatus.OFFLINE
            } else {
                database.withTransaction {
                    if (uid == deletionAccount.value) return@withTransaction
                    val known = synced.getAll(uid).associateBy { it.verseId }
                    val updates = documents.mapNotNull { it.bookmark(uid) }.filter { remote ->
                        val current = known[remote.verseId]
                        current == null || (!current.pending && remote.isNewerThan(current))
                    }
                    synced.save(updates)
                }
                remoteStatus.value = BookmarkSyncStatus.UP_TO_DATE
            }
        }
    }

    private suspend fun uploadPendingChanges(uid: String) {
        val cloud = requireNotNull(firestore)
        val path = bookmarks(uid)
        synced.observePending(uid)
            .map { it.firstOrNull() }
            .distinctUntilChanged()
            .filterNotNull()
            .collectLatest { pending ->
                val ref = path.document(pending.verseId.toString())
                var attempts = 0L
                while (true) {
                    val winner = try {
                        cloud.runTransaction { transaction ->
                            val remote = transaction.get(ref).bookmark(uid)
                            val winner = pending.cloudWinner(remote)
                            if (winner != remote) {
                                transaction.set(ref, mapOf(
                                    "saved" to winner.saved,
                                    "editedAt" to winner.editedAt,
                                    "editId" to winner.editId
                                ))
                            }
                            winner
                        }.await()
                    } catch (error: Exception) {
                        if (error is CancellationException) throw error
                        remoteStatus.value = statusFor(error)
                        retryLater(error, attempts++)
                        continue
                    }

                    database.withTransaction {
                        if (synced.get(uid, pending.verseId)?.editId == pending.editId) synced.save(winner)
                    }
                    remoteStatus.value = BookmarkSyncStatus.UP_TO_DATE
                    break
                }
            }
    }

    private fun bookmarks(uid: String): CollectionReference =
        requireNotNull(firestore).collection("users").document(uid).collection("bookmarks")

    private fun DocumentSnapshot.bookmark(uid: String): SyncedBookmark? {
        val verseId = id.toIntOrNull()?.takeIf { it > 0 } ?: return null
        val saved = getBoolean("saved") ?: return null
        val editedAt = getLong("editedAt") ?: return null
        val editId = getString("editId") ?: return null
        return SyncedBookmark(uid, verseId, saved, editedAt, editId)
    }

    private fun newEdit(uid: String, verseId: Int, saved: Boolean, editedAt: Long) =
        SyncedBookmark(uid, verseId, saved, editedAt, UUID.randomUUID().toString(), pending = true)

    private fun statusFor(error: Throwable): BookmarkSyncStatus =
        when {
            error is FirebaseNetworkException -> BookmarkSyncStatus.OFFLINE
            error is FirebaseFirestoreException && error.code in offlineErrors -> BookmarkSyncStatus.OFFLINE
            else -> BookmarkSyncStatus.ERROR
        }

    private suspend fun retryLater(error: Throwable, attempt: Long) {
        Log.w("BookmarkSync", "Bookmark sync will retry", error)
        delay((1_000L shl attempt.coerceAtMost(6).toInt()).coerceAtMost(60_000L))
    }

    companion object {
        private const val RETAINED_UID = "retained_uid"
        private var cloudClient: FirebaseFirestore? = null

        private fun bookmarkPreferences(context: Context) =
            context.applicationContext.getSharedPreferences("bookmark_sync", Context.MODE_PRIVATE)

        @Synchronized
        private fun firestoreClient(app: FirebaseApp): FirebaseFirestore {
            return cloudClient ?: FirebaseFirestore.getInstance(app, "bookmark-sync").apply {
                firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                    .build()
                cloudClient = this
            }
        }

        private val offlineErrors = setOf(
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
        )

        private fun firebaseApp(context: Context): FirebaseApp? =
            FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }

        private fun FirebaseUser?.toBookmarkAccount(): BookmarkAccount? =
            this?.let { BookmarkAccount(it.uid, it.email.orEmpty(), it.isEmailVerified) }

        suspend fun bookmarkIdsForWidget(context: Context): List<Int> {
            val database = BookmarkDatabase.getDatabase(context)
            val user = firebaseApp(context)?.let { FirebaseAuth.getInstance(it).currentUser }
            val retainedUid = bookmarkPreferences(context).getString(RETAINED_UID, null)
            val uid = user.toBookmarkAccount().localBookmarkOwner(retainedUid)
            return if (uid == null) {
                database.bookmarkDao().getBookmarkedVerseIds().first()
            } else {
                database.syncDao().observeSavedIds(uid).first()
            }
        }
    }
}
