package com.example

import com.example.model.AcceptedWorker
import com.example.model.AdminSecurityRules
import com.example.model.AppLanguage
import com.example.model.AppStringsProvider
import com.example.model.ContractorProfile
import com.example.model.KaamConstants
import com.example.model.LiveRequest
import com.example.model.LocationScope
import com.example.model.RawUserAccount
import com.example.model.UserSession
import com.example.model.WorkerProfile
import com.example.viewmodel.KaamFilterEngine
import com.example.viewmodel.KaamFilterState
import com.example.viewmodel.PhonePinValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KaamConnectLogicTest {

  @Test
  fun userSession_supportsPhonePinAndGoogleAccounts() {
    assertFalse(UserSession().isLoggedIn)
    assertFalse(UserSession(uid = "", fullName = "Rajesh", phone = "9876543210").isLoggedIn)
    assertFalse(UserSession(uid = "phone_1", fullName = "Rajesh", phone = "98765").isLoggedIn)
    assertFalse(UserSession(uid = "phone_1", fullName = "", phone = "9876543210").isLoggedIn)
    assertTrue(
      UserSession(
        uid = "phone_9876543210",
        fullName = "Rajesh Kumar",
        phone = "9876543210",
        authMethod = "phone_pin",
      ).isLoggedIn
    )
    assertTrue(
      UserSession(
        uid = "google_uid_abc",
        fullName = "Vikram",
        email = "vikram@example.com",
        authMethod = "google",
      ).isLoggedIn
    )
  }

  @Test
  fun phonePinValidator_validatesTenDigitPhoneAndFourToSixDigitPin() {
    assertEquals("9124419479", PhonePinValidator.sanitizeIndianMobile("+91 91244-19479"))
    assertEquals("9124419479", PhonePinValidator.sanitizeIndianMobile("09124419479"))
    assertEquals("9124419479", PhonePinValidator.sanitizeIndianMobile("91 91244 19479"))
    assertEquals("9876543210", PhonePinValidator.sanitizePhone("+91 98765-43210"))
    assertTrue(PhonePinValidator.isValidTenDigitPhone("+91 91244-19479"))
    assertTrue(PhonePinValidator.isValidTenDigitPhone("09124419479"))
    assertTrue(PhonePinValidator.isValidTenDigitPhone("9876543210"))
    assertFalse(PhonePinValidator.isValidTenDigitPhone("987654321"))
    assertFalse(PhonePinValidator.isValidTenDigitPhone("987654321012"))
    assertEquals("123456", PhonePinValidator.sanitizePin("12a34567"))
    assertTrue(PhonePinValidator.isValidPin("1234"))
    assertTrue(PhonePinValidator.isValidPin("123456"))
    assertFalse(PhonePinValidator.isValidPin("123"))
    assertFalse(PhonePinValidator.isValidPin("1234567"))
    assertFalse(PhonePinValidator.isValidPin("12ab"))
  }

  @Test
  fun filterWorkers_respectsMyCityOutstationAndAvailability() {
    val user =
      UserSession(
        fullName = "Vikram",
        phone = "9876543210",
        preferredState = "Odisha",
        preferredCity = "Rourkela",
      )
    val workers =
      listOf(
        WorkerProfile(
          id = "1",
          name = "Suresh",
          phone = "9000000001",
          skill = "MIG Welder",
          state = "Odisha",
          city = "Rourkela",
          isAvailable = true,
        ),
        WorkerProfile(
          id = "2",
          name = "Mahesh",
          phone = "9000000002",
          skill = "Arc Welder",
          state = "Odisha",
          city = "Angul",
          outstationReady = true,
          isAvailable = false,
        ),
        WorkerProfile(
          id = "3",
          name = "Ramesh",
          phone = "9000000003",
          skill = "MIG Welder",
          state = "Gujarat",
          city = "Surat",
          outstationReady = false,
          isAvailable = true,
        ),
        WorkerProfile(
          id = "4",
          name = "Blocked Worker",
          phone = "9000000004",
          skill = "MIG Welder",
          state = "Odisha",
          city = "Rourkela",
          isAvailable = true,
          isBlocked = true,
        ),
      )

    val myCityAll =
      KaamFilterEngine.filterWorkers(
        workers,
        KaamFilterState(locationScope = LocationScope.MY_CITY),
        user,
      )
    assertEquals(listOf("1", "2"), myCityAll.map { it.id })

    val myCityAvailableOnly =
      KaamFilterEngine.filterWorkers(
        workers,
        KaamFilterState(
          locationScope = LocationScope.MY_CITY,
          onlyAvailableWorkers = true,
        ),
        user,
      )
    assertEquals(listOf("1"), myCityAvailableOnly.map { it.id })

    val allIndiaMig =
      KaamFilterEngine.filterWorkers(
        workers,
        KaamFilterState(
          locationScope = LocationScope.ALL_INDIA,
          filterState = "Gujarat",
          workerSkillFilter = "MIG Welder",
        ),
        user,
      )
    assertEquals(listOf("3"), allIndiaMig.map { it.id })
  }

  @Test
  fun filterContractors_respectsHiringToggleTradesAndBlockedFlag() {
    val user = UserSession(preferredState = "Odisha", preferredCity = "Rourkela")
    val contractors =
      listOf(
        ContractorProfile(
          id = "c1",
          name = "Rakesh Enterprises",
          phone = "9111111111",
          tradesNeeded = listOf("MIG Welder", "Rigger"),
          state = "Odisha",
          city = "Rourkela",
          isHiring = true,
        ),
        ContractorProfile(
          id = "c2",
          name = "Steel Works",
          phone = "9222222222",
          tradesNeeded = listOf("Pipe / Structure Fitter"),
          state = "Odisha",
          city = "Rourkela",
          isHiring = false,
        ),
        ContractorProfile(
          id = "c3",
          name = "Blocked Contractor",
          phone = "9333333333",
          tradesNeeded = listOf("MIG Welder"),
          state = "Odisha",
          city = "Rourkela",
          isHiring = true,
          isBlocked = true,
        ),
      )

    val onlyHiring =
      KaamFilterEngine.filterContractors(
        contractors,
        KaamFilterState(onlyHiringContractors = true),
        user,
      )
    assertEquals(listOf("c1"), onlyHiring.map { it.id })

    val fitterFilter =
      KaamFilterEngine.filterContractors(
        contractors,
        KaamFilterState(contractorTradeFilter = "Fitter"),
        user,
      )
    assertEquals(listOf("c2"), fitterFilter.map { it.id })
  }

  @Test
  fun filterLiveRequests_hidesExpiredSkippedReportedAndClosed() {
    val now = 1_000_000_000L
    val user = UserSession(fullName = "Ajay", phone = "9876543210", preferredCity = "Rourkela")
    val requests =
      listOf(
        LiveRequest(
          id = "recent",
          contractorName = "A",
          contractorPhone = "9000000010",
          city = "Rourkela",
          createdAtMs = now - 60_000L,
        ),
        LiveRequest(
          id = "expired",
          contractorName = "B",
          contractorPhone = "9000000011",
          city = "Rourkela",
          createdAtMs = now - KaamConstants.SIX_HOURS_MS - 1_000L,
        ),
        LiveRequest(
          id = "closed",
          contractorName = "C",
          contractorPhone = "9000000012",
          city = "Rourkela",
          status = "closed",
          createdAtMs = now - 10_000L,
        ),
        LiveRequest(
          id = "accepted_even_if_older",
          contractorName = "D",
          contractorPhone = "9000000013",
          city = "Patna",
          acceptedWorkers = listOf(AcceptedWorker(name = "Ajay", phone = "9876543210")),
          createdAtMs = now - KaamConstants.SIX_HOURS_MS - 1_000L,
        ),
      )

    val visible =
      KaamFilterEngine.filterVisibleLiveRequests(
        requests = requests,
        f = KaamFilterState(locationScope = LocationScope.MY_CITY),
        user = user,
        skipped = setOf("skipped_id"),
        reported = emptySet(),
        nowMs = now,
      )

    assertEquals(listOf("recent", "accepted_even_if_older"), visible.map { it.id })
  }

  @Test
  fun liveRequest_slotCapacityMatchesConfirmedCount() {
    val open = LiveRequest(requiredCount = 5, confirmedCount = 4)
    val full = LiveRequest(requiredCount = 5, confirmedCount = 5)
    assertFalse(open.isFilled)
    assertTrue(full.isFilled)
  }

  @Test
  fun bilingualStrings_provideBothEnglishAndHindiLabels() {
    val en = AppStringsProvider.get(AppLanguage.ENGLISH)
    val hi = AppStringsProvider.get(AppLanguage.HINDI)
    assertEquals("Kaam Connect", en.appName)
    assertEquals("काम कनेक्ट", hi.appName)
    assertTrue(hi.tagline.isNotBlank())
    assertTrue(hi.tabLiveDuty.isNotBlank())
    assertTrue(hi.acceptJob.isNotBlank())
  }

  @Test
  fun adminSecurityRules_lockoutTimerAndPasswordChangeValidation() {
    val now = 2_000_000_000L
    val lockedUntil = now + AdminSecurityRules.LOCKOUT_DURATION_MS
    assertTrue(AdminSecurityRules.isLockedOut(lockedUntil, now))
    assertEquals(900L, AdminSecurityRules.remainingLockSeconds(lockedUntil, now))
    assertFalse(AdminSecurityRules.isLockedOut(now - 1L, now))
    assertEquals(0L, AdminSecurityRules.remainingLockSeconds(now - 1L, now))

    assertTrue(AdminSecurityRules.isValidOwnerPasswordChange("owner99", "owner99"))
    assertFalse(AdminSecurityRules.isValidOwnerPasswordChange("12345", "12345"))
    assertFalse(AdminSecurityRules.isValidOwnerPasswordChange("owner99", "owner98"))
  }

  @Test
  fun adminSecurityRules_mergeDirectoryUsersCombinesRolesPinsAndFlags() {
    val users =
      listOf(
        RawUserAccount(
          docId = "phone_9876543210",
          uid = "phone_9876543210",
          fullName = "Suresh Yadav",
          phone = "9876543210",
          pin = "4321",
          isVerified = false,
          isBlocked = false,
          createdAtMs = 100L,
        ),
        RawUserAccount(
          docId = "google_xyz",
          uid = "google_xyz",
          fullName = "Anita Google",
          phone = "",
          email = "anita@example.com",
          authMethod = "google",
          createdAtMs = 200L,
        ),
      )
    val workers =
      listOf(
        WorkerProfile(
          id = "w1",
          name = "Suresh Yadav",
          phone = "9876543210",
          skill = "MIG Welder",
          city = "Rourkela",
          state = "Odisha",
          isOnline = true,
          isVerified = true,
          createdAtMs = 150L,
        )
      )
    val contractors =
      listOf(
        ContractorProfile(
          id = "c1",
          name = "Suresh Contractors",
          phone = "9876543210",
          tradesNeeded = listOf("Pipe / Structure Fitter"),
          city = "Rourkela",
          state = "Odisha",
          isBlocked = true,
          createdAtMs = 180L,
        )
      )

    val merged = AdminSecurityRules.mergeDirectoryUsers(users, workers, contractors)
    assertEquals(2, merged.size)

    val suresh = merged.first { it.phone == "9876543210" }
    assertEquals("Worker & Contractor", suresh.roleSummary)
    assertEquals("4321", suresh.pin)
    assertTrue(suresh.isVerified)
    assertTrue(suresh.isBlocked)
    assertTrue(suresh.isOnline)
    assertTrue(suresh.skillsSummary.contains("MIG Welder"))

    val googleUser = merged.first { it.userDocId == "google_xyz" }
    assertEquals("Google User", googleUser.roleSummary)
    assertEquals("anita@example.com", googleUser.email)
  }
}
