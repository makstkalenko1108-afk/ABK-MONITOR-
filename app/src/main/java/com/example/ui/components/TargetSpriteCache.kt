package com.example.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.data.model.ThreatType
import java.util.Locale

/**
 * Resolves the exact photo-extracted drawable sprite for a target type / subtype hint.
 * Returns null for target types without a provided reference photo (falls back to crisp vector glyph).
 */
@DrawableRes
fun resolveTargetSpriteRes(threatType: ThreatType, hintText: String? = null): Int? {
    val h = hintText.orEmpty().lowercase(Locale.ROOT)
    return when {
        h.contains("герань-5") || h.contains("герань 5") || h.contains("geran-5") -> R.drawable.ic_target_geran5
        h.contains("герань-4") || h.contains("герань 4") || h.contains("geran-4") -> R.drawable.ic_target_reactive_uav
        h.contains("точка-у") || h.contains("точка у") || h.contains("точка") || h.contains("tochka") -> R.drawable.ic_target_tochka
        h.contains("kn-23") || h.contains("кн-23") || h.contains("kn23") || h.contains("кн23") -> R.drawable.ic_target_kn23
        h.contains("с-400") || h.contains("s-400") || h.contains("с400") || h.contains("s400") -> R.drawable.ic_target_s400
        h.contains("циркон") || h.contains("zircon") -> R.drawable.ic_target_zircon
        h.contains("іскандер-к") || h.contains("искандер-к") || h.contains("iskander-k") -> R.drawable.ic_target_cruise_missile
        h.contains("іскандер-м") || h.contains("искандер-м") || h.contains("iskander-m") -> R.drawable.ic_target_ballistic
        threatType == ThreatType.UAV -> R.drawable.ic_target_uav
        threatType == ThreatType.REACTIVE_UAV -> R.drawable.ic_target_reactive_uav
        threatType == ThreatType.CRUISE_MISSILE -> R.drawable.ic_target_cruise_missile
        threatType == ThreatType.BALLISTIC -> R.drawable.ic_target_ballistic
        else -> null
    }
}

private val ALL_TARGET_SPRITE_RES = listOf(
    R.drawable.ic_target_uav,
    R.drawable.ic_target_reactive_uav,
    R.drawable.ic_target_geran5,
    R.drawable.ic_target_ballistic,
    R.drawable.ic_target_cruise_missile,
    R.drawable.ic_target_tochka,
    R.drawable.ic_target_kn23,
    R.drawable.ic_target_s400,
    R.drawable.ic_target_zircon
)

private object TargetSpriteMemoryCache {
    @Volatile
    private var cached: Map<Int, ImageBitmap>? = null

    fun get(context: Context): Map<Int, ImageBitmap> {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val appCtx = context.applicationContext
            val map = HashMap<Int, ImageBitmap>(ALL_TARGET_SPRITE_RES.size)
            for (resId in ALL_TARGET_SPRITE_RES) {
                val bmp = BitmapFactory.decodeResource(appCtx.resources, resId)
                if (bmp != null) {
                    map[resId] = bmp.asImageBitmap()
                }
            }
            cached = map
            return map
        }
    }
}

@Composable
fun rememberTargetSpriteBitmaps(): Map<Int, ImageBitmap> {
    val context = LocalContext.current
    return remember(context) { TargetSpriteMemoryCache.get(context) }
}
