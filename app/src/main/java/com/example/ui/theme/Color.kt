package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Exact Stake dark slate surface hierarchy sampled from screenshots
val StakeBgDeep = Color(0xFF0E1B24)         // Input wells, chart canvas, bottom utility bar
val StakeBgApp = Color(0xFF141F27)          // Outer frame & top header backdrop
val StakeCardArena = Color(0xFF1A252E)      // Main dice slider arena card
val StakeCardElevated = Color(0xFF21303B)   // Stats header, multiplier input card, controls panel
val StakeCardControls = Color(0xFF1E2B35)   // Lower betting controls panel matching screenshots
val StakeSurfaceControl = Color(0xFF2F4553) // Borders, ½/2× buttons, slider bezel, active tab
val StakeSurfaceHover = Color(0xFF3C5566)   // Pressed/hover surface

// Primary actions & accents
val StakeBluePrimary = Color(0xFF1475E1)    // Bet button, wallet circle
val StakeBluePressed = Color(0xFF0D62C4)
val StakeBlueThumb = Color(0xFF2689EE)      // Slider handle face
val StakeBlueThumbTop = Color(0xFF4CA4FF)   // Slider handle highlight
val StakeBlueThumbLip = Color(0xFF1464B8)   // Slider handle bottom 3D edge

// Win / Loss semantics
val StakeGreenWin = Color(0xFF00E701)       // Winning track, win badges, profit text
val StakeGreenTextDark = Color(0xFF013B01)  // Bold text on green roll pills
val StakeGreenChart = Color(0xFF00E701)
val StakeGreenChartFillTop = Color(0xFF00A06A)
val StakeGreenChartFillBottom = Color(0xFF005C4F)

val StakeRedLoss = Color(0xFFE9113C)        // Losing track, loss text
val StakeRedChart = Color(0xFFFF3A5E)
val StakeAmberWarn = Color(0xFFFFB800)

// Borders & Typography
val StakeBorder = Color(0xFF2C404E)
val StakeBorderFocused = Color(0xFF557086)
val StakeTextPrimary = Color(0xFFFFFFFF)
val StakeTextSecondary = Color(0xFFB1BAD3)
val StakeTextMuted = Color(0xFF8196A8)
