package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AdminSecurityRules
import com.example.model.AppLanguage
import com.example.model.KaamConstants
import com.example.model.UserSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.kaamDataStore: DataStore<Preferences> by preferencesDataStore(name = "kaam_connect_prefs")

class SessionStore(private val context: Context) {

  private object Keys {
    val UID = stringPreferencesKey("user_uid")
    val FULL_NAME = stringPreferencesKey("user_full_name")
    val PHONE = stringPreferencesKey("user_phone")
    val EMAIL = stringPreferencesKey("user_email")
    val AUTH_METHOD = stringPreferencesKey("user_auth_method")
    val PREFERRED_STATE = stringPreferencesKey("preferred_state")
    val PREFERRED_CITY = stringPreferencesKey("preferred_city")
    val SKIPPED_REQUESTS = stringSetPreferencesKey("skipped_request_ids")
    val REPORTED_REQUESTS = stringSetPreferencesKey("reported_request_ids")
    val LANGUAGE = stringPreferencesKey("app_language")
    val ADMIN_FAILED_ATTEMPTS = intPreferencesKey("admin_failed_attempts")
    val ADMIN_LOCKED_UNTIL_MS = longPreferencesKey("admin_locked_until_ms")
    val KAAM_OWNER_PASSWORD = stringPreferencesKey("kaam_owner_password")
    val KAAM_OWNER_PHONE = stringPreferencesKey("kaam_owner_phone")
  }

  val sessionFlow: Flow<UserSession> =
    context.kaamDataStore.data.map { prefs ->
      UserSession(
        uid = prefs[Keys.UID].orEmpty(),
        fullName = prefs[Keys.FULL_NAME].orEmpty(),
        phone = prefs[Keys.PHONE].orEmpty(),
        email = prefs[Keys.EMAIL].orEmpty(),
        authMethod = prefs[Keys.AUTH_METHOD] ?: "phone_pin",
        preferredState = prefs[Keys.PREFERRED_STATE] ?: KaamConstants.DEFAULT_STATE,
        preferredCity = prefs[Keys.PREFERRED_CITY] ?: KaamConstants.DEFAULT_CITY,
      )
    }

  val languageFlow: Flow<AppLanguage> =
    context.kaamDataStore.data.map { prefs ->
      if (prefs[Keys.LANGUAGE] == AppLanguage.HINDI.code) AppLanguage.HINDI else AppLanguage.ENGLISH
    }

  val skippedRequestIdsFlow: Flow<Set<String>> =
    context.kaamDataStore.data.map { prefs -> prefs[Keys.SKIPPED_REQUESTS] ?: emptySet() }

  val reportedRequestIdsFlow: Flow<Set<String>> =
    context.kaamDataStore.data.map { prefs -> prefs[Keys.REPORTED_REQUESTS] ?: emptySet() }

  val adminLockoutFlow: Flow<Pair<Int, Long>> =
    context.kaamDataStore.data.map { prefs ->
      (prefs[Keys.ADMIN_FAILED_ATTEMPTS] ?: 0) to (prefs[Keys.ADMIN_LOCKED_UNTIL_MS] ?: 0L)
    }

  val ownerCredentialsFlow: Flow<Pair<String, String>> =
    context.kaamDataStore.data.map { prefs ->
      val pass =
        prefs[Keys.KAAM_OWNER_PASSWORD]?.takeIf { it.isNotBlank() }
          ?: AdminSecurityRules.DEFAULT_OWNER_PASSWORD
      val phone =
        prefs[Keys.KAAM_OWNER_PHONE]?.takeIf { it.isNotBlank() }
          ?: AdminSecurityRules.DEFAULT_OWNER_PHONE
      pass to phone
    }

  suspend fun getOwnerCredentials(): Pair<String, String> = ownerCredentialsFlow.first()

  suspend fun saveOwnerCredentials(password: String, phone: String? = null) {
    val cleanPass = password.trim()
    if (cleanPass.isBlank()) return
    context.kaamDataStore.edit { prefs ->
      prefs[Keys.KAAM_OWNER_PASSWORD] = cleanPass
      if (!phone.isNullOrBlank()) {
        prefs[Keys.KAAM_OWNER_PHONE] = phone.trim()
      }
    }
  }

  suspend fun recordAdminFailedAttempt(nowMs: Long = System.currentTimeMillis()): Pair<Int, Long> {
    var updatedAttempts = 0
    var updatedLockUntil = 0L
    context.kaamDataStore.edit { prefs ->
      val currentLock = prefs[Keys.ADMIN_LOCKED_UNTIL_MS] ?: 0L
      val prevAttempts = if (currentLock in 1..nowMs) 0 else (prefs[Keys.ADMIN_FAILED_ATTEMPTS] ?: 0)
      updatedAttempts = prevAttempts + 1
      updatedLockUntil =
        if (updatedAttempts >= AdminSecurityRules.MAX_FAILED_ATTEMPTS) {
          nowMs + AdminSecurityRules.LOCKOUT_DURATION_MS
        } else {
          0L
        }
      prefs[Keys.ADMIN_FAILED_ATTEMPTS] = updatedAttempts
      prefs[Keys.ADMIN_LOCKED_UNTIL_MS] = updatedLockUntil
    }
    return updatedAttempts to updatedLockUntil
  }

  suspend fun resetAdminFailedAttempts() {
    context.kaamDataStore.edit { prefs ->
      prefs[Keys.ADMIN_FAILED_ATTEMPTS] = 0
      prefs[Keys.ADMIN_LOCKED_UNTIL_MS] = 0L
    }
  }

  suspend fun saveLogin(
    uid: String,
    fullName: String,
    phone: String,
    email: String = "",
    authMethod: String = "phone_pin",
    preferredState: String? = null,
    preferredCity: String? = null,
  ) {
    val sanitizedPhone =
      phone
        .filter { it.isDigit() }
        .replace(Regex("^91(?=\\d{10}$)"), "")
        .replace(Regex("^0(?=\\d{10}$)"), "")
        .takeLast(10)
    context.kaamDataStore.edit { prefs ->
      prefs[Keys.UID] = uid
      prefs[Keys.FULL_NAME] = fullName.trim()
      prefs[Keys.PHONE] = sanitizedPhone
      prefs[Keys.EMAIL] = email.trim()
      prefs[Keys.AUTH_METHOD] = authMethod
      if (!preferredState.isNullOrBlank()) prefs[Keys.PREFERRED_STATE] = preferredState.trim()
      if (!preferredCity.isNullOrBlank()) prefs[Keys.PREFERRED_CITY] = preferredCity.trim()
    }
  }

  suspend fun saveLanguage(language: AppLanguage) {
    context.kaamDataStore.edit { prefs ->
      prefs[Keys.LANGUAGE] = language.code
    }
  }

  suspend fun savePreferredLocation(state: String, city: String) {
    context.kaamDataStore.edit { prefs ->
      if (state.isNotBlank()) prefs[Keys.PREFERRED_STATE] = state.trim()
      if (city.isNotBlank()) prefs[Keys.PREFERRED_CITY] = city.trim()
    }
  }

  suspend fun markRequestSkipped(requestId: String) {
    context.kaamDataStore.edit { prefs ->
      val current = prefs[Keys.SKIPPED_REQUESTS] ?: emptySet()
      prefs[Keys.SKIPPED_REQUESTS] = current + requestId
    }
  }

  suspend fun markRequestReported(requestId: String) {
    context.kaamDataStore.edit { prefs ->
      val current = prefs[Keys.REPORTED_REQUESTS] ?: emptySet()
      prefs[Keys.REPORTED_REQUESTS] = current + requestId
    }
  }

  suspend fun logout() {
    context.kaamDataStore.edit { prefs ->
      prefs.remove(Keys.UID)
      prefs.remove(Keys.FULL_NAME)
      prefs.remove(Keys.PHONE)
      prefs.remove(Keys.EMAIL)
      prefs.remove(Keys.AUTH_METHOD)
    }
  }
}
