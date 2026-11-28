package com.example.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.UiLocalizationTier
import com.example.i18n.VoxLanguage
import com.example.i18n.VoxStringsProvider
import com.example.ui.theme.LocalReduceAnimations
import com.example.ui.theme.LocalVoxSemanticColors
import com.example.ui.theme.VoxThemeMode
import com.example.ui.theme.fontFamilyForScript
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlin.math.sin

@Composable
fun VoxCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            ),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.72f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            content = content
        )
    }
}

@Composable
fun StatusBadgePill(
    icon: ImageVector,
    label: String,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(99.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun SampleDataNoticeChip(
    label: String,
    modifier: Modifier = Modifier
) {
    val semantic = LocalVoxSemanticColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = semantic.softBlueTint,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = "Fictional demonstration data",
                tint = semantic.headingColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = semantic.onSoftBlue
            )
        }
    }
}

@Composable
fun OfflineCacheBanner(
    lastSyncedLabel: String,
    prefix: String,
    modifier: Modifier = Modifier
) {
    val semantic = LocalVoxSemanticColors.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("offline_cache_banner"),
        shape = RoundedCornerShape(14.dp),
        color = semantic.warningContainer,
        border = BorderStroke(1.dp, semantic.warning)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = "Offline saved plan",
                tint = semantic.warning,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "$prefix: $lastSyncedLabel",
                style = MaterialTheme.typography.labelMedium,
                color = semantic.onWarningContainer,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun LocalizationFallbackBanner(
    language: VoxLanguage,
    modifier: Modifier = Modifier
) {
    val bannerText = VoxStringsProvider.get(language).fallbackLocalizationBanner ?: return
    val semantic = LocalVoxSemanticColors.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("localization_fallback_banner"),
        shape = RoundedCornerShape(14.dp),
        color = semantic.softBlueTint,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Translate,
                contentDescription = "Language fallback information",
                tint = semantic.headingColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = bannerText,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.onSoftBlue
            )
        }
    }
}

@Composable
fun LanguageSelectorRow(
    selectedLanguage: VoxLanguage,
    onSelectLanguage: (VoxLanguage) -> Unit,
    modifier: Modifier = Modifier,
    onOpenAllLanguages: (() -> Unit)? = null
) {
    val semantic = LocalVoxSemanticColors.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VoxLanguage.primaryAppLanguages.forEach { lang ->
                val selected = lang == selectedLanguage
                Surface(
                    onClick = { onSelectLanguage(lang) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 64.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("language_option_${lang.code}"),
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .heightIn(min = 64.dp)
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = lang.nativeLabel,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = fontFamilyForScript(lang.scriptFamily)
                            ),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Text(
                            text = lang.englishLabel,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }

        if (onOpenAllLanguages != null || selectedLanguage !in VoxLanguage.primaryAppLanguages) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedLanguage !in VoxLanguage.primaryAppLanguages) {
                    StatusBadgePill(
                        icon = Icons.Rounded.Translate,
                        label = "${selectedLanguage.nativeLabel} (${selectedLanguage.englishLabel})",
                        containerColor = semantic.midnightNavy,
                        contentColor = semantic.onMidnightNavy
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                if (onOpenAllLanguages != null) {
                    TextButton(
                        onClick = onOpenAllLanguages,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("language_open_all_picker_button")
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("All 23 languages")
                    }
                }
            }
        }
    }
}

@Composable
fun LanguagePickerField(
    label: String,
    selectedLanguage: VoxLanguage,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supportingText: String? = null
) {
    val semantic = LocalVoxSemanticColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(semantic.softBlueTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${selectedLanguage.nativeLabel} · ${selectedLanguage.englishLabel}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = fontFamilyForScript(selectedLanguage.scriptFamily)
                    ),
                    color = semantic.headingColor,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = supportingText ?: selectedLanguage.uiLocalizationTier.badgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Choose language",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchableLanguagePickerSheet(
    title: String,
    selectedLanguage: VoxLanguage,
    onSelectLanguage: (VoxLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    val semantic = LocalVoxSemanticColors.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        VoxLanguage.entries.filter { it.matchesSearch(query) }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = semantic.headingColor
            )
            Text(
                text = "${VoxLanguage.fullUiLanguageCount} languages (English, Hindi, Kannada) have full UI menus. ${VoxLanguage.likelyDeviceAsrLanguageCount} of 23 have likely Android device ASR packs; all 23 support Gemini Q&A, translation, and local script fonts.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search 23 languages (e.g. Tamil, বাংলা, kn)…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("language_picker_search_input")
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 440.dp)
                    .testTag("language_picker_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.code }) { lang ->
                    val isSelected = lang == selectedLanguage
                    val cap = lang.capabilityProfile()
                    Surface(
                        onClick = {
                            onSelectLanguage(lang)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) semantic.softBlueTint else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("language_picker_item_${lang.code}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lang.nativeLabel,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = fontFamilyForScript(lang.scriptFamily)
                                    ),
                                    color = semantic.headingColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${lang.englishLabel} (${lang.code})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = buildString {
                                        append(
                                            if (cap.appUiLocalization == UiLocalizationTier.FULL_APP_UI) {
                                                "Menus: Full"
                                            } else {
                                                "Menus: English fallback"
                                            }
                                        )
                                        append(" · ")
                                        append(
                                            if (lang.likelyDeviceSpeechSupported) {
                                                "ASR: Device pack likely"
                                            } else {
                                                "ASR: Text/Optional cloud only"
                                            }
                                        )
                                        append(" · AI/Translation: Yes · ")
                                        append(
                                            if (lang.likelyDeviceSpeechSupported) {
                                                "TTS: Check voice pack"
                                            } else {
                                                "TTS: Limited"
                                            }
                                        )
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (lang.uiLocalizationTier == UiLocalizationTier.FULL_APP_UI) {
                                        semantic.success
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceWaveformCanvas(
    isActive: Boolean,
    rmsLevel: Float,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val reduceAnimations = LocalReduceAnimations.current
    val phase = if (isActive && !reduceAnimations) {
        val transition = rememberInfiniteTransition(label = "wave_phase")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        )
        p
    } else {
        0f
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth(0.75f)
            .height(26.dp)
    ) {
        val barCount = 15
        val spacing = size.width / (barCount * 2f)
        val barWidth = spacing
        val centerY = size.height / 2f
        val minBarHeight = size.height * 0.18f
        val activeBoost = if (isActive) (0.35f + rmsLevel * 0.65f) else 0.18f

        for (i in 0 until barCount) {
            val wave = if (isActive && !reduceAnimations) {
                ((sin(phase + i * 0.55f) + 1f) * 0.5f)
            } else if (isActive) {
                if (i % 2 == 0) 0.72f else 0.42f
            } else {
                0.22f
            }
            val barHeight = (minBarHeight + (size.height - minBarHeight) * wave * activeBoost)
                .coerceIn(minBarHeight, size.height)
            val left = i * (barWidth + spacing) + spacing * 0.5f
            drawRoundRect(
                color = barColor.copy(alpha = if (isActive) 0.88f else 0.30f),
                topLeft = Offset(left, centerY - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun ThemeSelectorRow(
    language: VoxLanguage,
    selectedThemeMode: VoxThemeMode,
    onSelectThemeMode: (VoxThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = VoxStringsProvider.get(language)
    val semantic = LocalVoxSemanticColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VoxThemeMode.entries.forEach { mode ->
            val selected = mode == selectedThemeMode
            val label = when (mode) {
                VoxThemeMode.SYSTEM -> strings.themeSystemLabel
                VoxThemeMode.LIGHT -> strings.themeLightLabel
                VoxThemeMode.DARK -> strings.themeDarkLabel
            }
            val icon = when (mode) {
                VoxThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                VoxThemeMode.LIGHT -> Icons.Rounded.LightMode
                VoxThemeMode.DARK -> Icons.Rounded.DarkMode
            }
            Surface(
                onClick = { onSelectThemeMode(mode) },
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("theme_option_${mode.code.lowercase()}"),
                shape = RoundedCornerShape(16.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    semantic.softBlueTint
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (selected) MaterialTheme.colorScheme.onPrimary else semantic.headingColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else semantic.headingColor
                    )
                }
            }
        }
    }
}

@Composable
fun VoxQrCodeView(
    payload: String,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(payload) { generateQrImageBitmap(payload, 512) }
    if (bitmap != null) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = modifier
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = "Care plan share QR code containing an opaque reference token only",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(200.dp)
                    .padding(14.dp)
                    .testTag("share_plan_qr_image")
            )
        }
    }
}

private fun generateQrImageBitmap(content: String, sizePx: Int): ImageBitmap? {
    if (content.isBlank()) return null
    return try {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        val darkColor = AndroidColor.rgb(23, 43, 77) // Midnight Navy #172B4D
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix.get(x, y)) darkColor else AndroidColor.WHITE
            }
        }
        Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888).asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

@Composable
fun EscalationAlertCard(
    title: String,
    body: String,
    ctaLabel: String,
    onLocateNearbyCare: () -> Unit,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val semantic = LocalVoxSemanticColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = semantic.emergencyContainer,
        border = BorderStroke(1.5.dp, semantic.emergency)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            StatusBadgePill(
                icon = Icons.Rounded.WarningAmber,
                label = "URGENT SAFETY GUIDANCE",
                containerColor = semantic.emergency,
                contentColor = Color.White
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = semantic.onEmergencyContainer,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.onEmergencyContainer
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onLocateNearbyCare,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = semantic.emergency,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("escalation_locate_care_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalHospital,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(ctaLabel)
                }
                if (onDismiss != null) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Acknowledge")
                    }
                }
            }
        }
    }
}

@Composable
fun LoadingStateBox(message: String = "Loading your care records…") {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ErrorStateCard(
    message: String,
    actionLabel: String = "Try Again",
    onRetry: (() -> Unit)? = null
) {
    val semantic = LocalVoxSemanticColors.current
    VoxCard(
        containerColor = semantic.emergencyContainer,
        borderColor = semantic.emergency
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = "Error",
                tint = semantic.emergency
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.onEmergencyContainer,
                modifier = Modifier.weight(1f)
            )
        }
        if (onRetry != null) {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onRetry,
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val semantic = LocalVoxSemanticColors.current
    VoxCard(containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(semantic.softBlueTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }

            @Composable
            fun VoxSectionHeader(
                title: String,
                subtitle: String? = null,
                modifier: Modifier = Modifier,
                trailing: (@Composable () -> Unit)? = null
            ) {
                val semantic = LocalVoxSemanticColors.current
                Row(
                    modifier = modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = semantic.headingColor,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (trailing != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        trailing()
                    }
                }
            }

            @Composable
            fun VoxPrimaryAction(
                text: String,
                onClick: () -> Unit,
                modifier: Modifier = Modifier,
                enabled: Boolean = true
            ) {
                Button(
                    onClick = onClick,
                    enabled = enabled,
                    shape = RoundedCornerShape(14.dp),
                    modifier = modifier
                        .heightIn(min = 48.dp)
                ) {
                    Text(text)
                }
            }

            @Composable
            fun VoxSecondaryAction(
                text: String,
                onClick: () -> Unit,
                modifier: Modifier = Modifier,
                enabled: Boolean = true
            ) {
                OutlinedButton(
                    onClick = onClick,
                    enabled = enabled,
                    shape = RoundedCornerShape(14.dp),
                    modifier = modifier
                        .heightIn(min = 48.dp)
                ) {
                    Text(text)
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = semantic.headingColor
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmergencyHelpSheet(
    caregiverName: String,
    caregiverPhone: String,
    clinicianName: String,
    clinicName: String,
    clinicianPhone: String = "",
    emergencyNumber: String = "112",
    onOpenNearbyCare: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalVoxSemanticColors.current
    val resolvedEmergency = emergencyNumber.filter { it.isDigit() || it == '+' }.ifBlank { "112" }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            StatusBadgePill(
                icon = Icons.Rounded.WarningAmber,
                label = "EMERGENCY & CLINICIAN HELP",
                containerColor = semantic.emergencyContainer,
                contentColor = semantic.onEmergencyContainer
            )
            Text(
                text = "Urgent Care & Warning Signs",
                style = MaterialTheme.typography.headlineSmall,
                color = semantic.emergency
            )
            Text(
                text = "Do not delay urgent medical attention if you notice fever above 100.4°F (38°C), spreading redness, foul-smelling drainage or pus, heavy bleeding, severe worsening pain, or wound separation.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = semantic.softBlueTint,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Your Care Team",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.headingColor
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$clinicianName · $clinicName",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Button(
                onClick = {
                    onDismiss()
                    onOpenNearbyCare()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("emergency_sheet_nearby_hospitals_button")
            ) {
                Icon(Icons.Rounded.LocalHospital, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Locate Nearby Hospitals on Map")
            }

            if (clinicianPhone.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clinicianPhone"))
                        context.startActivity(dialIntent)
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("emergency_call_clinician_button")
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Call Clinic: $clinicianPhone")
                }
            }

            if (caregiverPhone.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$caregiverPhone"))
                        context.startActivity(dialIntent)
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("emergency_call_caregiver_button")
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Call Caregiver: ${caregiverName.ifBlank { caregiverPhone }}")
                }
            }

            OutlinedButton(
                onClick = {
                    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$resolvedEmergency"))
                    context.startActivity(dialIntent)
                },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = semantic.emergency
                ),
                border = BorderStroke(1.dp, semantic.emergency),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("emergency_dial_112_button")
            ) {
                Icon(Icons.Rounded.Call, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Dial Emergency Helpline ($resolvedEmergency)")
            }
        }
    }
}
