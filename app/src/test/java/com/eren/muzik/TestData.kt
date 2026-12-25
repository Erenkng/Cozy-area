package com.eren.muzik

import java.io.File

/**
 * docs/testler altındaki TSV satırları; başlık satırı hariç, boş alanlar korunur.
 * Test adına satır metni yazılmaz: rapor dosyasının adı olur ve ş, | gibi harflerde bozulur.
 */
fun testRows(name: String): List<Array<String>> =
    File("../docs/testler/$name").readLines().drop(1).filter { it.isNotEmpty() }.map { it.split('\t').toTypedArray() }
