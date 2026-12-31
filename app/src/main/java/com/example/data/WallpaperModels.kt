package com.example.data

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.ui.graphics.vector.ImageVector
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class WallpaperCategory(
    val id: String,
    val label: String,
    val tagline: String,
    val icon: ImageVector,
    val artDirectionHint: String,
) {
    ALL(
        id = "All",
        label = "All",
        tagline = "Curated HD & 4K drops",
        icon = Icons.Rounded.GridView,
        artDirectionHint = "diverse luxury dark OLED, nature, space, abstract, and architectural scenes",
    ),
    AMOLED(
        id = "AMOLED",
        label = "AMOLED",
        tagline = "Deep pitch-black OLED art",
        icon = Icons.Rounded.Contrast,
        artDirectionHint = "true pitch-black #050507 OLED backgrounds with luminous glass, silk, or neon rim light",
    ),
    NATURE(
        id = "Nature",
        label = "Nature",
        tagline = "Alps, aurora & serenity",
        icon = Icons.Rounded.Landscape,
        artDirectionHint = "moody dramatic natural landscapes, aurora skies, alpine peaks, ocean mist, twilight forests",
    ),
    SPACE(
        id = "Space",
        label = "Space",
        tagline = "Nebulae, eclipses & cosmos",
        icon = Icons.Rounded.RocketLaunch,
        artDirectionHint = "deep space astronomical photography, nebulae, backlit ringed planets, solar eclipses, crisp starfields",
    ),
    ABSTRACT(
        id = "Abstract",
        label = "Abstract",
        tagline = "3D glass, waves & light",
        icon = Icons.Rounded.AutoAwesome,
        artDirectionHint = "museum-grade 3D sculptural renders, translucent smoked glass, fluid gradients, iridescent light refraction",
    ),
    MINIMAL(
        id = "Minimal",
        label = "Minimal",
        tagline = "Calm geometry & negative space",
        icon = Icons.Rounded.BlurOn,
        artDirectionHint = "clean minimalist geometric forms, soft shadows, harmonious calm palettes, generous top negative space for clock",
    ),
    ARCHITECTURE(
        id = "Architecture",
        label = "Architecture",
        tagline = "Sunlight, arches & brutalism",
        icon = Icons.Rounded.Apartment,
        artDirectionHint = "editorial modern architecture, travertine arches, golden hour diagonal shadows, twilight glass towers",
    );

    companion object {
        val generatableCategories: List<WallpaperCategory> =
            entries.filter { it != ALL }

        fun fromId(raw: String?): WallpaperCategory =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: AMOLED
    }
}

enum class ResolutionTier(
    val wireValue: String,
    val label: String,
    val pixelLabel: String,
) {
    HD("HD", "HD", "1080 × 1920"),
    UHD_4K("4K", "4K", "2160 × 3840");

    companion object {
        fun fromWire(raw: String?): ResolutionTier =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: UHD_4K
    }
}

enum class ThemeMode(val wireValue: String, val label: String) {
    DARK("DARK", "Dark"),
    LIGHT("LIGHT", "Light"),
    SYSTEM("SYSTEM", "System");

    companion object {
        fun fromWire(raw: String?): ThemeMode =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: DARK
    }
}

enum class PremiumPlan(
    val wireValue: String,
    val title: String,
    val priceLabel: String,
    val badge: String? = null,
) {
    NONE("NONE", "Free", "₹0"),
    MONTHLY("MONTHLY", "Monthly", "₹99 / mo"),
    YEARLY("YEARLY", "Yearly", "₹699 / yr", "Save 42%");

    companion object {
        fun fromWire(raw: String?): PremiumPlan =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: NONE
    }
}

sealed interface WallpaperSource {
    val sourceTypeWire: String
    val sourceRef: String

    data class Bundled(
        @DrawableRes val drawableRes: Int,
        override val sourceRef: String,
    ) : WallpaperSource {
        override val sourceTypeWire: String = "BUNDLED"
    }

    data class LocalFile(
        val fileName: String,
    ) : WallpaperSource {
        override val sourceTypeWire: String = "AI_GENERATED"
        override val sourceRef: String = fileName
    }
}

data class WallpaperItem(
    val id: String,
    val title: String,
    val category: WallpaperCategory,
    val resolution: ResolutionTier,
    val tags: List<String>,
    val source: WallpaperSource,
    val dateKey: String,
    val isDailyDrop: Boolean = false,
    val prompt: String = "",
    val createdAtMillis: Long = 0L,
)

// --- Firestore DTO Models (@Keep + @IgnoreExtraProperties + defaults + @DocumentId) ---

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val themeMode: String = ThemeMode.DARK.wireValue,
    val premiumActive: Boolean = false,
    val premiumPlan: String = PremiumPlan.NONE.wireValue,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FavoriteWallpaper(
    @DocumentId val id: String = "",
    val userId: String = "",
    val wallpaperId: String = "",
    val title: String = "",
    val category: String = WallpaperCategory.AMOLED.id,
    val resolution: String = ResolutionTier.UHD_4K.wireValue,
    val sourceType: String = "BUNDLED",
    val sourceRef: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GeneratedWallpaperRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = WallpaperCategory.AMOLED.id,
    val prompt: String = "",
    val resolution: String = ResolutionTier.UHD_4K.wireValue,
    val dateKey: String = "",
    val localFileName: String = "",
    val tags: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
