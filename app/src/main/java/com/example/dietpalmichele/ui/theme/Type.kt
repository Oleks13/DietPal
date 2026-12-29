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

// Il font Manrope con lo spessore scelto
@OptIn(ExperimentalTextApi::class)
private fun manrope(peso: FontWeight) = Font(
    resId = R.font.manrope,
    weight = peso,
    variationSettings = FontVariation.Settings(FontVariation.weight(peso.weight))
)

// su Android 7 lo spessore non funziona: resta il font del telefono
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

// Le misure di partenza dei testi
private val Base = Typography()

// Applica il font Manrope a un testo
private fun TextStyle.conManrope(peso: FontWeight? = fontWeight): TextStyle =
    copy(fontFamily = Manrope, fontWeight = peso)

// Gli stili dei testi usati nell'app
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
