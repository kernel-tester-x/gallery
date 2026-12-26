package com.google.ai.edge.gallery.ui.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.ui.theme.ClearType

/**
 * Artefact-styled floating glass header compatible with Gallery's Tools, Terminal,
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
  trailingActionEnabled: Boolean = true,
  trailingExtraContent: (@Composable RowScope.() -> Unit)? = null,
) {
  val palette = GlassTokens.palette()
  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    GlassBackButton(onBack = onBackClick, immediate = true)

    Spacer(Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = ClearType.Title,
        color = palette.ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = ClearType.Caption,
          color = palette.inkSoft,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (trailingExtraContent != null) {
      Spacer(Modifier.width(8.dp))
      trailingExtraContent()
    }

    if (trailingActionLabel != null && onTrailingActionClick != null) {
      Spacer(Modifier.width(8.dp))
      GlassPillButton(
        label = trailingActionLabel,
        onClick = onTrailingActionClick,
        enabled = trailingActionEnabled,
        accent = palette.accentSky,
      )
    }
  }
}
