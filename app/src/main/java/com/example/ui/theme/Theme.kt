package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

@Immutable
data class WalletFlowSemanticColors(
    val income: Color,
    val expense: Color,
    val profit: Color,
    val warning: Color,
    val transfer: Color,
    val cardBorder: Color,
    val elevatedSurface: Color,
    val isDark: Boolean
)

val LocalWalletFlowColors = staticCompositionLocalOf {
    WalletFlowSemanticColors(
        income = IncomeEmeraldDark,
        expense = ExpenseCoralDark,
        profit = ProfitMintDark,
        warning = WarningAmberDark,
        transfer = TransferSkyDark,
        cardBorder = DarkOutline,
        elevatedSurface = DarkElevatedSurface,
        isDark = true
    )
}

private val WalletDarkColorScheme = darkColorScheme(
    primary = SoftLavender,
    onPrimary = OnDarkPrimary,
    primaryContainer = LavenderContainerDark,
    onPrimaryContainer = SoftLavender,
    secondary = DeepLavender,
    onSecondary = OnDarkPrimary,
    secondaryContainer = DarkElevatedSurface,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = ProfitMintDark,
    onTertiary = OnDarkPrimary,
    background = CharcoalBackground,
    onBackground = DarkTextPrimary,
    surface = DarkCardSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkElevatedSurface,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = Color(0xFF282834),
    error = ExpenseCoralDark,
    onError = OnDarkPrimary
)

private val WalletLightColorScheme = lightColorScheme(
    primary = LightPrimaryIndigo,
    onPrimary = Color.White,
    primaryContainer = LightLavenderContainer,
    onPrimaryContainer = Color(0xFF211869),
    secondary = Color(0xFF6B63D6),
    onSecondary = Color.White,
    secondaryContainer = LightElevatedSurface,
    onSecondaryContainer = LightTextPrimary,
    tertiary = ProfitMintLight,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightCardSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightElevatedSurface,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    outlineVariant = Color(0xFFE7E7F1),
    error = ExpenseCoralLight,
    onError = Color.White
)

private val WalletFlowShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun WalletFlowTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) WalletDarkColorScheme else WalletLightColorScheme
    val semanticColors = if (darkTheme) {
        WalletFlowSemanticColors(
            income = IncomeEmeraldDark,
            expense = ExpenseCoralDark,
            profit = ProfitMintDark,
            warning = WarningAmberDark,
            transfer = TransferSkyDark,
            cardBorder = DarkOutline,
            elevatedSurface = DarkElevatedSurface,
            isDark = true
        )
    } else {
        WalletFlowSemanticColors(
            income = IncomeEmeraldLight,
            expense = ExpenseCoralLight,
            profit = ProfitMintLight,
            warning = WarningAmberLight,
            transfer = TransferSkyLight,
            cardBorder = LightOutline,
            elevatedSurface = LightElevatedSurface,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalWalletFlowColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WalletFlowTypography,
            shapes = WalletFlowShapes,
            content = content
        )
    }
}
