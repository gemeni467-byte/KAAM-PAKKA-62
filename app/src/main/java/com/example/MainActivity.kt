package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.Engineering
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.FirebaseProvider
import com.example.model.AppLanguage
import com.example.model.AppStringsProvider
import com.example.model.MainTab
import com.example.model.UiStrings
import com.example.ui.components.ChangeMyCityDialog
import com.example.ui.components.ContractorRegistrationDialog
import com.example.ui.components.JoinLoginDialog
import com.example.ui.components.KaamTopHeader
import com.example.ui.components.WorkerRegistrationDialog
import com.example.ui.screens.AdminPanelRoute
import com.example.ui.screens.ContractorsListScreen
import com.example.ui.screens.KaamSplashScreen
import com.example.ui.screens.LandingLoginScreen
import com.example.ui.screens.LiveDutyScreen
import com.example.ui.screens.MyAccountScreen
import com.example.ui.screens.WorkersListScreen
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.KaamConnectTheme
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.OnCrimsonContainer
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateTextSecondary
import com.example.util.IntentUtils
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.KaamConnectViewModel
import kotlinx.coroutines.delay

enum class AppLaunchStage {
  SPLASH,
  LANDING_LOGIN,
  DASHBOARD,
  ADMIN_PANEL,
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    FirebaseProvider.getOrInitApp(applicationContext)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
    )
    setContent {
      KaamConnectRoot()
    }
  }
}

@Composable
fun KaamConnectRoot(
  viewModel: KaamConnectViewModel = viewModel(),
  adminViewModel: AdminViewModel = viewModel(),
) {
  val session by viewModel.session.collectAsStateWithLifecycle()
  val isSessionHydrated by viewModel.isSessionHydrated.collectAsStateWithLifecycle()
  val language by viewModel.language.collectAsStateWithLifecycle()
  val authUiState by viewModel.authUiState.collectAsStateWithLifecycle()
  val strings = remember(language) { AppStringsProvider.get(language) }

  val allWorkers by viewModel.allWorkers.collectAsStateWithLifecycle()
  val allContractors by viewModel.allContractors.collectAsStateWithLifecycle()
  val visibleLiveRequests by viewModel.visibleLiveRequests.collectAsStateWithLifecycle()

  var launchStage by rememberSaveable { mutableStateOf(AppLaunchStage.SPLASH) }
  var minSplashElapsed by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    viewModel.checkPendingGoogleSignIn(
      onSuccess = {
        if (launchStage != AppLaunchStage.ADMIN_PANEL) {
          launchStage = AppLaunchStage.DASHBOARD
        }
      }
    )
    delay(950L)
    minSplashElapsed = true
  }

  LaunchedEffect(minSplashElapsed, isSessionHydrated) {
    if (launchStage == AppLaunchStage.SPLASH && minSplashElapsed && isSessionHydrated) {
      launchStage =
        if (session.isLoggedIn) AppLaunchStage.DASHBOARD else AppLaunchStage.LANDING_LOGIN
    }
  }

  LaunchedEffect(session.isLoggedIn, launchStage) {
    if (launchStage == AppLaunchStage.LANDING_LOGIN && session.isLoggedIn) {
      launchStage = AppLaunchStage.DASHBOARD
    }
  }

  KaamConnectTheme(useHindiTypography = language == AppLanguage.HINDI) {
    Crossfade(targetState = launchStage, label = "kaam_launch_stage") { stage ->
      when (stage) {
        AppLaunchStage.SPLASH -> KaamSplashScreen(strings = strings)

        AppLaunchStage.LANDING_LOGIN ->
          LandingLoginScreen(
            strings = strings,
            language = language,
            authUiState = authUiState,
            workersCount = allWorkers.count { it.isAvailable },
            contractorsCount = allContractors.count { it.isHiring },
            liveJobsCount = visibleLiveRequests.size,
            onToggleLanguage = viewModel::toggleLanguage,
            onSubmitPhonePin = { fullName, phone, pin ->
              viewModel.loginOrRegisterWithPhonePin(
                fullName = fullName,
                phone = phone,
                pin = pin,
                onSuccess = { launchStage = AppLaunchStage.DASHBOARD },
              )
            },
            onGoogleSignIn = { activity ->
              viewModel.signInWithGoogle(
                activity = activity,
                onSuccess = { launchStage = AppLaunchStage.DASHBOARD },
              )
            },
            onClearAuthError = viewModel::clearAuthError,
            onBrowseGuestClick = {
              launchStage = AppLaunchStage.DASHBOARD
            },
          )

        AppLaunchStage.DASHBOARD ->
          KaamConnectDashboard(
            viewModel = viewModel,
            strings = strings,
            language = language,
            onLoggedOutToLanding = { launchStage = AppLaunchStage.LANDING_LOGIN },
            onOpenAdminPanel = { launchStage = AppLaunchStage.ADMIN_PANEL },
          )

        AppLaunchStage.ADMIN_PANEL ->
          AdminPanelRoute(
            adminViewModel = adminViewModel,
            onExitToApp = { launchStage = AppLaunchStage.DASHBOARD },
          )
      }
    }
  }
}

@Composable
fun KaamConnectDashboard(
  viewModel: KaamConnectViewModel,
  strings: UiStrings,
  language: AppLanguage,
  onLoggedOutToLanding: () -> Unit,
  onOpenAdminPanel: () -> Unit,
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }

  val session by viewModel.session.collectAsStateWithLifecycle()
  val filters by viewModel.filters.collectAsStateWithLifecycle()
  val authUiState by viewModel.authUiState.collectAsStateWithLifecycle()
  val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
  val isDutyOnline by viewModel.isDutyOnline.collectAsStateWithLifecycle()
  val syncError by viewModel.syncError.collectAsStateWithLifecycle()

  val allWorkers by viewModel.allWorkers.collectAsStateWithLifecycle()
  val filteredWorkers by viewModel.filteredWorkers.collectAsStateWithLifecycle()
  val workersLoaded by viewModel.workersLoaded.collectAsStateWithLifecycle()
  val myWorkerProfile by viewModel.myWorkerProfile.collectAsStateWithLifecycle()

  val allContractors by viewModel.allContractors.collectAsStateWithLifecycle()
  val filteredContractors by viewModel.filteredContractors.collectAsStateWithLifecycle()
  val contractorsLoaded by viewModel.contractorsLoaded.collectAsStateWithLifecycle()
  val myContractorProfile by viewModel.myContractorProfile.collectAsStateWithLifecycle()

  val visibleLiveRequests by viewModel.visibleLiveRequests.collectAsStateWithLifecycle()
  val myPostedRequests by viewModel.myPostedRequests.collectAsStateWithLifecycle()
  val liveRequestsLoaded by viewModel.liveRequestsLoaded.collectAsStateWithLifecycle()

  var currentTab by rememberSaveable { mutableStateOf(MainTab.LIVE_DUTY) }
  var showLoginDialog by remember { mutableStateOf(false) }
  var showWorkerDialog by remember { mutableStateOf(false) }
  var editOwnWorker by remember { mutableStateOf(false) }
  var showContractorDialog by remember { mutableStateOf(false) }
  var editOwnContractor by remember { mutableStateOf(false) }
  var showChangeCityDialog by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    viewModel.messages.collect { message ->
      snackbarHostState.showSnackbar(message)
    }
  }

  LaunchedEffect(session.isLoggedIn) {
    if (session.isLoggedIn && showLoginDialog) {
      showLoginDialog = false
    }
  }

  BackHandler(enabled = currentTab != MainTab.LIVE_DUTY) {
    currentTab = MainTab.LIVE_DUTY
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 600.dp

    Scaffold(
      containerColor = SlateBackground,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      topBar = {
        KaamTopHeader(
          session = session,
          strings = strings,
          language = language,
          onToggleLanguage = viewModel::toggleLanguage,
          onShareClick = { IntentUtils.shareApp(context) },
          onLoginClick = {
            if (session.isLoggedIn) {
              currentTab = MainTab.MY_ACCOUNT
            } else {
              showLoginDialog = true
            }
          },
        )
      },
      bottomBar = {
        if (!useNavigationRail) {
          KaamBottomBar(
            currentTab = currentTab,
            strings = strings,
            onTabSelected = { currentTab = it },
          )
        }
      },
    ) { innerPadding ->
      Row(
        modifier =
          Modifier.fillMaxSize()
            .padding(innerPadding)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
      ) {
        if (useNavigationRail) {
          KaamNavRail(
            currentTab = currentTab,
            strings = strings,
            onTabSelected = { currentTab = it },
          )
        }

        Column(modifier = Modifier.fillMaxSize()) {
          if (syncError != null) {
            Surface(
              color = CrimsonContainer,
              contentColor = OnCrimsonContainer,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = "Cloud Sync Notice: $syncError",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
              )
            }
          }

          Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
          ) {
            when (currentTab) {
              MainTab.LIVE_DUTY ->
                LiveDutyScreen(
                  visibleRequests = visibleLiveRequests,
                  myPostedRequests = myPostedRequests,
                  availableWorkersCount = allWorkers.count { it.isAvailable },
                  hiringContractorsCount = allContractors.count { it.isHiring },
                  strings = strings,
                  session = session,
                  isDutyOnline = isDutyOnline,
                  filters = filters,
                  isLoaded = liveRequestsLoaded,
                  isBusy = isBusy,
                  onToggleDutyOnline = viewModel::toggleDutyOnline,
                  onScopeChange = viewModel::setLocationScope,
                  onAcceptRequest = viewModel::acceptLiveRequest,
                  onSkipRequest = viewModel::skipLiveRequest,
                  onReportRequest = viewModel::reportLiveRequest,
                  onCreateRequest = viewModel::createLiveRequest,
                  onCloseRequest = viewModel::closeLiveRequest,
                  onRequireLoginClick = { showLoginDialog = true },
                  onRegisterWorkerClick = {
                    editOwnWorker = false
                    showWorkerDialog = true
                  },
                  onNavigateToWorkers = { currentTab = MainTab.WORKERS },
                  onNavigateToContractors = { currentTab = MainTab.CONTRACTORS },
                )

              MainTab.WORKERS ->
                WorkersListScreen(
                  workers = filteredWorkers,
                  myWorkerProfile = myWorkerProfile,
                  session = session,
                  filters = filters,
                  isLoaded = workersLoaded,
                  onRegisterClick = {
                    editOwnWorker = false
                    showWorkerDialog = true
                  },
                  onToggleMyAvailability = viewModel::toggleMyWorkerAvailability,
                  onFilterScopeChange = viewModel::setLocationScope,
                  onFilterStateChange = viewModel::setFilterState,
                  onFilterCityChange = viewModel::setFilterCity,
                  onSkillFilterChange = viewModel::setWorkerSkillFilter,
                  onOnlyAvailableChange = viewModel::setOnlyAvailableWorkers,
                  onEditMyCityClick = { showChangeCityDialog = true },
                )

              MainTab.CONTRACTORS ->
                ContractorsListScreen(
                  contractors = filteredContractors,
                  myContractorProfile = myContractorProfile,
                  session = session,
                  filters = filters,
                  isLoaded = contractorsLoaded,
                  onRegisterClick = {
                    editOwnContractor = false
                    showContractorDialog = true
                  },
                  onToggleMyHiring = viewModel::toggleMyContractorHiring,
                  onFilterScopeChange = viewModel::setLocationScope,
                  onFilterStateChange = viewModel::setFilterState,
                  onFilterCityChange = viewModel::setFilterCity,
                  onTradeFilterChange = viewModel::setContractorTradeFilter,
                  onOnlyHiringChange = viewModel::setOnlyHiringContractors,
                  onEditMyCityClick = { showChangeCityDialog = true },
                )

              MainTab.MY_ACCOUNT ->
                MyAccountScreen(
                  session = session,
                  strings = strings,
                  authUiState = authUiState,
                  myWorkerProfile = myWorkerProfile,
                  myContractorProfile = myContractorProfile,
                  isDutyOnline = isDutyOnline,
                  onSubmitPhonePin = { fullName, phone, pin ->
                    viewModel.loginOrRegisterWithPhonePin(
                      fullName = fullName,
                      phone = phone,
                      pin = pin,
                    )
                  },
                  onGoogleSignIn = { activity ->
                    viewModel.signInWithGoogle(activity = activity)
                  },
                  onClearAuthError = viewModel::clearAuthError,
                  onLogout = {
                    viewModel.logout()
                    onLoggedOutToLanding()
                  },
                  onEditMyCityClick = { showChangeCityDialog = true },
                  onOpenWorkerRegister = { editExisting ->
                    editOwnWorker = editExisting
                    showWorkerDialog = true
                  },
                  onOpenContractorRegister = { editExisting ->
                    editOwnContractor = editExisting
                    showContractorDialog = true
                  },
                  onToggleWorkerAvailable = viewModel::toggleMyWorkerAvailability,
                  onToggleWorkerOnline = viewModel::toggleDutyOnline,
                  onToggleContractorHiring = viewModel::toggleMyContractorHiring,
                  onOpenAdminPanel = onOpenAdminPanel,
                )
            }
          }
        }
      }
    }
  }

  if (showLoginDialog) {
    JoinLoginDialog(
      initialSession = session,
      authUiState = authUiState,
      strings = strings,
      onDismiss = { showLoginDialog = false },
      onSubmitPhonePin = { fullName, phone, pin ->
        viewModel.loginOrRegisterWithPhonePin(
          fullName = fullName,
          phone = phone,
          pin = pin,
          onSuccess = { showLoginDialog = false },
        )
      },
      onGoogleSignIn = { activity ->
        viewModel.signInWithGoogle(
          activity = activity,
          onSuccess = { showLoginDialog = false },
        )
      },
      onClearAuthError = viewModel::clearAuthError,
    )
  }

  if (showChangeCityDialog) {
    ChangeMyCityDialog(
      initialState = session.preferredState,
      initialCity = session.preferredCity,
      onDismiss = { showChangeCityDialog = false },
      onSave = { state, city -> viewModel.updatePreferredLocation(state, city) },
    )
  }

  if (showWorkerDialog) {
    WorkerRegistrationDialog(
      initialProfile = if (editOwnWorker) myWorkerProfile else null,
      session = session,
      isBusy = isBusy,
      onDismiss = { showWorkerDialog = false },
      onSave = { profile ->
        viewModel.saveWorkerProfile(profile) {
          showWorkerDialog = false
        }
      },
    )
  }

  if (showContractorDialog) {
    ContractorRegistrationDialog(
      initialProfile = if (editOwnContractor) myContractorProfile else null,
      session = session,
      isBusy = isBusy,
      onDismiss = { showContractorDialog = false },
      onSave = { profile ->
        viewModel.saveContractorProfile(profile) {
          showContractorDialog = false
        }
      },
    )
  }
}

private fun MainTab.localizedLabel(strings: UiStrings): String =
  when (this) {
    MainTab.LIVE_DUTY -> strings.tabLiveDuty
    MainTab.WORKERS -> strings.tabWorkers
    MainTab.CONTRACTORS -> strings.tabContractors
    MainTab.MY_ACCOUNT -> strings.tabAccount
  }

@Composable
private fun KaamBottomBar(
  currentTab: MainTab,
  strings: UiStrings,
  onTabSelected: (MainTab) -> Unit,
) {
  NavigationBar(
    containerColor = Color.White,
    tonalElevation = 6.dp,
    windowInsets = WindowInsets.navigationBars,
  ) {
    MainTab.entries.forEach { tab ->
      val selected = currentTab == tab
      val tabLabel = tab.localizedLabel(strings)
      val icon =
        when (tab) {
          MainTab.LIVE_DUTY -> if (selected) Icons.Rounded.Bolt else Icons.Outlined.Bolt
          MainTab.WORKERS ->
            if (selected) Icons.Rounded.Engineering else Icons.Outlined.Engineering
          MainTab.CONTRACTORS ->
            if (selected) Icons.Rounded.BusinessCenter else Icons.Outlined.BusinessCenter
          MainTab.MY_ACCOUNT -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
        }

      NavigationBarItem(
        selected = selected,
        onClick = { onTabSelected(tab) },
        icon = { Icon(imageVector = icon, contentDescription = tabLabel) },
        label = {
          Text(
            text = tabLabel,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        colors =
          NavigationBarItemDefaults.colors(
            selectedIconColor = NavyDeep,
            selectedTextColor = NavyDeep,
            indicatorColor = AmberContainer,
            unselectedIconColor = SlateTextSecondary,
            unselectedTextColor = SlateTextSecondary,
          ),
        modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
      )
    }
  }
}

@Composable
private fun KaamNavRail(
  currentTab: MainTab,
  strings: UiStrings,
  onTabSelected: (MainTab) -> Unit,
) {
  NavigationRail(
    containerColor = Color.White,
    windowInsets = WindowInsets.navigationBars,
    modifier = Modifier.fillMaxHeight(),
  ) {
    MainTab.entries.forEach { tab ->
      val selected = currentTab == tab
      val tabLabel = tab.localizedLabel(strings)
      val icon =
        when (tab) {
          MainTab.LIVE_DUTY -> if (selected) Icons.Rounded.Bolt else Icons.Outlined.Bolt
          MainTab.WORKERS ->
            if (selected) Icons.Rounded.Engineering else Icons.Outlined.Engineering
          MainTab.CONTRACTORS ->
            if (selected) Icons.Rounded.BusinessCenter else Icons.Outlined.BusinessCenter
          MainTab.MY_ACCOUNT -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
        }

      NavigationRailItem(
        selected = selected,
        onClick = { onTabSelected(tab) },
        icon = { Icon(imageVector = icon, contentDescription = tabLabel) },
        label = {
          Text(
            text = tabLabel,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
          )
        },
        colors =
          NavigationRailItemDefaults.colors(
            selectedIconColor = NavyDeep,
            selectedTextColor = AmberPrimary,
            indicatorColor = AmberContainer,
          ),
      )
    }
  }
}
