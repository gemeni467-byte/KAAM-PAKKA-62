package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.AdminJobRecord
import com.example.model.AdminSession
import com.example.model.AdminUserRecord
import com.example.model.AdminUsersFilter
import com.example.model.AuditLogEntry
import com.example.model.ComplaintRecord
import com.example.model.StaffAdminAccount
import com.example.model.StaffAdminPermissions
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CrimsonBusy
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnCrimsonContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.SlateTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminAllUsersTab(
  adminSession: AdminSession,
  users: List<AdminUserRecord>,
  searchQuery: String,
  selectedFilter: AdminUsersFilter,
  isBusy: Boolean,
  onSearchChange: (String) -> Unit,
  onFilterChange: (AdminUsersFilter) -> Unit,
  onToggleVerify: (AdminUserRecord) -> Unit,
  onToggleBlock: (AdminUserRecord) -> Unit,
) {
  val canVerify = adminSession.isSuperOwner || adminSession.permissions.canVerifyUsers
  val canViewPins = adminSession.isSuperOwner || adminSession.permissions.canViewPins
  val canBlock = adminSession.isSuperOwner || adminSession.permissions.canBlockUsers

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchChange,
        label = { Text("Search Name, Mobile, City or Skill • खोजें") },
        leadingIcon = { Icon(imageVector = Icons.Rounded.Search, contentDescription = null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_users_search"),
      )
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AdminUsersFilter.entries.forEach { filter ->
          val label =
            when (filter) {
              AdminUsersFilter.ALL -> "All"
              AdminUsersFilter.WORKERS -> "Workers"
              AdminUsersFilter.CONTRACTORS -> "Contractors"
              AdminUsersFilter.BLOCKED -> "Blocked"
            }
          FilterChip(
            selected = selectedFilter == filter,
            onClick = { onFilterChange(filter) },
            label = { Text(label) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = NavyDeep,
                selectedLabelColor = Color.White,
              ),
          )
        }
      }
    }

    if (users.isEmpty()) {
      item {
        Text(
          text = "No matching users found in Firestore.",
          style = MaterialTheme.typography.bodyMedium,
          color = SlateTextSecondary,
          modifier = Modifier.padding(16.dp),
        )
      }
    } else {
      items(users, key = { it.keyId }) { user ->
        AdminUserCard(
          user = user,
          canVerify = canVerify,
          canViewPins = canViewPins,
          canBlock = canBlock,
          isBusy = isBusy,
          onToggleVerify = { onToggleVerify(user) },
          onToggleBlock = { onToggleBlock(user) },
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminUserCard(
  user: AdminUserRecord,
  canVerify: Boolean,
  canViewPins: Boolean,
  canBlock: Boolean,
  isBusy: Boolean,
  onToggleVerify: () -> Unit,
  onToggleBlock: () -> Unit,
) {
  Surface(
    color = Color.White,
    shape = RoundedCornerShape(16.dp),
    border =
      BorderStroke(
        width = if (user.isBlocked) 1.5.dp else 1.dp,
        color = if (user.isBlocked) CrimsonBusy else SlateBorder,
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = user.fullName.ifBlank { "Unnamed User" },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text =
              listOfNotNull(
                user.phone.takeIf { it.isNotBlank() }?.let { "+91 $it" },
                user.email.takeIf { it.isNotBlank() },
              ).joinToString(" • "),
            style = MaterialTheme.typography.bodySmall,
            color = SlateTextSecondary,
          )
        }
        StatusPill(
          text = user.roleSummary,
          containerColor = AmberContainer,
          contentColor = OnAmberContainer,
        )
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (user.city.isNotBlank()) {
          StatusPill(
            text = "${user.city}, ${user.state}",
            containerColor = SlateSurfaceVariant,
            contentColor = NavyDeep,
          )
        }
        if (user.isVerified) {
          StatusPill(
            text = "✓ Verified",
            containerColor = EmeraldContainer,
            contentColor = OnEmeraldContainer,
            dotColor = EmeraldSuccess,
          )
        }
        if (user.isBlocked) {
          StatusPill(
            text = "BLOCKED",
            containerColor = CrimsonContainer,
            contentColor = OnCrimsonContainer,
            dotColor = CrimsonBusy,
          )
        }
      }

      if (user.skillsSummary.isNotBlank()) {
        Text(
          text = "Skills: ${user.skillsSummary}",
          style = MaterialTheme.typography.bodySmall,
          color = NavyDeep,
        )
      }

      if (canViewPins && user.pin.isNotBlank()) {
        Surface(
          color = SlateSurfaceVariant,
          shape = RoundedCornerShape(8.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Key,
              contentDescription = null,
              tint = NavyDeep,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Saved Login PIN: ${user.pin}",
              style = MaterialTheme.typography.labelLarge,
              color = NavyDeep,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }

      if (canVerify || canBlock) {
        HorizontalDivider(color = SlateBorder)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (canVerify) {
            OutlinedButton(
              onClick = onToggleVerify,
              enabled = !isBusy,
              border =
                BorderStroke(
                  1.dp,
                  if (user.isVerified) SlateBorder else EmeraldSuccess,
                ),
              colors =
                ButtonDefaults.outlinedButtonColors(
                  contentColor = if (user.isVerified) NavyDeep else EmeraldSuccess,
                ),
              modifier = Modifier.weight(1f).heightIn(min = 46.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Verified,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = if (user.isVerified) "Unverify" else "Verify ✓",
                style = MaterialTheme.typography.labelMedium,
              )
            }
          }

          if (canBlock) {
            Button(
              onClick = onToggleBlock,
              enabled = !isBusy,
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = if (user.isBlocked) EmeraldSuccess else CrimsonBusy,
                  contentColor = Color.White,
                ),
              modifier = Modifier.weight(1f).heightIn(min = 46.dp),
            ) {
              Icon(
                imageVector =
                  if (user.isBlocked) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = if (user.isBlocked) "Unblock" else "Block User",
                style = MaterialTheme.typography.labelMedium,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun AdminJobsAndComplaintsTab(
  adminSession: AdminSession,
  jobs: List<AdminJobRecord>,
  complaints: List<ComplaintRecord>,
  isBusy: Boolean,
  onDeleteJob: (AdminJobRecord) -> Unit,
  onToggleComplaintStatus: (ComplaintRecord) -> Unit,
) {
  var showComplaints by rememberSaveable { mutableStateOf(false) }
  val canDeleteJobs = adminSession.isSuperOwner || adminSession.permissions.canDeleteJobs
  val canManageComplaints =
    adminSession.isSuperOwner || adminSession.permissions.canManageComplaints

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = !showComplaints,
          onClick = { showComplaints = false },
          label = { Text("Jobs (${jobs.size})") },
          modifier = Modifier.weight(1f),
        )
        FilterChip(
          selected = showComplaints,
          onClick = { showComplaints = true },
          label = { Text("Complaints (${complaints.size})") },
          modifier = Modifier.weight(1f),
        )
      }
    }

    if (!showComplaints) {
      if (jobs.isEmpty()) {
        item {
          Text(
            text = "No posted jobs found in Firestore.",
            style = MaterialTheme.typography.bodyMedium,
            color = SlateTextSecondary,
          )
        }
      } else {
        items(jobs, key = { "${it.sourceCollection}_${it.id}" }) { job ->
          Surface(
            color = Color.White,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = job.title,
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.weight(1f),
                )
                StatusPill(
                  text = job.sourceCollection,
                  containerColor = SlateSurfaceVariant,
                  contentColor = NavyDeep,
                )
              }
              Text(
                text =
                  "${job.contractorName} (+91 ${job.contractorPhone}) • ${job.city}, ${job.state}",
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary,
              )
              Text(
                text =
                  "₹${job.dailyWage}/day • Slots: ${job.confirmedCount}/${job.requiredCount} • Status: ${job.status}",
                style = MaterialTheme.typography.labelMedium,
                color = NavyDeep,
              )
              if (canDeleteJobs) {
                Button(
                  onClick = { onDeleteJob(job) },
                  enabled = !isBusy,
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = CrimsonBusy,
                      contentColor = Color.White,
                    ),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Delete Job / जॉब हटाएं", style = MaterialTheme.typography.labelMedium)
                }
              }
            }
          }
        }
      }
    } else {
      if (!canManageComplaints) {
        item {
          Surface(
            color = CrimsonContainer,
            contentColor = OnCrimsonContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "You do not have permission (canManageComplaints) to manage complaints.",
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(14.dp),
            )
          }
        }
      } else if (complaints.isEmpty()) {
        item {
          Text(
            text = "No complaints found in Firestore.",
            style = MaterialTheme.typography.bodyMedium,
            color = SlateTextSecondary,
          )
        }
      } else {
        items(complaints, key = { it.id }) { complaint ->
          val isResolved = complaint.status.equals("Resolved", ignoreCase = true)
          Surface(
            color = Color.White,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = complaint.reason,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.weight(1f),
                )
                StatusPill(
                  text = if (isResolved) "Resolved" else "Pending",
                  containerColor = if (isResolved) EmeraldContainer else CrimsonContainer,
                  contentColor = if (isResolved) OnEmeraldContainer else OnCrimsonContainer,
                )
              }
              if (complaint.targetInfo.isNotBlank()) {
                Text(
                  text = "Target: ${complaint.targetInfo}",
                  style = MaterialTheme.typography.bodySmall,
                  color = NavyDeep,
                )
              }
              Text(
                text = "Reporter: ${complaint.reporterName} (${complaint.reporterPhone})",
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary,
              )
              OutlinedButton(
                onClick = { onToggleComplaintStatus(complaint) },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
              ) {
                Text(
                  text = if (isResolved) "Reopen as Pending" else "Mark Resolved ✓",
                  style = MaterialTheme.typography.labelLarge,
                )
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminSecuritySettingsTab(
  staffAdmins: List<StaffAdminAccount>,
  auditLogs: List<AuditLogEntry>,
  isBusy: Boolean,
  onChangeOwnerPassword: (String, String, String, () -> Unit) -> Unit,
  onSaveStaffAdmin: (String, String, String, Boolean, StaffAdminPermissions, () -> Unit) -> Unit,
  onToggleStaffActive: (StaffAdminAccount) -> Unit,
  onDeleteStaffAdmin: (StaffAdminAccount) -> Unit,
) {
  var currentPass by remember { mutableStateOf("") }
  var newPass by remember { mutableStateOf("") }
  var confirmPass by remember { mutableStateOf("") }
  var showPassFields by remember { mutableStateOf(false) }

  var staffName by remember { mutableStateOf("") }
  var staffPhone by remember { mutableStateOf("") }
  var staffPin by remember { mutableStateOf("") }
  var staffActive by remember { mutableStateOf(true) }
  var permVerify by remember { mutableStateOf(true) }
  var permViewPins by remember { mutableStateOf(false) }
  var permBlock by remember { mutableStateOf(true) }
  var permDeleteJobs by remember { mutableStateOf(true) }
  var permComplaints by remember { mutableStateOf(true) }

  val timeFormatter = remember { SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // 1. Change Owner Password Form
    item {
      Surface(
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Change Owner Password • मालिक पासवर्ड बदलें",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { showPassFields = !showPassFields }) {
              Icon(
                imageVector =
                  if (showPassFields) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = "Toggle password visibility",
              )
            }
          }

          val vis =
            if (showPassFields) VisualTransformation.None else PasswordVisualTransformation()

          OutlinedTextField(
            value = currentPass,
            onValueChange = { currentPass = it },
            label = { Text("Current Owner Password *") },
            visualTransformation = vis,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = newPass,
            onValueChange = { newPass = it },
            label = { Text("New Password (min 6 chars) *") },
            visualTransformation = vis,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = confirmPass,
            onValueChange = { confirmPass = it },
            label = { Text("Confirm New Password *") },
            visualTransformation = vis,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          Button(
            onClick = {
              onChangeOwnerPassword(currentPass, newPass, confirmPass) {
                currentPass = ""
                newPass = ""
                confirmPass = ""
              }
            },
            enabled = !isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = NavyDeep),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          ) {
            Text("Update Owner Password", style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }

    // 2. Add New Staff Admin Manager
    item {
      Surface(
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.PersonAdd,
              contentDescription = null,
              tint = AmberPrimary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Staff Admin Manager • नया स्टाफ जोड़ें",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
          }

          OutlinedTextField(
            value = staffName,
            onValueChange = { staffName = it },
            label = { Text("Staff Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = staffPhone,
            onValueChange = { staffPhone = it.filter { ch -> ch.isDigit() }.take(10) },
            label = { Text("Staff 10-Digit Mobile *") },
            prefix = { Text("+91 ") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = staffPin,
            onValueChange = { staffPin = it.filter { ch -> ch.isDigit() }.take(6) },
            label = { Text("Staff PIN (4–6 digits) *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          PermissionToggleRow("Account Active (सक्रिय)", staffActive) { staffActive = it }
          PermissionToggleRow("canVerifyUsers (Verify badge दे सकें)", permVerify) {
            permVerify = it
          }
          PermissionToggleRow("canViewPins (User का PIN देख सकें)", permViewPins) {
            permViewPins = it
          }
          PermissionToggleRow("canBlockUsers (User को Block कर सकें)", permBlock) {
            permBlock = it
          }
          PermissionToggleRow("canDeleteJobs (फर्जी Job हटा सकें)", permDeleteJobs) {
            permDeleteJobs = it
          }
          PermissionToggleRow("canManageComplaints (शिकायतें देख सकें)", permComplaints) {
            permComplaints = it
          }

          Button(
            onClick = {
              onSaveStaffAdmin(
                staffName,
                staffPhone,
                staffPin,
                staffActive,
                StaffAdminPermissions(
                  canVerifyUsers = permVerify,
                  canViewPins = permViewPins,
                  canBlockUsers = permBlock,
                  canDeleteJobs = permDeleteJobs,
                  canManageComplaints = permComplaints,
                ),
              ) {
                staffName = ""
                staffPhone = ""
                staffPin = ""
              }
            },
            enabled = !isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          ) {
            Text("+ Save Staff Admin", style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }

    // Existing Staff Admins list
    items(staffAdmins, key = { it.id }) { staff ->
      Surface(
        color = Color.White,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = staff.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "+91 ${staff.phone} • PIN: ${staff.staffPin}",
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary,
              )
            }
            Switch(
              checked = staff.isActive,
              onCheckedChange = { onToggleStaffActive(staff) },
            )
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (staff.permissions.canVerifyUsers) {
              StatusPill("Verify", EmeraldContainer, OnEmeraldContainer)
            }
            if (staff.permissions.canViewPins) {
              StatusPill("View PINs", AmberContainer, OnAmberContainer)
            }
            if (staff.permissions.canBlockUsers) {
              StatusPill("Block Users", CrimsonContainer, OnCrimsonContainer)
            }
            if (staff.permissions.canDeleteJobs) {
              StatusPill("Delete Jobs", SlateSurfaceVariant, NavyDeep)
            }
            if (staff.permissions.canManageComplaints) {
              StatusPill("Complaints", SlateSurfaceVariant, NavyDeep)
            }
          }

          OutlinedButton(
            onClick = { onDeleteStaffAdmin(staff) },
            border = BorderStroke(1.dp, CrimsonBusy.copy(alpha = 0.5f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonBusy),
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Delete,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Delete Staff Admin", style = MaterialTheme.typography.labelMedium)
          }
        }
      }
    }

    // 3. Security Audit Logs Viewer
    item {
      Text(
        text = "Security Audit Logs (${auditLogs.size})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    }

    items(auditLogs, key = { it.id }) { entry ->
      val isAlert = entry.action.contains("FAILED", ignoreCase = true)
      Surface(
        color = if (isAlert) CrimsonContainer.copy(alpha = 0.45f) else Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isAlert) CrimsonBusy else SlateBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = entry.action,
              style = MaterialTheme.typography.labelLarge,
              color = if (isAlert) CrimsonBusy else NavyDeep,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = timeFormatter.format(Date(entry.timestampMs)),
              style = MaterialTheme.typography.labelSmall,
              color = SlateTextSecondary,
            )
          }
          Text(
            text = "Actor: ${entry.actor} • Target: ${entry.target}",
            style = MaterialTheme.typography.bodySmall,
            color = NavyDeep,
          )
          if (entry.deviceInfo.isNotBlank()) {
            Text(
              text = entry.deviceInfo,
              style = MaterialTheme.typography.labelSmall,
              color = SlateTextSecondary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PermissionToggleRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.weight(1f).padding(end = 8.dp),
    )
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
