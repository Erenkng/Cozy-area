package com.eren.muzik.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareCardTest {
    @Test
    fun `davet ve cevap aynen okunur`() {
        val invite = Invite.random()
        val me = Peer("Ayşe'nin telefonu", -12345)
        assertTrue(ShareCard.isSelect(ShareCard.select))
        assertTrue(ShareCard.isHello(ShareCard.hello))
        assertEquals(invite to me, ShareCard.readInvite(ShareCard.invite(invite, me)))
        assertEquals(me, ShareCard.readAnswer(ShareCard.answer(me)))
    }

    @Test
    fun `uzun ve tuhaf adlar sigar`() {
        val command = ShareCard.invite(Invite.random(), Peer("\"ğ\n🎧".repeat(60), Int.MIN_VALUE))
        assertTrue(command.size <= 261)
        assertNotNull(ShareCard.readInvite(command))
    }

    @Test
    fun `baska kartin cevabi sayilmaz`() {
        assertNull(ShareCard.readAnswer(byteArrayOf(0x6A, 0x82.toByte())))
        assertNull(ShareCard.readAnswer("bozuk".encodeToByteArray() + 0x90.toByte() + 0x00))
        assertNull(ShareCard.readInvite(byteArrayOf(0x80.toByte(), 0x10, 0, 0, 50, 1)))
        assertNull(ShareCard.readInvite(ShareCard.invite(Invite("EvAgi", "x".repeat(20), "y".repeat(32)), Peer("a", null))))
    }

    @Test
    fun `kod iki telefonda ayni anahtari verir`() {
        val code = Invite.newCode()
        assertEquals(Invite.CODE_LENGTH, code.length)
        val invite = Invite.ofCode(code)
        assertEquals(invite, Invite.ofCode(code))
        // Aynı biçim NFC'de de kabul edilir: Wi-Fi Direct'in istediği ad ve parola boyu.
        assertNotNull(ShareCard.readInvite(ShareCard.invite(invite, Peer("a", null))))
        assertEquals(20, invite.pass.length)
        assertEquals(32, invite.secret.length)
        assertEquals("ABCD2345", Invite.cleanCode("ab-cd 0o1il 2345 xyz"))
    }
}
