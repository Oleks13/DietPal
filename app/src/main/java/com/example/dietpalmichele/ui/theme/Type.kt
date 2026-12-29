package com.example.dietpalmichele.ui.theme

import android.os.Build
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.example.dietpalmichele.R

// Il file del font contiene tutti gli spessori: qui si sceglie quale usare
@OptIn(ExperimentalTextApi::class)
private fun manrope(peso: FontWeight) = Font(
    resId = R.font.manrope,
    weight = peso,
    variationSettings = FontVariation.Settings(FontVariation.weight(peso.weight))
)

// Android 7 non sa scegliere lo spessore e mostrerebbe lettere sottilissime:
// lì resta il font di sistema
private val Manrope: FontFamily = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
    FontFamily(
        manrope(FontWeight.Normal),
        manrope(FontWeight.Medium),
        manrope(FontWeight.SemiBold),
        manrope(FontWeight.Bold)
    )
} else {
    FontFamily.Default
}

// I testi di partenza di Material 3
private val Base = Typography()

private fun TextStyle.conManrope(peso: FontWeight? = fontWeight): TextStyle =
    copy(fontFamily = Manrope, fontWeight = peso)

// Uguali a quelli di partenza, ma con il font Manrope e i titoli più marcati
val Typography = Typography(
    displayLarge = Base.displayLarge.conManrope(),
    displayMedium = Base.displayMedium.conManrope(),
    displaySmall = Base.displaySmall.conManrope(FontWeight.Bold),
    headlineLarge = Base.headlineLarge.conManrope(FontWeight.Bold),
    headlineMedium = Base.headlineMedium.conManrope(FontWeight.Bold),
    headlineSmall = Base.headlineSmall.conManrope(FontWeight.Bold),
    titleLarge = Base.titleLarge.conManrope(FontWeight.Bold),
    titleMedium = Base.titleMedium.conManrope(FontWeight.SemiBold),
    titleSmall = Base.titleSmall.conManrope(FontWeight.SemiBold),
    bodyLarge = Base.bodyLarge.conManrope(),
    bodyMedium = Base.bodyMedium.conManrope(),
    bodySmall = Base.bodySmall.conManrope(),
    labelLarge = Base.labelLarge.conManrope(FontWeight.SemiBold),
    labelMedium = Base.labelMedium.conManrope(),
    labelSmall = Base.labelSmall.conManrope()
)
