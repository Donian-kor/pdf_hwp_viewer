package kr.docuview.app.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

/**
 * DocumentImporter의 dedup 핵심 규칙 테스트.
 * 문서 ID는 SHA-256 다이제스트의 소문자 헥스 인코딩이며, 두 임포트 경로
 * (file:///content://)가 이 단일 지점(toHex)을 공유한다. 인코딩이 대문자를
 * 섞거나 길이가 달라지면 동일 문서가 중복 등록되므로 결정성과 형식을 고정한다.
 */
class DocumentImporterDedupTest {

    @Test
    fun `empty digest encodes to empty string`() {
        assertEquals("", toHex(ByteArray(0)))
    }

    @Test
    fun `encodes each byte as two lowercase hex digits`() {
        // 0x00..0x0F -> "000102...0f": 1자리 패딩 누락(0x5 -> "5")을 잡는다.
        val bytes = ByteArray(16) { it.toByte() }
        assertEquals("000102030405060708090a0b0c0d0e0f", toHex(bytes))
    }

    @Test
    fun `high bytes use two digits not one`() {
        // 0xFF -> "ff", 0xA5 -> "a5": and 0xff 마스킹 누락(부호 확장)을 잡는다.
        val bytes = byteArrayOf(0xff.toByte(), 0xa5.toByte(), 0x10.toByte())
        assertEquals("ffa510", toHex(bytes))
    }

    @Test
    fun `matches sha256 known vector for abc`() {
        val digest = MessageDigest.getInstance("SHA-256").digest("abc".encodeToByteArray())
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            toHex(digest),
        )
    }

    @Test
    fun `same content produces same id and different content does not`() {
        val sha = MessageDigest.getInstance("SHA-256")
        val a = toHex(sha.digest("document-v1".encodeToByteArray()))
        val sha2 = MessageDigest.getInstance("SHA-256")
        val aAgain = toHex(sha2.digest("document-v1".encodeToByteArray()))
        val sha3 = MessageDigest.getInstance("SHA-256")
        val b = toHex(sha3.digest("document-v2".encodeToByteArray()))

        assertEquals(a, aAgain)
        assertNotEquals(a, b)
        assertEquals(64, a.length) // SHA-256 = 32바이트 = 헥스 64자
        val allowedChars = "0123456789abcdef"
        assertTrue(a.all { ch -> ch in allowedChars })
    }
}
