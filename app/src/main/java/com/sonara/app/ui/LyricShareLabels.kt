// SPDX-License-Identifier: AGPL-3.0-or-later
package com.sonara.app.ui

/**
 * Picker labels for the lyric-share template options. These lists are indexed
 * by the matching enum's entries (`LyricTheme`, `TokyoSceneTime`,
 * `TokyoSceneLandmark`, `PlayerWeather`) and belong to the share feature;
 * they used to live in the removed NowPlayingSettingsPage and are restored
 * here verbatim so the share pages keep their own data.
 */
internal fun lyricThemeLabels(): List<String> = listOf(
    tr("player_theme_blur", "模糊"),
    tr("lyric_theme_deep_star_sea", "深潜星海"),
    tr("lyric_theme_afterglow_shore", "余晖漫岸"),
    tr("lyric_theme_streaming_shadows", "流光碎影"),
    tr("lyric_theme_light_year_drift", "光年漫溯"),
    tr("lyric_theme_neon_city", "霓虹城市"),
    tr("lyric_theme_wind_letter", "风起信笺"),
    tr("lyric_theme_star_moon", "碎星揽月"),
    tr("lyric_theme_lime_soda", "青柠苏打"),
    tr("lyric_theme_monet_garden", "莫奈花园"),
    tr("lyric_theme_faded_film", "褪色胶片"),
    tr("lyric_theme_tokyo_cityscape", "3D 东京"),
)

internal fun tokyoSceneTimeLabels(): List<String> = listOf(
    tr("tokyo_time_follow_system", "跟随系统时间"),
    tr("tokyo_time_dawn", "清晨"),
    tr("tokyo_time_morning", "上午"),
    tr("tokyo_time_noon", "正午"),
    tr("tokyo_time_dusk", "黄昏"),
    tr("tokyo_time_night", "夜晚"),
)

internal fun tokyoSceneLandmarkLabels(): List<String> = listOf(
    tr("tokyo_landmark_city_walk", "城市漫步"),
    tr("tokyo_landmark_shibuya", "涩谷十字路口"),
    tr("tokyo_landmark_tokyo_tower", "东京塔"),
    tr("tokyo_landmark_shinjuku", "新宿不夜街"),
    tr("tokyo_landmark_asakusa", "浅草仲见世"),
    tr("tokyo_landmark_odaiba", "台场彩虹湾"),
)

internal fun playerWeatherLabels(): List<String> = listOf(
    tr("player_effect_none", "不显示"),
    tr("player_effect_snow", "降雪"),
    tr("player_effect_rain", "降雨"),
)
