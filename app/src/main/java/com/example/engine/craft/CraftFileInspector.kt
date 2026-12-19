package com.example.engine.craft

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.ln

object CraftFileInspector {
    private val MAGIC_SIGNATURES: List<Pair<ByteArray, String>> = listOf(
        byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) to "PNG image",
        byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) to "JPEG image",
        byteArrayOf(0x47, 0x49, 0x46, 0x38) to "GIF image",
        byteArrayOf(0x25, 0x50, 0x44, 0x46) to "PDF document",
        byteArrayOf(0x50, 0x4B, 0x03, 0x04) to "ZIP / APK / JAR archive",
        byteArrayOf(0x50, 0x4B, 0x05, 0x06) to "Empty ZIP archive",
        byteArrayOf(0x64, 0x65, 0x78, 0x0A) to "Android DEX bytecode",
        byteArrayOf(0x7F, 0x45, 0x4C, 0x46) to "ELF native binary",
        byteArrayOf(0x4D, 0x5A) to "PE / Windows executable (MZ)",
        byteArrayOf(0x00, 0x61, 0x73, 0x6D) to "WebAssembly (WASM) module",
        byteArrayOf(0x1F, 0x8B.toByte()) to "GZIP compressed stream",
        byteArrayOf(0x53, 0x51, 0x4C, 0x69, 0x74, 0x65, 0x20, 0x66) to "SQLite 3 database",
        byteArrayOf(0xD4.toByte(), 0xC3.toByte(), 0xB2.toByte(), 0xA1.toByte()) to "libpcap capture (LE)",
        byteArrayOf(0xA1.toByte(), 0xB2.toByte(), 0xC3.toByte(), 0xD4.toByte()) to "libpcap capture (BE)",
        byteArrayOf(0x0A, 0x0D, 0x0D, 0x0A) to "pcapng capture",
        byteArrayOf(0xCA.toByte(), 0xFE.toByte(), 0xBA.toByte(), 0xBE.toByte()) to "Java class / Mach-O fat binary"
    )

    fun detectMagicBytes(bytes: ByteArray): JSONObject {
        val headLen = bytes.size.coerceAtMost(16)
        val hex = (0 until headLen).joinToString(" ") { String.format(Locale.US, "%02X", bytes[it].toInt() and 0xFF) }
        var detected = "Unknown binary"
        var mimeHint = "application/octet-stream"

        // Check WEBP (RIFF....WEBP)
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) {
            detected = "WebP image"
            mimeHint = "image/webp"
        } else {
            for ((sig, label) in MAGIC_SIGNATURES) {
                if (bytes.size >= sig.size && sig.indices.all { bytes[it] == sig[it] }) {
                    detected = label
                    mimeHint = when {
                        label.contains("PNG") -> "image/png"
                        label.contains("JPEG") -> "image/jpeg"
                        label.contains("GIF") -> "image/gif"
                        label.contains("PDF") -> "application/pdf"
                        label.contains("ZIP") -> "application/zip"
                        label.contains("SQLite") -> "application/x-sqlite3"
                        label.contains("pcap") -> "application/vnd.tcpdump.pcap"
                        label.contains("WASM") -> "application/wasm"
                        else -> "application/octet-stream"
                    }
                    break
                }
            }
            if (detected == "Unknown binary" && isLikelyText(bytes)) {
                val sample = String(bytes, 0, bytes.size.coerceAtMost(256), Charsets.UTF_8).trim()
                detected = when {
                    sample.startsWith("{") || sample.startsWith("[") -> "UTF-8 JSON text"
                    sample.startsWith("<") -> "UTF-8 HTML / XML text"
                    else -> "UTF-8 plain text / script"
                }
                mimeHint = when {
                    detected.contains("JSON") -> "application/json"
                    detected.contains("HTML") -> "text/html"
                    else -> "text/plain"
                }
            }
        }
        return JSONObject()
            .put("type", detected)
            .put("mimeHint", mimeHint)
            .put("headerHex", hex)
            .put("sizeBytes", bytes.size)
    }

    private fun isLikelyText(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        val len = bytes.size.coerceAtMost(1024)
        var printable = 0
        for (i in 0 until len) {
            val b = bytes[i].toInt() and 0xFF
            if (b in 32..126 || b == 9 || b == 10 || b == 13) printable++
        }
        return printable.toDouble() / len >= 0.85
    }

    fun computeSha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { String.format(Locale.US, "%02x", it.toInt() and 0xFF) }

    fun computeEntropy(bytes: ByteArray): JSONObject {
        if (bytes.isEmpty()) return JSONObject().put("entropy", 0.0).put("classification", "empty")
        val counts = IntArray(256)
        bytes.forEach { counts[it.toInt() and 0xFF]++ }
        val total = bytes.size.toDouble()
        var entropy = 0.0
        for (c in counts) {
            if (c == 0) continue
            val p = c / total
            entropy -= p * (ln(p) / ln(2.0))
        }
        val rounded = String.format(Locale.US, "%.3f", entropy).toDouble()
        val label = when {
            entropy < 3.5 -> "low (structured text / sparse data)"
            entropy < 5.5 -> "medium (source code / markup / prose)"
            entropy < 7.2 -> "elevated (compiled code / mixed binary)"
            else -> "high (compressed / encrypted / packed)"
        }
        return JSONObject()
            .put("entropy", rounded)
            .put("maxBits", 8.0)
            .put("classification", label)
            .put("bytesSampled", bytes.size)
    }

    fun extractPrintableStrings(bytes: ByteArray, minLen: Int = 4, limit: Int = 120): JSONArray {
        val safeMin = minLen.coerceIn(3, 32)
        val safeLimit = limit.coerceIn(1, 500)
        val out = mutableListOf<String>()
        val seen = linkedSetOf<String>()
        val cur = StringBuilder()
        for (b in bytes) {
            val ch = b.toInt() and 0xFF
            if (ch in 32..126) {
                cur.append(ch.toChar())
            } else {
                if (cur.length >= safeMin) {
                    val s = cur.toString().trim()
                    if (s.length >= safeMin && seen.add(s)) {
                        out.add(s.take(180))
                        if (out.size >= safeLimit) break
                    }
                }
                cur.clear()
            }
        }
        if (out.size < safeLimit && cur.length >= safeMin) {
            val s = cur.toString().trim()
            if (s.length >= safeMin && seen.add(s)) out.add(s.take(180))
        }
        return JSONArray(out)
    }

    fun inspectZipOrApk(bytes: ByteArray, entryLimit: Int = 200): JSONObject {
        val entries = JSONArray()
        var totalEntries = 0
        var totalUncompressed = 0L
        var totalCompressed = 0L
        var hasManifest = false
        var hasResources = false
        var hasMetaInf = false
        var dexCount = 0
        val abis = sortedSetOf<String>()
        var assetCount = 0
        val dynamicCodeHints = mutableListOf<String>()

        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    totalEntries++
                    val name = entry.name
                    if (name == "AndroidManifest.xml") hasManifest = true
                    if (name == "resources.arsc") hasResources = true
                    if (name.startsWith("META-INF/")) hasMetaInf = true
                    if (name.endsWith(".dex")) dexCount++
                    if (name.startsWith("assets/")) assetCount++
                    if (name.startsWith("lib/") && name.endsWith(".so")) {
                        val parts = name.split('/')
                        if (parts.size >= 3) abis.add(parts[1])
                    }
                    if (name.endsWith(".dex") && !name.matches(Regex("classes\\d*\\.dex"))) {
                        dynamicCodeHints.add(name)
                    }
                    val size = if (entry.size >= 0) entry.size else 0L
                    val csize = if (entry.compressedSize >= 0) entry.compressedSize else 0L
                    totalUncompressed += size
                    totalCompressed += csize
                    if (entries.length() < entryLimit) {
                        entries.put(
                            JSONObject()
                                .put("name", name)
                                .put("size", size)
                                .put("compressedSize", csize)
                                .put("isDir", entry.isDirectory)
                        )
                    }
                    zis.closeEntry()
                }
            }
        }.onFailure { err ->
            return JSONObject().put("isZip", false).put("error", err.message ?: "Invalid ZIP/APK stream")
        }

        val isApk = hasManifest && (dexCount > 0 || hasResources)
        val ratio = if (totalUncompressed > 0) String.format(Locale.US, "%.2f", totalCompressed.toDouble() / totalUncompressed).toDouble() else 0.0
        return JSONObject()
            .put("isZip", totalEntries > 0)
            .put("looksLikeApk", isApk)
            .put("totalEntries", totalEntries)
            .put("totalUncompressedBytes", totalUncompressed)
            .put("totalCompressedBytes", totalCompressed)
            .put("compressionRatio", ratio)
            .put("hasAndroidManifest", hasManifest)
            .put("hasResourcesArsc", hasResources)
            .put("hasMetaInf", hasMetaInf)
            .put("dexCount", dexCount)
            .put("assetCount", assetCount)
            .put("nativeAbis", JSONArray(abis.toList()))
            .put("secondaryDexHints", JSONArray(dynamicCodeHints.take(20)))
            .put("entries", entries)
    }

    fun parsePcap(bytes: ByteArray, maxPackets: Int = 50): JSONObject {
        if (bytes.size < 24) return JSONObject().put("isPcap", false).put("error", "File smaller than 24-byte pcap header")
        val magicLE = ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
        val order = when (magicLE) {
            0xA1B2C3D4L, 0xA1B23C4DL -> ByteOrder.LITTLE_ENDIAN
            0xD4C3B2A1L, 0x4D3CB2A1L -> ByteOrder.BIG_ENDIAN
            else -> return JSONObject().put("isPcap", false).put("error", "Not a classic libpcap magic header (got 0x${magicLE.toString(16)})")
        }
        val buf = ByteBuffer.wrap(bytes).order(order)
        val major = buf.getShort(4).toInt() and 0xFFFF
        val minor = buf.getShort(6).toInt() and 0xFFFF
        val snapLen = buf.getInt(16).toLong() and 0xFFFFFFFFL
        val linkType = buf.getInt(20).toLong() and 0xFFFFFFFFL

        var offset = 24
        var totalPackets = 0
        var totalCapturedBytes = 0L
        val protoCounts = linkedMapOf<String, Int>()
        val packets = JSONArray()

        while (offset + 16 <= bytes.size) {
            val tsSec = buf.getInt(offset).toLong() and 0xFFFFFFFFL
            val tsUsec = buf.getInt(offset + 4).toLong() and 0xFFFFFFFFL
            val inclLen = (buf.getInt(offset + 8).toLong() and 0xFFFFFFFFL).toInt()
            val origLen = buf.getInt(offset + 12).toLong() and 0xFFFFFFFFL
            offset += 16
            if (inclLen < 0 || offset + inclLen > bytes.size) break

            totalPackets++
            totalCapturedBytes += inclLen
            val (proto, summary) = summarizeFrame(bytes, offset, inclLen, linkType)
            protoCounts[proto] = (protoCounts[proto] ?: 0) + 1
            if (packets.length() < maxPackets.coerceIn(1, 200)) {
                packets.put(
                    JSONObject()
                        .put("index", totalPackets)
                        .put("timestamp", "$tsSec.${tsUsec.toString().padStart(6, '0')}")
                        .put("capturedBytes", inclLen)
                        .put("originalBytes", origLen)
                        .put("protocol", proto)
                        .put("summary", summary)
                )
            }
            offset += inclLen
        }

        return JSONObject()
            .put("isPcap", true)
            .put("version", "$major.$minor")
            .put("endianness", if (order == ByteOrder.LITTLE_ENDIAN) "little" else "big")
            .put("linkType", linkType)
            .put("snapLen", snapLen)
            .put("totalPackets", totalPackets)
            .put("totalCapturedBytes", totalCapturedBytes)
            .put("protocolCounts", JSONObject(protoCounts as Map<*, *>))
            .put("packets", packets)
    }

    private fun summarizeFrame(bytes: ByteArray, offset: Int, len: Int, linkType: Long): Pair<String, String> {
        // Ethernet (linkType == 1) -> IPv4 (0x0800) / IPv6 (0x86DD) / ARP (0x0806)
        if (linkType == 1L && len >= 14) {
            val etherType = ((bytes[offset + 12].toInt() and 0xFF) shl 8) or (bytes[offset + 13].toInt() and 0xFF)
            return when (etherType) {
                0x0800 -> summarizeIpv4(bytes, offset + 14, len - 14)
                0x86DD -> "IPv6" to "IPv6 frame (${len - 14} B payload)"
                0x0806 -> "ARP" to "Address Resolution Protocol"
                else -> "ETH-0x${etherType.toString(16)}" to "EtherType 0x${etherType.toString(16)}"
            }
        }
        return "RAW" to "Frame ($len B, linkType=$linkType)"
    }

    private fun summarizeIpv4(bytes: ByteArray, off: Int, len: Int): Pair<String, String> {
        if (len < 20) return "IPv4" to "Truncated IPv4"
        val ihl = (bytes[off].toInt() and 0x0F) * 4
        val protoNum = bytes[off + 9].toInt() and 0xFF
        val src = (0..3).joinToString(".") { (bytes[off + 12 + it].toInt() and 0xFF).toString() }
        val dst = (0..3).joinToString(".") { (bytes[off + 16 + it].toInt() and 0xFF).toString() }
        val protoName = when (protoNum) {
            6 -> "TCP"
            17 -> "UDP"
            1 -> "ICMP"
            else -> "IP-$protoNum"
        }
        val portInfo = if ((protoNum == 6 || protoNum == 17) && len >= ihl + 4) {
            val sp = ((bytes[off + ihl].toInt() and 0xFF) shl 8) or (bytes[off + ihl + 1].toInt() and 0xFF)
            val dp = ((bytes[off + ihl + 2].toInt() and 0xFF) shl 8) or (bytes[off + ihl + 3].toInt() and 0xFF)
            "$src:$sp -> $dst:$dp"
        } else {
            "$src -> $dst"
        }
        return protoName to portInfo
    }

    fun inspectBytes(fileName: String, bytes: ByteArray): JSONObject {
        val magic = detectMagicBytes(bytes)
        val sha256 = computeSha256(bytes)
        val entropy = computeEntropy(bytes)
        val strings = extractPrintableStrings(bytes, minLen = 4, limit = 80)
        val report = JSONObject()
            .put("fileName", fileName)
            .put("sizeBytes", bytes.size)
            .put("sha256", sha256)
            .put("magic", magic)
            .put("entropy", entropy)
            .put("stringsSample", strings)

        val lower = fileName.lowercase(Locale.US)
        val magicType = magic.optString("type")
        if (magicType.contains("ZIP") || lower.endsWith(".apk") || lower.endsWith(".zip") || lower.endsWith(".jar")) {
            report.put("archive", inspectZipOrApk(bytes, 160))
        }
        if (magicType.contains("libpcap") || lower.endsWith(".pcap")) {
            report.put("pcap", parsePcap(bytes, 50))
        }
        if (magicType.contains("UTF-8") || lower.endsWith(".js") || lower.endsWith(".mjs") || lower.endsWith(".json")) {
            val text = String(bytes, 0, bytes.size.coerceAtMost(250_000), Charsets.UTF_8)
            report.put("jsAnalysis", CraftJsApiAnalyzer.analyzeScriptText(fileName, text))
        }
        return report
    }

    fun inspectUri(context: Context, uri: Uri, maxBytes: Int = 8 * 1024 * 1024): JSONObject {
        var displayName = uri.lastPathSegment ?: "selected_file"
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = c.getString(idx) ?: displayName
                }
            }
        }
        val out = ByteArrayOutputStream()
        var truncated = false
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                val allowed = (maxBytes - total).coerceAtMost(n)
                out.write(buf, 0, allowed)
                total += allowed
                if (total >= maxBytes) {
                    truncated = true
                    break
                }
            }
        } ?: return JSONObject().put("error", "Unable to open selected document stream")

        val report = inspectBytes(displayName, out.toByteArray())
        report.put("truncated", truncated)
        report.put("maxBytesLimit", maxBytes)
        return report
    }
}
