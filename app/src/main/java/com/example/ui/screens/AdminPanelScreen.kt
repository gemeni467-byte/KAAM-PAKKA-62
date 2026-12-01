package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AdminDashboardTab
import com.example.model.AdminLoginTab
import com.example.model.AdminRole
import com.example.model.AdminSession
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CrimsonBusy
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyMuted
import com.example.ui.theme.NavySurface
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnCrimsonContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextSecondary
import com.example.viewmodel.AdminLockUiState
import com.example.viewmodel.AdminOverviewStats
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.PhonePinValidator

@Composable
fun AdminPanelRoute(
  adminViewModel: AdminViewModel,
  onExitToApp: () -> Unit,
) {
  val adminSession by adminViewModel.adminSession.collectAsStateWithLifecycle()
  val lockUiState by adminViewModel.lockUiState.collectAsStateWithLifecycle()
  val overviewStats by adminViewModel.overviewStats.collectAsStateWithLifecycle()
  val adminUsers by adminViewModel.filteredAdminUsers.collectAsStateWithLifecycle()
  val userSearchQuery by adminViewModel.userSearchQuery.collectAsStateWithLifecycle()
  val userFilter by adminViewModel.userFilter.collectAsStateWithLifecycle()
  val allJobs by adminViewModel.allAdminJobs.collectAsStateWithLifecycle()
  val complaints by adminViewModel.complaints.collectAsStateWithLifecycle()
  val staffAdmins by adminViewModel.staffAdmins.collectAsStateWithLifecycle()
  val auditLogs by adminViewModel.auditLogs.collectAsStateWithLifecycle()
  val isActionBusy by adminViewModel.isActionBusy.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(Unit) {
    adminViewModel.messages.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  BackHandler {
    adminViewModel.lockAndExitAdmin()
    onExitToApp()
  }

  Scaffold(
    containerColor = SlateBackground,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
      if (!adminSession.isUnlocked) {
        AdminLockScreen(
          lockUiState = lockUiState,
          onOwnerLogin = adminViewModel::loginAsOwner,
          onStaffLogin = adminViewModel::loginAsStaff,
          onClearError = adminViewModel::clearLockError,
          onBackClick = {
            adminViewModel.lockAndExitAdmin()
            onExitToApp()
          },
        )
      } else {
        var selectedTab by rememberSaveable { mutableStateOf(AdminDashboardTab.OVERVIEW) }
        val availableTabs =
          remember(adminSession.isSuperOwner) {
            if (adminSession.isSuperOwner) {
              AdminDashboardTab.entries
            } else {
              listOf(
                AdminDashboardTab.OVERVIEW,
                AdminDashboardTab.ALL_USERS,
                AdminDashboardTab.JOBS_AND_COMPLAINTS,
              )
            }
          }

        LaunchedEffect(adminSession.isSuperOwner) {
          if (!adminSession.isSuperOwner && selectedTab == AdminDashboardTab.SECURITY_SETTINGS) {
            selectedTab = AdminDashboardTab.OVERVIEW
          }
        }

        Column(modifier = Modifier.fillMaxSize()) {
          AdminUnlockedTopBar(
            adminSession = adminSession,
            onLockAndExit = {
              adminViewModel.lockAndExitAdmin()
              onExitToApp()
            },
          )

          ScrollableTabRow(
            selectedTabIndex = availableTabs.indexOf(selectedTab).coerceAtLeast(0),
            containerColor = Color.White,
            contentColor = NavyDeep,
            edgePadding = 12.dp,
          ) {
            availableTabs.forEach { tab ->
              Tab(
                selected = selectedTab == tab,
                onClick = { selectedTab = tab },
                text = {
                  Text(
                    text = tab.displayTitle(),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}"),
              )
            }
          }

          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab) {
              AdminDashboardTab.OVERVIEW ->
                AdminOverviewTab(
                  adminSession = adminSession,
                  stats = overviewStats,
                )

              AdminDashboardTab.ALL_USERS ->
                AdminAllUsersTab(
                  adminSession = adminSession,
                  users = adminUsers,
                  searchQuery = userSearchQuery,
                  selectedFilter = userFilter,
                  isBusy = isActionBusy,
                  onSearchChange = adminViewModel::setUserSearchQuery,
                  onFilterChange = adminViewModel::setUserFilter,
                  onToggleVerify = adminViewModel::toggleVerifyUser,
                  onToggleBlock = adminViewModel::toggleBlockUser,
                )

              AdminDashboardTab.JOBS_AND_COMPLAINTS ->
                AdminJobsAndComplaintsTab(
                  adminSession = adminSession,
                  jobs = allJobs,
                  complaints = complaints,
                  isBusy = isActionBusy,
                  onDeleteJob = adminViewModel::deleteJob,
                  onToggleComplaintStatus = adminViewModel::toggleComplaintStatus,
                )

              AdminDashboardTab.SECURITY_SETTINGS ->
                if (adminSession.isSuperOwner) {
                  AdminSecuritySettingsTab(
                    staffAdmins = staffAdmins,
                    auditLogs = auditLogs,
                    isBusy = isActionBusy,
                    onChangeOwnerPassword = adminViewModel::changeOwnerPassword,
                    onSaveStaffAdmin = adminViewModel::saveStaffAdmin,
                    onToggleStaffActive = adminViewModel::toggleStaffAdminActive,
                    onDeleteStaffAdmin = adminViewModel::deleteStaffAdmin,
                  )
                }
            }
          }
        }
      }
    }
  }
}

private fun AdminDashboardTab.displayTitle(): String =
  when (this) {
    AdminDashboardTab.OVERVIEW -> "Overview • लाइव हिसाब"
    AdminDashboardTab.ALL_USERS -> "All Users • सभी यूज़र्स"
    AdminDashboardTab.JOBS_AND_COMPLAINTS -> "Jobs & Complaints • शिकायतें"
    AdminDashboardTab.SECURITY_SETTINGS -> "Security & Settings • सुरक्षा"
  }

@Composable
private fun AdminLockScreen(
  lockUiState: AdminLockUiState,
  onOwnerLogin: (String) -> Unit,
  onStaffLogin: (String, String) -> Unit,
  onClearError: () -> Unit,
  onBackClick: () -> Unit,
) {
  var activeTab by rememberSaveable { mutableStateOf(AdminLoginTab.OWNER) }
  var ownerPassword by remember { mutableStateOf("") }
  var ownerPasswordVisible by remember { mutableStateOf(false) }

  var staffPhone by remember { mutableStateOf("") }
  var staffPin by remember { mutableStateOf("") }
  var staffPinVisible by remember { mutableStateOf(false) }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(SlateBackground)
        .verticalScroll(rememberScrollState())
        .imePadding(),
  ) {
    Surface(
      color = NavyDeep,
      contentColor = Color.White,
      shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .windowInsetsPadding(
              WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          OutlinedButton(
            onClick = onBackClick,
            border = BorderStroke(1.dp, NavyMuted),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            modifier = Modifier.heightIn(min = 44.dp).testTag("admin_lock_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Back",
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Back")
          }

          Surface(
            color = NavySurface,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, AmberBright.copy(alpha = 0.5f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = AmberBright,
                modifier = Modifier.size(15.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = "HIGH SECURITY GATE",
                style = MaterialTheme.typography.labelSmall,
                color = AmberBright,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.AdminPanelSettings,
            contentDescription = null,
            tint = AmberBright,
            modifier = Modifier.size(32.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text(
              text = "Admin Security Gate • एडमिन लॉक",
              style = MaterialTheme.typography.titleLarge,
              color = Color.White,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Authorized Owner or Staff Admin login required",
              style = MaterialTheme.typography.bodySmall,
              color = Color(0xFFCBD5E1),
            )
          }
        }
      }
    }

    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      if (lockUiState.isLockedOut) {
        val mins = lockUiState.remainingSeconds / 60
        val secs = lockUiState.remainingSeconds % 60
        val formattedTime = "%02d:%02d".format(mins, secs)

        Surface(
          color = CrimsonContainer,
          contentColor = OnCrimsonContainer,
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(1.5.dp, CrimsonBusy),
          modifier = Modifier.fillMaxWidth().testTag("admin_lockout_banner"),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.LockClock,
              contentDescription = null,
              tint = CrimsonBusy,
              modifier = Modifier.size(32.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
              Text(
                text = "सुरक्षा कारणों से 15 मिनट के लिए लॉक किया गया है",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "Locked after 5 wrong attempts. Retry in $formattedTime",
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        }
      }

      Surface(
        color = Color.White,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, SlateBorder),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          TabRow(
            selectedTabIndex = if (activeTab == AdminLoginTab.OWNER) 0 else 1,
            containerColor = SlateBackground,
            contentColor = NavyDeep,
          ) {
            Tab(
              selected = activeTab == AdminLoginTab.OWNER,
              onClick = {
                activeTab = AdminLoginTab.OWNER
                onClearError()
              },
              text = {
                Text(
                  text = "Owner Login\n(मालिक लॉगिन)",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                )
              },
              modifier = Modifier.testTag("admin_gate_owner_tab"),
            )
            Tab(
              selected = activeTab == AdminLoginTab.STAFF,
              onClick = {
                activeTab = AdminLoginTab.STAFF
                onClearError()
              },
              text = {
                Text(
                  text = "Staff Admin Login\n(स्टाफ एडमिन)",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                )
              },
              modifier = Modifier.testTag("admin_gate_staff_tab"),
            )
          }

          if (activeTab == AdminLoginTab.OWNER) {
            OutlinedTextField(
              value = ownerPassword,
              onValueChange = {
                ownerPassword = it
                onClearError()
              },
              label = { Text("Master Owner Password • मालिक पासवर्ड *") },
              placeholder = { Text("Enter Master Owner Password") },
              leadingIcon = {
                Icon(imageVector = Icons.Rounded.Security, contentDescription = null, tint = NavyDeep)
              },
              trailingIcon = {
                IconButton(onClick = { ownerPasswordVisible = !ownerPasswordVisible }) {
                  Icon(
                    imageVector =
                      if (ownerPasswordVisible) Icons.Rounded.VisibilityOff
                      else Icons.Rounded.Visibility,
                    contentDescription =
                      if (ownerPasswordVisible) "Hide Password" else "Show Password",
                  )
                }
              },
              visualTransformation =
                if (ownerPasswordVisible) VisualTransformation.None
                else PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
              singleLine = true,
              enabled = !lockUiState.isLockedOut && !lockUiState.isAuthenticating,
              modifier = Modifier.fillMaxWidth().testTag("admin_owner_password_input"),
            )
          } else {
            OutlinedTextField(
              value = staffPhone,
              onValueChange = { input ->
                staffPhone = PhonePinValidator.sanitizeIndianMobile(input).take(10)
                onClearError()
              },
              label = { Text("Staff 10-Digit Mobile Number *") },
              prefix = { Text("+91 ") },
              leadingIcon = {
                Icon(imageVector = Icons.Rounded.Phone, contentDescription = null, tint = NavyDeep)
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
              singleLine = true,
              enabled = !lockUiState.isLockedOut && !lockUiState.isAuthenticating,
              modifier = Modifier.fillMaxWidth().testTag("admin_staff_phone_input"),
            )

            OutlinedTextField(
              value = staffPin,
              onValueChange = { input ->
                staffPin = input.filter { it.isDigit() }.take(6)
                onClearError()
              },
              label = { Text("Staff PIN (4-6 digits) *") },
              leadingIcon = {
                Icon(imageVector = Icons.Rounded.Pin, contentDescription = null, tint = NavyDeep)
              },
              trailingIcon = {
                IconButton(onClick = { staffPinVisible = !staffPinVisible }) {
                  Icon(
                    imageVector =
                      if (staffPinVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (staffPinVisible) "Hide PIN" else "Show PIN",
                  )
                }
              },
              visualTransformation =
                if (staffPinVisible) VisualTransformation.None else PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
              singleLine = true,
              enabled = !lockUiState.isLockedOut && !lockUiState.isAuthenticating,
              modifier = Modifier.fillMaxWidth().testTag("admin_staff_pin_input"),
            )
          }

          AnimatedVisibility(visible = !lockUiState.errorMessage.isNullOrBlank()) {
            Surface(
              color = CrimsonContainer,
              contentColor = OnCrimsonContainer,
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, CrimsonBusy.copy(alpha = 0.4f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = lockUiState.errorMessage.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(12.dp),
              )
            }
          }

          Button(
            onClick = {
              if (activeTab == AdminLoginTab.OWNER) {
                onOwnerLogin(ownerPassword)
              } else {
                onStaffLogin(staffPhone, staffPin)
              }
            },
            enabled = !lockUiState.isLockedOut && !lockUiState.isAuthenticating,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = AmberPrimary,
                contentColor = Color.White,
              ),
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("admin_unlock_submit_button"),
          ) {
            if (lockUiState.isAuthenticating) {
              CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Verifying...", style = MaterialTheme.typography.labelLarge)
            } else {
              Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text =
                  if (activeTab == AdminLoginTab.OWNER) "Unlock as Owner • खोलें"
                  else "Unlock as Staff Admin • खोलें",
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AdminUnlockedTopBar(
  adminSession: AdminSession,
  onLockAndExit: () -> Unit,
) {
  Surface(
    color = NavyDeep,
    contentColor = Color.White,
    shadowElevation = 4.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
          )
          .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
          color =
            if (adminSession.role == AdminRole.SUPER_OWNER) AmberContainer
            else EmeraldContainer,
          contentColor =
            if (adminSession.role == AdminRole.SUPER_OWNER) OnAmberContainer
            else OnEmeraldContainer,
          shape = RoundedCornerShape(50),
        ) {
          Text(
            text =
              if (adminSession.role == AdminRole.SUPER_OWNER) "SUPER OWNER"
              else "STAFF ADMIN",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }

        Text(
          text = adminSession.actorName,
          style = MaterialTheme.typography.titleMedium,
          color = Color.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Spacer(modifier = Modifier.width(8.dp))

      Button(
        onClick = onLockAndExit,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = CrimsonBusy,
            contentColor = Color.White,
          ),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.heightIn(min = 44.dp).testTag("admin_lock_exit_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Lock,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("Lock / Exit Admin", style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminOverviewTab(
  adminSession: AdminSession,
  stats: AdminOverviewStats,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text(
        text = "Live System Overview • लाइव हिसाब",
        style = MaterialTheme.typography.headlineSmall,
      )
      Text(
        text = "Real-time counts synced from Cloud Firestore",
        style = MaterialTheme.typography.bodySmall,
        color = SlateTextSecondary,
      )
    }

    item {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        maxItemsInEachRow = 2,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        AdminStatCard(
          title = "Total Workers\nकुल कारीगर",
          value = stats.totalWorkers.toString(),
          icon = Icons.Rounded.Engineering,
          accentColor = NavyDeep,
          modifier = Modifier.weight(1f),
        )
        AdminStatCard(
          title = "Live Duty ON\nऑनलाइन कारीगर",
          value = stats.liveDutyOnWorkers.toString(),
          icon = Icons.Rounded.Bolt,
          accentColor = EmeraldSuccess,
          modifier = Modifier.weight(1f),
        )
        AdminStatCard(
          title = "Total Contractors\nकुल ठेकेदार",
          value = stats.totalContractors.toString(),
          icon = Icons.Rounded.BusinessCenter,
          accentColor = AmberPrimary,
          modifier = Modifier.weight(1f),
        )
        AdminStatCard(
          title = "Posted Jobs\nकुल जॉब्स",
          value = stats.totalPostedJobs.toString(),
          icon = Icons.Rounded.Work,
          accentColor = NavyDeep,
          modifier = Modifier.weight(1f),
        )
        AdminStatCard(
          title = "Open Complaints\nखुली शिकायतें",
          value = stats.openComplaints.toString(),
          icon = Icons.Rounded.ReportProblem,
          accentColor = CrimsonBusy,
          modifier = Modifier.weight(1f),
        )
        if (adminSession.isSuperOwner) {
          AdminStatCard(
            title = "Failed Alerts\nगलत लॉगिन प्रयास",
            value = stats.failedLoginAlerts.toString(),
            icon = Icons.Rounded.Warning,
            accentColor = CrimsonBusy,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun AdminStatCard(
  title: String,
  value: String,
  icon: ImageVector,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = Color.White,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, SlateBorder),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = accentColor,
        modifier = Modifier.size(22.dp),
      )
      Text(
        text = value,
        style = MaterialTheme.typography.headlineMedium,
        color = accentColor,
        fontWeight = FontWeight.ExtraBold,
      )
      Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = SlateTextSecondary,
      )
    }
  }
}
