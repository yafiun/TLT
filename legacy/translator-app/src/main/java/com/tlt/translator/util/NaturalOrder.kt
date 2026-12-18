package com.tlt.translator.util

/**
 * Case-insensitive "natural" file-name ordering with numeric runs compared by
 * value, mirroring JavaScript's
 * `localeCompare(other, undefined, { numeric: true, sensitivity: 'base' })`.
 *
 * `Page 2.jpg` sorts before `Page 10.jpg`, and arbitrary-length digit runs are
 * compared without converting them to fixed-width integers.
 */
object NaturalOrder : Comparator<String> {

    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0

        while (i < a.length && j < b.length) {
            val digitA = Character.digit(a[i], 10)
            val digitB = Character.digit(b[j], 10)

            if (digitA >= 0 && digitB >= 0) {
                // Skip leading zeros, then compare the significant digit runs.
                var startA = i
                while (startA < a.length && Character.digit(a[startA], 10) == 0) startA++
                var startB = j
                while (startB < b.length && Character.digit(b[startB], 10) == 0) startB++

                var endA = startA
                while (endA < a.length && Character.digit(a[endA], 10) >= 0) endA++
                var endB = startB
                while (endB < b.length && Character.digit(b[endB], 10) >= 0) endB++

                val lengthA = endA - startA
                val lengthB = endB - startB
                if (lengthA != lengthB) return lengthA.compareTo(lengthB)

                for (offset in 0 until lengthA) {
                    val diff = Character.digit(a[startA + offset], 10) -
                        Character.digit(b[startB + offset], 10)
                    if (diff != 0) return diff
                }

                i = endA
                j = endB
            } else {
                val lowerA = a[i].lowercaseChar()
                val lowerB = b[j].lowercaseChar()
                if (lowerA != lowerB) return lowerA.compareTo(lowerB)
                i++
                j++
            }
        }

        return (a.length - i).compareTo(b.length - j)
    }
}
