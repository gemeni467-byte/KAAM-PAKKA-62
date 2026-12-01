package com.example.viewmodel

import android.app.Activity
import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FirebaseProvider
import com.example.data.KaamConnectRepository
import com.example.data.PhonePinAuthResult
import com.example.data.SessionStore
import com.example.model.AppLanguage
import com.example.model.ContractorProfile
import com.example.model.KaamConstants
import com.example.model.LiveRequest
import com.example.model.LocationScope
import com.example.model.UserSession
import com.example.model.WorkerProfile
import com.google.firebase.FirebaseException
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class KaamFilterState(
  val locationScope: LocationScope = LocationScope.ALL_INDIA,
  val filterState: String = "All States",
  val filterCity: String = "",
  val workerSkillFilter: String = "All Trades",
  val onlyAvailableWorkers: Boolean = false,
  val contractorTradeFilter: String = "All Trades",
  val onlyHiringContractors: Boolean = false,
)

sealed class AuthUiState {
  data object Idle : AuthUiState()

  data object LoadingPhonePin : AuthUiState()

  data object LoadingGoogle : AuthUiState()

  data class Error(val message: String) : AuthUiState()
}

object PhonePinValidator {
  private val TEN_DIGITS_REGEX = Regex("^\\d{10}$")

  fun sanitizeIndianMobile(raw: String): String =
    raw
      .filter { it.isDigit() }
      .replace(Regex("^91(?=\\d{10}$)"), "")
      .replace(Regex("^0(?=\\d{10}$)"), "")

  fun sanitizePhone(raw: String): String = sanitizeIndianMobile(raw).takeLast(10)

  fun isValidTenDigitPhone(raw: String): Boolean {
    val clean = sanitizeIndianMobile(raw)
    return TEN_DIGITS_REGEX.matches(clean)
  }

  fun sanitizePin(raw: String): String = raw.filter { it.isDigit() }.take(6)

  fun isValidPin(raw: String): Boolean =
    raw.length in 4..6 && raw.all { it.isDigit() }
}

object KaamFilterEngine {
  fun filterWorkers(
    workers: List<WorkerProfile>,
    f: KaamFilterState,
    user: UserSession,
  ): List<WorkerProfile> =
    workers.filter { w ->
      val matchesScope =
        when (f.locationScope) {
          LocationScope.MY_CITY ->
            w.city.equals(user.preferredCity, ignoreCase = true) ||
              (w.outstationReady && w.state.equals(user.preferredState, ignoreCase = true))
          LocationScope.ALL_INDIA -> {
            val stateMatch =
              f.filterState == "All States" || w.state.equals(f.filterState, ignoreCase = true)
            val cityMatch =
              f.filterCity.isBlank() || w.city.contains(f.filterCity.trim(), ignoreCase = true)
            stateMatch && cityMatch
          }
        }
      val matchesSkill =
        f.workerSkillFilter == "All Trades" ||
          w.skill.contains(f.workerSkillFilter.trim(), ignoreCase = true)
      val matchesAvailability = !f.onlyAvailableWorkers || w.isAvailable
      !w.isBlocked && matchesScope && matchesSkill && matchesAvailability
    }

  fun filterContractors(
    contractors: List<ContractorProfile>,
    f: KaamFilterState,
    user: UserSession,
  ): List<ContractorProfile> =
    contractors.filter { c ->
      val matchesScope =
        when (f.locationScope) {
          LocationScope.MY_CITY -> c.city.equals(user.preferredCity, ignoreCase = true)
          LocationScope.ALL_INDIA -> {
            val stateMatch =
              f.filterState == "All States" || c.state.equals(f.filterState, ignoreCase = true)
            val cityMatch =
              f.filterCity.isBlank() || c.city.contains(f.filterCity.trim(), ignoreCase = true)
            stateMatch && cityMatch
          }
        }
      val matchesTrade =
        f.contractorTradeFilter == "All Trades" ||
          c.tradesNeeded.any { it.contains(f.contractorTradeFilter.trim(), ignoreCase = true) }
      val matchesHiring = !f.onlyHiringContractors || c.isHiring
      !c.isBlocked && matchesScope && matchesTrade && matchesHiring
    }

  fun filterVisibleLiveRequests(
    requests: List<LiveRequest>,
    f: KaamFilterState,
    user: UserSession,
    skipped: Set<String>,
    reported: Set<String>,
    nowMs: Long = System.currentTimeMillis(),
  ): List<LiveRequest> {
    val cutoffMs = nowMs - KaamConstants.SIX_HOURS_MS
    return requests.filter { req ->
      val isRecent = req.createdAtMs <= 0L || req.createdAtMs >= cutoffMs
      val notClosed = !req.isClosed
      val notSkippedOrReported = req.id !in skipped && req.id !in reported
      val notReportedByMe = user.phone.isBlank() || user.phone !in req.reportedByPhones
      val alreadyAcceptedByMe =
        user.phone.isNotBlank() && req.acceptedWorkers.any { it.phone == user.phone }

      val matchesScope =
        when (f.locationScope) {
          LocationScope.MY_CITY -> req.city.equals(user.preferredCity, ignoreCase = true)
          LocationScope.ALL_INDIA -> {
            val stateMatch =
              f.filterState == "All States" || req.state.equals(f.filterState, ignoreCase = true)
            val cityMatch =
              f.filterCity.isBlank() || req.city.contains(f.filterCity.trim(), ignoreCase = true)
            stateMatch && cityMatch
          }
        }
      (alreadyAcceptedByMe && notClosed) ||
        (isRecent && notClosed && notSkippedOrReported && notReportedByMe && matchesScope)
    }
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
class KaamConnectViewModel(application: Application) : AndroidViewModel(application) {

  private val sessionStore = SessionStore(application)
  private val _repository = MutableStateFlow<KaamConnectRepository?>(null)
  private var firebaseAuth: FirebaseAuth? = null

  init {
    viewModelScope.launch(Dispatchers.IO) {
      val firestore = FirebaseProvider.getFirestore(application)
      val auth = FirebaseProvider.getAuth(application)
      firebaseAuth = auth
      _repository.value = KaamConnectRepository(firestore)
    }
  }

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  private val _filters = MutableStateFlow(KaamFilterState())
  val filters: StateFlow<KaamFilterState> = _filters.asStateFlow()

  private val _authUiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
  val authUiState: StateFlow<AuthUiState> = _authUiState.asStateFlow()

  private val _isBusy = MutableStateFlow(false)
  val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

  private val _localDutyOnline = MutableStateFlow(false)

  private val _isSessionHydrated = MutableStateFlow(false)
  val isSessionHydrated: StateFlow<Boolean> = _isSessionHydrated.asStateFlow()

  private val _workersLoaded = MutableStateFlow(false)
  val workersLoaded: StateFlow<Boolean> = _workersLoaded.asStateFlow()

  private val _contractorsLoaded = MutableStateFlow(false)
  val contractorsLoaded: StateFlow<Boolean> = _contractorsLoaded.asStateFlow()

  private val _liveRequestsLoaded = MutableStateFlow(false)
  val liveRequestsLoaded: StateFlow<Boolean> = _liveRequestsLoaded.asStateFlow()

  private val _syncError = MutableStateFlow<String?>(null)
  val syncError: StateFlow<String?> = _syncError.asStateFlow()

  val session: StateFlow<UserSession> =
    sessionStore.sessionFlow
      .onEach { _isSessionHydrated.value = true }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserSession(),
      )

  val language: StateFlow<AppLanguage> =
    sessionStore.languageFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue = AppLanguage.ENGLISH,
    )

  private val skippedIds: StateFlow<Set<String>> =
    sessionStore.skippedRequestIdsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = emptySet(),
    )

  private val reportedIds: StateFlow<Set<String>> =
    sessionStore.reportedRequestIdsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = emptySet(),
    )

  val allWorkers: StateFlow<List<WorkerProfile>> =
    _repository
      .flatMapLatest { repo ->
        if (repo == null) {
          flowOf(emptyList())
        } else {
          repo
            .observeWorkers()
            .onEach {
              _workersLoaded.value = true
              _syncError.value = null
            }
            .catch { err ->
              _syncError.value = formatExactFirebaseError(err)
              _workersLoaded.value = true
              emit(emptyList())
            }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
      )

  val allContractors: StateFlow<List<ContractorProfile>> =
    _repository
      .flatMapLatest { repo ->
        if (repo == null) {
          flowOf(emptyList())
        } else {
          repo
            .observeContractors()
            .onEach {
              _contractorsLoaded.value = true
              _syncError.value = null
            }
            .catch { err ->
              _syncError.value = formatExactFirebaseError(err)
              _contractorsLoaded.value = true
              emit(emptyList())
            }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
      )

  val allLiveRequests: StateFlow<List<LiveRequest>> =
    _repository
      .flatMapLatest { repo ->
        if (repo == null) {
          flowOf(emptyList())
        } else {
          repo
            .observeLiveRequests()
            .onEach {
              _liveRequestsLoaded.value = true
              _syncError.value = null
            }
            .catch { err ->
              _syncError.value = formatExactFirebaseError(err)
              _liveRequestsLoaded.value = true
              emit(emptyList())
            }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
      )

  val myWorkerProfile: StateFlow<WorkerProfile?> =
    combine(allWorkers, session) { workers, user ->
        if (user.phone.isBlank()) null else workers.firstOrNull { it.phone == user.phone }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

  val myContractorProfile: StateFlow<ContractorProfile?> =
    combine(allContractors, session) { contractors, user ->
        if (user.phone.isBlank()) null else contractors.firstOrNull { it.phone == user.phone }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

  val isDutyOnline: StateFlow<Boolean> =
    combine(myWorkerProfile, _localDutyOnline) { profile, local ->
        profile?.isOnline ?: local
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

  val filteredWorkers: StateFlow<List<WorkerProfile>> =
    combine(allWorkers, filters, session) { workers, f, user ->
        KaamFilterEngine.filterWorkers(workers, f, user)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val filteredContractors: StateFlow<List<ContractorProfile>> =
    combine(allContractors, filters, session) { contractors, f, user ->
        KaamFilterEngine.filterContractors(contractors, f, user)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val visibleLiveRequests: StateFlow<List<LiveRequest>> =
    combine(allLiveRequests, filters, session, skippedIds, reportedIds) {
        requests,
        f,
        user,
        skipped,
        reported ->
        KaamFilterEngine.filterVisibleLiveRequests(requests, f, user, skipped, reported)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val myPostedRequests: StateFlow<List<LiveRequest>> =
    combine(allLiveRequests, session) { requests, user ->
        if (user.phone.isBlank()) emptyList()
        else requests.filter { it.contractorPhone == user.phone }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private fun requireRepository(): KaamConnectRepository {
    return _repository.value
      ?: KaamConnectRepository(FirebaseProvider.getFirestore(getApplication())).also {
        _repository.value = it
      }
  }

  private fun requireAuth(): FirebaseAuth {
    return firebaseAuth ?: FirebaseProvider.getAuth(getApplication()).also { firebaseAuth = it }
  }

  fun setLanguage(language: AppLanguage) {
    viewModelScope.launch { sessionStore.saveLanguage(language) }
  }

  fun toggleLanguage() {
    val next =
      if (language.value == AppLanguage.ENGLISH) AppLanguage.HINDI else AppLanguage.ENGLISH
    setLanguage(next)
  }

  fun setLocationScope(scope: LocationScope) {
    _filters.update { it.copy(locationScope = scope) }
  }

  fun setFilterState(state: String) {
    _filters.update { it.copy(filterState = state) }
  }

  fun setFilterCity(city: String) {
    _filters.update { it.copy(filterCity = city) }
  }

  fun setWorkerSkillFilter(skill: String) {
    _filters.update { it.copy(workerSkillFilter = skill) }
  }

  fun setOnlyAvailableWorkers(onlyAvailable: Boolean) {
    _filters.update { it.copy(onlyAvailableWorkers = onlyAvailable) }
  }

  fun setContractorTradeFilter(trade: String) {
    _filters.update { it.copy(contractorTradeFilter = trade) }
  }

  fun setOnlyHiringContractors(onlyHiring: Boolean) {
    _filters.update { it.copy(onlyHiringContractors = onlyHiring) }
  }

  fun loginOrRegisterWithPhonePin(
    fullName: String,
    phone: String,
    pin: String,
    onSuccess: () -> Unit = {},
  ) {
    val cleanPhone = PhonePinValidator.sanitizeIndianMobile(phone)
    val cleanPin = PhonePinValidator.sanitizePin(pin)
    if (!PhonePinValidator.isValidTenDigitPhone(cleanPhone)) {
      _authUiState.value = AuthUiState.Error("कृपया 10 अंकों का सही मोबाइल नंबर डालें।")
      return
    }
    if (!PhonePinValidator.isValidPin(cleanPin)) {
      _authUiState.value =
        AuthUiState.Error("कृपया 4 से 6 अंकों का PIN डालें (Enter a 4 to 6 digit PIN).")
      return
    }

    _authUiState.value = AuthUiState.LoadingPhonePin
    viewModelScope.launch {
      try {
        val currentPrefs = session.value
        val result =
          requireRepository()
            .authenticateWithPhonePin(
              fullName = fullName.trim(),
              phone = cleanPhone,
              pin = cleanPin,
              defaultState = currentPrefs.preferredState,
              defaultCity = currentPrefs.preferredCity,
            )

        result
          .onSuccess { outcome ->
            when (outcome) {
              is PhonePinAuthResult.WrongPin -> {
                val msg = "गलत PIN! कृपया सही PIN डालें (Wrong PIN)"
                _authUiState.value = AuthUiState.Error(msg)
              }
              is PhonePinAuthResult.MissingNameForNewUser -> {
                val msg =
                  "नया खाता बनाने के लिए कृपया अपना पूरा नाम डालें (Please enter Full Name for new account)."
                _authUiState.value = AuthUiState.Error(msg)
              }
              is PhonePinAuthResult.Blocked -> {
                val msg =
                  "आपका खाता एडमिन द्वारा ब्लॉक किया गया है (Account blocked by Admin)."
                _authUiState.value = AuthUiState.Error(msg)
                _messages.tryEmit(msg)
              }
              is PhonePinAuthResult.Success -> {
                sessionStore.saveLogin(
                  uid = outcome.uid,
                  fullName = outcome.fullName,
                  phone = outcome.phone,
                  email = outcome.email,
                  authMethod = "phone_pin",
                  preferredState = outcome.preferredState,
                  preferredCity = outcome.preferredCity,
                )
                _authUiState.value = AuthUiState.Idle
                val toast =
                  if (outcome.isNewAccount) {
                    "नया खाता बन गया! स्वागत है, ${outcome.fullName}"
                  } else {
                    "लॉगिन सफल! स्वागत है, ${outcome.fullName}"
                  }
                _messages.tryEmit(toast)
                onSuccess()
              }
            }
          }
          .onFailure { err ->
            val msg = formatExactFirebaseError(err)
            _authUiState.value = AuthUiState.Error(msg)
            _messages.tryEmit(msg)
          }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        Log.e("KaamAuth", "Phone+PIN login/register failed", t)
        val msg = formatExactFirebaseError(t)
        _authUiState.value = AuthUiState.Error(msg)
        _messages.tryEmit(msg)
      } finally {
        if (_authUiState.value is AuthUiState.LoadingPhonePin) {
          _authUiState.value = AuthUiState.Idle
        }
      }
    }
  }

  fun checkPendingGoogleSignIn(onSuccess: () -> Unit = {}) {
    viewModelScope.launch {
      try {
        val auth = withContext(Dispatchers.IO) { requireAuth() }
        val pendingTask = auth.pendingAuthResult ?: return@launch
        _authUiState.value = AuthUiState.LoadingGoogle
        val authResult = pendingTask.await()
        completeGoogleAuthResult(authResult, onSuccess)
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        Log.e("KaamAuth", "Pending Google redirect result failed", t)
        val msg = formatExactFirebaseError(t)
        _authUiState.value = AuthUiState.Error(msg)
        _messages.tryEmit(msg)
      } finally {
        if (_authUiState.value is AuthUiState.LoadingGoogle) {
          _authUiState.value = AuthUiState.Idle
        }
      }
    }
  }

  fun signInWithGoogle(
    activity: Activity?,
    onSuccess: () -> Unit = {},
  ) {
    if (activity == null) {
      _authUiState.value =
        AuthUiState.Error("[NO_ACTIVITY] Google sign-in requires an active screen context.")
      return
    }

    _authUiState.value = AuthUiState.LoadingGoogle
    viewModelScope.launch {
      try {
        val auth = requireAuth()
        val provider =
          OAuthProvider.newBuilder(GoogleAuthProvider.PROVIDER_ID)
            .addCustomParameter("prompt", "select_account")
            .build()
        val pendingTask = auth.pendingAuthResult
        val authResult: AuthResult =
          if (pendingTask != null) {
            pendingTask.await()
          } else {
            auth.startActivityForSignInWithProvider(activity, provider).await()
          }
        completeGoogleAuthResult(authResult, onSuccess)
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        Log.e("KaamAuth", "Google sign-in failed", t)
        val msg = formatExactFirebaseError(t)
        _authUiState.value = AuthUiState.Error(msg)
        _messages.tryEmit(msg)
      } finally {
        if (_authUiState.value is AuthUiState.LoadingGoogle) {
          _authUiState.value = AuthUiState.Idle
        }
      }
    }
  }

  private suspend fun completeGoogleAuthResult(
    authResult: AuthResult,
    onSuccess: () -> Unit,
  ) {
    val firebaseUser =
      authResult.user ?: throw IllegalStateException("Google AuthResult returned null user.")
    val currentPrefs = session.value
    val syncResult =
      requireRepository()
        .syncGoogleUserAccount(
          uid = firebaseUser.uid,
          fullName = firebaseUser.displayName.orEmpty(),
          email = firebaseUser.email.orEmpty(),
          phone = firebaseUser.phoneNumber.orEmpty(),
          defaultState = currentPrefs.preferredState,
          defaultCity = currentPrefs.preferredCity,
        )

    syncResult
      .onSuccess { account ->
        sessionStore.saveLogin(
          uid = account.uid,
          fullName = account.fullName,
          phone = account.phone,
          email = account.email,
          authMethod = "google",
          preferredState = account.preferredState,
          preferredCity = account.preferredCity,
        )
        _authUiState.value = AuthUiState.Idle
        _messages.tryEmit("Google से लॉगिन सफल! स्वागत है ${account.fullName}")
        onSuccess()
      }
      .onFailure { err ->
        val msg = formatExactFirebaseError(err)
        _authUiState.value = AuthUiState.Error(msg)
        _messages.tryEmit(msg)
      }
  }

  private fun formatExactFirebaseError(t: Throwable): String {
    return when (t) {
      is FirebaseAuthException -> {
        val code = t.errorCode.ifBlank { "AUTH_ERROR" }
        val message = t.localizedMessage ?: t.message ?: t.toString()
        "[$code] $message"
      }
      is FirebaseFirestoreException -> {
        val code = t.code.name
        val message = t.localizedMessage ?: t.message ?: t.toString()
        "[firestore/$code] $message"
      }
      is FirebaseException -> {
        val code = t.javaClass.simpleName
        val message = t.localizedMessage ?: t.message ?: t.toString()
        "[$code] $message"
      }
      else -> {
        val code = t.javaClass.simpleName
        val message = t.localizedMessage ?: t.message ?: t.toString()
        "[$code] $message"
      }
    }
  }

  fun clearAuthError() {
    if (_authUiState.value is AuthUiState.Error) {
      _authUiState.value = AuthUiState.Idle
    }
  }

  fun logout() {
    _authUiState.value = AuthUiState.Idle
    viewModelScope.launch {
      withContext(NonCancellable) {
        runCatching { requireAuth().signOut() }
        sessionStore.logout()
      }
      _localDutyOnline.value = false
      _messages.tryEmit("Logged out successfully.")
    }
  }

  fun updatePreferredLocation(state: String, city: String) {
    viewModelScope.launch {
      sessionStore.savePreferredLocation(state, city)
      val user = session.value
      if (user.isLoggedIn && user.uid.isNotBlank()) {
        requireRepository()
          .updateUserAccountMetadata(
            uid = user.uid,
            preferredState = state,
            preferredCity = city,
          )
      }
      _messages.tryEmit("My City updated to $city, $state.")
    }
  }

  fun saveWorkerProfile(profile: WorkerProfile, onSuccess: () -> Unit) {
    viewModelScope.launch {
      _isBusy.value = true
      val result = requireRepository().saveWorkerProfile(profile)
      _isBusy.value = false
      result
        .onSuccess {
          val user = session.value
          if (user.isLoggedIn && user.phone.isBlank() && profile.phone.length == 10) {
            sessionStore.saveLogin(
              uid = user.uid,
              fullName = user.fullName,
              phone = profile.phone,
              email = user.email,
              authMethod = user.authMethod,
              preferredState = user.preferredState,
              preferredCity = user.preferredCity,
            )
            requireRepository().updateUserAccountMetadata(uid = user.uid, phone = profile.phone)
          }
          _messages.tryEmit("Worker profile saved to Cloud!")
          onSuccess()
        }
        .onFailure { err ->
          _messages.tryEmit(err.message ?: "Failed to save worker profile.")
        }
    }
  }

  fun toggleMyWorkerAvailability(isAvailable: Boolean) {
    val profile = myWorkerProfile.value ?: return
    viewModelScope.launch {
      requireRepository()
        .toggleWorkerAvailability(profile.id, isAvailable)
        .onSuccess {
          val label = if (isAvailable) "Available for Work" else "Busy / On Site"
          _messages.tryEmit("Status updated: $label")
        }
        .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to update status.") }
    }
  }

  fun toggleDutyOnline(isOnline: Boolean) {
    _localDutyOnline.value = isOnline
    val profile = myWorkerProfile.value
    if (profile != null) {
      viewModelScope.launch {
        requireRepository()
          .toggleWorkerOnline(profile.id, isOnline)
          .onSuccess {
            _messages.tryEmit(if (isOnline) "Duty is now ON (Online)" else "Duty is now OFF")
          }
          .onFailure { err -> _messages.tryEmit(err.message ?: "Could not update Duty status.") }
      }
    } else {
      _messages.tryEmit(
        if (isOnline) "Duty ON — Ready for live requests!" else "Duty OFF"
      )
    }
  }

  fun saveContractorProfile(profile: ContractorProfile, onSuccess: () -> Unit) {
    viewModelScope.launch {
      _isBusy.value = true
      val result = requireRepository().saveContractorProfile(profile)
      _isBusy.value = false
      result
        .onSuccess {
          val user = session.value
          if (user.isLoggedIn && user.phone.isBlank() && profile.phone.length == 10) {
            sessionStore.saveLogin(
              uid = user.uid,
              fullName = user.fullName,
              phone = profile.phone,
              email = user.email,
              authMethod = user.authMethod,
              preferredState = user.preferredState,
              preferredCity = user.preferredCity,
            )
            requireRepository().updateUserAccountMetadata(uid = user.uid, phone = profile.phone)
          }
          _messages.tryEmit("Contractor profile saved to Cloud!")
          onSuccess()
        }
        .onFailure { err ->
          _messages.tryEmit(err.message ?: "Failed to save contractor profile.")
        }
    }
  }

  fun toggleMyContractorHiring(isHiring: Boolean) {
    val profile = myContractorProfile.value ?: return
    viewModelScope.launch {
      requireRepository()
        .toggleContractorHiring(profile.id, isHiring)
        .onSuccess {
          val label = if (isHiring) "Hiring ON" else "Hiring OFF (Calls Protected)"
          _messages.tryEmit("Contractor status: $label")
        }
        .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to update hiring status.") }
    }
  }

  fun createLiveRequest(request: LiveRequest, onSuccess: () -> Unit) {
    viewModelScope.launch {
      _isBusy.value = true
      val result = requireRepository().createLiveRequest(request)
      _isBusy.value = false
      result
        .onSuccess {
          _messages.tryEmit("Instant request sent live to workers!")
          onSuccess()
        }
        .onFailure { err ->
          _messages.tryEmit(err.message ?: "Failed to send instant request.")
        }
    }
  }

  fun acceptLiveRequest(request: LiveRequest) {
    val user = session.value
    if (!user.isLoggedIn) {
      _messages.tryEmit("कृपया पहले लॉगिन करें (Please login first).")
      return
    }
    val contactPhone = user.phone.ifBlank { myWorkerProfile.value?.phone.orEmpty() }
    if (contactPhone.length != 10) {
      _messages.tryEmit("कृपया पहले My Account या Worker Profile में अपना 10 अंकों का मोबाइल नंबर जोड़ें।")
      return
    }
    if (request.contractorPhone == contactPhone) {
      _messages.tryEmit("This is your own request.")
      return
    }
    val workerSkill =
      myWorkerProfile.value?.skill?.takeIf { it.isNotBlank() }
        ?: request.skill.ifBlank { "Helper / Labour" }

    viewModelScope.launch {
      _isBusy.value = true
      val result =
        requireRepository().acceptLiveRequest(
          requestId = request.id,
          workerName = user.fullName,
          workerPhone = contactPhone,
          workerSkill = workerSkill,
        )
      _isBusy.value = false
      result
        .onSuccess {
          _messages.tryEmit("Job Confirmed! Call or WhatsApp the contractor now.")
        }
        .onFailure { err ->
          _messages.tryEmit(err.message ?: "Unable to accept job.")
        }
    }
  }

  fun skipLiveRequest(requestId: String) {
    viewModelScope.launch {
      sessionStore.markRequestSkipped(requestId)
      _messages.tryEmit("Request skipped.")
    }
  }

  fun reportLiveRequest(requestId: String) {
    viewModelScope.launch {
      sessionStore.markRequestReported(requestId)
      requireRepository().reportLiveRequest(requestId, session.value.phone)
      _messages.tryEmit("Request reported and hidden.")
    }
  }

  fun closeLiveRequest(requestId: String) {
    viewModelScope.launch {
      requireRepository()
        .closeLiveRequest(requestId)
        .onSuccess { _messages.tryEmit("Live request closed.") }
        .onFailure { err -> _messages.tryEmit(err.message ?: "Failed to close request.") }
    }
  }
}
