package com.eren.muzik.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

/** Her sekmenin üstüne açılan sayfalar, en üstteki sonda; metin olarak ki ekran yeniden kurulunca kaybolmasın. */
internal class PageStacks(start: Map<Tab, List<String>> = emptyMap()) {
    private var all by mutableStateOf(start)

    operator fun get(tab: Tab): List<String> = all[tab].orEmpty()

    operator fun set(tab: Tab, pages: List<String>) {
        all = all + (tab to pages)
    }

    companion object {
        val Saver = listSaver<PageStacks, String>(
            save = { stacks -> stacks.all.flatMap { (tab, pages) -> pages.map { "${tab.name} $it" } } },
            restore = { saved -> PageStacks(saved.groupBy({ Tab.valueOf(it.substringBefore(' ')) }, { it.substringAfter(' ') })) },
        )
    }
}
