package dev.goodwy.rphone.modal.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactPhotoEncodingTest {
    @Test fun fortyEightMegapixelsDecodeAtOneSixtyFourthPixelCount() {
        assertEquals(ContactPhotoDecode(8, 720, 540), contactPhotoDecode(8000, 6000))
        assertEquals(ContactPhotoDecode(8, 540, 720), contactPhotoDecode(6000, 8000))
    }

    @Test fun preserveSmallImagesAndComputeAspectFromOriginalNotRoundedSample() {
        assertEquals(ContactPhotoDecode(1, 320, 180), contactPhotoDecode(320, 180))
        assertEquals(ContactPhotoDecode(1, 720, 720), contactPhotoDecode(720, 720))
        assertEquals(ContactPhotoDecode(2, 720, 360), contactPhotoDecode(1440, 721))
        assertNull(contactPhotoDecode(-1, 800))
        assertNull(contactPhotoDecode(800, 0))
    }

    @Test fun sampleIsPowerOfTwoAndDecodedLongEdgeIsBounded() {
        for (edge in listOf(721, 1439, 1440, 1460, 2880, 8000, 12000, Int.MAX_VALUE)) {
            val plan = requireNotNull(contactPhotoDecode(edge, 1))
            val sample = plan.sample
            assertEquals(1, Integer.bitCount(sample))
            assertEquals(1, plan.height)
            check(edge / sample in 720..1439)
        }
    }
}
