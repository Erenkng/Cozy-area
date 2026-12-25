package androidx.compose.ui.text.font

import com.eren.muzik.R

private val files: Map<Int, String> by lazy { R.font::class.java.fields.filter { it.type == Int::class.java }.associate { it.getInt(null) to it.name } }

/** Telefondaki yazı tipi dosyaları. */
fun Font(resId: Int, weight: FontWeight): Font = androidx.compose.ui.text.platform.Font("font/${files.getValue(resId)}.ttf", weight)
