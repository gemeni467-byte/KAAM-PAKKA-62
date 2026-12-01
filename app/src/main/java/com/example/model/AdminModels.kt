package com.example.model

enum class AdminRole {
  SUPER_OWNER,
  STAFF_ADMIN,
}

enum class AdminLoginTab {
  OWNER,
  STAFF,
}

enum class AdminDashboardTab {
  OVERVIEW,
  ALL_USERS,
  JOBS_AND_COMPLAINTS,
  SECURITY_SETTINGS,
}

enum class AdminUsersFilter {
  ALL,
  WORKERS,
  CONTRACTORS,
  BLOCKED,
}

data class StaffAdminPermissions(
  val canVerifyUsers: Boolean = false,
  val canViewPins: Boolean = false,
  val canBlockUsers: Boolean = false,
  val canDeleteJobs: Boolean = false,
  val canManageComplaints: Boolean = false,
) {
  companion object {
    val FULL_OWNER =
      StaffAdminPermissions(
        canVerifyUsers = true,
        canViewPins = true,
        canBlockUsers = true,
        canDeleteJobs = true,
        canManageComplaints = true,
      )
  }
}

data class StaffAdminAccount(
  val id: String = "",
  val name: String = "",
  val phone: String = "",
  val staffPin: String = "",
  val isActive: Boolean = true,
  val permissions: StaffAdminPermissions = StaffAdminPermissions(),
  val createdAtMs: Long = 0L,
)

data class AdminSession(
  val isUnlocked: Boolean = false,
  val role: AdminRole = AdminRole.STAFF_ADMIN,
  val actorName: String = "",
  val actorPhone: String = "",
  val permissions: StaffAdminPermissions = StaffAdminPermissions(),
) {
  val isSuperOwner: Boolean
    get() = isUnlocked && role == AdminRole.SUPER_OWNER

  val actorLabel: String
    get() =
      when {
        role == AdminRole.SUPER_OWNER -> "SUPER OWNER ($actorPhone)"
        actorPhone.isNotBlank() -> "$actorName ($actorPhone)"
        else -> actorName
      }
}

data class RawUserAccount(
  val docId: String = "",
  val uid: String = "",
  val fullName: String = "",
  val phone: String = "",
  val email: String = "",
  val pin: String = "",
  val authMethod: String = "",
  val preferredState: String = "",
  val preferredCity: String = "",
  val isVerified: Boolean = false,
  val isBlocked: Boolean = false,
  val createdAtMs: Long = 0L,
)

data class AdminUserRecord(
  val keyId: String = "",
  val userDocId: String? = null,
  val workerDocId: String? = null,
  val contractorDocId: String? = null,
  val fullName: String = "",
  val phone: String = "",
  val email: String = "",
  val pin: String = "",
  val roleSummary: String = "",
  val city: String = "",
  val state: String = "",
  val skillsSummary: String = "",
  val isWorker: Boolean = false,
  val isContractor: Boolean = false,
  val isVerified: Boolean = false,
  val isBlocked: Boolean = false,
  val isOnline: Boolean = false,
  val createdAtMs: Long = 0L,
)

data class AdminJobRecord(
  val id: String = "",
  val title: String = "",
  val skill: String = "",
  val contractorName: String = "",
  val contractorPhone: String = "",
  val city: String = "",
  val state: String = "",
  val dailyWage: Int = 0,
  val requiredCount: Int = 1,
  val confirmedCount: Int = 0,
  val status: String = "active",
  val sourceCollection: String = "jobs",
  val createdAtMs: Long = 0L,
)

data class ComplaintRecord(
  val id: String = "",
  val reporterName: String = "",
  val reporterPhone: String = "",
  val targetInfo: String = "",
  val reason: String = "",
  val status: String = "Pending",
  val requestId: String = "",
  val createdAtMs: Long = 0L,
)

data class AuditLogEntry(
  val id: String = "",
  val action: String = "",
  val actor: String = "",
  val target: String = "",
  val deviceInfo: String = "",
  val timestampMs: Long = 0L,
)

object AdminSecurityRules {
  const val MAX_FAILED_ATTEMPTS = 5
  const val LOCKOUT_DURATION_MS = 15L * 60L * 1000L
  const val DEFAULT_OWNER_PASSWORD = "620230"
  const val DEFAULT_OWNER_PHONE = "9124419479"

  fun isLockedOut(lockedUntilMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
    lockedUntilMs > nowMs

  fun remainingLockSeconds(lockedUntilMs: Long, nowMs: Long = System.currentTimeMillis()): Long =
    ((lockedUntilMs - nowMs).coerceAtLeast(0L) + 999L) / 1000L

  fun isValidOwnerPasswordChange(
    newPassword: String,
    confirmPassword: String,
  ): Boolean = newPassword.trim().length >= 6 && newPassword.trim() == confirmPassword.trim()

  fun mergeDirectoryUsers(
    users: List<RawUserAccount>,
    workers: List<WorkerProfile>,
    contractors: List<ContractorProfile>,
  ): List<AdminUserRecord> {
    val usersByPhone = users.filter { it.phone.isNotBlank() }.associateBy { it.phone }
    val workersByPhone = workers.filter { it.phone.isNotBlank() }.associateBy { it.phone }
    val contractorsByPhone = contractors.filter { it.phone.isNotBlank() }.associateBy { it.phone }

    val allPhones =
      linkedSetOf<String>().apply {
        addAll(usersByPhone.keys)
        addAll(workersByPhone.keys)
        addAll(contractorsByPhone.keys)
      }

    val mergedByPhone =
      allPhones.map { phone ->
        val u = usersByPhone[phone]
        val w = workersByPhone[phone]
        val c = contractorsByPhone[phone]
        val isWorker = w != null
        val isContractor = c != null
        val role =
          when {
            isWorker && isContractor -> "Worker & Contractor"
            isWorker -> "Worker"
            isContractor -> "Contractor"
            else -> "Account User"
          }
        val skills =
          listOfNotNull(
            w?.skill?.takeIf { it.isNotBlank() },
            c?.tradesNeeded?.takeIf { it.isNotEmpty() }?.joinToString(", "),
          ).joinToString(" • ")

        AdminUserRecord(
          keyId = "phone_$phone",
          userDocId = u?.docId,
          workerDocId = w?.id,
          contractorDocId = c?.id,
          fullName = u?.fullName?.ifBlank { null } ?: w?.name?.ifBlank { null } ?: c?.name.orEmpty(),
          phone = phone,
          email = u?.email.orEmpty(),
          pin = u?.pin.orEmpty(),
          roleSummary = role,
          city = w?.city?.ifBlank { null } ?: c?.city?.ifBlank { null } ?: u?.preferredCity.orEmpty(),
          state = w?.state?.ifBlank { null } ?: c?.state?.ifBlank { null } ?: u?.preferredState.orEmpty(),
          skillsSummary = skills,
          isWorker = isWorker,
          isContractor = isContractor,
          isVerified = (u?.isVerified == true) || (w?.isVerified == true) || (c?.isVerified == true),
          isBlocked = (u?.isBlocked == true) || (w?.isBlocked == true) || (c?.isBlocked == true),
          isOnline = w?.isOnline == true,
          createdAtMs = listOfNotNull(u?.createdAtMs, w?.createdAtMs, c?.createdAtMs).maxOrNull() ?: 0L,
        )
      }

    val phoneLessUsers =
      users
        .filter { it.phone.isBlank() }
        .map { u ->
          AdminUserRecord(
            keyId = "uid_${u.docId}",
            userDocId = u.docId,
            fullName = u.fullName,
            phone = "",
            email = u.email,
            pin = u.pin,
            roleSummary = if (u.authMethod == "google") "Google User" else "Account User",
            city = u.preferredCity,
            state = u.preferredState,
            skillsSummary = "",
            isWorker = false,
            isContractor = false,
            isVerified = u.isVerified,
            isBlocked = u.isBlocked,
            createdAtMs = u.createdAtMs,
          )
        }

    return (mergedByPhone + phoneLessUsers).sortedByDescending { it.createdAtMs }
  }
}
