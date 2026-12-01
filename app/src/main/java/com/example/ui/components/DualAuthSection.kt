package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.UiStrings
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CrimsonBusy
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.OnCrimsonContainer
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.SlateTextSecondary
import com.example.viewmodel.AuthUiState
import com.example.viewmodel.PhonePinValidator

tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

@Composable
fun DualAuthSection(
  authUiState: AuthUiState,
  strings: UiStrings,
  initialName: String = "",
  initialPhone: String = "",
  testTagPrefix: String = "auth",
  onSubmitPhonePin: (fullName: String, phone: String, pin: String) -> Unit,
  onGoogleSignIn: (activity: Activity?) -> Unit,
  onClearError: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val activity = remember(context) { context.findActivity() }

  var fullName by remember(initialName) { mutableStateOf(initialName) }
  var phone by remember(initialPhone) {
    mutableStateOf(PhonePinValidator.sanitizeIndianMobile(initialPhone).take(10))
  }
  var pin by remember { mutableStateOf("") }
  var pinVisible by remember { mutableStateOf(false) }

  val isLoadingPhonePin = authUiState is AuthUiState.LoadingPhonePin
  val isLoadingGoogle = authUiState is AuthUiState.LoadingGoogle
  val isBusy = isLoadingPhonePin || isLoadingGoogle

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    OutlinedTextField(
      value = fullName,
      onValueChange = {
        fullName = it
        if (authUiState is AuthUiState.Error) onClearError()
      },
      label = { Text(strings.fullNameLabel) },
      placeholder = { Text("e.g. Rajesh Kumar") },
      supportingText = { Text(strings.fullNameHelper) },
      leadingIcon = {
        Icon(
          imageVector = Icons.Rounded.Person,
          contentDescription = null,
          tint = NavyDeep,
        )
      },
      singleLine = true,
      enabled = !isBusy,
      modifier = Modifier.fillMaxWidth().testTag("${testTagPrefix}_name_input"),
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        color = SlateSurfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.padding(top = 8.dp).heightIn(min = 56.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.Phone,
            contentDescription = null,
            tint = NavyDeep,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "+91",
            style = MaterialTheme.typography.titleMedium,
            color = NavyDeep,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      OutlinedTextField(
        value = phone,
        onValueChange = { input ->
          val clean = PhonePinValidator.sanitizeIndianMobile(input)
          phone = if (clean.length > 10) clean.take(10) else clean
          if (authUiState is AuthUiState.Error) onClearError()
        },
        label = { Text(strings.mobileLabel) },
        placeholder = { Text("9876543210") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        singleLine = true,
        enabled = !isBusy,
        modifier = Modifier.weight(1f).testTag("${testTagPrefix}_phone_input"),
      )
    }

    OutlinedTextField(
      value = pin,
      onValueChange = { input ->
        pin = input.filter { it.isDigit() }.take(6)
        if (authUiState is AuthUiState.Error) onClearError()
      },
      label = { Text(strings.pinLabel) },
      placeholder = { Text("4–6 digits (e.g. 2580)") },
      supportingText = { Text(strings.pinHelper) },
      leadingIcon = {
        Icon(
          imageVector = Icons.Rounded.Lock,
          contentDescription = null,
          tint = NavyDeep,
        )
      },
      trailingIcon = {
        IconButton(
          onClick = { pinVisible = !pinVisible },
          modifier = Modifier.testTag("${testTagPrefix}_pin_toggle"),
        ) {
          Icon(
            imageVector = if (pinVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
            contentDescription = if (pinVisible) "Hide PIN" else "Show PIN",
            tint = SlateTextSecondary,
          )
        }
      },
      visualTransformation =
        if (pinVisible) VisualTransformation.None else PasswordVisualTransformation(),
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
      singleLine = true,
      enabled = !isBusy,
      modifier = Modifier.fillMaxWidth().testTag("${testTagPrefix}_pin_input"),
    )

    AnimatedVisibility(visible = authUiState is AuthUiState.Error) {
      val errorMsg = (authUiState as? AuthUiState.Error)?.message.orEmpty()
      Surface(
        color = CrimsonContainer,
        contentColor = OnCrimsonContainer,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.5.dp, CrimsonBusy),
        modifier = Modifier.fillMaxWidth().testTag("${testTagPrefix}_error_box"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Rounded.Warning,
            contentDescription = null,
            tint = CrimsonBusy,
            modifier = Modifier.size(18.dp).padding(top = 2.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = errorMsg,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }

    Button(
      onClick = {
        val cleanPhone = PhonePinValidator.sanitizeIndianMobile(phone)
        onSubmitPhonePin(fullName, cleanPhone, pin)
      },
      enabled = !isBusy,
      colors =
        ButtonDefaults.buttonColors(
          containerColor = AmberPrimary,
          contentColor = Color.White,
        ),
      shape = RoundedCornerShape(12.dp),
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 52.dp)
          .testTag("${testTagPrefix}_pin_submit_button"),
    ) {
      if (isLoadingPhonePin) {
        CircularProgressIndicator(
          color = Color.White,
          strokeWidth = 2.dp,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(strings.loggingInPin, style = MaterialTheme.typography.labelLarge)
      } else {
        Text(strings.loginWithPin, style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      HorizontalDivider(modifier = Modifier.weight(1f), color = SlateBorder)
      Text(
        text = strings.orSeparator,
        style = MaterialTheme.typography.labelMedium,
        color = SlateTextSecondary,
        fontWeight = FontWeight.SemiBold,
      )
      HorizontalDivider(modifier = Modifier.weight(1f), color = SlateBorder)
    }

    OutlinedButton(
      onClick = { onGoogleSignIn(activity) },
      enabled = !isBusy,
      shape = RoundedCornerShape(12.dp),
      border = BorderStroke(1.2.dp, SlateBorder),
      colors =
        ButtonDefaults.outlinedButtonColors(
          containerColor = Color.White,
          contentColor = NavyDeep,
        ),
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 52.dp)
          .testTag("${testTagPrefix}_google_button"),
    ) {
      if (isLoadingGoogle) {
        CircularProgressIndicator(
          color = NavyDeep,
          strokeWidth = 2.dp,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(strings.connectingGoogle, style = MaterialTheme.typography.labelLarge)
      } else {
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier.size(24.dp)
              .clip(CircleShape)
              .background(Color(0xFFE8F0FE)),
        ) {
          Text(
            text = "G",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF1A73E8),
          )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = strings.continueWithGoogle,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}
