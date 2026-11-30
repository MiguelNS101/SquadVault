package com.example.domain

import java.text.Normalizer
import java.util.Locale

object PixEngine {

    private fun emvField(id: String, value: String): String {
        val len = value.length.toString().padStart(2, '0')
        return "$id$len$value"
    }

    private fun sanitizeAscii(input: String, maxLen: Int, fallback: String): String {
        val clean = Normalizer.normalize(input.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^A-Za-z0-9 @._\\-/]"), "")
            .trim()
            .take(maxLen)
        return clean.ifBlank { fallback }
    }

    fun generateBrCode(
        pixKey: String,
        merchantName: String,
        merchantCity: String,
        amountCents: Int? = null,
        txId: String = "SQUADVAULT"
    ): String {
        val cleanKey = pixKey.trim()
        if (cleanKey.isBlank()) return ""

        val cleanName = sanitizeAscii(merchantName, 25, "SQUADVAULT").uppercase(Locale.US)
        val cleanCity = sanitizeAscii(merchantCity, 15, "SAO PAULO").uppercase(Locale.US)
        val cleanTxId = sanitizeAscii(txId.replace(" ", ""), 25, "SQUADVAULT")

        val merchantAccount = emvField("00", "br.gov.bcb.pix") + emvField("01", cleanKey)
        val additionalData = emvField("05", cleanTxId)

        val sb = StringBuilder()
        sb.append(emvField("00", "01")) // Payload Format Indicator
        sb.append(emvField("26", merchantAccount))
        sb.append(emvField("52", "0000")) // Merchant Category Code
        sb.append(emvField("53", "986")) // Currency BRL
        if (amountCents != null && amountCents > 0) {
            val amountStr = String.format(Locale.US, "%.2f", amountCents / 100.0)
            sb.append(emvField("54", amountStr))
        }
        sb.append(emvField("58", "BR"))
        sb.append(emvField("59", cleanName))
        sb.append(emvField("60", cleanCity))
        sb.append(emvField("62", additionalData))
        sb.append("6304")

        val crc = crc16Ccitt(sb.toString())
        sb.append(crc)
        return sb.toString()
    }

    fun crc16Ccitt(payload: String): String {
        var crc = 0xFFFF
        val bytes = payload.toByteArray(Charsets.UTF_8)
        for (b in bytes) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            for (i in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc.toString(16).uppercase(Locale.US).padStart(4, '0')
    }
}

/**
 * Pure Kotlin QR Code (Model 2, Error Correction Level L, Byte Mode, Versions 1..10)
 * Produces an exact ISO/IEC 18004 scannable QR matrix for Pix EMV payloads up to 271 bytes.
 */
data class QrMatrix(val size: Int, val modules: BooleanArray) {
    fun get(x: Int, y: Int): Boolean = modules[y * size + x]
}

object QrCodeEncoder {

    // Level L capacities (bytes in Byte mode), total codewords, ec codewords per block, block counts
    private data class VersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val ecPerBlock: Int,
        val numBlocks: Int,
        val byteCapacity: Int,
        val alignmentCenters: IntArray
    )

    private val SPECS = listOf(
        VersionSpec(1, 26, 7, 1, 17, intArrayOf()),
        VersionSpec(2, 44, 10, 1, 32, intArrayOf(6, 18)),
        VersionSpec(3, 70, 15, 1, 53, intArrayOf(6, 22)),
        VersionSpec(4, 100, 20, 1, 78, intArrayOf(6, 26)),
        VersionSpec(5, 134, 26, 1, 106, intArrayOf(6, 30)),
        VersionSpec(6, 172, 18, 2, 134, intArrayOf(6, 34)),
        VersionSpec(7, 196, 20, 2, 154, intArrayOf(6, 22, 38)),
        VersionSpec(8, 242, 24, 2, 192, intArrayOf(6, 24, 42)),
        VersionSpec(9, 292, 30, 2, 230, intArrayOf(6, 26, 46)),
        VersionSpec(10, 346, 18, 4, 271, intArrayOf(6, 28, 50))
    )

    // Precomputed GF(256) log/exp tables with primitive polynomial 0x11D
    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x >= 256) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            gfExp[i] = gfExp[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val root = gfExp[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
            }
            poly = next
        }
        return poly
    }

    private fun rsComputeRemainder(data: IntArray, ecLen: Int): IntArray {
        val gen = rsGeneratorPoly(ecLen)
        val rem = IntArray(ecLen)
        for (b in data) {
            val factor = b xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            for (j in 0 until ecLen) {
                rem[j] = rem[j] xor gfMul(gen[j + 1], factor)
            }
        }
        return rem
    }

    fun encode(text: String): QrMatrix {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val spec = SPECS.firstOrNull { bytes.size <= it.byteCapacity } ?: SPECS.last()
        val clipped = if (bytes.size > spec.byteCapacity) bytes.copyOf(spec.byteCapacity) else bytes

        val dataCodewordsTotal = spec.totalCodewords - spec.ecPerBlock * spec.numBlocks
        val bits = ArrayList<Boolean>(dataCodewordsTotal * 8)
        fun appendBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) {
                bits.add(((value shr i) and 1) != 0)
            }
        }

        // Mode indicator: Byte (0100)
        appendBits(0b0100, 4)
        // Character count indicator (8 bits for versions 1..9, 16 bits for version 10)
        appendBits(clipped.size, if (spec.version <= 9) 8 else 16)
        for (b in clipped) {
            appendBits(b.toInt() and 0xFF, 8)
        }
        // Terminator up to 4 zeros
        val maxDataBits = dataCodewordsTotal * 8
        repeat(minOf(4, maxDataBits - bits.size)) { bits.add(false) }
        while (bits.size % 8 != 0) bits.add(false)

        val dataBytes = IntArray(dataCodewordsTotal)
        var idx = 0
        for (i in 0 until bits.size step 8) {
            var v = 0
            for (j in 0 until 8) {
                v = (v shl 1) or (if (bits[i + j]) 1 else 0)
            }
            dataBytes[idx++] = v
        }
        var padByte = 0xEC
        while (idx < dataCodewordsTotal) {
            dataBytes[idx++] = padByte
            padByte = if (padByte == 0xEC) 0x11 else 0xEC
        }

        // Split into blocks and interleave data + ECC
        val shortBlockLen = dataCodewordsTotal / spec.numBlocks
        val numLongBlocks = dataCodewordsTotal % spec.numBlocks
        val numShortBlocks = spec.numBlocks - numLongBlocks

        val dataBlocks = ArrayList<IntArray>(spec.numBlocks)
        val ecBlocks = ArrayList<IntArray>(spec.numBlocks)
        var offset = 0
        for (b in 0 until spec.numBlocks) {
            val len = shortBlockLen + if (b >= numShortBlocks) 1 else 0
            val block = dataBytes.copyOfRange(offset, offset + len)
            offset += len
            dataBlocks.add(block)
            ecBlocks.add(rsComputeRemainder(block, spec.ecPerBlock))
        }

        val finalCodewords = IntArray(spec.totalCodewords)
        var out = 0
        val maxDataBlockLen = shortBlockLen + if (numLongBlocks > 0) 1 else 0
        for (i in 0 until maxDataBlockLen) {
            for (block in dataBlocks) {
                if (i < block.size) finalCodewords[out++] = block[i]
            }
        }
        for (i in 0 until spec.ecPerBlock) {
            for (ec in ecBlocks) {
                finalCodewords[out++] = ec[i]
            }
        }

        val size = spec.version * 4 + 17
        val modules = BooleanArray(size * size)
        val isFunction = BooleanArray(size * size)

        fun setFunc(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until size && y in 0 until size) {
                modules[y * size + x] = dark
                isFunction[y * size + x] = true
            }
        }

        fun drawFinder(cx: Int, cy: Int) {
            for (dy in -4..4) {
                for (dx in -4..4) {
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    val x = cx + dx
                    val y = cy + dy
                    if (x in 0 until size && y in 0 until size) {
                        setFunc(x, y, dist != 2 && dist != 4)
                    }
                }
            }
        }

        drawFinder(3, 3)
        drawFinder(size - 4, 3)
        drawFinder(3, size - 4)

        // Timing patterns
        for (i in 0 until size) {
            if (!isFunction[6 * size + i]) setFunc(i, 6, i % 2 == 0)
            if (!isFunction[i * size + 6]) setFunc(6, i, i % 2 == 0)
        }

        // Alignment patterns
        val centers = spec.alignmentCenters
        for (cy in centers) {
            for (cx in centers) {
                if ((cx == 6 && cy == 6) || (cx == 6 && cy == size - 7) || (cx == size - 7 && cy == 6)) continue
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                        setFunc(cx + dx, cy + dy, dist != 1)
                    }
                }
            }
        }

        // Reserve format info + dark module
        for (i in 0..8) {
            if (i != 6) {
                setFunc(8, i, false)
                setFunc(i, 8, false)
            }
        }
        for (i in 0 until 8) {
            setFunc(size - 1 - i, 8, false)
            setFunc(8, size - 1 - i, false)
        }
        setFunc(8, size - 8, true)

        // Version info for v >= 7
        if (spec.version >= 7) {
            var rem = spec.version
            repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
            val vBits = (spec.version shl 12) or rem
            for (i in 0 until 18) {
                val bit = ((vBits ushr i) and 1) != 0
                val a = size - 11 + (i % 3)
                val b = i / 3
                setFunc(a, b, bit)
                setFunc(b, a, bit)
            }
        }

        // Place data bits in zigzag
        var bitIdx = 0
        val totalBits = finalCodewords.size * 8
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right--
            for (vert in 0 until size) {
                val upward = ((right + 1) and 2) == 0
                val y = if (upward) size - 1 - vert else vert
                for (j in 0..1) {
                    val x = right - j
                    if (!isFunction[y * size + x]) {
                        val dark = if (bitIdx < totalBits) {
                            ((finalCodewords[bitIdx ushr 3] ushr (7 - (bitIdx and 7))) and 1) != 0
                        } else false
                        modules[y * size + x] = dark
                        bitIdx++
                    }
                }
            }
            right -= 2
        }

        // Apply Mask 0 ((x + y) % 2 == 0) & write format bits (Level L = 01, Mask 0 = 000)
        val maskPattern = 0
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (!isFunction[y * size + x] && ((x + y) % 2 == 0)) {
                    modules[y * size + x] = !modules[y * size + x]
                }
            }
        }

        // Format bits for EC Level L (01) and Mask 0 (000) => data = 0b01000 = 8
        val formatData = (0b01 shl 3) or maskPattern
        var rem = formatData
        repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
        val formatBits = ((formatData shl 10) or rem) xor 0x5412

        for (i in 0..5) setFunc(8, i, ((formatBits ushr i) and 1) != 0)
        setFunc(8, 7, ((formatBits ushr 6) and 1) != 0)
        setFunc(8, 8, ((formatBits ushr 7) and 1) != 0)
        setFunc(7, 8, ((formatBits ushr 8) and 1) != 0)
        for (i in 9..14) setFunc(14 - i, 8, ((formatBits ushr i) and 1) != 0)
        for (i in 0..7) setFunc(size - 1 - i, 8, ((formatBits ushr i) and 1) != 0)
        for (i in 8..14) setFunc(8, size - 15 + i, ((formatBits ushr i) and 1) != 0)
        setFunc(8, size - 8, true)

        return QrMatrix(size, modules)
    }
}
