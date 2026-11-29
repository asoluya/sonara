package com.sonara.app.playback

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

enum class PlayerTheme { AURORA, AURORA_BLUR, BLUR, COLOR, FULLSCREEN, MATERIAL, ONE }
enum class PlayerColorTheme { FOLLOW_APP, LIGHT, DARK }
enum class GlowProgressStyle { OFF, HYPER, ONE }
enum class MaterialPlayerBackground { MATERIAL, BLUR, AURORA, AURORA_BLUR }
enum class PlayerWeather { NONE, SNOW, RAIN }
enum class CoverAnimation { DEFAULT, CARD, BLUR, COVER, PAGE, STACK, VERTICAL_FLIP, HORIZONTAL_FLIP }
enum class CoverTheme { SQUARE, COVERFLOW, TILED }
enum class StatusBarHideMode { NEVER, ALWAYS, NOW_PLAYING_ONLY, LANDSCAPE_ONLY }
enum class LyricCopyMode {
    ASK_EVERY_TIME,
    ORIGINAL_ONLY,
    ORIGINAL_AND_TRANSLATION,
    ORIGINAL_AND_PRONUNCIATION,
    ORIGINAL_PRONUNCIATION_AND_TRANSLATION,
    PRONUNCIATION_AND_TRANSLATION,
}
enum class LyricTheme {
    BLUR,
    DEEP_STAR_SEA,
    AFTERGLOW_SHORE,
    STREAMING_SHADOWS,
    LIGHT_YEAR_DRIFT,
    NEON_CITY,
    WIND_LETTER,
    STAR_MOON,
    LIME_SODA,
    MONET_GARDEN,
    FADED_FILM,
    TOKYO_CITYSCAPE,
}

enum class TokyoSceneTime {
    FOLLOW_SYSTEM,
    DAWN,
    MORNING,
    NOON,
    DUSK,
    NIGHT,
}

enum class TokyoSceneLandmark {
    CITY_WALK,
    SHIBUYA_CROSSING,
    TOKYO_TOWER,
    SHINJUKU_NEON,
    ASAKUSA_LANTERN,
    ODAIBA_BAY,
}

internal const val PARALLAX_SENSITIVITY_MIN = 0.2f
internal const val PARALLAX_SENSITIVITY_MAX = 2.5f
internal const val PARALLAX_SENSITIVITY_DEFAULT = 1.0f
internal const val LYRIC_SCALE_MIN_PERCENT = -100f
internal const val LYRIC_SCALE_MAX_PERCENT = 200f
internal const val LYRIC_SCALE_DEFAULT_PERCENT = 0f

internal fun clampParallaxSensitivity(value: Float): Float {
    if (!value.isFinite()) return PARALLAX_SENSITIVITY_DEFAULT
    return ((value.coerceIn(PARALLAX_SENSITIVITY_MIN, PARALLAX_SENSITIVITY_MAX) * 10f).roundToInt() / 10f)
}

internal fun clampLyricScalePercent(value: Float): Float {
    if (!value.isFinite()) return LYRIC_SCALE_DEFAULT_PERCENT
    val rounded = (value.coerceIn(LYRIC_SCALE_MIN_PERCENT, LYRIC_SCALE_MAX_PERCENT) * 10f).roundToInt() / 10f
    return if (rounded == -0.0f) 0f else rounded
}

internal fun lyricScaleMultiplier(percent: Float): Float =
    (1f + clampLyricScalePercent(percent) / 100f).coerceAtLeast(0f)

internal fun formatLyricScalePercent(percent: Float): String =
    String.format(Locale.US, "%.1f%%", clampLyricScalePercent(percent))

internal fun shouldPromptLyricThemePowerNotice(
    target: LyricTheme,
    dismissed: Boolean,
): Boolean = target != LyricTheme.BLUR && !dismissed

internal fun shouldPromptSpatialLyricsPowerNotice(
    enabling: Boolean,
    dismissed: Boolean,
): Boolean = enabling && !dismissed

internal fun shouldPromptSpatialCoverPowerNotice(
    enabling: Boolean,
    dismissed: Boolean,
): Boolean = enabling && !dismissed

data class NowPlayingConfig(
    val theme: PlayerTheme = PlayerTheme.AURORA,
    val blur: Int = 0,
    val weather: PlayerWeather = PlayerWeather.NONE,
    val coverAnimation: CoverAnimation = CoverAnimation.DEFAULT,
    val immersiveCover: Boolean = false,
    val appleMusicAnimatedCover: Boolean = false,
    // Artist/album Apple Music extras are hardwired on (their settings page
    // was removed); these fields stay as always-true constants.
    val albumAnimatedCover: Boolean = true,
    val appleMusicAlbumRecordLabel: Boolean = true,
    val appleMusicArtistArtwork: Boolean = true,
    val artistAnimatedCover: Boolean = true,
    val artistWordmarkLogo: Boolean = true,
    val coverTheme: CoverTheme = CoverTheme.SQUARE,
    val tiledSwitchDwellSeconds: Float = 2.0f,
    val coverflowParallax: Boolean = false,
    val coverflowParallaxSensitivity: Float = PARALLAX_SENSITIVITY_DEFAULT,
    val tiledParallax: Boolean = false,
    val tiledParallaxSensitivity: Float = PARALLAX_SENSITIVITY_DEFAULT,
    val landscapeAutoCoverflow: Boolean = false,
    val showVolume: Boolean = true,
    val openFromNotification: Boolean = true,
    val keepLyricsAwake: Boolean = false,
    val showAudioInfo: Boolean = true,
    val swipeTracks: Boolean = true,
    val immersiveLyrics: Boolean = false,
    val immersiveSeconds: Int = 5,
    val fullscreenGlass: Boolean = true,
    val materialBackground: MaterialPlayerBackground = MaterialPlayerBackground.MATERIAL,
    val materialColorMix: Int = 50,
    val glowProgress: GlowProgressStyle = GlowProgressStyle.OFF,
    val lyricTheme: LyricTheme = LyricTheme.BLUR,
    val tokyoSceneTime: TokyoSceneTime = TokyoSceneTime.FOLLOW_SYSTEM,
    val tokyoSceneLandmark: TokyoSceneLandmark = TokyoSceneLandmark.CITY_WALK,
    val lyricThemePowerNoticeDismissed: Boolean = false,
    val spatialLyrics: Boolean = false,
    val spatialLyricsSensitivity: Float = PARALLAX_SENSITIVITY_DEFAULT,
    val spatialLyricsPowerNoticeDismissed: Boolean = false,
    val spatialCover: Boolean = false,
    val spatialCoverSensitivity: Float = PARALLAX_SENSITIVITY_DEFAULT,
    val spatialCoverPowerNoticeDismissed: Boolean = false,
    val spatialCoverDepthModel: String = "depth_anything_v2_small",
    val spatialCoverMattingModel: String = "matting_u2netp",
    val spatialCoverHardwareAcceleration: Boolean = true,
    val spatialCoverViewActive: Boolean = true,
    val mainLyricScalePercent: Float = LYRIC_SCALE_DEFAULT_PERCENT,
    val bgLyricScalePercent: Float = LYRIC_SCALE_DEFAULT_PERCENT,
    val statusBarHideMode: StatusBarHideMode = StatusBarHideMode.NEVER,
    val lyricCopyMode: LyricCopyMode = LyricCopyMode.ASK_EVERY_TIME,
    val colorThemes: Map<PlayerTheme, PlayerColorTheme> = emptyMap(),
) {
    val usesArtworkBackground: Boolean
        get() = theme == PlayerTheme.AURORA_BLUR ||
            theme == PlayerTheme.BLUR ||
            theme == PlayerTheme.FULLSCREEN ||
            (theme == PlayerTheme.MATERIAL && (materialBackground == MaterialPlayerBackground.BLUR || materialBackground == MaterialPlayerBackground.AURORA_BLUR))

    val hasBlurControl: Boolean
        get() = theme == PlayerTheme.BLUR ||
            theme == PlayerTheme.AURORA_BLUR ||
            (theme == PlayerTheme.MATERIAL && (materialBackground == MaterialPlayerBackground.BLUR || materialBackground == MaterialPlayerBackground.AURORA_BLUR))
    // 0 keeps the existing default. Negative values approach clear, positive values add blur.
    val blurRadius get() = if (blur < 0) 48f * (blur.coerceAtLeast(-64) + 64) / 64 else 48f + blur.coerceAtMost(96)

    fun colorThemeFor(target: PlayerTheme = theme): PlayerColorTheme =
        colorThemes[target] ?: PlayerColorTheme.FOLLOW_APP

    fun withColorTheme(value: PlayerColorTheme, target: PlayerTheme = theme): NowPlayingConfig =
        copy(colorThemes = colorThemes + (target to value))

    fun resolveDarkTheme(appDark: Boolean, target: PlayerTheme = theme): Boolean = when (colorThemeFor(target)) {
        PlayerColorTheme.FOLLOW_APP -> appDark
        PlayerColorTheme.LIGHT -> false
        PlayerColorTheme.DARK -> true
    }
}

/** Now-playing appearance is frozen at the built-in defaults (the settings
 * page was removed); kept as an in-memory holder so existing readers keep
 * working and session-only changes (e.g. lyric copy mode) still apply. */
class NowPlayingSettings(context: Context) {
    private val mutable = MutableStateFlow(NowPlayingConfig())
    val state = mutable.asStateFlow()
    fun update(change: (NowPlayingConfig) -> NowPlayingConfig) {
        mutable.value = change(mutable.value)
    }
}
