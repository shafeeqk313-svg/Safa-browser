package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.SafaAlabasterBg
import com.example.ui.theme.SafaEmerald
import com.example.ui.theme.SafaNightBg
import com.example.ui.theme.SafaNightInk
import com.example.ui.theme.SafaPureBlack
import com.example.ui.theme.SafaPureWhite
import com.example.ui.theme.SafaSepiaBg
import com.example.ui.theme.SafaSepiaInk
import com.example.ui.theme.SafaThemeOption
import com.example.ui.theme.SafaUrduNastaliq

private data class ThemePreviewMeta(
    val option: SafaThemeOption,
    val titleRes: Int,
    val urduTitleRes: Int,
    val descRes: Int,
    val bgSwatch: Color,
    val textSwatch: Color,
    val testTag: String
)

private val THEME_OPTIONS = listOf(
    ThemePreviewMeta(
        option = SafaThemeOption.PURE_WHITE,
        titleRes = R.string.theme_pure_white_en,
        urduTitleRes = R.string.theme_pure_white_urdu,
        descRes = R.string.theme_pure_white_desc,
        bgSwatch = SafaPureWhite,
        textSwatch = SafaPureBlack,
        testTag = "theme_option_pure_white"
    ),
    ThemePreviewMeta(
        option = SafaThemeOption.EMERALD_LIGHT,
        titleRes = R.string.theme_emerald_en,
        urduTitleRes = R.string.theme_emerald_urdu,
        descRes = R.string.theme_emerald_desc,
        bgSwatch = SafaAlabasterBg,
        textSwatch = SafaEmerald,
        testTag = "theme_option_emerald_light"
    ),
    ThemePreviewMeta(
        option = SafaThemeOption.WARM_SEPIA,
        titleRes = R.string.theme_sepia_en,
        urduTitleRes = R.string.theme_sepia_urdu,
        descRes = R.string.theme_sepia_desc,
        bgSwatch = SafaSepiaBg,
        textSwatch = SafaSepiaInk,
        testTag = "theme_option_warm_sepia"
    ),
    ThemePreviewMeta(
        option = SafaThemeOption.MIDNIGHT_DARK,
        titleRes = R.string.theme_dark_en,
        urduTitleRes = R.string.theme_dark_urdu,
        descRes = R.string.theme_dark_desc,
        bgSwatch = SafaNightBg,
        textSwatch = SafaNightInk,
        testTag = "theme_option_midnight_dark"
    )
)

@Composable
fun SafaThemePickerDialog(
    selectedTheme: SafaThemeOption,
    onSelectTheme: (SafaThemeOption) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Palette,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.theme_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.theme_dialog_title_urdu),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = SafaUrduNastaliq,
                        fontSize = 15.sp,
                        lineHeight = 26.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                THEME_OPTIONS.forEach { item ->
                    val isSelected = item.option == selectedTheme
                    Surface(
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = if (isSelected) 1.6.dp else 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectTheme(item.option) }
                            .testTag(item.testTag)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Two-tone swatch preview showing background & text contrast
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(item.bgSwatch)
                                    .border(
                                        width = 1.2.dp,
                                        color = MaterialTheme.colorScheme.outline,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Aa",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = item.textSwatch
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(item.titleRes),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "·",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = stringResource(item.urduTitleRes),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = SafaUrduNastaliq,
                                            fontSize = 13.sp,
                                            lineHeight = 20.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Spacer(modifier = Modifier.height(1.dp))
                                Text(
                                    text = stringResource(item.descRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("theme_dialog_done_button")
            ) {
                Text(
                    text = stringResource(R.string.action_done),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    )
}
