package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

data class SaldoSemanticColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val caution: Color,
    val loanGranted: Color,
    val loanReceived: Color
)

val LocalSaldoColors = staticCompositionLocalOf {
    SaldoSemanticColors(
        income = IncomeEmeraldLight,
        incomeContainer = IncomeContainerLight,
        expense = ExpenseRoseLight,
        expenseContainer = ExpenseContainerLight,
        caution = CautionAmberLight,
        loanGranted = LoanGrantedLight,
        loanReceived = LoanReceivedLight
    )
}

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = EmeraldOnPrimaryLight,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = EmeraldOnContainerLight,
    secondary = SlateSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = SlateContainerLight,
    onSecondaryContainer = LightOnSurface,
    tertiary = LoanGrantedLight,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = ExpenseRoseLight,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = EmeraldOnPrimaryDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldOnContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = DarkBackground,
    secondaryContainer = SlateContainerDark,
    onSecondaryContainer = DarkOnSurface,
    tertiary = LoanGrantedDark,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = ExpenseRoseDark,
    onError = Color(0xFF4C0519)
)

private val SaldoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SaldoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) {
        SaldoSemanticColors(
            income = IncomeEmeraldDark,
            incomeContainer = IncomeContainerDark,
            expense = ExpenseRoseDark,
            expenseContainer = ExpenseContainerDark,
            caution = CautionAmberDark,
            loanGranted = LoanGrantedDark,
            loanReceived = LoanReceivedDark
        )
    } else {
        SaldoSemanticColors(
            income = IncomeEmeraldLight,
            incomeContainer = IncomeContainerLight,
            expense = ExpenseRoseLight,
            expenseContainer = ExpenseContainerLight,
            caution = CautionAmberLight,
            loanGranted = LoanGrantedLight,
            loanReceived = LoanReceivedLight
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalSaldoColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SaldoTypography,
            shapes = SaldoShapes,
            content = content
        )
    }
}
