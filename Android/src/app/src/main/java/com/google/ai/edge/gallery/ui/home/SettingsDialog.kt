/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.ai.edge.gallery.ui.home

import com.google.android.gms.oss.licenses.OssLicensesMenuActivity
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.ai.edge.gallery.BuildConfig
import com.google.ai.edge.gallery.R
import com.google.ai.edge.gallery.proto.Theme
import com.google.ai.edge.gallery.services.asr.AsrEngineType
import com.google.ai.edge.gallery.ui.common.ClickableLink
import com.google.ai.edge.gallery.ui.common.tos.AppTosDialog
import androidx.compose.foundation.horizontalScroll
import com.google.ai.edge.gallery.ui.glass.GlassChip
import com.google.ai.edge.gallery.ui.glass.GlassPillButton
import com.google.ai.edge.gallery.ui.glass.GlassSettings
import com.google.ai.edge.gallery.ui.glass.GlassStyle
import com.google.ai.edge.gallery.ui.glass.GlassToggle
import com.google.ai.edge.gallery.ui.glass.GlassTokens
import com.google.ai.edge.gallery.ui.glass.MotionSettings
import com.google.ai.edge.gallery.ui.glass.MotionStyle
import com.google.ai.edge.gallery.ui.glass.Wallpaper
import com.google.ai.edge.gallery.ui.glass.glassChrome
import com.google.ai.edge.gallery.ui.glass.glassPressBounce
import com.google.ai.edge.gallery.ui.modelmanager.ModelManagerViewModel
import com.google.ai.edge.gallery.ui.modelmanager.checkAsrEngineSupport
import com.google.ai.edge.gallery.ui.modelmanager.saveAsrEngineType
import com.google.ai.edge.gallery.ui.theme.AppFont
import com.google.ai.edge.gallery.ui.theme.Candy
import com.google.ai.edge.gallery.ui.theme.ClearType
import com.google.ai.edge.gallery.ui.theme.ThemeSettings
import com.google.ai.edge.gallery.ui.theme.labelSmallNarrow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.min

private val THEME_OPTIONS = listOf(Theme.THEME_AUTO, Theme.THEME_LIGHT, Theme.THEME_DARK)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDialog(
  curThemeOverride: Theme,
  curFirebaseAnalytics: Boolean,
  modelManagerViewModel: ModelManagerViewModel,
  onDismissed: () -> Unit,
) {
  var selectedTheme by remember { mutableStateOf(curThemeOverride) }
  var selectedFirebaseAnalytics by remember { mutableStateOf(curFirebaseAnalytics) }
  var hfToken by remember { mutableStateOf(modelManagerViewModel.getTokenStatusAndData().data) }
  val dateFormatter = remember {
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
      .withZone(ZoneId.systemDefault())
      .withLocale(Locale.getDefault())
  }
  var customHfToken by remember { mutableStateOf("") }
  var isFocused by remember { mutableStateOf(false) }
  val focusRequester = remember { FocusRequester() }
  val interactionSource = remember { MutableInteractionSource() }
  var showTos by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) { modelManagerViewModel.checkAsrEngineSupport() }

  Dialog(onDismissRequest = onDismissed) {
    val focusManager = LocalFocusManager.current
    val dialogPalette = GlassTokens.palette()
    val dialogShape = RoundedCornerShape(24.dp)
    Card(
      modifier =
        Modifier.fillMaxWidth()
          .glassChrome(shape = dialogShape, palette = dialogPalette, borderWidth = 1.dp)
          .clickable(
            interactionSource = interactionSource,
            indication = null,
          ) {
            focusManager.clearFocus()
          },
      shape = dialogShape,
      colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Column {
          Text(
            stringResource(R.string.drawer_settings_label),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(bottom = 8.dp),
          )
          Text(
            "App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            style = labelSmallNarrow,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.offset(y = (-6).dp),
          )
        }

        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()).weight(1f, fill = false),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          val context = LocalContext.current
          Column(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
            Text(
              stringResource(R.string.theme_title),
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            )
            MultiChoiceSegmentedButtonRow {
              THEME_OPTIONS.forEachIndexed { index, theme ->
                SegmentedButton(
                  shape =
                    SegmentedButtonDefaults.itemShape(index = index, count = THEME_OPTIONS.size),
                  onCheckedChange = {
                    selectedTheme = theme
                    ThemeSettings.themeOverride.value = theme
                    modelManagerViewModel.saveThemeOverride(theme)
                    val uiModeManager =
                      context.applicationContext.getSystemService(Context.UI_MODE_SERVICE)
                        as UiModeManager
                    when (theme) {
                      Theme.THEME_LIGHT ->
                        uiModeManager.setApplicationNightMode(UiModeManager.MODE_NIGHT_NO)
                      Theme.THEME_DARK ->
                        uiModeManager.setApplicationNightMode(UiModeManager.MODE_NIGHT_YES)
                      Theme.THEME_AUTO,
                      Theme.THEME_UNSPECIFIED,
                      Theme.UNRECOGNIZED ->
                        uiModeManager.setApplicationNightMode(UiModeManager.MODE_NIGHT_AUTO)
                    }
                  },
                  checked = theme == selectedTheme,
                  label = {
                    Text(
                      stringResource(themeLabelRes(theme)),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      softWrap = false,
                    )
                  },
                )
              }
            }
          }

          LiquidGlassSettingsSection(context = context)

          val selectedAsrEngine by
            modelManagerViewModel.selectedAsrEngineType.collectAsStateWithLifecycle()
          val supportedAsrEngines by
            modelManagerViewModel.supportedAsrEngines.collectAsStateWithLifecycle()
          Column(
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              stringResource(R.string.asr_engine_title),
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            )
            Column(
              modifier = Modifier.selectableGroup(),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              for (engineType in AsrEngineType.entries) {
                val isSupported = engineType in supportedAsrEngines
                AsrEngineOptionRow(
                  title = stringResource(asrEngineLabelResId(engineType)),
                  subtitle =
                    if (!isSupported) {
                      stringResource(R.string.model_unavailable_status)
                    } else {
                      null
                    },
                  selected = selectedAsrEngine == engineType,
                  enabled = isSupported,
                  onClick = {
                    if (isSupported) {
                      modelManagerViewModel.saveAsrEngineType(engineType)
                    }
                  },
                )
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(
              modifier = Modifier.weight(1f).padding(end = 16.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text(
                stringResource(R.string.settings_dialog_firebase_analytics_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
              )
              Text(
                stringResource(R.string.settings_dialog_firebase_analytics_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = selectedFirebaseAnalytics,
              onCheckedChange = { checked ->
                selectedFirebaseAnalytics = checked
                modelManagerViewModel.saveFirebaseAnalytics(checked)
              },
            )
          }

          Column(
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              "HuggingFace access token",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            )
            val curHfToken = hfToken
            if (curHfToken != null && curHfToken.accessToken.isNotEmpty()) {
              Text(
                curHfToken.accessToken.substring(0, min(16, curHfToken.accessToken.length)) + "...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                "Expires at: ${dateFormatter.format(Instant.ofEpochMilli(curHfToken.expiresAtMs))}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              Text(
                "Not available",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                "The token will be automatically retrieved when a gated model is downloaded",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              val clearInteraction = remember { MutableInteractionSource() }
              OutlinedButton(
                onClick = {
                  modelManagerViewModel.clearAccessToken()
                  hfToken = null
                },
                enabled = curHfToken != null,
                interactionSource = clearInteraction,
                modifier = Modifier.glassPressBounce(clearInteraction, enabled = curHfToken != null),
              ) {
                Text("Clear")
              }
              val handleSaveToken = {
                modelManagerViewModel.saveAccessToken(
                  accessToken = customHfToken,
                  refreshToken = "",
                  expiresAt = System.currentTimeMillis() + 1000L * 60 * 60 * 24 * 365 * 10,
                )
                hfToken = modelManagerViewModel.getTokenStatusAndData().data
                focusManager.clearFocus()
              }
              BasicTextField(
                value = customHfToken,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { handleSaveToken() }),
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(top = 4.dp)
                    .focusRequester(focusRequester)
                    .onFocusChanged { isFocused = it.isFocused },
                onValueChange = { customHfToken = it },
                textStyle =
                  MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = TextUnit.Unspecified,
                  ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
              ) { innerTextField ->
                Box(
                  modifier =
                    Modifier.border(
                        width = if (isFocused) 2.dp else 1.dp,
                        color =
                          if (isFocused) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.outline,
                        shape = CircleShape,
                      )
                      .height(40.dp),
                  contentAlignment = Alignment.CenterStart,
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.padding(start = 16.dp).weight(1f)) {
                      if (customHfToken.isEmpty()) {
                        Text(
                          "Enter token manually",
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          style = MaterialTheme.typography.bodySmall,
                        )
                      }
                      innerTextField()
                    }
                    if (customHfToken.isNotEmpty()) {
                      IconButton(modifier = Modifier.offset(x = 1.dp), onClick = handleSaveToken) {
                        Icon(
                          Icons.Rounded.CheckCircle,
                          contentDescription = stringResource(R.string.cd_done_icon),
                        )
                      }
                    }
                  }
                }
              }
            }
          }

          Column(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
            Text(
              stringResource(R.string.third_party_libraries),
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            )
            var showRuntimeNotices by remember { mutableStateOf(false) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = {
                  val intent = Intent(context, OssLicensesMenuActivity::class.java)
                  context.startActivity(intent)
                }
              ) {
                Text(stringResource(R.string.view_licenses))
              }
              OutlinedButton(onClick = { showRuntimeNotices = true }) {
                Text("Runtime notices")
              }
            }
            if (showRuntimeNotices) {
              androidx.compose.material3.AlertDialog(
                onDismissRequest = { showRuntimeNotices = false },
                title = { Text("Runtime notices") },
                text = {
                  Text(
                    "• PRoot — GPL-2.0-or-later (separate executable)\n" +
                      "• talloc — LGPL-3.0-or-later\n" +
                      "• libandroid-shmem — Apache-2.0 / BSD-style\n" +
                      "• llama.cpp (v1.0.0) — MIT License (separate CPU executable)\n" +
                      "• Commons Compress — Apache-2.0\n" +
                      "• zstd-jni — BSD 2-Clause\n" +
                      "• Process launcher patterns — MIT License\n" +
                      "• Artefact UI glass/motion/haptics — MIT OR Apache-2.0\n" +
                      "• AndroidLiquidGlass (backdrop) — Apache-2.0\n" +
                      "• AndroidLiquidGlassView stretch — MIT License\n" +
                      "• UniFFI — MPL-2.0; JNA — Apache-2.0\n" +
                      "• Outfit / Plus Jakarta Sans / Fraunces / DM Serif / Doto / Bricolage — SIL OFL 1.1"
                  )
                },
                confirmButton = {
                  androidx.compose.material3.TextButton(onClick = { showRuntimeNotices = false }) {
                    Text("OK")
                  }
                },
              )
            }
          }

          Column(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
            Text(
              stringResource(R.string.settings_dialog_tos_title),
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            )
            OutlinedButton(onClick = { showTos = true }) {
              Text(stringResource(R.string.settings_dialog_view_app_terms_of_service))
            }
            ClickableLink(
              url = "https://ai.google.dev/gemma/terms",
              linkText = stringResource(R.string.tos_dialog_title_gemma),
              textAlign = TextAlign.Start,
              modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            ClickableLink(
              url = "https://ai.google.dev/gemma/prohibited_use_policy",
              linkText = stringResource(R.string.settings_dialog_gemma_prohibited_use_policy),
              textAlign = TextAlign.Start,
              modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
          horizontalArrangement = Arrangement.End,
        ) {
          GlassPillButton(
            label = stringResource(R.string.close),
            onClick = { onDismissed() },
            accent = dialogPalette.accentSky,
          )
        }
      }
    }
  }

  if (showTos) {
    AppTosDialog(onTosAccepted = { showTos = false }, viewingMode = true)
  }
}

@StringRes
private fun themeLabelRes(theme: Theme): Int =
  when (theme) {
    Theme.THEME_AUTO -> R.string.theme_auto
    Theme.THEME_LIGHT -> R.string.theme_light
    Theme.THEME_DARK -> R.string.theme_dark
    else -> R.string.unknown
  }

@StringRes
private fun asrEngineLabelResId(engineType: AsrEngineType): Int =
  when (engineType) {
    AsrEngineType.SYSTEM_DEFAULT -> R.string.asr_engine_system_default
    AsrEngineType.MLKIT_BASIC -> R.string.asr_engine_mlkit_basic
    AsrEngineType.MLKIT_ADVANCED -> R.string.asr_engine_mlkit_advanced
    AsrEngineType.SPEECH_PROCESSOR -> R.string.asr_engine_speech_processor
  }

@Composable
private fun AsrEngineOptionRow(
  title: String,
  subtitle: String?,
  selected: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .selectable(
          selected = selected,
          enabled = enabled,
          role = Role.RadioButton,
          onClick = onClick,
        )
        .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        color =
          if (enabled) MaterialTheme.colorScheme.onSurface
          else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
      )
      if (subtitle != null) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
    RadioButton(selected = selected, onClick = null, enabled = enabled)
  }
}

@Composable
private fun LiquidGlassSettingsSection(context: Context) {
  val palette = GlassTokens.palette()
  val glassPresets = remember {
    listOf(
      "Default" to GlassStyle.Default,
      "Frosted" to GlassStyle.Frosted,
      "Crystal" to GlassStyle.Crystal,
      "Lite" to GlassStyle.Lite,
    )
  }
  val motionPresets = remember {
    listOf(
      "Calm" to MotionStyle.Calm,
      "Normal" to MotionStyle.Normal,
      "Bouncy" to MotionStyle.Bouncy,
      "Jelly" to MotionStyle.Jelly,
    )
  }
  val wallpapers = remember {
    listOf(
      "Aurora" to Wallpaper.Aurora,
      "Liquid" to Wallpaper.Liquid,
    )
  }

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = "Liquid glass & motion",
      style = ClearType.Title,
      color = palette.ink,
    )

    Text(text = "Glass style", style = ClearType.Caption, color = palette.inkSoft)
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      glassPresets.forEach { (label, preset) ->
        val selected = GlassSettings.style == preset
        GlassChip(
          onClick = { GlassSettings.update(context, preset) },
          height = 36.dp,
          fill = { if (selected) Candy.Sky.copy(alpha = 0.24f) else androidx.compose.ui.graphics.Color.Transparent },
          ink = if (selected) Candy.Sky else palette.ink,
          label = label,
        ) {
          Text(label, style = ClearType.Label, color = if (selected) Candy.Sky else palette.ink, maxLines = 1)
        }
      }
    }

    Text(text = "Motion feel", style = ClearType.Caption, color = palette.inkSoft)
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      motionPresets.forEach { (label, preset) ->
        val selected = MotionSettings.style == preset
        GlassChip(
          onClick = { MotionSettings.update(context, preset) },
          height = 36.dp,
          fill = { if (selected) Candy.Grape.copy(alpha = 0.22f) else androidx.compose.ui.graphics.Color.Transparent },
          ink = if (selected) Candy.Grape else palette.ink,
          label = label,
        ) {
          Text(label, style = ClearType.Label, color = if (selected) Candy.Grape else palette.ink, maxLines = 1)
        }
      }
    }

    Text(text = "Wallpaper", style = ClearType.Caption, color = palette.inkSoft)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      wallpapers.forEach { (label, wp) ->
        val selected = GlassSettings.wallpaper == wp
        GlassChip(
          onClick = { GlassSettings.updateWallpaper(context, wp) },
          height = 36.dp,
          fill = { if (selected) Candy.Mint.copy(alpha = 0.22f) else androidx.compose.ui.graphics.Color.Transparent },
          ink = if (selected) Candy.Mint else palette.ink,
          label = label,
        ) {
          Text(label, style = ClearType.Label, color = if (selected) Candy.Mint else palette.ink, maxLines = 1)
        }
      }
    }

    GlassSettingToggleRow(
      title = "Adaptive luminance",
      checked = GlassSettings.adaptive,
      accent = Candy.Sky,
      onChange = { GlassSettings.updateAdaptive(context, it) },
    )
    GlassSettingToggleRow(
      title = "Reduce transparency",
      checked = GlassSettings.reduceTransparency,
      accent = Candy.Tangerine,
      onChange = { GlassSettings.updateReduceTransparency(context, it) },
    )
    GlassSettingToggleRow(
      title = "Haptic feedback",
      checked = GlassSettings.haptics,
      accent = Candy.Mint,
      onChange = { GlassSettings.updateHaptics(context, it) },
    )
    GlassSettingToggleRow(
      title = "System font (off = Outfit)",
      checked = AppFont.system,
      accent = Candy.Bubblegum,
      onChange = { on ->
        AppFont.system = on
        context.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putBoolean("systemFont", on).apply()
      },
    )
  }
}

@Composable
private fun GlassSettingToggleRow(
  title: String,
  checked: Boolean,
  accent: androidx.compose.ui.graphics.Color,
  onChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = title,
      style = ClearType.Body,
      color = GlassTokens.palette().ink,
      modifier = Modifier.weight(1f).padding(end = 12.dp),
    )
    GlassToggle(
      checked = checked,
      onChange = onChange,
      accent = accent,
    )
  }
}
