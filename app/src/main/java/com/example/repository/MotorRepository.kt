package com.example.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.model.SinglePhaseMotor
import com.example.model.ThreePhaseMotor
import com.example.model.CustomCategory
import com.example.model.CustomMotor
import com.example.model.MotorDuplicateDetector
import com.example.model.SearchMotorType
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

class MotorRepository {
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    
    // The API key is securely injected into BuildConfig from .env or environment variables.
    private val IMGBB_API_KEY = com.example.BuildConfig.IMGBB_API_KEY

    enum class SafeKeyStatus {
        KEY_PRESENT,
        KEY_EMPTY,
        KEY_LITERAL_PLACEHOLDER
    }

    data class SafeDiagnostic(
        val status: SafeKeyStatus,
        val length: Int,
        val isUsable: Boolean,
        val summary: String
    )

    fun getSafeDiagnostic(): SafeDiagnostic {
        val rawKey = IMGBB_API_KEY?.trim() ?: ""
        val length = rawKey.length
        val isPlaceholder = rawKey.startsWith("YOUR_") ||
            rawKey.startsWith("PASTE_") ||
            rawKey.startsWith("$") ||
            rawKey.startsWith("<") ||
            rawKey.equals("null", ignoreCase = true) ||
            rawKey.equals("undefined", ignoreCase = true) ||
            rawKey.equals("MY_API_KEY", ignoreCase = true)

        val status = when {
            length == 0 -> SafeKeyStatus.KEY_EMPTY
            isPlaceholder -> SafeKeyStatus.KEY_LITERAL_PLACEHOLDER
            else -> SafeKeyStatus.KEY_PRESENT
        }

        return SafeDiagnostic(
            status = status,
            length = length,
            isUsable = (status == SafeKeyStatus.KEY_PRESENT),
            summary = when (status) {
                SafeKeyStatus.KEY_PRESENT -> "KEY_PRESENT (length: $length)"
                SafeKeyStatus.KEY_EMPTY -> "KEY_EMPTY (length: 0)"
                SafeKeyStatus.KEY_LITERAL_PLACEHOLDER -> "KEY_LITERAL_PLACEHOLDER (length: $length)"
            }
        )
    }

    data class ImgBBDiagnostic(
        val isConfigured: Boolean,
        val statusSummary: String,
        val keyStatus: SafeKeyStatus = SafeKeyStatus.KEY_EMPTY,
        val keyLength: Int = 0
    )

    fun getImgBBConfigDiagnostic(): ImgBBDiagnostic {
        val diag = getSafeDiagnostic()
        return ImgBBDiagnostic(
            isConfigured = diag.isUsable,
            statusSummary = diag.summary,
            keyStatus = diag.status,
            keyLength = diag.length
        )
    }

    suspend fun uploadImage(context: Context, uri: Uri): Result<String> {
        return withContext(Dispatchers.IO) {
            try {
                val apiKey = IMGBB_API_KEY?.trim() ?: ""
                val diag = getSafeDiagnostic()
                android.util.Log.d("ImgBBUpload", "Diagnostic: status=${diag.status}, length=${diag.length}")

                if (!diag.isUsable) {
                    val reason = when (diag.status) {
                        SafeKeyStatus.KEY_EMPTY -> "API key is missing in build configuration"
                        SafeKeyStatus.KEY_LITERAL_PLACEHOLDER -> "API key is set to a placeholder rather than a real key"
                        else -> "API key is not configured"
                    }
                    android.util.Log.e("ImgBBUpload", "Upload aborted: $reason")
                    return@withContext Result.failure(Exception("ImgBB key status: ${diag.status}. Please check AI Studio Secrets."))
                }

                android.util.Log.d("ImgBBUpload", "Upload initiated. Status: ${diag.status}, length: ${diag.length}")

                // Read and compress image
                val inputStream = context.contentResolver.openInputStream(uri)
                val originalBitmap = BitmapFactory.decodeStream(inputStream)
                inputStream?.close()
                
                if (originalBitmap == null) {
                    return@withContext Result.failure(Exception("Could not decode image"))
                }
                
                // Resize image to max 1200px to ensure fast upload
                val maxWidth = 1200f
                val maxHeight = 1200f
                val ratio = Math.min(maxWidth / originalBitmap.width, maxHeight / originalBitmap.height)
                val finalBitmap = if (ratio < 1) {
                    Bitmap.createScaledBitmap(originalBitmap, (originalBitmap.width * ratio).toInt(), (originalBitmap.height * ratio).toInt(), true)
                } else {
                    originalBitmap
                }
                
                val outputStream = ByteArrayOutputStream()
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 75, outputStream)
                val imageBytes = outputStream.toByteArray()
                
                // Upload to ImgBB
                val requestBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("key", apiKey)
                    .addFormDataPart(
                        "image", 
                        "upload.jpg", 
                        imageBytes.toRequestBody("image/jpeg".toMediaTypeOrNull())
                    )
                    .build()
                    
                val requestUrl = "https://api.imgbb.com/1/upload"
                
                val request = Request.Builder()
                    .url(requestUrl)
                    .post(requestBody)
                    .build()
                    
                val response = client.newCall(request).execute()
                val responseBody = response.body?.string()
                
                if (response.isSuccessful && !responseBody.isNullOrBlank()) {
                    val jsonObject = JSONObject(responseBody)
                    if (jsonObject.optBoolean("success", false) || jsonObject.optInt("status", 0) == 200) {
                        val data = jsonObject.optJSONObject("data")
                        val url = data?.optString("url")?.takeIf { it.isNotEmpty() }
                            ?: data?.optString("display_url")?.takeIf { it.isNotEmpty() }
                        if (!url.isNullOrBlank()) {
                            Result.success(url)
                        } else {
                            Result.failure(Exception("ImgBB returned success but image URL was empty"))
                        }
                    } else {
                        val errorObj = jsonObject.optJSONObject("error")
                        val msg = errorObj?.optString("message") ?: "Upload failed"
                        Result.failure(Exception(msg))
                    }
                } else {
                    val errorMsg = try {
                        if (!responseBody.isNullOrBlank()) {
                            val json = JSONObject(responseBody)
                            val errorObj = json.optJSONObject("error")
                            val message = errorObj?.optString("message")?.trim() ?: ""
                            val statusTxt = json.optString("status_txt").trim()
                            
                            when {
                                message.contains("Invalid API v1 key", ignoreCase = true) ||
                                message.contains("Empty API v1 key", ignoreCase = true) -> {
                                    "Invalid ImgBB API key. Please check your key in AI Studio Secrets."
                                }
                                message.contains("forbidden", ignoreCase = true) -> {
                                    "ImgBB API key is forbidden or revoked. Please provide a new key in AI Studio Secrets."
                                }
                                message.isNotEmpty() -> {
                                    message
                                }
                                statusTxt.isNotEmpty() -> {
                                    "Upload failed: $statusTxt (HTTP ${response.code})"
                                }
                                else -> {
                                    "Upload failed (HTTP ${response.code})"
                                }
                            }
                        } else {
                            "Upload failed (HTTP ${response.code})"
                        }
                    } catch (_: Exception) {
                        "Upload failed (HTTP ${response.code})"
                    }
                    android.util.Log.e("ImgBBUpload", "Upload failed: HTTP ${response.code} -> $errorMsg")
                    Result.failure(Exception(errorMsg))
                }
            } catch (e: Exception) {
                android.util.Log.e("ImgBBUpload", "Exception during upload", e)
                Result.failure(e)
            }
        }
    }

    suspend fun saveSinglePhaseMotor(motor: SinglePhaseMotor): Result<SinglePhaseMotor> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (authUser == null) {
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            val id = motor.id.ifEmpty { db.collection("single_phase_motors").document().id }
            val currentUid = authUser.uid
            val statusToSave = motor.status.ifBlank { "pending" }
            val cleanCompany = motor.companyName.trim()
            val motorToSave = motor.copy(
                id = id,
                companyName = cleanCompany,
                normalizedCompanyName = MotorDuplicateDetector.normalizeCompanyName(cleanCompany),
                companySearchTokens = MotorDuplicateDetector.buildCompanySearchTokens(cleanCompany),
                status = statusToSave,
                createdBy = motor.createdBy.ifEmpty { currentUid },
                createdAt = if (motor.createdAt == 0L) System.currentTimeMillis() else motor.createdAt
            )
            db.collection("single_phase_motors").document(id).set(motorToSave).await()
            Result.success(motorToSave)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getSinglePhaseMotors(isAdmin: Boolean = false, currentUserId: String? = null): Result<List<SinglePhaseMotor>> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (authUser == null) {
            return Result.failure(Exception("Authentication required"))
        }
        val effectiveUid = currentUserId?.ifBlank { authUser.uid } ?: authUser.uid
        return try {
            if (isAdmin) {
                val query = db.collection("single_phase_motors").get().await()
                Result.success(query.documents.mapNotNull { safeParseSinglePhaseMotor(it) })
            } else {
                // Public user: query approved records AND user's own submissions
                val approvedSnap = db.collection("single_phase_motors")
                    .whereEqualTo("status", "approved")
                    .get().await()
                val approvedMotors = approvedSnap.documents
                    .mapNotNull { safeParseSinglePhaseMotor(it) }
                    .filter { it.isExplicitlyApproved() }
                
                val userMotors = if (effectiveUid.isNotEmpty()) {
                    try {
                        val userSnap = db.collection("single_phase_motors")
                            .whereEqualTo("createdBy", effectiveUid)
                            .get().await()
                        userSnap.documents.mapNotNull { safeParseSinglePhaseMotor(it) }
                    } catch (_: Exception) {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
                Result.success((approvedMotors + userMotors).distinctBy { it.id })
            }
        } catch (e: Exception) {
            try {
                val approvedSnap = db.collection("single_phase_motors")
                    .whereEqualTo("status", "approved")
                    .get().await()
                val approvedMotors = approvedSnap.toObjects(SinglePhaseMotor::class.java).filter { it.isExplicitlyApproved() }
                val userMotors = if (effectiveUid.isNotEmpty()) {
                    try {
                        db.collection("single_phase_motors")
                            .whereEqualTo("createdBy", effectiveUid)
                            .get().await().toObjects(SinglePhaseMotor::class.java)
                    } catch (_: Exception) {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
                Result.success((approvedMotors + userMotors).distinctBy { it.id })
            } catch (_: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun getApprovedSinglePhaseMotors(): Result<List<SinglePhaseMotor>> {
        if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser == null) {
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            val query = db.collection("single_phase_motors")
                .whereEqualTo("status", "approved")
                .get().await()
            val list = query.toObjects(SinglePhaseMotor::class.java).filter { it.isExplicitlyApproved() }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUserSinglePhaseMotors(userId: String): Result<List<SinglePhaseMotor>> {
        if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser == null) {
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            val query = db.collection("single_phase_motors")
                .whereEqualTo("createdBy", userId)
                .get().await()
            Result.success(query.toObjects(SinglePhaseMotor::class.java))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteSinglePhaseMotor(id: String): Result<Unit> {
        return try {
            db.collection("single_phase_motors").document(id).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateSinglePhaseStatus(id: String, status: String, rejectionReason: String = ""): Result<Unit> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        val adminUid = authUser?.uid ?: ""
        val adminName = authUser?.displayName ?: "Admin"
        val updates = mutableMapOf<String, Any>(
            "status" to status,
            "rejectionReason" to (if (status == "rejected") rejectionReason.trim() else ""),
            "reviewedAt" to System.currentTimeMillis(),
            "reviewedBy" to adminUid,
            "reviewedByName" to adminName,
            "adminSeen" to true,
            "seen" to true
        )
        return try {
            db.collection("single_phase_motors").document(id).update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveThreePhaseMotor(motor: ThreePhaseMotor): Result<ThreePhaseMotor> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (authUser == null) {
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            val id = motor.id.ifEmpty { db.collection("three_phase_motors").document().id }
            val currentUid = authUser.uid
            val statusToSave = motor.status.ifBlank { "pending" }
            val cleanName = motor.name.trim()
            val motorToSave = motor.copy(
                id = id,
                name = cleanName,
                normalizedCompanyName = MotorDuplicateDetector.normalizeCompanyName(cleanName),
                companySearchTokens = MotorDuplicateDetector.buildCompanySearchTokens(cleanName),
                status = statusToSave,
                createdBy = motor.createdBy.ifEmpty { currentUid },
                createdAt = if (motor.createdAt == 0L) System.currentTimeMillis() else motor.createdAt
            )
            db.collection("three_phase_motors").document(id).set(motorToSave).await()
            Result.success(motorToSave)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getThreePhaseMotors(isAdmin: Boolean = false, currentUserId: String? = null): Result<List<ThreePhaseMotor>> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (authUser == null) {
            return Result.failure(Exception("Authentication required"))
        }
        val effectiveUid = currentUserId?.ifBlank { authUser.uid } ?: authUser.uid
        return try {
            if (isAdmin) {
                val query = db.collection("three_phase_motors").get().await()
                Result.success(query.documents.mapNotNull { safeParseThreePhaseMotor(it) })
            } else {
                val approvedSnap = db.collection("three_phase_motors")
                    .whereEqualTo("status", "approved")
                    .get().await()
                val approvedMotors = approvedSnap.documents
                    .mapNotNull { safeParseThreePhaseMotor(it) }
                    .filter { it.isExplicitlyApproved() }
                
                val userMotors = if (effectiveUid.isNotEmpty()) {
                    try {
                        val userSnap = db.collection("three_phase_motors")
                            .whereEqualTo("createdBy", effectiveUid)
                            .get().await()
                        userSnap.documents.mapNotNull { safeParseThreePhaseMotor(it) }
                    } catch (_: Exception) {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
                Result.success((approvedMotors + userMotors).distinctBy { it.id })
            }
        } catch (e: Exception) {
            try {
                val approvedSnap = db.collection("three_phase_motors")
                    .whereEqualTo("status", "approved")
                    .get().await()
                val approvedMotors = approvedSnap.toObjects(ThreePhaseMotor::class.java).filter { it.isExplicitlyApproved() }
                val userMotors = if (effectiveUid.isNotEmpty()) {
                    try {
                        db.collection("three_phase_motors")
                            .whereEqualTo("createdBy", effectiveUid)
                            .get().await().toObjects(ThreePhaseMotor::class.java)
                    } catch (_: Exception) {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
                Result.success((approvedMotors + userMotors).distinctBy { it.id })
            } catch (_: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun getApprovedThreePhaseMotors(): Result<List<ThreePhaseMotor>> {
        if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser == null) {
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            val query = db.collection("three_phase_motors")
                .whereEqualTo("status", "approved")
                .get().await()
            val list = query.toObjects(ThreePhaseMotor::class.java).filter { it.isExplicitlyApproved() }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUserThreePhaseMotors(userId: String): Result<List<ThreePhaseMotor>> {
        if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser == null) {
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            val query = db.collection("three_phase_motors")
                .whereEqualTo("createdBy", userId)
                .get().await()
            Result.success(query.toObjects(ThreePhaseMotor::class.java))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteThreePhaseMotor(id: String): Result<Unit> {
        return try {
            db.collection("three_phase_motors").document(id).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateThreePhaseStatus(id: String, status: String, rejectionReason: String = ""): Result<Unit> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        val adminUid = authUser?.uid ?: ""
        val adminName = authUser?.displayName ?: "Admin"
        val updates = mutableMapOf<String, Any>(
            "status" to status,
            "rejectionReason" to (if (status == "rejected") rejectionReason.trim() else ""),
            "reviewedAt" to System.currentTimeMillis(),
            "reviewedBy" to adminUid,
            "reviewedByName" to adminName,
            "adminSeen" to true,
            "seen" to true
        )
        return try {
            db.collection("three_phase_motors").document(id).update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Custom Category Methods ---
    suspend fun saveCustomCategory(category: CustomCategory): Result<Unit> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (authUser == null) {
            Log.e("MotorRepository", "saveCustomCategory failed: Authentication required (currentUser is null)")
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            val id = category.id.ifEmpty { db.collection("custom_categories").document().id }
            val currentUid = authUser.uid
            val categoryToSave = category.copy(
                id = id,
                createdBy = category.createdBy.ifEmpty { currentUid },
                createdAt = if (category.createdAt == 0L) System.currentTimeMillis() else category.createdAt
            )
            Log.d("MotorRepository", "saveCustomCategory: Saving category id=$id, name='${categoryToSave.name}', uid=$currentUid to collection 'custom_categories'")
            db.collection("custom_categories").document(id).set(categoryToSave).await()
            Log.d("MotorRepository", "saveCustomCategory: Successfully saved category id=$id")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("MotorRepository", "saveCustomCategory failed for category id=${category.id.ifEmpty { "new" }}: ${e.javaClass.simpleName} - ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun getCustomCategories(isAdmin: Boolean = false): Result<List<CustomCategory>> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (authUser == null) {
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            val query = if (isAdmin) {
                db.collection("custom_categories").get().await()
            } else {
                db.collection("custom_categories").whereEqualTo("isActive", true).get().await()
            }
            Result.success(query.toObjects(CustomCategory::class.java))
        } catch (e: Exception) {
            try {
                val query = db.collection("custom_categories").whereEqualTo("isActive", true).get().await()
                Result.success(query.toObjects(CustomCategory::class.java))
            } catch (_: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun deleteCustomCategory(id: String): Result<Unit> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (authUser == null) {
            Log.e("MotorRepository", "deleteCustomCategory failed: Authentication required (currentUser is null)")
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            Log.d("MotorRepository", "deleteCustomCategory: Deleting category id=$id, uid=${authUser.uid} from collection 'custom_categories'")
            db.collection("custom_categories").document(id).delete().await()
            Log.d("MotorRepository", "deleteCustomCategory: Successfully deleted category id=$id")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("MotorRepository", "deleteCustomCategory failed for category id=$id: ${e.javaClass.simpleName} - ${e.message}")
            Result.failure(e)
        }
    }

    // --- Custom Motor Methods ---
    suspend fun saveCustomMotor(motor: CustomMotor): Result<CustomMotor> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (authUser == null) {
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            val id = motor.id.ifEmpty { db.collection("custom_motors").document().id }
            val currentUid = authUser.uid
            val statusToSave = motor.status.ifBlank { "pending" }.trim().lowercase()
            val motorToSave = motor.copy(
                id = id,
                categoryId = motor.categoryId.trim(),
                status = statusToSave,
                createdBy = if (statusToSave == "pending") currentUid else motor.createdBy.ifEmpty { currentUid },
                createdAt = if (motor.createdAt == 0L) System.currentTimeMillis() else motor.createdAt
            )
            db.collection("custom_motors").document(id).set(motorToSave).await()
            Result.success(motorToSave)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getCustomMotors(isAdmin: Boolean = false, currentUserId: String? = null): Result<List<CustomMotor>> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (authUser == null) {
            return Result.failure(Exception("Authentication required"))
        }
        val effectiveUid = currentUserId?.ifBlank { authUser.uid } ?: authUser.uid
        return try {
            if (isAdmin) {
                val query = db.collection("custom_motors").get().await()
                Result.success(query.toObjects(CustomMotor::class.java))
            } else {
                val approvedMotors = try {
                    val approvedSnap = db.collection("custom_motors")
                        .whereIn("status", listOf("approved", "Approved", "APPROVED"))
                        .get().await()
                    approvedSnap.toObjects(CustomMotor::class.java).filter { it.isExplicitlyApproved() }
                } catch (_: Exception) {
                    val fallbackSnap = db.collection("custom_motors")
                        .whereEqualTo("status", "approved")
                        .get().await()
                    fallbackSnap.toObjects(CustomMotor::class.java).filter { it.isExplicitlyApproved() }
                }
                
                val userMotors = if (effectiveUid.isNotEmpty()) {
                    try {
                        val userSnap = db.collection("custom_motors")
                            .whereEqualTo("createdBy", effectiveUid)
                            .get().await()
                        userSnap.toObjects(CustomMotor::class.java)
                    } catch (_: Exception) {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
                Result.success((approvedMotors + userMotors).distinctBy { it.id })
            }
        } catch (e: Exception) {
            try {
                val approvedSnap = db.collection("custom_motors")
                    .whereEqualTo("status", "approved")
                    .get().await()
                val approvedMotors = approvedSnap.toObjects(CustomMotor::class.java).filter { it.isExplicitlyApproved() }
                val userMotors = if (effectiveUid.isNotEmpty()) {
                    try {
                        db.collection("custom_motors")
                            .whereEqualTo("createdBy", effectiveUid)
                            .get().await().toObjects(CustomMotor::class.java)
                    } catch (_: Exception) {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
                Result.success((approvedMotors + userMotors).distinctBy { it.id })
            } catch (_: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun getUserCustomMotors(userId: String): Result<List<CustomMotor>> {
        if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser == null) {
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            val query = db.collection("custom_motors")
                .whereEqualTo("createdBy", userId)
                .get().await()
            Result.success(query.toObjects(CustomMotor::class.java))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getApprovedCustomMotors(categoryId: String? = null): Result<List<CustomMotor>> {
        if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser == null) {
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            var query = db.collection("custom_motors")
                .whereEqualTo("status", "approved")
            if (!categoryId.isNullOrBlank()) {
                query = query.whereEqualTo("categoryId", categoryId)
            }
            val snapshot = query.get().await()
            val list = snapshot.toObjects(CustomMotor::class.java).filter { it.isExplicitlyApproved() }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteCustomMotor(id: String): Result<Unit> {
        return try {
            db.collection("custom_motors").document(id).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateCustomMotorStatus(id: String, status: String, rejectionReason: String = ""): Result<Unit> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        val adminUid = authUser?.uid ?: ""
        val adminName = authUser?.displayName ?: "Admin"
        val updates = mutableMapOf<String, Any>(
            "status" to status,
            "rejectionReason" to (if (status == "rejected") rejectionReason.trim() else ""),
            "reviewedAt" to System.currentTimeMillis(),
            "reviewedBy" to adminUid,
            "reviewedByName" to adminName,
            "adminSeen" to true,
            "seen" to true
        )
        return try {
            db.collection("custom_motors").document(id).update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markMotorAsSeen(type: String, id: String): Result<Unit> {
        return try {
            val collectionName = when (type.lowercase()) {
                "single" -> "single_phase_motors"
                "three" -> "three_phase_motors"
                "custom" -> "custom_motors"
                else -> "single_phase_motors"
            }
            db.collection(collectionName).document(id).update(
                mapOf(
                    "adminSeen" to true,
                    "seen" to true
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Paginated Search & Detail Lookup Methods ---
    data class PaginatedSearchPage(
        val singlePhaseMotors: List<SinglePhaseMotor>,
        val threePhaseMotors: List<ThreePhaseMotor>,
        val nextSingleCursor: DocumentSnapshot?,
        val nextThreeCursor: DocumentSnapshot?,
        val hasMoreSingle: Boolean,
        val hasMoreThree: Boolean
    )

    private suspend fun executePaginatedCollectionQuery(
        collectionName: String,
        isAdmin: Boolean,
        cursor: DocumentSnapshot?,
        pageSize: Long
    ): QuerySnapshot {
        val base = db.collection(collectionName)
        return if (isAdmin) {
            try {
                var q: Query = base.orderBy("createdAt", Query.Direction.DESCENDING)
                if (cursor != null) q = q.startAfter(cursor)
                q.limit(pageSize).get().await()
            } catch (_: Exception) {
                var q: Query = base
                if (cursor != null) q = q.startAfter(cursor)
                q.limit(pageSize).get().await()
            }
        } else {
            // Public Search MUST query ONLY approved records to comply with firestore.rules
            try {
                var q: Query = base
                    .whereIn("status", listOf("approved", "APPROVED", "Approved"))
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                if (cursor != null) q = q.startAfter(cursor)
                q.limit(pageSize).get().await()
            } catch (_: Exception) {
                try {
                    var q: Query = base.whereIn("status", listOf("approved", "APPROVED", "Approved"))
                    if (cursor != null) q = q.startAfter(cursor)
                    q.limit(pageSize).get().await()
                } catch (_: Exception) {
                    var q: Query = base.whereEqualTo("status", "approved")
                    if (cursor != null) q = q.startAfter(cursor)
                    q.limit(pageSize).get().await()
                }
            }
        }
    }

    suspend fun fetchSearchMotorPage(
        isAdmin: Boolean,
        motorType: SearchMotorType = SearchMotorType.ALL,
        fetchSingle: Boolean = motorType != SearchMotorType.THREE_PHASE,
        fetchThree: Boolean = motorType != SearchMotorType.SINGLE_PHASE,
        singleCursor: DocumentSnapshot? = null,
        threeCursor: DocumentSnapshot? = null,
        pageSize: Long = 25L
    ): Result<PaginatedSearchPage> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (authUser == null) {
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            var singleMotors = emptyList<SinglePhaseMotor>()
            var nextSingleCursor = singleCursor
            var hasMoreSingle = false

            if (fetchSingle) {
                val snap = executePaginatedCollectionQuery(
                    collectionName = "single_phase_motors",
                    isAdmin = isAdmin,
                    cursor = singleCursor,
                    pageSize = pageSize
                )
                val parsed = snap.documents.mapNotNull { safeParseSinglePhaseMotor(it) }
                singleMotors = if (isAdmin) parsed else parsed.filter { it.isExplicitlyApproved() }
                nextSingleCursor = snap.documents.lastOrNull() ?: singleCursor
                hasMoreSingle = snap.documents.size.toLong() >= pageSize
            }

            var threeMotors = emptyList<ThreePhaseMotor>()
            var nextThreeCursor = threeCursor
            var hasMoreThree = false

            if (fetchThree) {
                val snap = executePaginatedCollectionQuery(
                    collectionName = "three_phase_motors",
                    isAdmin = isAdmin,
                    cursor = threeCursor,
                    pageSize = pageSize
                )
                val parsed = snap.documents.mapNotNull { safeParseThreePhaseMotor(it) }
                threeMotors = if (isAdmin) parsed else parsed.filter { it.isExplicitlyApproved() }
                nextThreeCursor = snap.documents.lastOrNull() ?: threeCursor
                hasMoreThree = snap.documents.size.toLong() >= pageSize
            }

            Result.success(
                PaginatedSearchPage(
                    singlePhaseMotors = singleMotors,
                    threePhaseMotors = threeMotors,
                    nextSingleCursor = nextSingleCursor,
                    nextThreeCursor = nextThreeCursor,
                    hasMoreSingle = hasMoreSingle,
                    hasMoreThree = hasMoreThree
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getSinglePhaseMotorById(id: String, isAdmin: Boolean): Result<SinglePhaseMotor?> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (authUser == null || id.isBlank()) {
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            val doc = db.collection("single_phase_motors").document(id).get().await()
            val motor = safeParseSinglePhaseMotor(doc)
            if (motor == null) {
                Result.success(null)
            } else if (!isAdmin && !motor.isExplicitlyApproved() && motor.createdBy != authUser.uid) {
                Result.failure(Exception("Access denied"))
            } else {
                Result.success(motor)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getThreePhaseMotorById(id: String, isAdmin: Boolean): Result<ThreePhaseMotor?> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (authUser == null || id.isBlank()) {
            return Result.failure(Exception("Authentication required"))
        }
        return try {
            val doc = db.collection("three_phase_motors").document(id).get().await()
            val motor = safeParseThreePhaseMotor(doc)
            if (motor == null) {
                Result.success(null)
            } else if (!isAdmin && !motor.isExplicitlyApproved() && motor.createdBy != authUser.uid) {
                Result.failure(Exception("Access denied"))
            } else {
                Result.success(motor)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Tolerant Firestore Document Parsing (Handles Numbers/Timestamps/Legacy Field Aliases) ---

    private fun readStringField(doc: DocumentSnapshot, vararg keys: String): String {
        val data = doc.data ?: return ""
        for (key in keys) {
            val value = data[key] ?: continue
            val text = when (value) {
                is String -> value.trim()
                is Long -> value.toString()
                is Int -> value.toString()
                is Double -> java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
                is Float -> java.math.BigDecimal.valueOf(value.toDouble()).stripTrailingZeros().toPlainString()
                is Number -> value.toString()
                else -> value.toString().trim()
            }
            if (text.isNotEmpty()) return text
        }
        return ""
    }

    private fun readLongField(doc: DocumentSnapshot, vararg keys: String): Long {
        val data = doc.data ?: return 0L
        for (key in keys) {
            val value = data[key] ?: continue
            when (value) {
                is Long -> return value
                is Int -> return value.toLong()
                is Number -> return value.toLong()
                is com.google.firebase.Timestamp -> return value.toDate().time
                is java.util.Date -> return value.time
                is String -> value.toLongOrNull()?.let { return it }
            }
        }
        return 0L
    }

    private fun readBoolField(doc: DocumentSnapshot, vararg keys: String): Boolean {
        val data = doc.data ?: return false
        for (key in keys) {
            val value = data[key] ?: continue
            when (value) {
                is Boolean -> return value
                is String -> return value.equals("true", ignoreCase = true)
            }
        }
        return false
    }

    private fun readStringListField(doc: DocumentSnapshot, key: String): List<String> {
        val raw = doc.data?.get(key) as? List<*> ?: return emptyList()
        return raw.mapNotNull { item -> item?.toString()?.trim()?.takeIf { it.isNotEmpty() } }
    }

    private fun safeParseSinglePhaseMotor(doc: DocumentSnapshot): SinglePhaseMotor? {
        if (!doc.exists()) return null
        return runCatching {
            val parsedId = readStringField(doc, "id").ifBlank { doc.id }
            val resolvedCompany = readStringField(doc, "companyName", "name", "motorName")
            val resolvedPhotoUrls = readStringListField(doc, "photoUrls")
            val resolvedPhotoUrl = readStringField(doc, "photoUrl").ifBlank { resolvedPhotoUrls.firstOrNull() ?: "" }
            SinglePhaseMotor(
                id = parsedId,
                photoUrl = resolvedPhotoUrl,
                photoUrls = resolvedPhotoUrls,
                category = readStringField(doc, "category"),
                companyName = resolvedCompany,
                hp = readStringField(doc, "hp"),
                capacitor = readStringField(doc, "capacitor"),
                rpm = readStringField(doc, "rpm"),
                amps = readStringField(doc, "amps"),
                coilSize = readStringField(doc, "coilSize"),
                connection = readStringField(doc, "connection"),
                runningPitch = readStringField(doc, "runningPitch", "pitch"),
                runningTurn = readStringField(doc, "runningTurn", "turn"),
                runningSwg = readStringField(doc, "runningSwg", "swg", "wireSize"),
                runningWeight = readStringField(doc, "runningWeight", "weight"),
                startingPitch = readStringField(doc, "startingPitch"),
                startingTurn = readStringField(doc, "startingTurn"),
                startingSwg = readStringField(doc, "startingSwg"),
                startingWeight = readStringField(doc, "startingWeight"),
                createdAt = readLongField(doc, "createdAt"),
                createdBy = readStringField(doc, "createdBy"),
                createdByName = readStringField(doc, "createdByName"),
                status = readStringField(doc, "status"),
                adminSeen = readBoolField(doc, "adminSeen"),
                seen = readBoolField(doc, "seen"),
                rejectionReason = readStringField(doc, "rejectionReason"),
                reviewedAt = readLongField(doc, "reviewedAt"),
                reviewedBy = readStringField(doc, "reviewedBy"),
                reviewedByName = readStringField(doc, "reviewedByName"),
                normalizedCompanyName = readStringField(doc, "normalizedCompanyName"),
                companySearchTokens = readStringListField(doc, "companySearchTokens"),
                duplicateWarningBypassed = readBoolField(doc, "duplicateWarningBypassed"),
                duplicateMatchedIds = readStringListField(doc, "duplicateMatchedIds"),
                duplicateBypassLevel = readStringField(doc, "duplicateBypassLevel"),
                duplicateBypassedAt = readLongField(doc, "duplicateBypassedAt")
            )
        }.onFailure { err ->
            Log.w("MotorRepository", "Skipped unparseable single_phase_motors doc ${doc.id}: ${err.message}")
        }.getOrNull()
    }

    private fun safeParseThreePhaseMotor(doc: DocumentSnapshot): ThreePhaseMotor? {
        if (!doc.exists()) return null
        return runCatching {
            val parsedId = readStringField(doc, "id").ifBlank { doc.id }
            val resolvedName = readStringField(doc, "name", "companyName", "motorName")
            val resolvedPhotoUrls = readStringListField(doc, "photoUrls")
            val resolvedPhotoUrl = readStringField(doc, "photoUrl").ifBlank { resolvedPhotoUrls.firstOrNull() ?: "" }
            ThreePhaseMotor(
                id = parsedId,
                photoUrl = resolvedPhotoUrl,
                photoUrls = resolvedPhotoUrls,
                category = readStringField(doc, "category"),
                name = resolvedName,
                slot = readStringField(doc, "slot"),
                hp = readStringField(doc, "hp"),
                rpm = readStringField(doc, "rpm"),
                amps = readStringField(doc, "amps"),
                coilSize = readStringField(doc, "coilSize"),
                connection = readStringField(doc, "connection"),
                pitch = readStringField(doc, "pitch", "runningPitch"),
                turn = readStringField(doc, "turn", "runningTurn"),
                swg = readStringField(doc, "swg", "wireSize", "runningSwg"),
                weight = readStringField(doc, "weight", "runningWeight"),
                createdAt = readLongField(doc, "createdAt"),
                createdBy = readStringField(doc, "createdBy"),
                createdByName = readStringField(doc, "createdByName"),
                status = readStringField(doc, "status"),
                adminSeen = readBoolField(doc, "adminSeen"),
                seen = readBoolField(doc, "seen"),
                rejectionReason = readStringField(doc, "rejectionReason"),
                reviewedAt = readLongField(doc, "reviewedAt"),
                reviewedBy = readStringField(doc, "reviewedBy"),
                reviewedByName = readStringField(doc, "reviewedByName"),
                normalizedCompanyName = readStringField(doc, "normalizedCompanyName"),
                companySearchTokens = readStringListField(doc, "companySearchTokens"),
                duplicateWarningBypassed = readBoolField(doc, "duplicateWarningBypassed"),
                duplicateMatchedIds = readStringListField(doc, "duplicateMatchedIds"),
                duplicateBypassLevel = readStringField(doc, "duplicateBypassLevel"),
                duplicateBypassedAt = readLongField(doc, "duplicateBypassedAt")
            )
        }.onFailure { err ->
            Log.w("MotorRepository", "Skipped unparseable three_phase_motors doc ${doc.id}: ${err.message}")
        }.getOrNull()
    }

    // --- Smart Duplicate Detection Queries (Rule-Compliant, Paginated & Legacy-Compatible) ---

    private suspend fun queryNormalizedMatches(
        collectionName: String,
        rawCompany: String,
        isAdmin: Boolean,
        effectiveUid: String
    ): List<DocumentSnapshot> {
        val base = db.collection(collectionName)
        val trimmedRaw = rawCompany.trim()
        val norm = MotorDuplicateDetector.normalizeCompanyName(trimmedRaw)
        val tokens = MotorDuplicateDetector.buildCompanySearchTokens(trimmedRaw)
        if (norm.isEmpty()) return emptyList()

        val docs = mutableListOf<DocumentSnapshot>()
        if (isAdmin) {
            runCatching {
                docs += base.whereEqualTo("normalizedCompanyName", norm).limit(100).get().await().documents
            }
            if (tokens.isNotEmpty()) {
                runCatching {
                    docs += base.whereArrayContainsAny("companySearchTokens", tokens.take(10)).limit(150).get().await().documents
                }
            }
            if (trimmedRaw.isNotEmpty()) {
                runCatching {
                    val primaryField = if (collectionName == "single_phase_motors") "companyName" else "name"
                    docs += base.whereEqualTo(primaryField, trimmedRaw).limit(100).get().await().documents
                }
            }
        } else {
            runCatching {
                docs += base.whereEqualTo("status", "approved")
                    .whereEqualTo("normalizedCompanyName", norm)
                    .limit(100)
                    .get()
                    .await()
                    .documents
            }
            if (effectiveUid.isNotEmpty()) {
                runCatching {
                    docs += base.whereEqualTo("createdBy", effectiveUid)
                        .limit(150)
                        .get()
                        .await()
                        .documents
                }
            }
        }
        return docs.distinctBy { it.id }
    }

    private suspend fun queryPaginatedByEquality(
        base: com.google.firebase.firestore.CollectionReference,
        field: String,
        value: String,
        pageSize: Long,
        maxPages: Int
    ): List<DocumentSnapshot> {
        val collected = mutableListOf<DocumentSnapshot>()
        var cursor: DocumentSnapshot? = null
        for (page in 0 until maxPages) {
            var q: Query = base.whereEqualTo(field, value).limit(pageSize)
            if (cursor != null) q = q.startAfter(cursor)
            val snap = q.get().await()
            collected += snap.documents
            if (snap.documents.size.toLong() < pageSize) break
            cursor = snap.documents.lastOrNull() ?: break
        }
        return collected
    }

    private suspend fun queryPaginatedPermittedDocs(
        collectionName: String,
        isAdmin: Boolean,
        effectiveUid: String,
        pageSize: Long = 300L,
        maxPages: Int = 30
    ): List<DocumentSnapshot> {
        val base = db.collection(collectionName)
        val collected = mutableListOf<DocumentSnapshot>()

        if (isAdmin) {
            var cursor: DocumentSnapshot? = null
            for (page in 0 until maxPages) {
                var q: Query = base.limit(pageSize)
                if (cursor != null) q = q.startAfter(cursor)
                val snap = q.get().await()
                collected += snap.documents
                if (snap.documents.size.toLong() < pageSize) break
                cursor = snap.documents.lastOrNull() ?: break
            }
        } else {
            // Public users strictly query ONLY approved records (1:1 rule-compliant) + their own submissions
            var approvedLoaded = false
            var primaryError: Exception? = null

            try {
                collected += queryPaginatedByEquality(base, "status", "approved", pageSize, maxPages)
                approvedLoaded = true
            } catch (e: Exception) {
                primaryError = e
            }

            // Include legacy capitalized approved records safely without failing the primary query
            runCatching {
                collected += queryPaginatedByEquality(base, "status", "Approved", pageSize, maxPages)
                approvedLoaded = true
            }
            runCatching {
                collected += queryPaginatedByEquality(base, "status", "APPROVED", pageSize, maxPages)
                approvedLoaded = true
            }

            var ownLoaded = false
            if (effectiveUid.isNotEmpty()) {
                try {
                    collected += queryPaginatedByEquality(base, "createdBy", effectiveUid, pageSize, maxPages)
                    ownLoaded = true
                } catch (e: Exception) {
                    if (primaryError == null) primaryError = e
                }
            }

            if (!approvedLoaded && !ownLoaded) {
                throw (primaryError ?: Exception("Unable to query motor records for duplicate verification."))
            }
        }

        return collected.distinctBy { it.id }
    }

    suspend fun findDuplicateCandidateSinglePhaseMotors(
        isAdmin: Boolean,
        currentUserId: String?,
        companyName: String
    ): Result<List<SinglePhaseMotor>> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
            ?: return Result.failure(Exception("Authentication required to check duplicates."))
        val effectiveUid = currentUserId?.ifBlank { authUser.uid } ?: authUser.uid
        return try {
            val indexedDocs = queryNormalizedMatches("single_phase_motors", companyName, isAdmin, effectiveUid)
            val permittedDocs = queryPaginatedPermittedDocs(
                collectionName = "single_phase_motors",
                isAdmin = isAdmin,
                effectiveUid = effectiveUid
            )
            val allDocs = (indexedDocs + permittedDocs).distinctBy { it.id }
            val motors = allDocs.mapNotNull { doc ->
                safeParseSinglePhaseMotor(doc)
            }.filter { motor ->
                isAdmin || motor.isExplicitlyApproved() || motor.createdBy == effectiveUid
            }
            Result.success(motors)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun findDuplicateCandidateThreePhaseMotors(
        isAdmin: Boolean,
        currentUserId: String?,
        motorName: String
    ): Result<List<ThreePhaseMotor>> {
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
            ?: return Result.failure(Exception("Authentication required to check duplicates."))
        val effectiveUid = currentUserId?.ifBlank { authUser.uid } ?: authUser.uid
        return try {
            val indexedDocs = queryNormalizedMatches("three_phase_motors", motorName, isAdmin, effectiveUid)
            val permittedDocs = queryPaginatedPermittedDocs(
                collectionName = "three_phase_motors",
                isAdmin = isAdmin,
                effectiveUid = effectiveUid
            )
            val allDocs = (indexedDocs + permittedDocs).distinctBy { it.id }
            val motors = allDocs.mapNotNull { doc ->
                safeParseThreePhaseMotor(doc)
            }.filter { motor ->
                isAdmin || motor.isExplicitlyApproved() || motor.createdBy == effectiveUid
            }
            Result.success(motors)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
