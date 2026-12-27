package com.airmesh.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.airmesh.R

/** Noto Serif Display, for names and titles. All fonts are under the SIL Open Font License, see assets/licenses. */
val Display = FontFamily(
    Font(R.font.display_medium, FontWeight.Medium),
    Font(R.font.display_semibold, FontWeight.SemiBold),
)

/** Commissioner, a Greek typeface, for everything that has to be read quickly. */
val Body = FontFamily(
    Font(R.font.body_regular, FontWeight.Normal),
    Font(R.font.body_medium, FontWeight.Medium),
    Font(R.font.body_semibold, FontWeight.SemiBold),
)

/** GFS Neohellenic, made for classical texts. It takes the place of [Body], which has no breathings. */
val AncientBody = FontFamily(
    Font(R.font.ancient_regular, FontWeight.Normal),
    Font(R.font.ancient_bold, FontWeight.SemiBold),
)
