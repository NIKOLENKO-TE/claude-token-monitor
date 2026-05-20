package com.claudemonitor.settings

import com.intellij.ui.JBColor
import com.intellij.util.ui.UIUtil
import java.awt.Color

/** Light/dark palette for settings previews only (not the live status-bar popup). */
object PreviewDisplayTheme {

    var lightPreview: Boolean = false

    fun widgetBackground(): Color =
        if (lightPreview) Color(0xFAFAFA) else Color(0x2B2B2B)

    fun popupBackground(): Color = widgetBackground()

    fun chartBackground(): Color =
        if (lightPreview) Color(0xF5F5F5) else Color(0x252525)
}

/** Resolves popup colors: [forcedLight] null = follow IDE LaF, true/false = fixed settings preview theme. */
internal fun previewThemeColor(forcedLight: Boolean?, light: Color, dark: Color): Color =
    when (forcedLight) {
        true -> light
        false -> dark
        null -> JBColor(light, dark)
    }

internal fun previewLabelForeground(forcedLight: Boolean?): Color =
    when (forcedLight) {
        true -> Color(0x1E1E1E)
        false -> Color(0xCCCCCC)
        null -> UIUtil.getLabelForeground()
    }
