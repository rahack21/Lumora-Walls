package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class WallpaperRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireOwner(userId: String) {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")
        check(uid == userId) { "Signed-in account changed; aborting Firestore write." }
    }

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        return cleaned.ifBlank { "wall_${System.currentTimeMillis()}" }
    }

    fun observePreferences(userId: String): Flow<UserPreferences?> {
        val path = "users/$userId"
        return db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(
                        UserPreferences::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                } else {
                    null
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                }
                throw error
            }
    }

    suspend fun ensurePreferences(userId: String, displayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireOwner(userId)
            val docRef = db.collection("users").document(userId)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val safeName = displayName.trim().ifBlank { "Lumora Member" }.take(100)
                val payload = mapOf(
                    "userId" to userId,
                    "displayName" to safeName,
                    "themeMode" to ThemeMode.DARK.wireValue,
                    "premiumActive" to false,
                    "premiumPlan" to PremiumPlan.NONE.wireValue,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateThemeMode(
        userId: String,
        displayName: String,
        mode: ThemeMode,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireOwner(userId)
            val docRef = db.collection("users").document(userId)
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                docRef.update(
                    mapOf(
                        "themeMode" to mode.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val safeName = displayName.trim().ifBlank { "Lumora Member" }.take(100)
                docRef.set(
                    mapOf(
                        "userId" to userId,
                        "displayName" to safeName,
                        "themeMode" to mode.wireValue,
                        "premiumActive" to false,
                        "premiumPlan" to PremiumPlan.NONE.wireValue,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePremiumPlan(
        userId: String,
        displayName: String,
        plan: PremiumPlan,
        active: Boolean,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireOwner(userId)
            val docRef = db.collection("users").document(userId)
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                docRef.update(
                    mapOf(
                        "premiumActive" to active,
                        "premiumPlan" to plan.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val safeName = displayName.trim().ifBlank { "Lumora Member" }.take(100)
                docRef.set(
                    mapOf(
                        "userId" to userId,
                        "displayName" to safeName,
                        "themeMode" to ThemeMode.DARK.wireValue,
                        "premiumActive" to active,
                        "premiumPlan" to plan.wireValue,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeFavorites(userId: String): Flow<List<FavoriteWallpaper>> {
        val path = "users/$userId/favorites"
        return db.collection("users").document(userId).collection("favorites")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    FavoriteWallpaper::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun toggleFavorite(
        userId: String,
        item: WallpaperItem,
        currentlyFavorited: Boolean,
    ): Result<Boolean> {
        val safeId = sanitizeDocId(item.id)
        val path = "users/$userId/favorites/$safeId"
        return try {
            requireOwner(userId)
            val docRef = db.collection("users").document(userId)
                .collection("favorites").document(safeId)
            if (currentlyFavorited) {
                docRef.delete().await()
                Result.success(false)
            } else {
                val payload = mapOf(
                    "userId" to userId,
                    "wallpaperId" to safeId,
                    "title" to item.title.take(100).ifBlank { "Untitled" },
                    "category" to item.category.id.take(40),
                    "resolution" to item.resolution.wireValue,
                    "sourceType" to item.source.sourceTypeWire,
                    "sourceRef" to item.source.sourceRef.take(200),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (currentlyFavorited) OperationType.DELETE else OperationType.CREATE,
                path
            )
            Result.failure(e)
        }
    }

    fun observeGeneratedWallpapers(userId: String): Flow<List<GeneratedWallpaperRecord>> {
        val path = "users/$userId/daily_wallpapers"
        return db.collection("users").document(userId).collection("daily_wallpapers")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    GeneratedWallpaperRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun saveGeneratedWallpaper(
        userId: String,
        wallpaperId: String,
        title: String,
        category: WallpaperCategory,
        prompt: String,
        resolution: ResolutionTier,
        dateKey: String,
        localFileName: String,
        tags: List<String>,
    ): Result<Unit> {
        val safeId = sanitizeDocId(wallpaperId)
        val path = "users/$userId/daily_wallpapers/$safeId"
        return try {
            requireOwner(userId)
            val safeTags = tags.map { it.trim().take(30) }.filter { it.isNotBlank() }.take(8)
            val payload = mapOf(
                "userId" to userId,
                "title" to title.trim().take(100).ifBlank { "${category.label} Drop" },
                "category" to category.id.take(40),
                "prompt" to prompt.trim().take(500).ifBlank { category.tagline },
                "resolution" to resolution.wireValue,
                "dateKey" to dateKey,
                "localFileName" to localFileName.take(180),
                "tags" to safeTags,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("users").document(userId)
                .collection("daily_wallpapers").document(safeId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGeneratedWallpaper(userId: String, wallpaperId: String): Result<Unit> {
        val safeId = sanitizeDocId(wallpaperId)
        val path = "users/$userId/daily_wallpapers/$safeId"
        return try {
            requireOwner(userId)
            db.collection("users").document(userId)
                .collection("daily_wallpapers").document(safeId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
