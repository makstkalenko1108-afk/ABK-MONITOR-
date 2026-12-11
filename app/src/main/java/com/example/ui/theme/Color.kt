package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Obsidian Cockpit Dark Palette
val RadarDeepBg = Color(0xFF040810)
val RadarSurface = Color(0xFF0A111D)
val RadarSurfaceElevated = Color(0xFF101B2D)
val RadarSurfaceHighlight = Color(0xFF17263D)
val RadarBorderSubtle = Color(0xFF1C2F47)
val RadarBorderBright = Color(0xFF2B486B)

// Luminous Tactical Accents
val RadarCyan = Color(0xFF22D3EE)
val RadarCyanDim = Color(0xFF0E4A5C)
val RadarTeal = Color(0xFF14B8A6)
val RadarGreen = Color(0xFF10B981)
val RadarGreenDim = Color(0xFF0D3B2C)

// Threat Classification Colors
val ThreatBallisticRed = Color(0xFFFF2E4C)
val ThreatMissileOrange = Color(0xFFFF4D6D)
val ThreatUavAmber = Color(0xFFFACC15)       // Clear tactical yellow for UAVs & yellow alerts
val ThreatAlertYellow = Color(0xFFFDE047)    // Bright warning yellow for approaching / watch zones
val ThreatCabBlue = Color(0xFF38BDF8)
val ThreatAviationPurple = Color(0xFFA855F7)
val ThreatReconTeal = Color(0xFF2DD4BF)

// Cartographic Map Layer Colors
val MapWaterFill = Color(0xFF030A14)          // Black Sea & Sea of Azov deep marine
val MapNeighborLand = Color(0xFF07101A)       // Surrounding neighbor territory
val MapLandBase = Color(0xFF101F30)           // Clear Ukraine territory
val MapLandAlertFill = Color(0x70EF233C)      // Vivid RED alert fill (CRITICAL: air raid / missiles / ballistics)
val MapLandWarningFill = Color(0x5CFACC15)    // Vivid YELLOW alert fill (WARNING: UAV / CAB threat)
val MapLandWatchFill = Color(0x3DFDE047)      // Soft YELLOW early-warning fill (WATCH: projected flight corridor)
val MapOblastStroke = Color(0xFF436F99)
val MapRaionStroke = Color(0xFF2E4D6D)
val MapCityBorderStroke = Color(0xFF5CE1E6)
val MapCityFill = Color(0x285CE1E6)
val MapGridStroke = Color(0x1438BDF8)

// Text Colors
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)
val TextMuted = Color(0xFF64748B)
