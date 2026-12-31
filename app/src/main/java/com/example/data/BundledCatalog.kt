package com.example.data

import androidx.annotation.DrawableRes
import com.example.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BundledCatalog {

    const val KEY_AMOLED_PRISM = "amoled_prism"
    const val KEY_NATURE_AURORA = "nature_aurora"
    const val KEY_SPACE_NEBULA = "space_nebula"
    const val KEY_ARCH_BRUTALIST = "arch_brutalist"

    fun todayKey(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return formatter.format(Date())
    }

    @DrawableRes
    fun drawableForKey(key: String): Int = when (key) {
        KEY_NATURE_AURORA -> R.drawable.img_wall_nature_aurora_1798725034563
        KEY_SPACE_NEBULA -> R.drawable.img_wall_space_nebula_1798725035982
        KEY_ARCH_BRUTALIST -> R.drawable.img_wall_arch_brutalist_1798725036962
        else -> R.drawable.img_wall_amoled_prism_1798725035994
    }

    val starterWallpapers: List<WallpaperItem>
        get() {
            val today = todayKey()
            return listOf(
                WallpaperItem(
                    id = "bundled_amoled_prism",
                    title = "Smoked Glass Ribbon",
                    category = WallpaperCategory.AMOLED,
                    resolution = ResolutionTier.UHD_4K,
                    tags = listOf("amoled", "black", "glass", "cyan", "3d", "dark"),
                    source = WallpaperSource.Bundled(
                        drawableRes = R.drawable.img_wall_amoled_prism_1798725035994,
                        sourceRef = KEY_AMOLED_PRISM,
                    ),
                    dateKey = today,
                    isDailyDrop = true,
                    prompt = "Translucent smoked glass ribbons glowing with cyan and indigo on pure OLED black.",
                    createdAtMillis = 4L,
                ),
                WallpaperItem(
                    id = "bundled_nature_aurora",
                    title = "Midnight Alpine Aurora",
                    category = WallpaperCategory.NATURE,
                    resolution = ResolutionTier.UHD_4K,
                    tags = listOf("aurora", "mountains", "lake", "night", "emerald", "nature"),
                    source = WallpaperSource.Bundled(
                        drawableRes = R.drawable.img_wall_nature_aurora_1798725034563,
                        sourceRef = KEY_NATURE_AURORA,
                    ),
                    dateKey = today,
                    isDailyDrop = true,
                    prompt = "Snow-capped alpine peaks beneath emerald aurora borealis mirrored in a glacial lake.",
                    createdAtMillis = 3L,
                ),
                WallpaperItem(
                    id = "bundled_space_nebula",
                    title = "Ringed Eclipse Nebula",
                    category = WallpaperCategory.SPACE,
                    resolution = ResolutionTier.UHD_4K,
                    tags = listOf("space", "nebula", "planet", "cosmos", "stars", "violet"),
                    source = WallpaperSource.Bundled(
                        drawableRes = R.drawable.img_wall_space_nebula_1798725035982,
                        sourceRef = KEY_SPACE_NEBULA,
                    ),
                    dateKey = today,
                    isDailyDrop = true,
                    prompt = "Deep cobalt, violet, and molten gold emission nebula framing a backlit ringed planet.",
                    createdAtMillis = 2L,
                ),
                WallpaperItem(
                    id = "bundled_arch_brutalist",
                    title = "Travertine Golden Court",
                    category = WallpaperCategory.ARCHITECTURE,
                    resolution = ResolutionTier.UHD_4K,
                    tags = listOf("architecture", "minimal", "arches", "warm", "sunlight", "gold"),
                    source = WallpaperSource.Bundled(
                        drawableRes = R.drawable.img_wall_arch_brutalist_1798725036962,
                        sourceRef = KEY_ARCH_BRUTALIST,
                    ),
                    dateKey = today,
                    isDailyDrop = true,
                    prompt = "Modern travertine courtyard arches casting crisp diagonal shadows at golden hour.",
                    createdAtMillis = 1L,
                ),
                WallpaperItem(
                    id = "bundled_abstract_prism",
                    title = "Iridescent Obsidian Flow",
                    category = WallpaperCategory.ABSTRACT,
                    resolution = ResolutionTier.HD,
                    tags = listOf("abstract", "minimal", "glass", "indigo", "dark", "fluid"),
                    source = WallpaperSource.Bundled(
                        drawableRes = R.drawable.img_wall_amoled_prism_1798725035994,
                        sourceRef = KEY_AMOLED_PRISM,
                    ),
                    dateKey = today,
                    isDailyDrop = false,
                    prompt = "Curated HD edition tuned for crisp lock screen clock contrast.",
                    createdAtMillis = 0L,
                ),
                WallpaperItem(
                    id = "bundled_minimal_arch",
                    title = "Solstice Shadow Study",
                    category = WallpaperCategory.MINIMAL,
                    resolution = ResolutionTier.HD,
                    tags = listOf("minimal", "calm", "sand", "shadow", "clean", "sky"),
                    source = WallpaperSource.Bundled(
                        drawableRes = R.drawable.img_wall_arch_brutalist_1798725036962,
                        sourceRef = KEY_ARCH_BRUTALIST,
                    ),
                    dateKey = today,
                    isDailyDrop = false,
                    prompt = "Warm minimalist stone geometry with deep cobalt negative space above.",
                    createdAtMillis = 0L,
                ),
            )
        }
}
