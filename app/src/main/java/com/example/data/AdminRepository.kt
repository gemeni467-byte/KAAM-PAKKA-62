package com.example.data

import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.example.model.AdminJobRecord
import com.example.model.AdminSecurityRules
import com.example.model.AuditLogEntry
import com.example.model.ComplaintRecord
import com.example.model.KaamConstants
import com.example.model.RawUserAccount
import com.example.model.StaffAdminAccount
import com.example.model.StaffAdminPermissions
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.resume

class AdminRepository(private val db: FirebaseFirestore) {

  private val adminSecurityDoc = db.collection("appSettings").document("adminSecurity")
  private val adminUsersRef = db.collection("adminUsers")
  private val auditLogsRef = db.collection("auditLogs")
  private val usersRef = db.collection("users")
  private val workersRef = db.collection("workers")
  private val contractorsRef = db.collection("contractors")
  private val jobsRef = db.collection("jobs")
  private val liveRequestsRef = db.collection("live_requests")
  private val complaintsRef = db.collection("complaints")

  private fun deviceAgentString(): String =
    "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) • ${Build.MANUFACTURER} ${Build.MODEL} • v${BuildConfig.VERSION_NAME}"

  /**
   * Initializes `appSettings/adminSecurity` without throwing `client is offline` on cold boot.
   * Waits cleanly via snapshot listener until server state arrives, then seeds defaults if absent.
   */
  suspend fun ensureAdminSecurityInitialized(): Result<Unit> = runCatchingSafe {
    val serverSnap =
      try {
        adminSecurityDoc.get(Source.SERVER).await()
      } catch (e: FirebaseFirestoreException) {
        if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
          Log.w("AdminRepo", "Firestore client offline during startup; deferring adminSecurity check.")
          awaitServerSnapshotOrNull()
        } else {
          throw e
        }
      }

    if (serverSnap != null && !serverSnap.exists()) {
      adminSecurityDoc
        .set(
          mapOf(
            "ownerPassword" to AdminSecurityRules.DEFAULT_OWNER_PASSWORD,
            "ownerPhone" to AdminSecurityRules.DEFAULT_OWNER_PHONE,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
          SetOptions.merge(),
        )
        .await()
    }
  }

  private suspend fun awaitServerSnapshotOrNull(): DocumentSnapshot? =
    suspendCancellableCoroutine { cont ->
      var reg: ListenerRegistration? = null
      reg =
        adminSecurityDoc.addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
          if (err != null) {
            Log.w("AdminRepo", "Deferred adminSecurity listener notice: ${err.code} ${err.message}")
            reg?.remove()
            if (cont.isActive) cont.resume(null)
            return@addSnapshotListener
          }
          if (snap != null && !snap.metadata.isFromCache) {
            reg?.remove()
            if (cont.isActive) cont.resume(snap)
          }
        }
      cont.invokeOnCancellation { reg?.remove() }
    }

  fun observeOwnerSecurity(): Flow<Pair<String, String>> = callbackFlow {
    val reg =
      adminSecurityDoc.addSnapshotListener { snap, err ->
        if (err != null) {
          Log.w("AdminRepo", "observeOwnerSecurity notice: ${err.code} ${err.message}")
          return@addSnapshotListener
        }
        if (snap != null && snap.exists()) {
          val pass =
            snap.getString("ownerPassword").orEmpty().ifBlank {
              AdminSecurityRules.DEFAULT_OWNER_PASSWORD
            }
          val phone =
            snap.getString("ownerPhone").orEmpty().ifBlank {
              AdminSecurityRules.DEFAULT_OWNER_PHONE
            }
          trySend(pass to phone)
        }
      }
    awaitClose { reg.remove() }
  }

  suspend fun tryFetchRemoteOwnerSecurity(): Pair<String, String>? {
    return try {
      val snap = adminSecurityDoc.get(Source.SERVER).await()
      if (!snap.exists()) {
        // Seed default document asynchronously without blocking if connection drops mid-write
        adminSecurityDoc.set(
          mapOf(
            "ownerPassword" to AdminSecurityRules.DEFAULT_OWNER_PASSWORD,
            "ownerPhone" to AdminSecurityRules.DEFAULT_OWNER_PHONE,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
          SetOptions.merge(),
        )
        AdminSecurityRules.DEFAULT_OWNER_PASSWORD to AdminSecurityRules.DEFAULT_OWNER_PHONE
      } else {
        val pass =
          snap.getString("ownerPassword").orEmpty().ifBlank {
            AdminSecurityRules.DEFAULT_OWNER_PASSWORD
          }
        val phone =
          snap.getString("ownerPhone").orEmpty().ifBlank {
            AdminSecurityRules.DEFAULT_OWNER_PHONE
          }
        pass to phone
      }
    } catch (e: Exception) {
      Log.w("AdminRepo", "Remote ownerSecurity check skipped (${e.message}); using local store.")
      null
    }
  }

  fun syncOwnerPasswordToFirestore(newPassword: String, ownerPhone: String) {
    val cleanNew = newPassword.trim()
    val cleanPhone = ownerPhone.trim().ifBlank { AdminSecurityRules.DEFAULT_OWNER_PHONE }
    if (cleanNew.length < 6) return
    adminSecurityDoc
      .set(
        mapOf(
          "ownerPassword" to cleanNew,
          "ownerPhone" to cleanPhone,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
        SetOptions.merge(),
      )
      .addOnFailureListener { err ->
        Log.w("AdminRepo", "Background owner password sync queued/deferred: ${err.message}")
      }
  }

  suspend fun verifyStaffAdminLogin(
    phone: String,
    staffPin: String,
  ): Result<StaffAdminAccount?> = runCatchingSafe {
    val cleanPhone = phone.filter { it.isDigit() }.takeLast(10)
    val cleanPin = staffPin.filter { it.isDigit() }
    require(cleanPhone.length == 10) { "Enter a valid 10-digit staff mobile number." }
    require(cleanPin.length in 4..6) { "Enter 4 to 6 digit Staff PIN." }

    val querySnap =
      try {
        adminUsersRef.whereEqualTo("phone", cleanPhone).limit(1).get(Source.SERVER).await()
      } catch (serverErr: Exception) {
        try {
          adminUsersRef.whereEqualTo("phone", cleanPhone).limit(1).get(Source.CACHE).await()
        } catch (_: Exception) {
          throw serverErr
        }
      }
    val doc =
      querySnap.documents.firstOrNull()
        ?: try {
          adminUsersRef.document("staff_$cleanPhone").get().await().takeIf { it.exists() }
        } catch (_: Exception) {
          adminUsersRef.document("staff_$cleanPhone").get(Source.CACHE).await().takeIf { it.exists() }
        }
        ?: return@runCatchingSafe null

    val staff = parseStaffAdmin(doc) ?: return@runCatchingSafe null
    if (!staff.isActive) {
      throw IllegalStateException("This Staff Admin account is inactive. Contact the Owner.")
    }
    if (staff.staffPin != cleanPin) {
      return@runCatchingSafe null
    }
    staff
  }

  suspend fun logAuditAction(
    action: String,
    actor: String,
    target: String,
  ) {
    runCatching {
      auditLogsRef
        .add(
          mapOf(
            "timestamp" to FieldValue.serverTimestamp(),
            "action" to action,
            "actor" to actor,
            "target" to target,
            "deviceInfo" to deviceAgentString(),
          )
        )
        .await()
    }.onFailure { err ->
      Log.w("AdminRepo", "Audit log write skipped: ${err.message}")
    }
  }

  fun observeRawUsers(): Flow<List<RawUserAccount>> = callbackFlow {
    val reg =
      usersRef.addSnapshotListener { snap, err ->
        if (err != null) {
          Log.e("AdminRepo", "observeRawUsers error", err)
          trySend(emptyList())
          return@addSnapshotListener
        }
        val list = snap?.documents?.mapNotNull { parseRawUser(it) } ?: emptyList()
        trySend(list)
      }
    awaitClose { reg.remove() }
  }

  fun observeStaffAdmins(): Flow<List<StaffAdminAccount>> = callbackFlow {
    val reg =
      adminUsersRef.addSnapshotListener { snap, err ->
        if (err != null) {
          Log.e("AdminRepo", "observeStaffAdmins error", err)
          trySend(emptyList())
          return@addSnapshotListener
        }
        val list =
          snap?.documents
            ?.mapNotNull { parseStaffAdmin(it) }
            ?.sortedByDescending { it.createdAtMs }
            ?: emptyList()
        trySend(list)
      }
    awaitClose { reg.remove() }
  }

  fun observeJobsCollection(): Flow<List<AdminJobRecord>> = callbackFlow {
    val reg =
      jobsRef.addSnapshotListener { snap, err ->
        if (err != null) {
          Log.e("AdminRepo", "observeJobs error", err)
          trySend(emptyList())
          return@addSnapshotListener
        }
        val list =
          snap?.documents
            ?.mapNotNull { parseJobDoc(it, "jobs") }
            ?.sortedByDescending { it.createdAtMs }
            ?: emptyList()
        trySend(list)
      }
    awaitClose { reg.remove() }
  }

  fun observeComplaints(): Flow<List<ComplaintRecord>> = callbackFlow {
    val reg =
      complaintsRef.addSnapshotListener { snap, err ->
        if (err != null) {
          Log.e("AdminRepo", "observeComplaints error", err)
          trySend(emptyList())
          return@addSnapshotListener
        }
        val list =
          snap?.documents
            ?.mapNotNull { parseComplaint(it) }
            ?.sortedByDescending { it.createdAtMs }
            ?: emptyList()
        trySend(list)
      }
    awaitClose { reg.remove() }
  }

  fun observeAuditLogs(): Flow<List<AuditLogEntry>> = callbackFlow {
    val reg =
      auditLogsRef
        .orderBy("timestamp", Query.Direction.DESCENDING)
        .limit(100)
        .addSnapshotListener { snap, err ->
          if (err != null) {
            Log.e("AdminRepo", "observeAuditLogs error", err)
            auditLogsRef.limit(100).get().addOnSuccessListener { fallback ->
              val items =
                fallback.documents
                  .mapNotNull { parseAuditLog(it) }
                  .sortedByDescending { it.timestampMs }
              trySend(items)
            }
            return@addSnapshotListener
          }
          val list =
            snap?.documents
              ?.mapNotNull { parseAuditLog(it) }
              ?.sortedByDescending { it.timestampMs }
              ?: emptyList()
          trySend(list)
        }
    awaitClose { reg.remove() }
  }

  suspend fun setUserVerified(
    userDocId: String?,
    workerDocId: String?,
    contractorDocId: String?,
    phone: String,
    isVerified: Boolean,
  ): Result<Unit> = runCatchingSafe {
    val updates = mapOf("isVerified" to isVerified, "updatedAt" to FieldValue.serverTimestamp())
    val cleanPhone = phone.filter { it.isDigit() }.takeLast(10)

    if (!userDocId.isNullOrBlank()) {
      usersRef.document(userDocId).set(updates, SetOptions.merge()).await()
    } else if (cleanPhone.length == 10) {
      val matchingUsers = usersRef.whereEqualTo("phone", cleanPhone).get().await()
      matchingUsers.documents.forEach { it.reference.set(updates, SetOptions.merge()).await() }
    }

    if (!workerDocId.isNullOrBlank()) {
      workersRef.document(workerDocId).set(updates, SetOptions.merge()).await()
    }
    if (!contractorDocId.isNullOrBlank()) {
      contractorsRef.document(contractorDocId).set(updates, SetOptions.merge()).await()
    }
    if (cleanPhone.length == 10) {
      workersRef.whereEqualTo("phone", cleanPhone).get().await().documents.forEach {
        it.reference.set(updates, SetOptions.merge()).await()
      }
      contractorsRef.whereEqualTo("phone", cleanPhone).get().await().documents.forEach {
        it.reference.set(updates, SetOptions.merge()).await()
      }
    }
  }

  suspend fun setUserBlocked(
    userDocId: String?,
    workerDocId: String?,
    contractorDocId: String?,
    phone: String,
    fullName: String,
    isBlocked: Boolean,
  ): Result<Unit> = runCatchingSafe {
    val updates = mapOf("isBlocked" to isBlocked, "updatedAt" to FieldValue.serverTimestamp())
    val cleanPhone = phone.filter { it.isDigit() }.takeLast(10)

    if (!userDocId.isNullOrBlank()) {
      usersRef.document(userDocId).set(updates, SetOptions.merge()).await()
    } else if (cleanPhone.length == 10) {
      val matchingUsers = usersRef.whereEqualTo("phone", cleanPhone).get().await()
      if (matchingUsers.isEmpty) {
        usersRef
          .document("phone_$cleanPhone")
          .set(
            mapOf(
              "uid" to "phone_$cleanPhone",
              "fullName" to fullName.ifBlank { "Kaam Connect User" },
              "phone" to cleanPhone,
              "isBlocked" to isBlocked,
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge(),
          )
          .await()
      } else {
        matchingUsers.documents.forEach { it.reference.set(updates, SetOptions.merge()).await() }
      }
    }

    if (!workerDocId.isNullOrBlank()) {
      workersRef.document(workerDocId).set(updates, SetOptions.merge()).await()
    }
    if (!contractorDocId.isNullOrBlank()) {
      contractorsRef.document(contractorDocId).set(updates, SetOptions.merge()).await()
    }
    if (cleanPhone.length == 10) {
      workersRef.whereEqualTo("phone", cleanPhone).get().await().documents.forEach {
        it.reference.set(updates, SetOptions.merge()).await()
      }
      contractorsRef.whereEqualTo("phone", cleanPhone).get().await().documents.forEach {
        it.reference.set(updates, SetOptions.merge()).await()
      }
    }
  }

  suspend fun saveStaffAdmin(
    name: String,
    phone: String,
    staffPin: String,
    isActive: Boolean,
    permissions: StaffAdminPermissions,
  ): Result<Unit> = runCatchingSafe {
    val cleanName = name.trim()
    val cleanPhone = phone.filter { it.isDigit() }.takeLast(10)
    val cleanPin = staffPin.filter { it.isDigit() }
    require(cleanName.length >= 2) { "Enter staff admin full name." }
    require(cleanPhone.length == 10) { "Enter a valid 10-digit mobile number." }
    require(cleanPin.length in 4..6) { "Enter a 4 to 6 digit Staff PIN." }

    val docId = "staff_$cleanPhone"
    val payload =
      mapOf(
        "name" to cleanName,
        "phone" to cleanPhone,
        "staffPin" to cleanPin,
        "isActive" to isActive,
        "canVerifyUsers" to permissions.canVerifyUsers,
        "canViewPins" to permissions.canViewPins,
        "canBlockUsers" to permissions.canBlockUsers,
        "canDeleteJobs" to permissions.canDeleteJobs,
        "canManageComplaints" to permissions.canManageComplaints,
        "updatedAt" to FieldValue.serverTimestamp(),
        "createdAt" to FieldValue.serverTimestamp(),
      )
    adminUsersRef.document(docId).set(payload, SetOptions.merge()).await()
  }

  suspend fun toggleStaffAdminActive(staffId: String, isActive: Boolean): Result<Unit> =
    runCatchingSafe {
      require(staffId.isNotBlank()) { "Staff admin not found." }
      adminUsersRef
        .document(staffId)
        .update(mapOf("isActive" to isActive, "updatedAt" to FieldValue.serverTimestamp()))
        .await()
    }

  suspend fun deleteStaffAdmin(staffId: String): Result<Unit> = runCatchingSafe {
    require(staffId.isNotBlank()) { "Staff admin not found." }
    adminUsersRef.document(staffId).delete().await()
  }

  suspend fun deleteJob(jobId: String, sourceCollection: String): Result<Unit> = runCatchingSafe {
    require(jobId.isNotBlank()) { "Invalid job ID." }
    val targetCollection = if (sourceCollection == "live_requests") liveRequestsRef else jobsRef
    targetCollection.document(jobId).delete().await()
  }

  suspend fun toggleComplaintStatus(complaintId: String, newStatus: String): Result<Unit> =
    runCatchingSafe {
      require(complaintId.isNotBlank()) { "Invalid complaint ID." }
      complaintsRef
        .document(complaintId)
        .update(
          mapOf(
            "status" to newStatus,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
    }

  private fun parseRawUser(doc: DocumentSnapshot): RawUserAccount? {
    val fullName = doc.getString("fullName").orEmpty().trim()
    val phone = doc.getString("phone").orEmpty().filter { it.isDigit() }.takeLast(10)
    val email = doc.getString("email").orEmpty().trim()
    if (fullName.isBlank() && phone.isBlank() && email.isBlank()) return null

    return RawUserAccount(
      docId = doc.id,
      uid = doc.getString("uid").orEmpty().ifBlank { doc.id },
      fullName = fullName.ifBlank { "Kaam Connect User" },
      phone = phone,
      email = email,
      pin = doc.getString("pin").orEmpty(),
      authMethod = doc.getString("authMethod").orEmpty(),
      preferredState = doc.getString("preferredState").orEmpty().ifBlank { KaamConstants.DEFAULT_STATE },
      preferredCity = doc.getString("preferredCity").orEmpty().ifBlank { KaamConstants.DEFAULT_CITY },
      isVerified = doc.getBoolean("isVerified") ?: false,
      isBlocked = doc.getBoolean("isBlocked") ?: false,
      createdAtMs = extractTimestampMillis(doc, "createdAt"),
    )
  }

  private fun parseStaffAdmin(doc: DocumentSnapshot): StaffAdminAccount? {
    val name = doc.getString("name").orEmpty().trim()
    val phone = doc.getString("phone").orEmpty().filter { it.isDigit() }.takeLast(10)
    val pin = doc.getString("staffPin").orEmpty()
    if (phone.isBlank() || pin.isBlank()) return null

    @Suppress("UNCHECKED_CAST")
    val nestedPerms = doc.get("permissions") as? Map<String, Any?>
    fun readPerm(key: String): Boolean =
      doc.getBoolean(key) ?: (nestedPerms?.get(key) as? Boolean ?: false)

    return StaffAdminAccount(
      id = doc.id,
      name = name.ifBlank { "Staff Admin" },
      phone = phone,
      staffPin = pin,
      isActive = doc.getBoolean("isActive") ?: true,
      permissions =
        StaffAdminPermissions(
          canVerifyUsers = readPerm("canVerifyUsers"),
          canViewPins = readPerm("canViewPins"),
          canBlockUsers = readPerm("canBlockUsers"),
          canDeleteJobs = readPerm("canDeleteJobs"),
          canManageComplaints = readPerm("canManageComplaints"),
        ),
      createdAtMs = extractTimestampMillis(doc, "createdAt"),
    )
  }

  private fun parseJobDoc(doc: DocumentSnapshot, sourceCollection: String): AdminJobRecord? {
    val skill = doc.getString("skill").orEmpty().trim()
    val title = doc.getString("title").orEmpty().trim().ifBlank { skill }
    val contractorName =
      doc.getString("contractorName").orEmpty().ifBlank { doc.getString("companyName").orEmpty() }
    val contractorPhone =
      doc.getString("contractorPhone").orEmpty().ifBlank { doc.getString("phone").orEmpty() }
    if (title.isBlank() && contractorName.isBlank() && contractorPhone.isBlank()) return null

    return AdminJobRecord(
      id = doc.id,
      title = title.ifBlank { "Site Work Requirement" },
      skill = skill.ifBlank { title },
      contractorName = contractorName.ifBlank { "Contractor" },
      contractorPhone = contractorPhone,
      city = doc.getString("city").orEmpty(),
      state = doc.getString("state").orEmpty(),
      dailyWage = ((doc.get("dailyWage") ?: doc.get("wage")) as? Number)?.toInt() ?: 0,
      requiredCount = ((doc.get("requiredCount") ?: doc.get("workersNeeded")) as? Number)?.toInt() ?: 1,
      confirmedCount = (doc.get("confirmedCount") as? Number)?.toInt() ?: 0,
      status = doc.getString("status").orEmpty().ifBlank { "active" },
      sourceCollection = sourceCollection,
      createdAtMs = extractTimestampMillis(doc, "createdAt"),
    )
  }

  private fun parseComplaint(doc: DocumentSnapshot): ComplaintRecord? {
    val reason = doc.getString("reason").orEmpty().trim()
    val target = doc.getString("targetInfo").orEmpty().trim()
    val reporterName = doc.getString("reporterName").orEmpty().trim()
    val reporterPhone = doc.getString("reporterPhone").orEmpty().trim()
    if (reason.isBlank() && target.isBlank() && reporterPhone.isBlank()) return null

    return ComplaintRecord(
      id = doc.id,
      reporterName = reporterName.ifBlank { "User" },
      reporterPhone = reporterPhone,
      targetInfo = target,
      reason = reason.ifBlank { "Reported issue" },
      status = doc.getString("status").orEmpty().ifBlank { "Pending" },
      requestId = doc.getString("requestId").orEmpty(),
      createdAtMs = extractTimestampMillis(doc, "createdAt"),
    )
  }

  private fun parseAuditLog(doc: DocumentSnapshot): AuditLogEntry? {
    val action = doc.getString("action").orEmpty().trim()
    if (action.isBlank()) return null
    return AuditLogEntry(
      id = doc.id,
      action = action,
      actor = doc.getString("actor").orEmpty(),
      target = doc.getString("target").orEmpty(),
      deviceInfo = doc.getString("deviceInfo").orEmpty(),
      timestampMs = extractTimestampMillis(doc, "timestamp"),
    )
  }

  private fun extractTimestampMillis(doc: DocumentSnapshot, field: String): Long {
    val ts = doc.getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    if (ts != null) return ts.toDate().time
    val numeric = (doc.get(field) as? Number)?.toLong()
    return numeric ?: System.currentTimeMillis()
  }

  private inline fun <T> runCatchingSafe(block: () -> T): Result<T> {
    return try {
      Result.success(block())
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      if (t is FirebaseFirestoreException && t.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
        Log.w("AdminRepo", "Firestore client offline: ${t.message}")
      } else {
        Log.e("AdminRepo", "Firestore admin operation failed", t)
      }
      Result.failure(t)
    }
  }
}
