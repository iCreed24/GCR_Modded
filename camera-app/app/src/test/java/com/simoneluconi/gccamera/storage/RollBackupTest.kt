package com.simoneluconi.gccamera.storage

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class RollBackupTest {
    @Test fun copyDigestChecksLengthAndContent() {
        val bytes="abc".toByteArray()
        val out=ByteArrayOutputStream()
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            RollBackup.copyDigest(bytes.inputStream(),out,3))
        assertArrayEquals(bytes,out.toByteArray())
    }
    @Test fun refusesShortLongAndOversizedStreams() {
        for(size in listOf(1L,4L,0L,32L*1024*1024+1)) {
            try {
                RollBackup.copyDigest("abc".byteInputStream(),null,size)
                fail("accepted invalid length $size")
            } catch(_:IllegalStateException) {}
        }
    }
}
