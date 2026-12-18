package com.tlt.translator.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font as ComposeFont
import com.tlt.translator.R

private const val GoogleSansFlexRond = 100f

/** Google Sans Flex Rounded variable font, matching the StitchX app design. */
@OptIn(ExperimentalTextApi::class)
private val ShellFontFamily = FontFamily(
    ComposeFont(
        resId = R.font.gflex_variable,
        weight = FontWeight.Light,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(FontWeight.Light.weight),
            FontVariation.Setting("ROND", GoogleSansFlexRond),
        ),
    ),
    ComposeFont(
        resId = R.font.gflex_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(FontWeight.Normal.weight),
            FontVariation.Setting("ROND", GoogleSansFlexRond),
        ),
    ),
    ComposeFont(
        resId = R.font.gflex_variable,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(FontWeight.Medium.weight),
            FontVariation.Setting("ROND", GoogleSansFlexRond),
        ),
    ),
    ComposeFont(
        resId = R.font.gflex_variable,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(FontWeight.SemiBold.weight),
            FontVariation.Setting("ROND", GoogleSansFlexRond),
        ),
    ),
    ComposeFont(
        resId = R.font.gflex_variable,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(FontWeight.Bold.weight),
            FontVariation.Setting("ROND", GoogleSansFlexRond),
        ),
    ),
)

private fun Typography.withShellFont(): Typography = copy(
    displayLarge = displayLarge.copy(fontFamily = ShellFontFamily),
    displayMedium = displayMedium.copy(fontFamily = ShellFontFamily),
    displaySmall = displaySmall.copy(fontFamily = ShellFontFamily),
    headlineLarge = headlineLarge.copy(fontFamily = ShellFontFamily),
    headlineMedium = headlineMedium.copy(fontFamily = ShellFontFamily),
    headlineSmall = headlineSmall.copy(fontFamily = ShellFontFamily),
    titleLarge = titleLarge.copy(fontFamily = ShellFontFamily),
    titleMedium = titleMedium.copy(fontFamily = ShellFontFamily),
    titleSmall = titleSmall.copy(fontFamily = ShellFontFamily),
    bodyLarge = bodyLarge.copy(fontFamily = ShellFontFamily),
    bodyMedium = bodyMedium.copy(fontFamily = ShellFontFamily),
    bodySmall = bodySmall.copy(fontFamily = ShellFontFamily),
    labelLarge = labelLarge.copy(fontFamily = ShellFontFamily),
    labelMedium = labelMedium.copy(fontFamily = ShellFontFamily),
    labelSmall = labelSmall.copy(fontFamily = ShellFontFamily),
    displayLargeEmphasized = displayLargeEmphasized.copy(fontFamily = ShellFontFamily),
    displayMediumEmphasized = displayMediumEmphasized.copy(fontFamily = ShellFontFamily),
    displaySmallEmphasized = displaySmallEmphasized.copy(fontFamily = ShellFontFamily),
    headlineLargeEmphasized = headlineLargeEmphasized.copy(fontFamily = ShellFontFamily),
    headlineMediumEmphasized = headlineMediumEmphasized.copy(fontFamily = ShellFontFamily),
    headlineSmallEmphasized = headlineSmallEmphasized.copy(fontFamily = ShellFontFamily),
    titleLargeEmphasized = titleLargeEmphasized.copy(fontFamily = ShellFontFamily),
    titleMediumEmphasized = titleMediumEmphasized.copy(fontFamily = ShellFontFamily),
    titleSmallEmphasized = titleSmallEmphasized.copy(fontFamily = ShellFontFamily),
    bodyLargeEmphasized = bodyLargeEmphasized.copy(fontFamily = ShellFontFamily),
    bodyMediumEmphasized = bodyMediumEmphasized.copy(fontFamily = ShellFontFamily),
    bodySmallEmphasized = bodySmallEmphasized.copy(fontFamily = ShellFontFamily),
    labelLargeEmphasized = labelLargeEmphasized.copy(fontFamily = ShellFontFamily),
    labelMediumEmphasized = labelMediumEmphasized.copy(fontFamily = ShellFontFamily),
    labelSmallEmphasized = labelSmallEmphasized.copy(fontFamily = ShellFontFamily),
)

val AppTypography: Typography = Typography().withShellFont()
