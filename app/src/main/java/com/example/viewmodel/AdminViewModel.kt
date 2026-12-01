package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminRepository
import com.example.data.FirebaseProvider
import com.example.data.KaamConnectRepository
import com.example.data.SessionStore
import com.example.model.AdminJobRecord
import com.example.model.AdminRole
import com.example.model.AdminSecurityRules
import com.example.model.AdminSession
import com.example.model.AdminUserRecord
import com.example.model.AdminUsersFilter
import com.example.model.AuditLogEntry
import com.example.model.ComplaintRecord
import com.example.model.StaffAdminAccount
import com.example.model.StaffAdminPermissions
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class AdminLockUiState(
  val failedAttempts: Int = 0,
  val lockedUntilMs: Long = 0L,
  val remainingSeconds: Long = 0L,
  val isAuthenticating: Boolean = false,
  val errorMessage: String? = null,
) {
  val isLockedOut: Boolean
    get() = remainingSeconds > 0L
}

data class AdminOverviewStats(
  val totalWorkers: Int = 0,
  val liveDutyOnWorkers: Int = 0,
  val totalContractors: Int = 0,
  val totalPostedJobs: Int = 0,
  val openComplaints: Int = 0,
  val failedLoginAlerts: Int = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AdminViewModel(application: Application) : AndroidViewModel(application) {

  private val sessionStore = SessionStore(application)
  private val _adminRepo = MutableStateFlow<AdminRepository?>(null)
  private val _kaamRepo = MutableStateFlow<KaamConnectRepository?>(null)

  private val _adminSession = MutableStateFlow(AdminSession())
  val adminSession: StateFlow<AdminSession> = _adminSession.asStateFlow()

  private val _nowTickerMs = MutableStateFlow(System.currentTimeMillis())
  private val _isAuthenticating = MutableStateFlow(false)
  private val _lockError = MutableStateFlow<String?>(null)

  private val _isActionBusy = MutableStateFlow(false)
  val isActionBusy: StateFlow<Boolean> = _isActionBusy.asStateFlow()

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  private val _userSearchQuery = MutableStateFlow("")
  val userSearchQuery: StateFlow<String> = _userSearchQuery.asStateFlow()

  private val _userFilter = MutableStateFlow(AdminUsersFilter.ALL)
  val userFilter: StateFlow<AdminUsersFilter> = _userFilter.asStateFlow()

  init {
    viewModelScope.launch(Dispatchers.IO) {
      val firestore = FirebaseProvider.getFirestore(application)
      val repo = AdminRepository(firestore)
      _adminRepo.value = repo
      _kaamRepo.value = KaamConnectRepository(firestore)
      launch { repo.ensureAdminSecurityInitialized() }
      launch {
        repo.observeOwnerSecurity().collect { (remotePass, remotePhone) ->
          sessionStore.saveOwnerCredentials(remotePass, remotePhone)
        }
      }
    }

    viewModelScope.launch {
      while (true) {
        delay(1_000L)
        _nowTickerMs.value = System.currentTimeMillis()
      }
    }
  }

  val lockUiState: StateFlow<AdminLockUiState> =
    combine(
        sessionStore.adminLockoutFlow,
        _nowTickerMs,
        _isAuthenticating,
        _lockError,
      ) { (attempts, lockedUntil), nowMs, busy, err ->
        val remaining = AdminSecurityRules.remainingLockSeconds(lockedUntil, nowMs)
        val effectiveAttempts = if (lockedUntil in 1..nowMs) 0 else attempts
        AdminLockUiState(
          failedAttempts = effectiveAttempts,
          lockedUntilMs = lockedUntil,
          remainingSeconds = remaining,
          isAuthenticating = busy,
          errorMessage = err,
        )
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdminLockUiState())

  private val rawUsers =
    combine(_adminSession, _adminRepo) { sess, repo ->
        if (sess.isUnlocked) repo else null
      }
      .flatMapLatest { repo -> repo?.observeRawUsers() ?: flowOf(emptyList()) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private val rawWorkers =
    combine(_adminSession, _kaamRepo) { sess, repo ->
        if (sess.isUnlocked) repo else null
      }
      .flatMapLatest { repo -> repo?.observeWorkers() ?: flowOf(emptyList()) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private val rawContractors =
    combine(_adminSession, _kaamRepo) { sess, repo ->
        if (sess.isUnlocked) repo else null
      }
      .flatMapLatest { repo -> repo?.observeContractors() ?: flowOf(emptyList()) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private val rawLiveRequests =
    combine(_adminSession, _kaamRepo) { sess, repo ->
        if (sess.isUnlocked) repo else null
      }
      .flatMapLatest { repo -> repo?.observeLiveRequests() ?: flowOf(emptyList()) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private val rawJobsCollection =
    combine(_adminSession, _adminRepo) { sess, repo ->
        if (sess.isUnlocked) repo else null
      }
      .flatMapLatest { repo -> repo?.observeJobsCollection() ?: flowOf(emptyList()) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val allAdminUsers: StateFlow<List<AdminUserRecord>> =
    combine(rawUsers, rawWorkers, rawContractors) { users, workers, contractors ->
        AdminSecurityRules.mergeDirectoryUsers(users, workers, contractors)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val filteredAdminUsers: StateFlow<List<AdminUserRecord>> =
    combine(allAdminUsers, _userSearchQuery, _userFilter) { list, query, filter ->
        val q = query.trim()
        list.filter { u ->
          val matchesFilter =
            when (filter) {
              AdminUsersFilter.ALL -> true
              AdminUsersFilter.WORKERS -> u.isWorker
              AdminUsersFilter.CONTRACTORS -> u.isContractor
              AdminUsersFilter.BLOCKED -> u.isBlocked
            }
          val matchesQuery =
            q.isBlank() ||
              u.fullName.contains(q, ignoreCase = true) ||
              u.phone.contains(q, ignoreCase = true) ||
              u.city.contains(q, ignoreCase = true) ||
              u.state.contains(q, ignoreCase = true) ||
              u.skillsSummary.contains(q, ignoreCase = true)
          matchesFilter && matchesQuery
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val allAdminJobs: StateFlow<List<AdminJobRecord>> =
    combine(rawJobsCollection, rawLiveRequests) { jobs, liveRequests ->
        val mappedLive =
          liveRequests.map { req ->
            AdminJobRecord(
              id = req.id,
              title = req.skill,
              skill = req.skill,
              contractorName = req.contractorName,
              contractorPhone = req.contractorPhone,
              city = req.city,
              state = req.state,
              dailyWage = req.dailyWage,
              requiredCount = req.requiredCount,
              confirmedCount = req.confirmedCount,
              status = req.status,
              sourceCollection = "live_requests",
              createdAtMs = req.createdAtMs,
            )
          }
        (jobs + mappedLive).sortedByDescending { it.createdAtMs }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val complaints: StateFlow<List<ComplaintRecord>> =
    combine(_adminSession, _adminRepo) { sess, repo ->
        if (sess.isUnlocked) repo else null
      }
      .flatMapLatest { repo -> repo?.observeComplaints() ?: flowOf(emptyList()) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  // STRICTLY OWNER-ONLY STREAMS: Never subscribe if logged in as Staff Admin!
  val staffAdmins: StateFlow<List<StaffAdminAccount>> =
    combine(_adminSession, _adminRepo) { sess, repo ->
        if (sess.isSuperOwner) repo else null
      }
      .flatMapLatest { repo -> repo?.observeStaffAdmins() ?: flowOf(emptyList()) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val auditLogs: StateFlow<List<AuditLogEntry>> =
    combine(_adminSession, _adminRepo) { sess, repo ->
        if (sess.isSuperOwner) repo else null
      }
      .flatMapLatest { repo -> repo?.observeAuditLogs() ?: flowOf(emptyList()) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val overviewStats: StateFlow<AdminOverviewStats> =
    combine(rawWorkers, rawContractors, allAdminJobs, complaints, auditLogs) {
        workers,
        contractors,
        jobs,
        comp,
        logs ->
        AdminOverviewStats(
          totalWorkers = workers.size,
          liveDutyOnWorkers = workers.count { it.isOnline && !it.isBlocked },
          totalContractors = contractors.size,
          totalPostedJobs = jobs.size,
          openComplaints = comp.count { !it.status.equals("Resolved", ignoreCase = true) },
          failedLoginAlerts = logs.count { it.action == "FAILED_ADMIN_ATTEMPT" },
        )
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdminOverviewStats())

  private fun requireAdminRepo(): AdminRepository {
    return _adminRepo.value
      ?: AdminRepository(FirebaseProvider.getFirestore(getApplication())).also {
        _adminRepo.value = it
      }
  }

  private fun formatExactError(err: Throwable): String {
    return if (err is FirebaseFirestoreException) {
      "[firestore/${err.code.name}] ${err.localizedMessage ?: err.message ?: err.toString()}"
    } else {
      "[${err.javaClass.simpleName}] ${err.localizedMessage ?: err.message ?: err.toString()}"
    }
  }

  fun clearLockError() {
    _lockError.value = null
  }

  fun setUserSearchQuery(query: String) {
    _userSearchQuery.value = query
  }

  fun setUserFilter(filter: AdminUsersFilter) {
    _userFilter.value = filter
  }

  fun loginAsOwner(password: String) {
    val lockState = lockUiState.value
    if (lockState.isLockedOut) {
      _lockError.value =
        "सुरक्षा कारणों से 15 मिनट के लिए लॉक किया गया है (Locked for security)."
      return
    }
    val entered = password.trim()
    if (entered.isBlank()) {
      _lockError.value = "कृपया Master Owner Password डालें (Enter Master Owner Password)."
      return
    }

    _isAuthenticating.value = true
    _lockError.value = null
    viewModelScope.launch {
      val repo = requireAdminRepo()
      val (localPass, localPhone) = sessionStore.getOwnerCredentials()
      val remoteCreds = withTimeoutOrNull(2_000L) { repo.tryFetchRemoteOwnerSecurity() }
      val expectedPassword: String
      val ownerPhone: String
      if (remoteCreds != null) {
        expectedPassword = remoteCreds.first
        ownerPhone = remoteCreds.second
        sessionStore.saveOwnerCredentials(expectedPassword, ownerPhone)
      } else {
        expectedPassword = localPass
        ownerPhone = localPhone
      }
      _isAuthenticating.value = false

      if (entered == expectedPassword) {
        sessionStore.resetAdminFailedAttempts()
        val session =
          AdminSession(
            isUnlocked = true,
            role = AdminRole.SUPER_OWNER,
            actorName = "Super Owner",
            actorPhone = ownerPhone,
            permissions = StaffAdminPermissions.FULL_OWNER,
          )
        _adminSession.value = session
        _messages.tryEmit("Owner Admin Panel unlocked.")
        launch(Dispatchers.IO) {
          repo.logAuditAction(
            action = "OWNER_LOGIN_SUCCESS",
            actor = session.actorLabel,
            target = "Admin Panel",
          )
        }
      } else {
        val (attempts, lockedUntil) = sessionStore.recordAdminFailedAttempt()
        launch(Dispatchers.IO) {
          repo.logAuditAction(
            action = "FAILED_ADMIN_ATTEMPT",
            actor = "Unknown Owner Login",
            target = "Attempt #$attempts",
          )
        }
        _lockError.value =
          if (lockedUntil > 0L) {
            "5 गलत प्रयास! सुरक्षा कारणों से 15 मिनट के लिए लॉक किया गया है।"
          } else {
            val left = AdminSecurityRules.MAX_FAILED_ATTEMPTS - attempts
            "गलत पासवर्ड! केवल $left प्रयास शेष हैं (Wrong Owner Password)."
          }
      }
    }
  }

  fun loginAsStaff(phone: String, staffPin: String) {
    val lockState = lockUiState.value
    if (lockState.isLockedOut) {
      _lockError.value =
        "सुरक्षा कारणों से 15 मिनट के लिए लॉक किया गया है (Locked for security)."
      return
    }
    val cleanPhone = PhonePinValidator.sanitizeIndianMobile(phone)
    val cleanPin = PhonePinValidator.sanitizePin(staffPin)
    if (cleanPhone.length != 10) {
      _lockError.value = "कृपया 10 अंकों का Staff मोबाइल नंबर डालें।"
      return
    }
    if (cleanPin.length !in 4..6) {
      _lockError.value = "कृपया 4 से 6 अंकों का Staff PIN डालें।"
      return
    }

    _isAuthenticating.value = true
    _lockError.value = null
    viewModelScope.launch {
      val repo = requireAdminRepo()
      val result = repo.verifyStaffAdminLogin(cleanPhone, cleanPin)
      _isAuthenticating.value = false
      result
        .onSuccess { staff ->
          if (staff != null) {
            sessionStore.resetAdminFailedAttempts()
            val session =
              AdminSession(
                isUnlocked = true,
                role = AdminRole.STAFF_ADMIN,
                actorName = staff.name,
                actorPhone = staff.phone,
                permissions = staff.permissions,
              )
            _adminSession.value = session
            repo.logAuditAction(
              action = "STAFF_LOGIN_SUCCESS",
              actor = session.actorLabel,
              target = "Admin Panel",
            )
            _messages.tryEmit("Staff Admin logged in: ${staff.name}")
          } else {
            val (attempts, lockedUntil) = sessionStore.recordAdminFailedAttempt()
            repo.logAuditAction(
              action = "FAILED_ADMIN_ATTEMPT",
              actor = "Staff Phone $cleanPhone",
              target = "Attempt #$attempts",
            )
            _lockError.value =
              if (lockedUntil > 0L) {
                "5 गलत प्रयास! सुरक्षा कारणों से 15 मिनट के लिए लॉक किया गया है।"
              } else {
                val left = AdminSecurityRules.MAX_FAILED_ATTEMPTS - attempts
                "गलत मोबाइल नंबर या Staff PIN! ($left प्रयास शेष)"
              }
          }
        }
        .onFailure { err ->
          _lockError.value = formatExactError(err)
        }
    }
  }

  fun lockAndExitAdmin() {
    _adminSession.value = AdminSession()
    _lockError.value = null
    _userSearchQuery.value = ""
    _userFilter.value = AdminUsersFilter.ALL
  }

  fun toggleVerifyUser(user: AdminUserRecord) {
    val sess = _adminSession.value
    if (!sess.isUnlocked || (!sess.isSuperOwner && !sess.permissions.canVerifyUsers)) {
      _messages.tryEmit("Permission denied: You cannot verify users.")
      return
    }
    val nextVerified = !user.isVerified
    viewModelScope.launch {
      _isActionBusy.value = true
      val repo = requireAdminRepo()
      val res =
        repo.setUserVerified(
          userDocId = user.userDocId,
          workerDocId = user.workerDocId,
          contractorDocId = user.contractorDocId,
          phone = user.phone,
          isVerified = nextVerified,
        )
      _isActionBusy.value = false
      res
        .onSuccess {
          repo.logAuditAction(
            action = if (nextVerified) "USER_VERIFIED" else "USER_UNVERIFIED",
            actor = sess.actorLabel,
            target = "${user.fullName} (${user.phone.ifBlank { user.email }})",
          )
          _messages.tryEmit(
            if (nextVerified) "${user.fullName} marked Verified ✓"
            else "Verification removed for ${user.fullName}"
          )
        }
        .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to update verification.") }
    }
  }

  fun toggleBlockUser(user: AdminUserRecord) {
    val sess = _adminSession.value
    if (!sess.isUnlocked || (!sess.isSuperOwner && !sess.permissions.canBlockUsers)) {
      _messages.tryEmit("Permission denied: You cannot block/unblock users.")
      return
    }
    val nextBlocked = !user.isBlocked
    viewModelScope.launch {
      _isActionBusy.value = true
      val repo = requireAdminRepo()
      val res =
        repo.setUserBlocked(
          userDocId = user.userDocId,
          workerDocId = user.workerDocId,
          contractorDocId = user.contractorDocId,
          phone = user.phone,
          fullName = user.fullName,
          isBlocked = nextBlocked,
        )
      _isActionBusy.value = false
      res
        .onSuccess {
          repo.logAuditAction(
            action = if (nextBlocked) "USER_BLOCKED" else "USER_UNBLOCKED",
            actor = sess.actorLabel,
            target = "${user.fullName} (${user.phone.ifBlank { user.email }})",
          )
          _messages.tryEmit(
            if (nextBlocked) "${user.fullName} has been BLOCKED."
            else "${user.fullName} has been Unblocked."
          )
        }
        .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to update block status.") }
    }
  }

  fun deleteJob(job: AdminJobRecord) {
    val sess = _adminSession.value
    if (!sess.isUnlocked || (!sess.isSuperOwner && !sess.permissions.canDeleteJobs)) {
      _messages.tryEmit("Permission denied: You cannot delete jobs.")
      return
    }
    viewModelScope.launch {
      _isActionBusy.value = true
      val repo = requireAdminRepo()
      val res = repo.deleteJob(job.id, job.sourceCollection)
      _isActionBusy.value = false
      res
        .onSuccess {
          repo.logAuditAction(
            action = "JOB_DELETED",
            actor = sess.actorLabel,
            target = "${job.title} • ${job.contractorName} (${job.sourceCollection}/${job.id})",
          )
          _messages.tryEmit("Job deleted successfully.")
        }
        .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to delete job.") }
    }
  }

  fun toggleComplaintStatus(complaint: ComplaintRecord) {
    val sess = _adminSession.value
    if (!sess.isUnlocked || (!sess.isSuperOwner && !sess.permissions.canManageComplaints)) {
      _messages.tryEmit("Permission denied: You cannot manage complaints.")
      return
    }
    val nextStatus =
      if (complaint.status.equals("Resolved", ignoreCase = true)) "Pending" else "Resolved"
    viewModelScope.launch {
      _isActionBusy.value = true
      val repo = requireAdminRepo()
      val res = repo.toggleComplaintStatus(complaint.id, nextStatus)
      _isActionBusy.value = false
      res
        .onSuccess {
          repo.logAuditAction(
            action = "COMPLAINT_${nextStatus.uppercase()}",
            actor = sess.actorLabel,
            target = "${complaint.targetInfo} (${complaint.id})",
          )
          _messages.tryEmit("Complaint marked as $nextStatus.")
        }
        .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to update complaint.") }
    }
  }

  fun changeOwnerPassword(
    currentPassword: String,
    newPassword: String,
    confirmPassword: String,
    onSuccess: () -> Unit = {},
  ) {
    val sess = _adminSession.value
    if (!sess.isSuperOwner) {
      _messages.tryEmit("Owner-only action denied.")
      return
    }
    val cleanCurrent = currentPassword.trim()
    val cleanNew = newPassword.trim()
    if (!AdminSecurityRules.isValidOwnerPasswordChange(cleanNew, confirmPassword)) {
      _messages.tryEmit("New password must be at least 6 characters and match confirmation.")
      return
    }
    viewModelScope.launch {
      _isActionBusy.value = true
      val repo = requireAdminRepo()
      val (localPass, localPhone) = sessionStore.getOwnerCredentials()
      val remoteCreds = withTimeoutOrNull(2_000L) { repo.tryFetchRemoteOwnerSecurity() }
      val expectedPass = remoteCreds?.first ?: localPass
      val ownerPhone = remoteCreds?.second ?: localPhone
      if (cleanCurrent != expectedPass) {
        _isActionBusy.value = false
        _messages.tryEmit("Current Owner Password is incorrect.")
        return@launch
      }

      sessionStore.saveOwnerCredentials(cleanNew, ownerPhone)
      repo.syncOwnerPasswordToFirestore(cleanNew, ownerPhone)
      _isActionBusy.value = false
      _messages.tryEmit("Owner Password updated & synced!")
      onSuccess()
      launch(Dispatchers.IO) {
        repo.logAuditAction(
          action = "PASSWORD_CHANGED",
          actor = sess.actorLabel,
          target = "appSettings/adminSecurity",
        )
      }
    }
  }

  fun saveStaffAdmin(
    name: String,
    phone: String,
    staffPin: String,
    isActive: Boolean,
    permissions: StaffAdminPermissions,
    onSuccess: () -> Unit = {},
  ) {
    val sess = _adminSession.value
    if (!sess.isSuperOwner) {
      _messages.tryEmit("Owner-only action denied.")
      return
    }
    viewModelScope.launch {
      _isActionBusy.value = true
      val repo = requireAdminRepo()
      val res = repo.saveStaffAdmin(name, phone, staffPin, isActive, permissions)
      _isActionBusy.value = false
      res
        .onSuccess {
          repo.logAuditAction(
            action = "STAFF_ADDED",
            actor = sess.actorLabel,
            target = "$name ($phone)",
          )
          _messages.tryEmit("Staff Admin saved: $name")
          onSuccess()
        }
        .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to save Staff Admin.") }
    }
  }

  fun toggleStaffAdminActive(staff: StaffAdminAccount) {
    val sess = _adminSession.value
    if (!sess.isSuperOwner) {
      _messages.tryEmit("Owner-only action denied.")
      return
    }
    val nextActive = !staff.isActive
    viewModelScope.launch {
      val repo = requireAdminRepo()
      repo
        .toggleStaffAdminActive(staff.id, nextActive)
        .onSuccess {
          repo.logAuditAction(
            action = if (nextActive) "STAFF_ACTIVATED" else "STAFF_DEACTIVATED",
            actor = sess.actorLabel,
            target = "${staff.name} (${staff.phone})",
          )
          _messages.tryEmit("${staff.name} is now ${if (nextActive) "Active" else "Inactive"}.")
        }
        .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to update staff status.") }
    }
  }

  fun deleteStaffAdmin(staff: StaffAdminAccount) {
    val sess = _adminSession.value
    if (!sess.isSuperOwner) {
      _messages.tryEmit("Owner-only action denied.")
      return
    }
    viewModelScope.launch {
      val repo = requireAdminRepo()
      repo
        .deleteStaffAdmin(staff.id)
        .onSuccess {
          repo.logAuditAction(
            action = "STAFF_DELETED",
            actor = sess.actorLabel,
            target = "${staff.name} (${staff.phone})",
          )
          _messages.tryEmit("Staff Admin removed: ${staff.name}")
        }
        .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to remove staff admin.") }
    }
  }
}
