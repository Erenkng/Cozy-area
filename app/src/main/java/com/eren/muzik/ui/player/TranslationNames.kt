package com.eren.muzik.ui.player

import com.eren.muzik.R
import com.eren.muzik.translate.TranslationModel

internal val TranslationModel.title: Int
    get() = when (this) {
        TranslationModel.QUALITY -> R.string.model_quality
        TranslationModel.FAST -> R.string.model_fast
        TranslationModel.PHONE -> R.string.model_phone
    }

internal val TranslationModel.note: Int
    get() = when (this) {
        TranslationModel.QUALITY -> R.string.model_quality_note
        TranslationModel.FAST -> R.string.model_fast_note
        TranslationModel.PHONE -> R.string.model_phone_note
    }
