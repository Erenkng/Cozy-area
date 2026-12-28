package com.eren.muzik.library

import com.eren.muzik.data.CoverResult
import com.eren.muzik.data.KnownSong
import com.eren.muzik.data.LibraryStore
import com.eren.muzik.data.SongDraft
import com.eren.muzik.data.SongRef
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun file(id: Int, size: Long = 1000L + id, modified: Long = 1, folder: String = "Music", title: String = "Şarkı $id") =
    AudioFile(
        "uri:$id", "$id.mp3", title, "Sanatçı", null, null, null, null, 200_000, folder, size, modified, 1,
        "audio/mpeg", null, false,
    )

private class FakeSource(var files: List<AudioFile>, val unreadable: MutableSet<String> = mutableSetOf()) : AudioSource {
    override suspend fun files() = files
    override suspend fun exists(uri: String) = uri !in unreadable
    val tagged = mutableSetOf<String>()
    override suspend fun hasAlbum(uri: String) = uri in tagged
}

private class FakeStore : LibraryStore {
    data class Row(val id: Long, val draft: SongDraft, val missing: Boolean = false, val cover: CoverResult? = null)

    val rows = linkedMapOf<Long, Row>()
    var saves = mutableListOf<Int>()
    private var nextId = 1L

    override suspend fun known() = rows.values.map {
        KnownSong(it.id, it.draft.mediaUri, it.draft.sizeBytes, it.draft.modifiedAt, it.draft.durationMs, it.missing)
    }

    override suspend fun save(drafts: List<SongDraft>) {
        saves += drafts.size
        drafts.forEach { val id = it.existingId ?: nextId++; rows[id] = Row(id, it) }
    }

    override suspend fun setMissing(ids: List<Long>, missing: Boolean) =
        ids.forEach { rows[it] = rows.getValue(it).copy(missing = missing) }

    override suspend fun withoutCover() =
        rows.values.filter { it.cover == null && !it.missing }.map { SongRef(it.id, it.draft.mediaUri) }

    override suspend fun setCovers(covers: List<CoverResult>) =
        covers.forEach { rows[it.songId] = rows.getValue(it.songId).copy(cover = it) }

    override suspend fun folderAlbums() = rows.values.filter { it.draft.album != null && it.draft.album == it.draft.folder.substringAfterLast('/') }.map { SongRef(it.id, it.draft.mediaUri) }
    override suspend fun markOpus(ids: List<Long>) = ids.forEach { id -> rows[id] = rows.getValue(id).let { if (it.draft.codec == "ogg") it.copy(draft = it.draft.copy(codec = "opus")) else it } }
    override suspend fun dropAlbums(ids: List<Long>) = ids.forEach { id -> rows[id] = rows.getValue(id).let { it.copy(draft = it.draft.copy(album = null)) } }
}

class LibraryScannerTest {
    private val store = FakeStore()
    private val source = FakeSource(emptyList())
    private val coverRequests = mutableListOf<String>()
    private var coverMaker = object : CoverMaker {
        override suspend fun make(uri: String): Cover? {
            coverRequests += uri
            return when (uri) {
                "uri:1" -> null
                "uri:2" -> error("disk dolu")
                else -> Cover("k$uri", 0)
            }
        }
    }

    private fun scanTest(body: suspend (scan: suspend () -> List<ScanProgress>) -> Unit) = runTest {
        val scanner = LibraryScanner(source, store, coverMaker, StandardTestDispatcher(testScheduler))
        body { scanner.scan().toList() }
    }

    @Test
    fun `sarkilar bitmeden parca parca yazilir`() = scanTest { scan ->
        source.files = List(400) { file(it) }
        val progress = scan()
        assertEquals(listOf(50, 250, 100), store.saves)
        assertEquals(ScanProgress.Songs(50, 400), progress[1])
        assertEquals(ScanProgress.Done(400, 0, 0), progress.last())
    }

    @Test
    fun `degismeyen dosya yeniden okunmaz, degisen ayni satira yazilir`() = scanTest { scan ->
        source.files = listOf(file(1), file(3))
        scan()
        store.saves.clear()
        source.files = listOf(file(1), file(3, modified = 2, title = "Yeni ad"))
        assertEquals(ScanProgress.Done(0, 1, 0), scan().last())
        assertEquals(1, store.saves.sum())
        assertEquals("Yeni ad", store.rows.getValue(2).draft.title)
    }

    @Test
    fun `silinen dosya eksik olur satiri kalir, geri gelince duzelir`() = scanTest { scan ->
        source.files = listOf(file(1), file(3))
        scan()
        source.files = listOf(file(1))
        source.unreadable += "uri:3"
        assertEquals(ScanProgress.Done(0, 0, 1), scan().last())
        assertTrue(store.rows.getValue(2).missing)

        source.files = listOf(file(1), file(3))
        source.unreadable.clear()
        scan()
        assertEquals(2, store.rows.size)
        assertEquals(false, store.rows.getValue(2).missing)
    }

    @Test
    fun `listede olmayan ama acilabilen dosya eksik sayilmaz`() = scanTest { scan ->
        source.files = listOf(file(1))
        scan()
        source.files = emptyList()
        assertEquals(ScanProgress.Done(0, 0, 0), scan().last())
        assertEquals(false, store.rows.getValue(1).missing)
    }

    @Test
    fun `tasinan dosya eski satirini korur`() = scanTest { scan ->
        source.files = listOf(file(1, size = 77))
        scan()
        source.files = listOf(file(9, size = 77, folder = "Music/Yeni"))
        source.unreadable += "uri:1"
        assertEquals(ScanProgress.Done(0, 1, 0), scan().last())
        assertEquals(listOf("uri:9"), store.rows.values.map { it.draft.mediaUri })
        assertEquals(false, store.rows.getValue(1).missing)
    }

    @Test
    fun `kapagi olmayan bir kez aranir, hata alan sonra yeniden denenir`() = scanTest { scan ->
        source.files = listOf(file(1), file(2), file(3))
        scan()
        assertEquals(CoverResult(3, "kuri:3", 0), store.rows.getValue(3).cover)
        coverRequests.clear()
        scan()
        assertEquals(listOf("uri:2"), coverRequests)
    }

    private fun inFolder(id: Int, artist: String, folder: String, trackNo: Int? = null) = file(id, folder = "Music/$folder").copy(artist = artist, album = folder, trackNo = trackNo)

    @Test
    fun `karisik klasorun adi album olmaz, etiketli ve tek sanatcili klasor kalir`() = runTest {
        source.files = listOf(
            inFolder(11, "Ayaz", "Yeni klasör"), inFolder(12, "Lodos", "Yeni klasör"), inFolder(13, "Defne", "Yeni klasör"), inFolder(14, "Defne", "Yeni klasör", trackNo = 3),
            inFolder(15, "Tuz", "Kıyı"), inFolder(16, "Tuz feat. Ayaz", "Kıyı"),
        )
        source.tagged += "uri:13"
        LibraryScanner(source, store, coverMaker, StandardTestDispatcher(testScheduler)).scan().toList()
        val albums = store.rows.values.associate { it.draft.mediaUri to it.draft.album }
        assertEquals(listOf(null, null, "Yeni klasör", "Yeni klasör", "Kıyı", "Kıyı"), (11..16).map { albums["uri:$it"] })
    }

    @Test
    fun `opus dosyasi ogg diye yazilmaz, eskiden yazilan duzelir`() = runTest {
        val scanner = LibraryScanner(source, store, coverMaker, StandardTestDispatcher(testScheduler))
        source.files = listOf(file(11).copy(displayName = "a.opus", mimeType = "audio/ogg"), file(12).copy(displayName = "b.ogg", mimeType = "audio/ogg"))
        scanner.scan().toList()
        assertEquals(listOf("opus", "ogg"), store.rows.values.map { it.draft.codec })
        store.rows.replaceAll { _, row -> row.copy(draft = row.draft.copy(codec = "ogg")) }
        scanner.scan().toList()
        assertEquals(listOf("opus", "ogg"), store.rows.values.map { it.draft.codec })
    }

    @Test
    fun `sonradan karisan klasorun eski albumu de kalkar`() = runTest {
        val scanner = LibraryScanner(source, store, coverMaker, StandardTestDispatcher(testScheduler))
        source.files = listOf(inFolder(11, "Ayaz", "İndirilen"))
        scanner.scan().toList()
        assertEquals("İndirilen", store.rows.values.single().draft.album)
        source.files += inFolder(12, "Lodos", "İndirilen")
        scanner.scan().toList()
        assertEquals(listOf(null, null), store.rows.values.map { it.draft.album })
    }
}

class AudioFilterTest {
    private fun accepts(file: AudioFile) = AudioFilter.accepts(file)

    @Test
    fun `muzik olmayanlar disarida`() {
        assertTrue(accepts(file(1)))
        assertEquals(false, accepts(file(1).copy(durationMs = 29_999)))
        assertEquals(false, accepts(file(1).copy(isSystemSound = true)))
        assertEquals(false, accepts(file(1, folder = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio")))
        assertEquals(false, accepts(file(1, folder = "Recordings/Voice Recorder")))
        assertTrue(accepts(file(1, folder = "Music/Live Recordings 1998")))
    }
}

class TrackNamingTest {
    private fun naming(title: String?, artist: String?, album: String? = null, folder: String = "Download") =
        TrackNaming.of(file(1, folder = folder).copy(displayName = "dosya adi.mp3", title = title, artist = artist, album = album))

    @Test
    fun `sanatci etiketi varsa ad bolunmez, yalniz ek temizlenir`() =
        assertEquals(TrackNaming("Gece - Gündüz", "Gece - Gündüz (Official Video)", "X", "A"), naming("Gece - Gündüz (Official Video)", "X", "A"))

    @Test
    fun `etiketsiz dosyada sanatci addan bulunur, klasor adi album sanilmaz`() =
        assertEquals(TrackNaming("Gece Treni", "Mavi Kedi - Gece Treni", "Mavi Kedi", null), naming("Mavi Kedi - Gece Treni", "<unknown>", "Download"))

    @Test
    fun `sira numarasi sanatci sanilmaz`() = assertEquals(TrackNaming("Gece Treni", "01 - Gece Treni", null, null), naming("01 - Gece Treni", null))

    @Test
    fun `hic etiket yoksa dosya adi`() = assertEquals(TrackNaming("dosya adi", "dosya adi", null, null), naming(null, null))
}

class DominantColorTest {
    private val white = 0xFFFFFFFF.toInt()
    private val red = 0xFFD02020.toInt()

    @Test
    fun `canli renk griden once gelir`() = assertEquals(red, DominantColor.of(IntArray(100) { if (it < 70) white else red }))

    @Test
    fun `yalniz gri varsa o`() = assertEquals(white, DominantColor.of(IntArray(10) { white }))

    @Test
    fun `saydam sayilmaz`() = assertEquals(null, DominantColor.of(IntArray(10) { 0x00FF0000 }))
}
