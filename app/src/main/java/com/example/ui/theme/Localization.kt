package com.example.ui.theme

import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

val LocalGfxResources = staticCompositionLocalOf<Resources?> { null }

@Composable
fun rememberLocalizedResources(language: AppLanguage): Resources {
    val context = LocalContext.current
    return remember(language, context) {
        val locale = Locale.forLanguageTag(language.code)
        val config = Configuration(context.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        context.createConfigurationContext(config).resources
    }
}

@Composable
@ReadOnlyComposable
fun gfxString(@StringRes id: Int): String {
    val res = LocalGfxResources.current ?: LocalContext.current.resources
    return res.getString(id)
}

@Composable
@ReadOnlyComposable
fun gfxString(@StringRes id: Int, vararg formatArgs: Any): String {
    val res = LocalGfxResources.current ?: LocalContext.current.resources
    return res.getString(id, *formatArgs)
}
