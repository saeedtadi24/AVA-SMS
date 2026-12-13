package com.example

import com.example.sms.MmsMediaPart
import com.example.sms.MmsSender
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class MmsSenderPduTest {

    @Test
    fun writeUintvar_encodesSingleAndMultiByteValues() {
        val single = ByteArrayOutputStream().apply { MmsSender.writeUintvar(this, 42) }.toByteArray()
        assertArrayEquals(byteArrayOf(42), single)

        val twoByte = ByteArrayOutputStream().apply { MmsSender.writeUintvar(this, 300) }.toByteArray()
        // 300 = (2 << 7) | 44 => 0x82, 0x2C
        assertArrayEquals(byteArrayOf(0x82.toByte(), 0x2C.toByte()), twoByte)
    }

    @Test
    fun buildMmsSendReqPdu_includesHeadersTextAndImageParts() {
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
        val pdu = MmsSender.buildMmsSendReqPdu(
            recipientAddress = "+989121234567",
            textBody = "سلام تصویر پیوست شد",
            imageParts = listOf(
                MmsMediaPart(
                    contentType = "image/jpeg",
                    fileName = "image_1.jpg",
                    bytes = fakeJpeg
                )
            ),
            transactionId = "ava-test-1"
        )

        // Starts with X-Mms-Message-Type (0x8C) = m-send-req (0x80)
        assertEquals(0x8C.toByte(), pdu[0])
        assertEquals(0x80.toByte(), pdu[1])

        val asAscii = String(pdu, Charsets.ISO_8859_1)
        assertTrue(asAscii.contains("ava-test-1"))
        assertTrue(asAscii.contains("+989121234567/TYPE=PLMN"))
        assertTrue(asAscii.contains("text_0.txt"))
        assertTrue(asAscii.contains("image_1.jpg"))

        val asUtf8 = String(pdu, Charsets.UTF_8)
        assertTrue(asUtf8.contains("سلام تصویر پیوست شد"))
    }

    @Test
    fun buildMmsSendReqPdu_imageOnlyOmitsTextPart() {
        val fakeJpeg = byteArrayOf(1, 2, 3, 4, 5)
        val pdu = MmsSender.buildMmsSendReqPdu(
            recipientAddress = "09120001122",
            textBody = "",
            imageParts = listOf(
                MmsMediaPart(
                    contentType = "image/jpeg",
                    fileName = "image_1.jpg",
                    bytes = fakeJpeg
                )
            ),
            transactionId = "ava-img-only"
        )

        val asAscii = String(pdu, Charsets.ISO_8859_1)
        assertTrue(asAscii.contains("image_1.jpg"))
        assertTrue(!asAscii.contains("text_0.txt"))
    }
}
