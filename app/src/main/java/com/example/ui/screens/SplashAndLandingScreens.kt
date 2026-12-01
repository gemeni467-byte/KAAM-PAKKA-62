package com.example.ui.screens

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppLanguage
import com.example.model.UiStrings
import com.example.ui.components.DualAuthSection
import com.example.ui.theme.AmberBright
import com.example.viewmodel.AuthUiState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CrimsonBusy
import com.example.ui.theme.DevanagariFontFamily
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyMuted
import com.example.ui.theme.NavySurface
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextSecondary

@Composable
fun KaamSplashScreen(
  strings: UiStrings,
  modifier: Modifier = Modifier,
) {
  val scale = remember { Animatable(0.86f) }
  val alpha = remember { Animatable(0f) }

  LaunchedEffect(Unit) {
    scale.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
    )
  }
  LaunchedEffect(Unit) {
    alpha.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 420),
    )
  }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(NavyDeep, Color(0xFF162440), NavyDeep),
          )
        )
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(24.dp)
        .testTag("kaam_splash_screen"),
  ) {
    Column(
      modifier =
        Modifier.align(Alignment.Center)
          .scale(scale.value)
          .alpha(alpha.value),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(26.dp),
        color = NavySurface,
        border = BorderStroke(1.5.dp, AmberBright.copy(alpha = 0.55f)),
        shadowElevation = 12.dp,
        modifier = Modifier.size(104.dp),
      ) {
        Image(
          painter = painterResource(id = R.drawable.kaam_connect_icon_clean),
          contentDescription = "Kaam Connect Logo",
          modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)),
        )
      }

      Spacer(modifier = Modifier.height(6.dp))

      Text(
        text = "Kaam Connect",
        style = MaterialTheme.typography.headlineMedium,
        color = Color.White,
        fontWeight = FontWeight.Bold,
      )

      Text(
        text = "काम कनेक्ट",
        fontFamily = DevanagariFontFamily,
        fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.titleLarge,
        color = AmberBright,
      )

      Text(
        text = strings.tagline,
        style = MaterialTheme.typography.bodyMedium,
        color = Color(0xFFCBD5E1),
        textAlign = TextAlign.Center,
      )

      Spacer(modifier = Modifier.height(14.dp))

      LinearProgressIndicator(
        color = AmberBright,
        trackColor = NavyMuted,
        modifier = Modifier.width(160.dp).height(4.dp).clip(RoundedCornerShape(50)),
      )
    }

    Text(
      text = "All-India Skilled Workforce Network",
      style = MaterialTheme.typography.labelMedium,
      color = Color(0xFF94A3B8),
      modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LandingLoginScreen(
  strings: UiStrings,
  language: AppLanguage,
  authUiState: AuthUiState,
  workersCount: Int,
  contractorsCount: Int,
  liveJobsCount: Int,
  onToggleLanguage: () -> Unit,
  onSubmitPhonePin: (fullName: String, phone: String, pin: String) -> Unit,
  onGoogleSignIn: (Activity?) -> Unit,
  onClearAuthError: () -> Unit,
  onBrowseGuestClick: () -> Unit,
  modifier: Modifier = Modifier,
) {

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(SlateBackground)
        .testTag("kaam_landing_login_screen"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .verticalScroll(rememberScrollState())
          .imePadding(),
    ) {
      // Full-bleed dark navy top hero section respecting status bar & notch
      Surface(
        color = NavyDeep,
        contentColor = Color.White,
        shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .windowInsetsPadding(WindowInsets.safeDrawing)
              .padding(horizontal = 20.dp, vertical = 18.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Image(
                painter = painterResource(id = R.drawable.kaam_connect_icon_clean),
                contentDescription = "Kaam Connect",
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = strings.appName,
                  style = MaterialTheme.typography.headlineSmall,
                  color = Color.White,
                )
                Text(
                  text =
                    if (language == AppLanguage.ENGLISH) "काम कनेक्ट • India"
                    else "Kaam Connect • भारत",
                  fontFamily = DevanagariFontFamily,
                  style = MaterialTheme.typography.labelMedium,
                  color = AmberBright,
                )
              }
            }

            Surface(
              onClick = onToggleLanguage,
              color = NavySurface,
              contentColor = Color.White,
              shape = RoundedCornerShape(50),
              border = BorderStroke(1.dp, NavyMuted),
              modifier = Modifier.heightIn(min = 42.dp).testTag("landing_language_toggle"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Rounded.Translate,
                  contentDescription = "Switch Language",
                  tint = AmberBright,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = if (language == AppLanguage.ENGLISH) "हिन्दी" else "English",
                  style = MaterialTheme.typography.labelLarge,
                )
              }
            }
          }

          Text(
            text = strings.tagline,
            style = MaterialTheme.typography.titleMedium,
            color = Color(0xFFE2E8F0),
          )

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            HeroStatChip(
              icon = Icons.Rounded.Bolt,
              text = "$liveJobsCount ${strings.liveJobsStat}",
            )
            HeroStatChip(
              icon = Icons.Rounded.Engineering,
              text = "$workersCount ${strings.workersStat}",
            )
            HeroStatChip(
              icon = Icons.Rounded.Public,
              text = "$contractorsCount ${strings.contractorsStat}",
            )
          }
        }
      }

      BoxWithConstraints(
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 20.dp)
            .windowInsetsPadding(WindowInsets.safeDrawing),
      ) {
        val isWide = maxWidth >= 600.dp

        if (isWide) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Box(modifier = Modifier.weight(1.1f)) {
              LandingLoginFormCard(
                strings = strings,
                authUiState = authUiState,
                onSubmitPhonePin = onSubmitPhonePin,
                onGoogleSignIn = onGoogleSignIn,
                onClearAuthError = onClearAuthError,
                onBrowseGuestClick = onBrowseGuestClick,
              )
            }
            Box(modifier = Modifier.weight(0.9f)) {
              LandingBenefitsCard(language = language)
            }
          }
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            LandingLoginFormCard(
              strings = strings,
              authUiState = authUiState,
              onSubmitPhonePin = onSubmitPhonePin,
              onGoogleSignIn = onGoogleSignIn,
              onClearAuthError = onClearAuthError,
              onBrowseGuestClick = onBrowseGuestClick,
            )

            LandingBenefitsCard(language = language)
          }
        }
      }
    }
  }
}

@Composable
private fun HeroStatChip(
  icon: ImageVector,
  text: String,
) {
  Surface(
    color = NavySurface,
    contentColor = Color.White,
    shape = RoundedCornerShape(50),
    border = BorderStroke(1.dp, NavyMuted),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = AmberBright,
        modifier = Modifier.size(15.dp),
      )
      Spacer(modifier = Modifier.width(5.dp))
      Text(text = text, style = MaterialTheme.typography.labelMedium)
    }
  }
}

@Composable
private fun LandingLoginFormCard(
  strings: UiStrings,
  authUiState: AuthUiState,
  onSubmitPhonePin: (fullName: String, phone: String, pin: String) -> Unit,
  onGoogleSignIn: (Activity?) -> Unit,
  onClearAuthError: () -> Unit,
  onBrowseGuestClick: () -> Unit,
) {
  Surface(
    color = Color.White,
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(1.dp, SlateBorder),
    shadowElevation = 3.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = strings.loginTitle,
        style = MaterialTheme.typography.titleLarge,
        color = NavyDeep,
      )
      Text(
        text = strings.loginSubtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = SlateTextSecondary,
      )

      DualAuthSection(
        authUiState = authUiState,
        strings = strings,
        testTagPrefix = "landing_auth",
        onSubmitPhonePin = onSubmitPhonePin,
        onGoogleSignIn = onGoogleSignIn,
        onClearError = onClearAuthError,
      )

      OutlinedButton(
        onClick = onBrowseGuestClick,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("landing_browse_guest"),
      ) {
        Text(strings.browseGuest, style = MaterialTheme.typography.labelLarge, color = NavyDeep)
      }
    }
  }
}

@Composable
private fun LandingBenefitsCard(language: AppLanguage) {
  Surface(
    color = AmberContainer.copy(alpha = 0.55f),
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, AmberBright.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text =
          if (language == AppLanguage.ENGLISH) "Built for Indian Industrial Sites"
          else "भारतीय औद्योगिक साइटों और कारीगरों के लिए",
        style = MaterialTheme.typography.titleMedium,
        color = OnAmberContainer,
        fontWeight = FontWeight.Bold,
      )
      BenefitRow(
        icon = Icons.Rounded.Call,
        text =
          if (language == AppLanguage.ENGLISH)
            "Direct Call & WhatsApp — No agent fees or commission"
          else "सीधे कॉल और व्हाट्सऐप — कोई एजेंट या कमीशन नहीं",
      )
      BenefitRow(
        icon = Icons.Rounded.Engineering,
        text =
          if (language == AppLanguage.ENGLISH)
            "Welders, Fitters, Gas Cutters, Riggers, Masons & Helpers"
          else "वेल्डर, फिटर, गैस कटर, रिगर, राजमिस्त्री और हेल्पर",
      )
      BenefitRow(
        icon = Icons.Rounded.Bolt,
        text =
          if (language == AppLanguage.ENGLISH)
            "Live Duty instant bookings & Contractor Hiring ON/OFF"
          else "लाइव ड्यूटी बुकिंग और ठेकेदार भर्ती ON/OFF सुरक्षा",
      )
    }
  }
}

@Composable
private fun BenefitRow(icon: ImageVector, text: String) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = EmeraldSuccess,
      modifier = Modifier.size(18.dp),
    )
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      color = OnAmberContainer,
    )
  }
}
