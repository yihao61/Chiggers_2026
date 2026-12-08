package com.example.ridervoice.voice

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

internal fun Context.withRiderLanguage(language: RiderLanguage): Context =
    createConfigurationContext(Configuration().apply {
        setLocale(Locale.forLanguageTag(language.localeTags.first()))
    })
