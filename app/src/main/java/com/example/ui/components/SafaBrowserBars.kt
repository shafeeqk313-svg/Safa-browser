package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.SafaUrduNastaliq

@Composable
fun SafaCompactTopBar(
    addressText: String,
    isFocused: Boolean,
    isLoading: Boolean,
    progress: Int,
    isBlockedPage: Boolean,
    isHome: Boolean,
    isDesktopMode: Boolean,
    isFullScreen: Boolean,
    isReaderActive: Boolean,
    tabCount: Int,
    canAddTab: Boolean,
    isBookmarked: Boolean,
    onAddressChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onSubmitAddress: (String) -> Unit,
    onTabsClick: () -> Unit,
    onNewTabClick: () -> Unit,
    onToggleBookmark: () -> Unit,
    onBookmarksClick: () -> Unit,
    onDownloadsClick: () -> Unit,
    onAddToHomeScreenClick: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onThemeClick: () -> Unit,
    onReloadOrStop: () -> Unit,
    onReaderClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SafaAddressField(
                    value = addressText,
                    isFocused = isFocused,
                    isBlockedPage = isBlockedPage,
                    isHome = isHome,
                    onValueChange = onAddressChange,
                    onFocusChange = onFocusChange,
                    onSubmit = onSubmitAddress,
                    modifier = Modifier.weight(1f)
                )

                // Media and human-image blocking run silently in the background without a counter pill

                // Open tabs badge button
                TabCountButton(count = tabCount, onClick = onTabsClick)

                // Top-right three-dots menu (view, tab & bookmark options only — zero media/safety toggles)
                SafaOverflowMenuButton(
                    isHome = isHome,
                    isBlockedPage = isBlockedPage,
                    isDesktopMode = isDesktopMode,
                    isFullScreen = isFullScreen,
                    isReaderActive = isReaderActive,
                    canAddTab = canAddTab,
                    isBookmarked = isBookmarked,
                    onNewTabClick = onNewTabClick,
                    onToggleBookmark = onToggleBookmark,
                    onBookmarksClick = onBookmarksClick,
                    onDownloadsClick = onDownloadsClick,
                    onAddToHomeScreenClick = onAddToHomeScreenClick,
                    onToggleDesktopMode = onToggleDesktopMode,
                    onToggleFullScreen = onToggleFullScreen,
                    onThemeClick = onThemeClick,
                    onReloadOrStop = onReloadOrStop,
                    onReaderClick = onReaderClick
                )
            }

            SafaProgressStrip(isLoading = isLoading, progress = progress)
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
fun SafaWideTopBar(
    addressText: String,
    isFocused: Boolean,
    isLoading: Boolean,
    progress: Int,
    isBlockedPage: Boolean,
    isHome: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isReaderActive: Boolean,
    isDesktopMode: Boolean,
    isFullScreen: Boolean,
    tabCount: Int,
    canAddTab: Boolean,
    isBookmarked: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onHome: () -> Unit,
    onReaderClick: () -> Unit,
    onTabsClick: () -> Unit,
    onNewTabClick: () -> Unit,
    onToggleBookmark: () -> Unit,
    onBookmarksClick: () -> Unit,
    onDownloadsClick: () -> Unit,
    onAddToHomeScreenClick: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onThemeClick: () -> Unit,
    onAddressChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onSubmitAddress: (String) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    enabled = canGoBack || isReaderActive,
                    modifier = Modifier.testTag("nav_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = onForward,
                    enabled = canGoForward && !isReaderActive,
                    modifier = Modifier.testTag("nav_forward_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = stringResource(R.string.cd_forward),
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = onReloadOrStop,
                    enabled = !isHome && !isReaderActive,
                    modifier = Modifier.testTag("nav_reload_button")
                ) {
                    Icon(
                        imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                        contentDescription = stringResource(if (isLoading) R.string.cd_stop else R.string.cd_reload),
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = onHome,
                    modifier = Modifier.testTag("nav_home_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = stringResource(R.string.cd_home),
                        tint = if (isHome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                SafaAddressField(
                    value = addressText,
                    isFocused = isFocused,
                    isBlockedPage = isBlockedPage,
                    isHome = isHome,
                    onValueChange = onAddressChange,
                    onFocusChange = onFocusChange,
                    onSubmit = onSubmitAddress,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(6.dp))

                ReaderActionChip(
                    enabled = !isHome && !isBlockedPage,
                    active = isReaderActive,
                    onClick = onReaderClick
                )

                TabCountButton(count = tabCount, onClick = onTabsClick)

                SafaOverflowMenuButton(
                    isHome = isHome,
                    isBlockedPage = isBlockedPage,
                    isDesktopMode = isDesktopMode,
                    isFullScreen = isFullScreen,
                    isReaderActive = isReaderActive,
                    canAddTab = canAddTab,
                    isBookmarked = isBookmarked,
                    onNewTabClick = onNewTabClick,
                    onToggleBookmark = onToggleBookmark,
                    onBookmarksClick = onBookmarksClick,
                    onDownloadsClick = onDownloadsClick,
                    onAddToHomeScreenClick = onAddToHomeScreenClick,
                    onToggleDesktopMode = onToggleDesktopMode,
                    onToggleFullScreen = onToggleFullScreen,
                    onThemeClick = onThemeClick,
                    onReloadOrStop = onReloadOrStop,
                    onReaderClick = onReaderClick
                )
            }

            SafaProgressStrip(isLoading = isLoading, progress = progress)
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
fun SafaBottomNavBar(
    isHome: Boolean,
    isLoading: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isBlockedPage: Boolean,
    isReaderActive: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onHome: () -> Unit,
    onReaderClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                NavIconAction(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    label = stringResource(R.string.label_back),
                    contentDescription = stringResource(R.string.cd_back),
                    enabled = canGoBack || isReaderActive || (!isHome && isBlockedPage),
                    active = false,
                    testTag = "nav_back_button",
                    onClick = onBack
                )
                NavIconAction(
                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                    label = stringResource(R.string.label_forward),
                    contentDescription = stringResource(R.string.cd_forward),
                    enabled = canGoForward && !isReaderActive,
                    active = false,
                    testTag = "nav_forward_button",
                    onClick = onForward
                )
                NavIconAction(
                    icon = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                    label = stringResource(if (isLoading) R.string.label_stop else R.string.label_reload),
                    contentDescription = stringResource(if (isLoading) R.string.cd_stop else R.string.cd_reload),
                    enabled = !isHome && !isReaderActive,
                    active = false,
                    testTag = "nav_reload_button",
                    onClick = onReloadOrStop
                )
                NavIconAction(
                    icon = Icons.Rounded.Home,
                    label = stringResource(R.string.label_home),
                    contentDescription = stringResource(R.string.cd_home),
                    enabled = true,
                    active = isHome && !isReaderActive,
                    testTag = "nav_home_button",
                    onClick = onHome
                )
                NavIconAction(
                    icon = Icons.Rounded.AutoStories,
                    label = stringResource(R.string.label_reader),
                    contentDescription = stringResource(R.string.cd_reader_mode),
                    enabled = !isHome && !isBlockedPage,
                    active = isReaderActive,
                    testTag = "nav_reader_button",
                    onClick = onReaderClick
                )
            }
        }
    }
}

@Composable
private fun NavIconAction(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    enabled: Boolean,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val tint = when {
        active -> MaterialTheme.colorScheme.primary
        enabled -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f)
    }
    val containerColor = if (active) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag)
            .semantics { this.contentDescription = contentDescription },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(containerColor)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ReaderActionChip(
    enabled: Boolean,
    active: Boolean,
    onClick: () -> Unit
) {
    val bg = when {
        active -> MaterialTheme.colorScheme.primary
        enabled -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        active -> MaterialTheme.colorScheme.onPrimary
        enabled -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }

    Row(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp)
            .testTag("nav_reader_button"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoStories,
            contentDescription = stringResource(R.string.cd_reader_mode),
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = stringResource(R.string.label_reader),
            style = MaterialTheme.typography.labelLarge,
            color = fg
        )
    }
}

@Composable
private fun SafaAddressField(
    value: String,
    isFocused: Boolean,
    isBlockedPage: Boolean,
    isHome: Boolean,
    onValueChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onSubmit: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val borderColor = when {
        isFocused -> MaterialTheme.colorScheme.primary
        isBlockedPage -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = if (isFocused) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(containerColor)
            .border(width = if (isFocused) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(24.dp))
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = when {
                isBlockedPage -> Icons.Rounded.Shield
                isHome || isFocused -> Icons.Rounded.Search
                else -> Icons.Rounded.Lock
            },
            contentDescription = stringResource(R.string.cd_security_shield),
            tint = if (isBlockedPage) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = stringResource(R.string.hint_address_bar),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (!isFocused && !isHome) FontWeight.Medium else FontWeight.Normal
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go
                ),
                keyboardActions = KeyboardActions(
                    onGo = {
                        if (value.isNotBlank()) {
                            focusManager.clearFocus()
                            onSubmit(value)
                        }
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { onFocusChange(it.isFocused) }
                    .testTag("address_bar_input")
            )
        }

        if (isFocused && value.isNotEmpty()) {
            IconButton(
                onClick = { onValueChange("") },
                modifier = Modifier.testTag("clear_url_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_clear_url),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else if (isFocused) {
            IconButton(
                onClick = {
                    if (value.isNotBlank()) {
                        focusManager.clearFocus()
                        onSubmit(value)
                    }
                },
                modifier = Modifier.testTag("search_submit_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = stringResource(R.string.cd_search_submit),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun SafaProgressStrip(isLoading: Boolean, progress: Int) {
    val animatedProgress by animateFloatAsState(
        targetValue = (progress / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180),
        label = "page_progress"
    )
    AnimatedVisibility(
        visible = isLoading && progress < 100,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(240))
    ) {
        LinearProgressIndicator(
            progress = { animatedProgress },
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
        )
    }
}

/**
 * Classic browser rounded-square tab counter button (minimum 48dp accessible touch target).
 */
@Composable
private fun TabCountButton(
    count: Int,
    onClick: () -> Unit
) {
    val label = if (count > 99) "99+" else count.toString()
    val cd = "${stringResource(R.string.cd_tabs_button)}: $label"
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .testTag("tabs_count_button")
            .semantics { contentDescription = cd }
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .border(
                    width = 1.8.dp,
                    color = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 12.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

/**
 * Top-right three-dots menu (⋮) containing strictly navigation, tab, bookmark, and view-mode options:
 * New Tab, Bookmarks, Desktop Site / Mobile Site, Full Screen, Reader Mode, and Reload.
 * Intentionally contains ZERO media, image, video, or blocklist toggles.
 */
@Composable
private fun SafaOverflowMenuButton(
    isHome: Boolean,
    isBlockedPage: Boolean,
    isDesktopMode: Boolean,
    isFullScreen: Boolean,
    isReaderActive: Boolean,
    canAddTab: Boolean,
    isBookmarked: Boolean,
    onNewTabClick: () -> Unit,
    onToggleBookmark: () -> Unit,
    onBookmarksClick: () -> Unit,
    onDownloadsClick: () -> Unit,
    onAddToHomeScreenClick: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onThemeClick: () -> Unit,
    onReloadOrStop: () -> Unit,
    onReaderClick: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag("browser_menu_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.cd_more_options),
                tint = if (isDesktopMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            DropdownMenuItem(
                text = {
                    Column {
                        Text(
                            text = stringResource(R.string.action_new_tab),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(R.string.action_new_tab_urdu),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = SafaUrduNastaliq,
                                fontSize = 12.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.AddBox,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                enabled = canAddTab,
                onClick = {
                    expanded = false
                    onNewTabClick()
                },
                modifier = Modifier.testTag("menu_new_tab_item")
            )

            if (!isHome && !isBlockedPage) {
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = stringResource(
                                    if (isBookmarked) R.string.menu_remove_bookmark else R.string.menu_add_bookmark
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = stringResource(
                                    if (isBookmarked) R.string.menu_remove_bookmark_urdu else R.string.menu_add_bookmark_urdu
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = SafaUrduNastaliq,
                                    fontSize = 12.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkAdd,
                            contentDescription = null,
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = {
                        expanded = false
                        onToggleBookmark()
                    },
                    modifier = Modifier.testTag("menu_toggle_bookmark_item")
                )
            }

            DropdownMenuItem(
                text = {
                    Column {
                        Text(
                            text = stringResource(R.string.menu_bookmarks),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(R.string.menu_bookmarks_urdu),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = SafaUrduNastaliq,
                                fontSize = 12.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Bookmarks,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                onClick = {
                    expanded = false
                    onBookmarksClick()
                },
                modifier = Modifier.testTag("menu_bookmarks_item")
            )

            DropdownMenuItem(
                text = {
                    Column {
                        Text(
                            text = stringResource(R.string.menu_downloads),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(R.string.menu_downloads_urdu),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = SafaUrduNastaliq,
                                fontSize = 12.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                onClick = {
                    expanded = false
                    onDownloadsClick()
                },
                modifier = Modifier.testTag("menu_downloads_item")
            )

            if (!isHome && !isBlockedPage) {
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = stringResource(R.string.menu_add_shortcut),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = stringResource(R.string.menu_add_shortcut_urdu),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = SafaUrduNastaliq,
                                    fontSize = 12.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AddToHomeScreen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = {
                        expanded = false
                        onAddToHomeScreenClick()
                    },
                    modifier = Modifier.testTag("menu_add_shortcut_item")
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            DropdownMenuItem(
                text = {
                    Column {
                        Text(
                            text = stringResource(R.string.menu_desktop_site),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(
                                if (isDesktopMode) R.string.menu_desktop_site_urdu else R.string.menu_mobile_site_urdu
                            ),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = SafaUrduNastaliq,
                                fontSize = 12.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (isDesktopMode) Icons.Rounded.DesktopWindows else Icons.Rounded.Smartphone,
                        contentDescription = null,
                        tint = if (isDesktopMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    Checkbox(
                        checked = isDesktopMode,
                        onCheckedChange = null
                    )
                },
                onClick = {
                    expanded = false
                    onToggleDesktopMode()
                },
                modifier = Modifier.testTag("menu_desktop_site_item")
            )

            DropdownMenuItem(
                text = {
                    Column {
                        Text(
                            text = stringResource(
                                if (isFullScreen) R.string.menu_exit_fullscreen else R.string.menu_fullscreen
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(
                                if (isFullScreen) R.string.menu_exit_fullscreen_urdu else R.string.menu_fullscreen_urdu
                            ),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = SafaUrduNastaliq,
                                fontSize = 12.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (isFullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                onClick = {
                    expanded = false
                    onToggleFullScreen()
                },
                modifier = Modifier.testTag("menu_fullscreen_item")
            )

            DropdownMenuItem(
                text = {
                    Column {
                        Text(
                            text = stringResource(R.string.menu_theme),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(R.string.menu_theme_urdu),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = SafaUrduNastaliq,
                                fontSize = 12.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                onClick = {
                    expanded = false
                    onThemeClick()
                },
                modifier = Modifier.testTag("menu_theme_item")
            )

            if (!isHome && !isBlockedPage) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = stringResource(R.string.label_reader_mode_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = stringResource(R.string.label_reader_mode_urdu),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = SafaUrduNastaliq,
                                    fontSize = 12.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AutoStories,
                            contentDescription = null,
                            tint = if (isReaderActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = {
                        expanded = false
                        onReaderClick()
                    },
                    modifier = Modifier.testTag("menu_reader_item")
                )

                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.label_reload),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = {
                        expanded = false
                        onReloadOrStop()
                    },
                    modifier = Modifier.testTag("menu_reload_item")
                )
            }
        }
    }
}

/**
 * Unobtrusive floating pill displayed in Full Screen mode so the user can exit anytime.
 */
@Composable
fun ExitFullScreenPill(
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onExit,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
        contentColor = MaterialTheme.colorScheme.onPrimary,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        modifier = modifier
            .height(48.dp)
            .testTag("exit_fullscreen_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.FullscreenExit,
                contentDescription = stringResource(R.string.menu_exit_fullscreen),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.menu_exit_fullscreen),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}
