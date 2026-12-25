package com.eren.muzik.artist

import com.eren.muzik.core.Clock
import com.eren.muzik.data.ArtistRef
import com.eren.muzik.data.ReleaseInfo
import com.eren.muzik.data.SongListItem
import com.eren.muzik.data.db.ArtistInfoDao
import com.eren.muzik.data.db.ArtistInfoEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

private const val DAY = 24 * 60 * 60 * 1000L

class ArtistInfoRepoTest {
    private val clock = object : Clock {
        var now = 1_000 * DAY
        override fun elapsedMs() = now
        override fun wallMs() = now
    }

    private val rows = mutableMapOf<Long, ArtistInfoEntity>()
    private val dao = object : ArtistInfoDao {
        override suspend fun traits() = emptyList<com.eren.muzik.data.db.ArtistTraits>()
        override fun observe(artistId: Long): Flow<ArtistInfoEntity?> = flowOf(rows[artistId])
        override suspend fun get(artistId: Long) = rows[artistId]
        override suspend fun save(info: ArtistInfoEntity) { rows[info.artistId] = info }
        override suspend fun artist(id: Long) = ArtistRef(id, "Sanatçı $id")
        override suspend fun stale(foundBefore: Long, missingBefore: Long, limit: Int) = (1L..4L).map { ArtistRef(it, "Sanatçı $it") }.take(limit)
        override fun mostPlayed(artistId: Long): Flow<List<SongListItem>> = flowOf(emptyList())
    }

    private var failure: IOException? = null
    private var imageFails = false
    private var bioText = "Metin"
    private val searched = mutableListOf<String>()
    private val source = object : ArtistSource {
        override suspend fun search(name: String): List<ArtistCandidate> {
            failure?.let { throw it }
            searched += name
            return if (name == "Sanatçı 9") emptyList() else listOf(ArtistCandidate("mb", name, emptyList(), 100, "TR"))
        }
        override suspend fun facts(mbid: String) = ArtistFacts(false, "İstanbul", 1943, 1999, listOf("rock", "pop"), "Q1")
        override suspend fun albums(mbid: String) = listOf(ReleaseInfo(1992, "Mega Manço"), ReleaseInfo(null, "Tarihsiz"))
        override suspend fun bio(wikidataId: String) = ArtistBio(bioText, "https://tr.wikipedia.org/wiki/X", "https://resim")
        override suspend fun image(url: String): ByteArray = if (imageFails) throw IOException("yok") else byteArrayOf(1)
    }
    private val repo = ArtistInfoRepo(dao, source, { "foto" to 5 }, clock)

    @Test
    fun `bulunan bilgi kaydedilir ve cevrimdisi okunur`() = runTest {
        repo.refresh(1)
        failure = IOException("çevrimdışı")
        val info = repo.info(1).first()!!
        assertEquals("Metin", info.bio)
        assertEquals(listOf("rock", "pop"), info.genres)
        assertEquals(listOf(ReleaseInfo(1992, "Mega Manço"), ReleaseInfo(null, "Tarihsiz")), info.discography)
        assertEquals("foto", info.imageKey)
    }

    @Test
    fun `bir gunden yeni bilgi yeniden sorulmaz, eskiyse tazelenir`() = runTest {
        repo.refresh(1)
        repo.refresh(1)
        assertEquals(1, searched.size)
        clock.now += DAY + 1
        bioText = "Yeni metin"
        repo.refresh(1)
        assertEquals("Yeni metin", repo.info(1).first()?.bio)
    }

    @Test
    fun `baglanti koparsa eldeki bilgi bozulmaz`() = runTest {
        repo.refresh(1)
        val before = rows[1]
        clock.now += 2 * DAY
        failure = IOException("koptu")
        assertThrows(IOException::class.java) { kotlinx.coroutines.runBlocking { repo.refresh(1) } }
        assertEquals(before, rows[1])
    }

    @Test
    fun `fotograf inmezse eskisi kalir, metin yenilenir`() = runTest {
        repo.refresh(1)
        clock.now += 2 * DAY
        imageFails = true
        bioText = "Yeni"
        repo.refresh(1)
        assertEquals("foto" to "Yeni", rows[1]!!.imageKey to rows[1]!!.bio)
    }

    private val withCatalog = ArtistInfoRepo(dao, source, { "foto" to 5 }, clock) { CatalogArtist("https://katalog", listOf(ReleaseInfo(2001, "Katalog albümü"))) }

    @Test
    fun `ansiklopediye ulasilamazsa sayfa katalogdan dolar, sonra yeniden denenir`() = runTest {
        failure = IOException("engelli")
        withCatalog.refresh(1)
        val info = withCatalog.info(1).first()!!
        assertEquals("foto" to listOf(ReleaseInfo(2001, "Katalog albümü")), info.imageKey to info.discography)
        failure = null
        withCatalog.refresh(1)
        assertEquals("hemen yeniden sorulmaz", null, withCatalog.info(1).first()?.bio)
        clock.now += DAY / 12
        withCatalog.refresh(1)
        assertEquals("Metin", withCatalog.info(1).first()?.bio)
    }

    @Test
    fun `katalogdaki kayit ansiklopediden gelen bilgiyi ezmez`() = runTest {
        withCatalog.refresh(1)
        clock.now += 2 * DAY
        failure = IOException("koptu")
        withCatalog.refresh(1)
        assertEquals("Metin", withCatalog.info(1).first()?.bio)
    }

    @Test
    fun `yanlis denen bilgi gosterilmez ve kendiliginden geri gelmez`() = runTest {
        repo.refresh(1)
        repo.hide(1)
        assertNull(repo.info(1).first())
        clock.now += 100 * DAY
        repo.refresh(1)
        assertNull(repo.info(1).first())
        repo.refresh(1, force = true)
        assertEquals("Metin", repo.info(1).first()?.bio)
    }

    @Test
    fun `bulunamayan sanatci isaretlenir`() = runTest {
        repo.refresh(9)
        assertEquals("none", rows[9]?.state)
        assertNull(repo.info(9).first())
    }

    @Test
    fun `toplu yenileme sinira uyar ve sunucu yavaslatinca durur`() = runTest {
        repo.refreshStale(2)
        assertEquals(setOf(1L, 2L), rows.keys)
        failure = TooManyRequests()
        repo.refreshStale(4)
        assertEquals(setOf(1L, 2L), rows.keys)
    }
}
