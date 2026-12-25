package com.eren.muzik.ui

import androidx.compose.ui.semantics.semantics
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import com.eren.muzik.R

internal enum class Tab(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    HOME(R.string.tab_home, R.drawable.ic_home),
    SEARCH(R.string.tab_search, R.drawable.ic_search),
    LIBRARY(R.string.tab_library, R.drawable.ic_library),

    /** Artık çubukta değil, Kitaplık'ta. Güncellemeden önceki ekranın kaydı okunabilsin diye adı duruyor. */
    DOWNLOADS(R.string.tab_downloads, R.drawable.ic_download);

    companion object {
        val shown = listOf(HOME, SEARCH, LIBRARY)
    }
}
