package com.spectraq.app.theme

import androidx.compose.ui.graphics.Color

// Whitish Modern Automotive Canvas & Surfaces
val WhiteCanvas = Color(0xFFF8FAFC)       // Clean slate-tinted off-white background
val WhiteSurface = Color(0xFFFFFFFF)      // Pure white card & container surfaces
val CardBorder = Color(0xFFE2E8F0)        // Subtle crisp divider & border
val CardBorderActive = Color(0xFFCBD5E1)  // Active/selected border
val CardBgMuted = Color(0xFFF1F5F9)       // Subtle recessed card background (slate 100)

// High-Contrast Slate Typography
val TextPrimary = Color(0xFF0F172A)       // Slate 900: High legibility in daylight & garage
val TextSecondary = Color(0xFF475569)     // Slate 600: Subtitles, units, secondary labels
val TextMuted = Color(0xFF94A3B8)         // Slate 400: Inactive states & placeholders
val TextHighlight = Color(0xFF1D4ED8)     // Tech Blue highlight

// Diagnostic Telemetry Accents
val BrandBlue = Color(0xFF1D4ED8)         // Deep Tech Royal Blue (primary branding & buttons)
val ElectricBlue = Color(0xFF2563EB)      // Primary telemetry accents (speed, gauges)
val EmeraldHealthy = Color(0xFF059669)    // MIL clear, normal temps, outbox synced
val EmeraldLight = Color(0xFFECFDF5)      // Emerald pill badge background
val AmberWarning = Color(0xFFD97706)      // Warning thresholds, connecting state
val AmberLight = Color(0xFFFFFBEB)        // Amber pill badge background
val CrimsonAlert = Color(0xFFDC2626)      // MIL active, redline, DTC errors
val CrimsonLight = Color(0xFFFEF2F2)      // Crimson pill badge background

// Backward compatibility aliases mapped to new whitish modern tokens
val CarbonDark = WhiteCanvas
val DarkSurface = WhiteSurface
val DarkCard = WhiteSurface
val BorderSubtle = CardBorder
val NeonCyan = BrandBlue
