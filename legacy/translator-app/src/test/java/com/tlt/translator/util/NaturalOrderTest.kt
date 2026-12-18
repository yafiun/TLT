package com.tlt.translator.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NaturalOrderTest {

    @Test
    fun sortsFileNamesNaturallyAndCaseInsensitively() {
        val names = listOf(
            "page10.jpg",
            "Page2.jpg",
            "page1.jpg",
            "PAGE20.jpg",
            "page3.jpg",
            "Page11.jpg",
        )

        val sorted = names.sortedWith(NaturalOrder)

        assertEquals(
            listOf("page1.jpg", "Page2.jpg", "page3.jpg", "page10.jpg", "Page11.jpg", "PAGE20.jpg"),
            sorted,
        )
    }

    @Test
    fun comparesLongDigitRunsByLengthWithoutOverflow() {
        assertTrue(
            NaturalOrder.compare(
                "page999999999999999999999999999999.jpg",
                "page1000000000000000000000000000000.jpg",
            ) < 0,
        )
        assertTrue(
            NaturalOrder.compare("v2.10", "v2.9") > 0,
        )
    }

    @Test
    fun treatsLeadingZerosAsEqualNumbersAndKeepsTrailingTextSignificant() {
        assertEquals(0, NaturalOrder.compare("page001.jpg", "page1.jpg"))
        assertTrue(NaturalOrder.compare("page1a.jpg", "page1b.jpg") < 0)
        assertTrue(NaturalOrder.compare("page1.jpg", "page1a.jpg") < 0)
    }

    @Test
    fun understandsUnicodeDecimalDigits() {
        val names = listOf("পেজ১০.jpg", "পেজ২.jpg", "পেজ১.jpg")
        assertEquals(
            listOf("পেজ১.jpg", "পেজ২.jpg", "পেজ১০.jpg"),
            names.sortedWith(NaturalOrder),
        )
    }

    @Test
    fun stableSortPreservesInsertionOrderForEqualNames() {
        val first = "Chapter 01 (a).jpg"
        val second = "chapter 1 (A).jpg"
        val sorted = listOf(first, second).sortedWith(NaturalOrder)
        assertEquals(listOf(first, second), sorted)
    }
}
