package com.localify.app.core.design

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

private fun localifyStyle(weight: FontWeight, size: TextUnit, lineHeight: TextUnit) = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = weight,
    fontSize = size,
    lineHeight = lineHeight
)

val LocalifyTypography = Typography(
    headlineMedium = localifyStyle(FontWeight.Bold, 28.sp, 34.sp),
    headlineSmall = localifyStyle(FontWeight.Bold, 24.sp, 30.sp),
    titleLarge = localifyStyle(FontWeight.Bold, 20.sp, 26.sp),
    titleMedium = localifyStyle(FontWeight.SemiBold, 16.sp, 22.sp),
    bodyLarge = localifyStyle(FontWeight.Normal, 16.sp, 22.sp),
    bodyMedium = localifyStyle(FontWeight.Normal, 14.sp, 20.sp),
    bodySmall = localifyStyle(FontWeight.Normal, 12.sp, 16.sp),
    labelLarge = localifyStyle(FontWeight.SemiBold, 14.sp, 20.sp)
)
