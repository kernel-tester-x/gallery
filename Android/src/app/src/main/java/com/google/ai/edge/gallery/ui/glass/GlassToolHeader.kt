package com.google.ai.edge.gallery.ui.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Drop-in Apple-inspired floating glass header compatible with Gallery's Tools, Terminal,
 * and AI Chat screens.
 */
@Composable
fun GlassToolHeader(
  title: String,
  subtitle: String? = null,
  onBackClick: () -> Unit,
  modifier: Modifier = Modifier,
  trailingActionLabel: String? = null,
  onTrailingActionClick: (() -> Unit)? = null,
) {
  val palette = GlassTokens.palette()
  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    GlassIconButton(onClick = onBackClick, palette = palette) {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = "Back",
        tint = palette.ink,
      )
    }

    Spacer(Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = palette.ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = palette.inkSoft,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (trailingActionLabel != null && onTrailingActionClick != null) {
      Spacer(Modifier.width(8.dp))
      GlassPillButton(
        label = trailingActionLabel,
        onClick = onTrailingActionClick,
        accent = palette.accentSky,
      )
    }
  }
}
