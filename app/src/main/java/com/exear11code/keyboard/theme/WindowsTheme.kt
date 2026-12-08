package com.exear11code.keyboard.theme

import org.json.JSONObject

enum class WindowsStyle(val id: String, val displayName: String, val shortTag: String) {
    WIN11("win11", "Windows 11 (Fluent / Mica)", "WIN11"),
    WIN10("win10", "Windows 10 (Moderno)", "WIN10"),
    WIN8("win8", "Windows 8 (Metro)", "WIN8"),
    WIN7("win7", "Windows 7 (Aero Glass)", "WIN7"),
    WINXP("winxp", "Windows XP (Luna)", "WINXP"),
    WINME("winme", "Windows Me (Clásico)", "WINME"),
    WIN98("win98", "Windows 98 (Retro)", "WIN98"),
    WIN96("win96", "Windows 96 (Retro 9x)", "WIN96");

    companion object {
        fun fromId(id: String): WindowsStyle = entries.firstOrNull { it.id == id } ?: WIN11
    }
}

enum class KeyFontStyle(val id: String, val displayName: String) {
    SANS("sans", "Sans-Serif (Moderna)"),
    MONO("mono", "Monospace (Código / Retro)"),
    SERIF("serif", "Serif (Clásica)"),
    BOLD("bold", "Negrita (Compacta)");

    companion object {
        fun fromId(id: String): KeyFontStyle = entries.firstOrNull { it.id == id } ?: SANS
    }
}

data class ThemeConfig(
    val styleId: String = WindowsStyle.WIN11.id,
    val bgColor: Int = 0xFF1C1E22.toInt(),
    val bgGradientEndColor: Int = 0xFF12151C.toInt(),
    val useGradient: Boolean = false,
    val toolbarColor: Int = 0xFF16181B.toInt(),
    val keyColor: Int = 0xFF2D3138.toInt(),
    val keyPressedColor: Int = 0xFF3E434D.toInt(),
    val specialKeyColor: Int = 0xFF23262C.toInt(),
    val actionKeyColor: Int = 0xFF0078D4.toInt(),
    val keyTextColor: Int = 0xFFF5F5F5.toInt(),
    val subTextColor: Int = 0xFF9BA3AF.toInt(),
    val shadowColor: Int = 0xFF111317.toInt(),
    val neonEnabled: Boolean = false,
    val neonColor: Int = 0xFF00E5FF.toInt(),
    val shadow3dEnabled: Boolean = true,
    val cornerRadiusDp: Float = 8f,
    val keyGapDp: Float = 2.5f,
    val keyTextSizeSp: Float = 18f,
    val keyOpacityPercent: Int = 100,
    val fontStyleId: String = KeyFontStyle.SANS.id,
    val useCustomBgImage: Boolean = false
) {
    fun toJson(): String {
        return JSONObject().apply {
            put("styleId", styleId)
            put("bgColor", bgColor)
            put("bgGradientEndColor", bgGradientEndColor)
            put("useGradient", useGradient)
            put("toolbarColor", toolbarColor)
            put("keyColor", keyColor)
            put("keyPressedColor", keyPressedColor)
            put("specialKeyColor", specialKeyColor)
            put("actionKeyColor", actionKeyColor)
            put("keyTextColor", keyTextColor)
            put("subTextColor", subTextColor)
            put("shadowColor", shadowColor)
            put("neonEnabled", neonEnabled)
            put("neonColor", neonColor)
            put("shadow3dEnabled", shadow3dEnabled)
            put("cornerRadiusDp", cornerRadiusDp.toDouble())
            put("keyGapDp", keyGapDp.toDouble())
            put("keyTextSizeSp", keyTextSizeSp.toDouble())
            put("keyOpacityPercent", keyOpacityPercent)
            put("fontStyleId", fontStyleId)
            put("useCustomBgImage", useCustomBgImage)
        }.toString(2)
    }

    companion object {
        fun fromJson(raw: String): ThemeConfig? {
            return try {
                val j = JSONObject(raw)
                ThemeConfig(
                    styleId = j.optString("styleId", WindowsStyle.WIN11.id),
                    bgColor = j.optInt("bgColor", 0xFF1C1E22.toInt()),
                    bgGradientEndColor = j.optInt("bgGradientEndColor", 0xFF12151C.toInt()),
                    useGradient = j.optBoolean("useGradient", false),
                    toolbarColor = j.optInt("toolbarColor", 0xFF16181B.toInt()),
                    keyColor = j.optInt("keyColor", 0xFF2D3138.toInt()),
                    keyPressedColor = j.optInt("keyPressedColor", 0xFF3E434D.toInt()),
                    specialKeyColor = j.optInt("specialKeyColor", 0xFF23262C.toInt()),
                    actionKeyColor = j.optInt("actionKeyColor", 0xFF0078D4.toInt()),
                    keyTextColor = j.optInt("keyTextColor", 0xFFF5F5F5.toInt()),
                    subTextColor = j.optInt("subTextColor", 0xFF9BA3AF.toInt()),
                    shadowColor = j.optInt("shadowColor", 0xFF111317.toInt()),
                    neonEnabled = j.optBoolean("neonEnabled", false),
                    neonColor = j.optInt("neonColor", 0xFF00E5FF.toInt()),
                    shadow3dEnabled = j.optBoolean("shadow3dEnabled", true),
                    cornerRadiusDp = j.optDouble("cornerRadiusDp", 8.0).toFloat().coerceIn(0f, 18f),
                    keyGapDp = j.optDouble("keyGapDp", 2.5).toFloat().coerceIn(1f, 6f),
                    keyTextSizeSp = j.optDouble("keyTextSizeSp", 18.0).toFloat().coerceIn(13f, 22f),
                    keyOpacityPercent = j.optInt("keyOpacityPercent", 100).coerceIn(35, 100),
                    fontStyleId = j.optString("fontStyleId", KeyFontStyle.SANS.id),
                    useCustomBgImage = j.optBoolean("useCustomBgImage", false)
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

object WindowsThemePresets {
    fun getPreset(style: WindowsStyle): ThemeConfig {
        return when (style) {
            WindowsStyle.WIN11 -> ThemeConfig(
                styleId = style.id,
                bgColor = 0xFF1C1E22.toInt(),
                bgGradientEndColor = 0xFF151820.toInt(),
                useGradient = false,
                toolbarColor = 0xFF16181B.toInt(),
                keyColor = 0xFF2D3138.toInt(),
                keyPressedColor = 0xFF424852.toInt(),
                specialKeyColor = 0xFF23262C.toInt(),
                actionKeyColor = 0xFF0078D4.toInt(),
                keyTextColor = 0xFFF5F5F5.toInt(),
                subTextColor = 0xFF9BA3AF.toInt(),
                shadowColor = 0xFF101216.toInt(),
                neonEnabled = false,
                shadow3dEnabled = true,
                cornerRadiusDp = 8f,
                keyGapDp = 2.5f,
                keyTextSizeSp = 18f,
                fontStyleId = KeyFontStyle.SANS.id
            )

            WindowsStyle.WIN10 -> ThemeConfig(
                styleId = style.id,
                bgColor = 0xFF1F1F1F.toInt(),
                bgGradientEndColor = 0xFF1F1F1F.toInt(),
                useGradient = false,
                toolbarColor = 0xFF141414.toInt(),
                keyColor = 0xFF333333.toInt(),
                keyPressedColor = 0xFF4D4D4D.toInt(),
                specialKeyColor = 0xFF272727.toInt(),
                actionKeyColor = 0xFF0078D7.toInt(),
                keyTextColor = 0xFFFFFFFF.toInt(),
                subTextColor = 0xFFB0B0B0.toInt(),
                shadowColor = 0xFF111111.toInt(),
                neonEnabled = false,
                shadow3dEnabled = false,
                cornerRadiusDp = 2f,
                keyGapDp = 2f,
                keyTextSizeSp = 18f,
                fontStyleId = KeyFontStyle.SANS.id
            )

            WindowsStyle.WIN8 -> ThemeConfig(
                styleId = style.id,
                bgColor = 0xFF180052.toInt(),
                bgGradientEndColor = 0xFF004050.toInt(),
                useGradient = true,
                toolbarColor = 0xFF11003A.toInt(),
                keyColor = 0xFF1BA1E2.toInt(),
                keyPressedColor = 0xFF49BCEF.toInt(),
                specialKeyColor = 0xFF00ABA9.toInt(),
                actionKeyColor = 0xFFE51400.toInt(),
                keyTextColor = 0xFFFFFFFF.toInt(),
                subTextColor = 0xFFE0F7FA.toInt(),
                shadowColor = 0xFF0B0026.toInt(),
                neonEnabled = false,
                shadow3dEnabled = false,
                cornerRadiusDp = 0f,
                keyGapDp = 3f,
                keyTextSizeSp = 18f,
                fontStyleId = KeyFontStyle.SANS.id
            )

            WindowsStyle.WIN7 -> ThemeConfig(
                styleId = style.id,
                bgColor = 0xFF1B3554.toInt(),
                bgGradientEndColor = 0xFF0E1D30.toInt(),
                useGradient = true,
                toolbarColor = 0xFF142840.toInt(),
                keyColor = 0xFF2F537B.toInt(),
                keyPressedColor = 0xFF4777AC.toInt(),
                specialKeyColor = 0xFF233F5E.toInt(),
                actionKeyColor = 0xFF3B9AE1.toInt(),
                keyTextColor = 0xFFF2F8FF.toInt(),
                subTextColor = 0xFFB8D4F0.toInt(),
                shadowColor = 0xFF091422.toInt(),
                neonEnabled = true,
                neonColor = 0xFF70C5FF.toInt(),
                shadow3dEnabled = true,
                cornerRadiusDp = 6f,
                keyGapDp = 2.5f,
                keyTextSizeSp = 18f,
                keyOpacityPercent = 88,
                fontStyleId = KeyFontStyle.SANS.id
            )

            WindowsStyle.WINXP -> ThemeConfig(
                styleId = style.id,
                bgColor = 0xFFECE9D8.toInt(),
                bgGradientEndColor = 0xFFDCD8C0.toInt(),
                useGradient = true,
                toolbarColor = 0xFF0054E3.toInt(),
                keyColor = 0xFFFFFFFF.toInt(),
                keyPressedColor = 0xFFD6E6FA.toInt(),
                specialKeyColor = 0xFFD8D4C2.toInt(),
                actionKeyColor = 0xFF3C9E3C.toInt(),
                keyTextColor = 0xFF141414.toInt(),
                subTextColor = 0xFFFFFFFF.toInt(),
                shadowColor = 0xFF8E8B7A.toInt(),
                neonEnabled = false,
                shadow3dEnabled = true,
                cornerRadiusDp = 5f,
                keyGapDp = 2.5f,
                keyTextSizeSp = 17.5f,
                fontStyleId = KeyFontStyle.SANS.id
            )

            WindowsStyle.WINME -> ThemeConfig(
                styleId = style.id,
                bgColor = 0xFFD4D0C8.toInt(),
                bgGradientEndColor = 0xFFD4D0C8.toInt(),
                useGradient = false,
                toolbarColor = 0xFF0A246A.toInt(),
                keyColor = 0xFFEAE8E3.toInt(),
                keyPressedColor = 0xFFBFBBB2.toInt(),
                specialKeyColor = 0xFFC5C1B8.toInt(),
                actionKeyColor = 0xFF0A246A.toInt(),
                keyTextColor = 0xFF111111.toInt(),
                subTextColor = 0xFFFFFFFF.toInt(),
                shadowColor = 0xFF6B6963.toInt(),
                neonEnabled = false,
                shadow3dEnabled = true,
                cornerRadiusDp = 0f,
                keyGapDp = 2f,
                keyTextSizeSp = 17f,
                fontStyleId = KeyFontStyle.SANS.id
            )

            WindowsStyle.WIN98 -> ThemeConfig(
                styleId = style.id,
                bgColor = 0xFFC0C0C0.toInt(),
                bgGradientEndColor = 0xFFC0C0C0.toInt(),
                useGradient = false,
                toolbarColor = 0xFF000080.toInt(),
                keyColor = 0xFFDCDCDC.toInt(),
                keyPressedColor = 0xFFA6A6A6.toInt(),
                specialKeyColor = 0xFFB0B0B0.toInt(),
                actionKeyColor = 0xFF000080.toInt(),
                keyTextColor = 0xFF000000.toInt(),
                subTextColor = 0xFFFFFFFF.toInt(),
                shadowColor = 0xFF555555.toInt(),
                neonEnabled = false,
                shadow3dEnabled = true,
                cornerRadiusDp = 0f,
                keyGapDp = 2f,
                keyTextSizeSp = 17f,
                fontStyleId = KeyFontStyle.MONO.id
            )

            WindowsStyle.WIN96 -> ThemeConfig(
                styleId = style.id,
                bgColor = 0xFFC3C7CB.toInt(),
                bgGradientEndColor = 0xFFB3B7BB.toInt(),
                useGradient = false,
                toolbarColor = 0xFF008080.toInt(),
                keyColor = 0xFFE4E6E8.toInt(),
                keyPressedColor = 0xFF9EA3A8.toInt(),
                specialKeyColor = 0xFFB4B8BC.toInt(),
                actionKeyColor = 0xFF008080.toInt(),
                keyTextColor = 0xFF000000.toInt(),
                subTextColor = 0xFFFFFFFF.toInt(),
                shadowColor = 0xFF4A4D50.toInt(),
                neonEnabled = false,
                shadow3dEnabled = true,
                cornerRadiusDp = 0f,
                keyGapDp = 2f,
                keyTextSizeSp = 17f,
                fontStyleId = KeyFontStyle.MONO.id
            )
        }
    }
}
