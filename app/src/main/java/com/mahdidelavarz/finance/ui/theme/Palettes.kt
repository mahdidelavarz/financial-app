package com.mahdidelavarz.finance.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Colors by role. Screens use these roles and never a color literal. */
@Immutable
data class AppColors(
    val canvas: Color,
    val surface: Color,
    val text: Color,
    val textMuted: Color,
    val line: Color,
    val card: Color,
    val onCard: Color,
    /** Decorative lines on the balance card. Use the card color to hide them. */
    val cardLines: Color,
    val action: Color,
    val onAction: Color,
    val income: Color,
    val expense: Color,
)

@Immutable
data class AppPalette(
    /** Saved on the device, so keep it stable. */
    val id: String,
    val name: String,
    val light: AppColors,
    val dark: AppColors,
)

/**
 * All color choices live in this file.
 *
 * To try new colors, edit a palette here, or copy one, give it a new [AppPalette.id] and add it to
 * [all]. It then appears in the in-app color picker.
 */
object Palettes {
    val Petrol = AppPalette(
        id = "petrol",
        name = "سبز نفتی",
        light = AppColors(
            canvas = Color(0xFFF3F1EC),
            surface = Color(0xFFFFFFFF),
            text = Color(0xFF1C2E34),
            textMuted = Color(0xFF5B6A6F),
            line = Color(0xFFE2DFD7),
            card = Color(0xFF084B4B),
            onCard = Color(0xFFFFFFFF),
            cardLines = Color(0xFFC68A4E),
            action = Color(0xFF084B4B),
            onAction = Color(0xFFFFFFFF),
            income = Color(0xFF356E4E),
            expense = Color(0xFF96392F),
        ),
        dark = AppColors(
            canvas = Color(0xFF0F1720),
            surface = Color(0xFF18222C),
            text = Color(0xFFEDE8DD),
            textMuted = Color(0xFFA3AEB3),
            line = Color(0xFF2A3641),
            card = Color(0xFF073D40),
            onCard = Color(0xFFFFFFFF),
            cardLines = Color(0xFFC68A4E),
            action = Color(0xFF0B6B66),
            onAction = Color(0xFFFFFFFF),
            income = Color(0xFF8CC7A1),
            expense = Color(0xFFFFB4A5),
        ),
    )

    val Mono = AppPalette(
        id = "mono",
        name = "تک‌رنگ",
        light = AppColors(
            canvas = Color(0xFFF3F3F2),
            surface = Color(0xFFFFFFFF),
            text = Color(0xFF0E0E0E),
            textMuted = Color(0xFF636361),
            line = Color(0xFFE4E4E2),
            card = Color(0xFF0E0E0E),
            onCard = Color(0xFFFFFFFF),
            cardLines = Color(0xFFE8461E),
            action = Color(0xFF0E0E0E),
            onAction = Color(0xFFFFFFFF),
            income = Color(0xFF13703F),
            expense = Color(0xFF0E0E0E),
        ),
        dark = AppColors(
            canvas = Color(0xFF0B0B0B),
            surface = Color(0xFF1C1C1B),
            text = Color(0xFFF6F6F4),
            textMuted = Color(0xFFA09F9B),
            line = Color(0xFF2C2C2B),
            card = Color(0xFF242423),
            onCard = Color(0xFFFFFFFF),
            cardLines = Color(0xFFFF6B42),
            action = Color(0xFFF6F6F4),
            onAction = Color(0xFF0E0E0E),
            income = Color(0xFF7DD3A0),
            expense = Color(0xFFF6F6F4),
        ),
    )

    val Blue = AppPalette(
        id = "blue",
        name = "آبی",
        light = AppColors(
            canvas = Color(0xFFEFF2F5),
            surface = Color(0xFFFFFFFF),
            text = Color(0xFF0F1C26),
            textMuted = Color(0xFF586873),
            line = Color(0xFFDFE5EA),
            card = Color(0xFF0069A8),
            onCard = Color(0xFFFFFFFF),
            cardLines = Color(0xFF6CC4F2),
            action = Color(0xFF0069A8),
            onAction = Color(0xFFFFFFFF),
            income = Color(0xFF13703F),
            expense = Color(0xFFA83228),
        ),
        dark = AppColors(
            canvas = Color(0xFF0B1218),
            surface = Color(0xFF151F27),
            text = Color(0xFFEAF1F6),
            textMuted = Color(0xFF93A4B0),
            line = Color(0xFF22303A),
            card = Color(0xFF0B4A70),
            onCard = Color(0xFFFFFFFF),
            cardLines = Color(0xFF4DB8F0),
            action = Color(0xFF4DB8F0),
            onAction = Color(0xFF06202F),
            income = Color(0xFF7DD3A0),
            expense = Color(0xFFFFB0A6),
        ),
    )

    val Graphite = AppPalette(
        id = "graphite",
        name = "گرافیت و نارنجی",
        light = AppColors(
            canvas = Color(0xFFF4F4F2),
            surface = Color(0xFFFFFFFF),
            text = Color(0xFF1A1C1E),
            textMuted = Color(0xFF62666A),
            line = Color(0xFFE3E3E0),
            card = Color(0xFF1D2023),
            onCard = Color(0xFFFFFFFF),
            cardLines = Color(0xFFFF6A2B),
            action = Color(0xFFFF6A2B),
            onAction = Color(0xFF1C0D05),
            income = Color(0xFF13703F),
            expense = Color(0xFFA83228),
        ),
        dark = AppColors(
            canvas = Color(0xFF101214),
            surface = Color(0xFF1B1E21),
            text = Color(0xFFF1F1EF),
            textMuted = Color(0xFF9DA2A6),
            line = Color(0xFF2A2E32),
            card = Color(0xFF282D32),
            onCard = Color(0xFFFFFFFF),
            cardLines = Color(0xFFFF7A40),
            action = Color(0xFFFF7A40),
            onAction = Color(0xFF1C0D05),
            income = Color(0xFF7DD3A0),
            expense = Color(0xFFFFB0A6),
        ),
    )

    val Default = Petrol
    val all = listOf(Petrol, Mono, Blue, Graphite)

    /** Falls back to the default when a saved palette no longer exists. */
    fun byId(id: String?) = all.find { it.id == id } ?: Default
}
