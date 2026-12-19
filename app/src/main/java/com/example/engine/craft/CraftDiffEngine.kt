package com.example.engine.craft

import android.graphics.Bitmap
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class PixelDiffResult(
    val report: JSONObject,
    val diffBitmap: Bitmap
)

object CraftDiffEngine {
    fun diffBitmaps(baseline: Bitmap, candidate: Bitmap, maxWidth: Int = 240): PixelDiffResult {
        val w = maxOf(1, minOf(maxWidth, max(baseline.width, candidate.width)))
        val aspectBase = if (baseline.width > 0) baseline.height.toDouble() / baseline.width else 1.0
        val h = maxOf(1, (w * aspectBase).roundToInt().coerceAtMost(480))

        val bScaled = Bitmap.createScaledBitmap(baseline, w, h, true)
        val cScaled = Bitmap.createScaledBitmap(candidate, w, h, true)
        val diffBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

        val total = w * h
        val bPixels = IntArray(total)
        val cPixels = IntArray(total)
        val dPixels = IntArray(total)
        bScaled.getPixels(bPixels, 0, w, 0, 0, w, h)
        cScaled.getPixels(cPixels, 0, w, 0, 0, w, h)

        var changedCount = 0
        var sumDelta = 0.0
        var topChanged = 0; var midChanged = 0; var botChanged = 0
        val third = maxOf(1, h / 3)
        val threshold = 28 // perceptual-ish Manhattan RGB threshold

        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                val idx = rowOff + x
                val p1 = bPixels[idx]
                val p2 = cPixels[idx]
                val dr = abs(Color.red(p1) - Color.red(p2))
                val dg = abs(Color.green(p1) - Color.green(p2))
                val db = abs(Color.blue(p1) - Color.blue(p2))
                val delta = (dr + dg + db) / 3.0
                sumDelta += delta
                if (dr + dg + db >= threshold) {
                    changedCount++
                    when {
                        y < third -> topChanged++
                        y < third * 2 -> midChanged++
                        else -> botChanged++
                    }
                    val intensity = (delta * 2.2).toInt().coerceIn(130, 255)
                    dPixels[idx] = Color.argb(255, intensity, 45, 70)
                } else {
                    // Dimmed grayscale base pixel so changes pop clearly
                    val lum = ((Color.red(p1) * 3 + Color.green(p1) * 6 + Color.blue(p1)) / 30).coerceIn(15, 75)
                    dPixels[idx] = Color.argb(255, lum, lum + 8, lum + 18)
                }
            }
        }
        diffBmp.setPixels(dPixels, 0, w, 0, 0, w, h)
        if (bScaled !== baseline) bScaled.recycle()
        if (cScaled !== candidate) cScaled.recycle()

        val diffPct = String.format(Locale.US, "%.2f", (changedCount * 100.0) / total).toDouble()
        val meanDelta = String.format(Locale.US, "%.2f", sumDelta / total).toDouble()
        val bandTotal = maxOf(1, total / 3)
        val report = JSONObject()
            .put("diffPercent", diffPct)
            .put("matchPercent", String.format(Locale.US, "%.2f", (100.0 - diffPct).coerceAtLeast(0.0)).toDouble())
            .put("meanChannelDelta", meanDelta)
            .put("changedPixels", changedCount)
            .put("totalComparedPixels", total)
            .put("baselineSize", "${baseline.width}x${baseline.height}")
            .put("candidateSize", "${candidate.width}x${candidate.height}")
            .put("sizeMatched", baseline.width == candidate.width && baseline.height == candidate.height)
            .put(
                "regions",
                JSONObject()
                    .put("topDiffPercent", String.format(Locale.US, "%.1f", (topChanged * 100.0) / bandTotal).toDouble())
                    .put("middleDiffPercent", String.format(Locale.US, "%.1f", (midChanged * 100.0) / bandTotal).toDouble())
                    .put("bottomDiffPercent", String.format(Locale.US, "%.1f", (botChanged * 100.0) / bandTotal).toDouble())
            )
        return PixelDiffResult(report, diffBmp)
    }

    fun diffSnapshotsJson(base: JSONObject, cand: JSONObject): JSONObject {
        val numericKeys = listOf(
            "domNodes", "links", "images", "brokenImages", "forms",
            "buttons", "inputs", "headings", "h1Count", "landmarks",
            "scripts", "stylesheets", "missingAlt"
        )
        val deltas = JSONObject()
        var penalty = 0.0
        var compared = 0
        val driftNotes = JSONArray()

        numericKeys.forEach { key ->
            val bVal = extractMetric(base, key)
            val cVal = extractMetric(cand, key)
            if (bVal != null && cVal != null) {
                compared++
                val diff = cVal - bVal
                deltas.put(key, JSONObject().put("baseline", bVal).put("candidate", cVal).put("delta", diff))
                val denom = maxOf(1.0, max(bVal, cVal).toDouble())
                penalty += (abs(diff).toDouble() / denom) * 100.0
                if (diff != 0) driftNotes.put("$key: $bVal -> $cVal (${if (diff > 0) "+$diff" else "$diff"})")
            }
        }

        val baseTitle = base.optString("title", base.optJSONObject("meta")?.optString("title").orEmpty())
        val candTitle = cand.optString("title", cand.optJSONObject("meta")?.optString("title").orEmpty())
        val titleMatch = baseTitle.equals(candTitle, ignoreCase = true)
        if (!titleMatch && (baseTitle.isNotBlank() || candTitle.isNotBlank())) {
            driftNotes.put("title changed: '$baseTitle' -> '$candTitle'")
        }

        val structuralScore = if (compared > 0) {
            (100.0 - (penalty / compared) - (if (!titleMatch) 6.0 else 0.0)).coerceIn(0.0, 100.0)
        } else 100.0

        val bAlt = extractMetric(base, "missingAlt") ?: 0
        val cAlt = extractMetric(cand, "missingAlt") ?: 0
        val a11yParity = (100.0 - abs(cAlt - bAlt) * 5.0).coerceIn(0.0, 100.0)

        return JSONObject()
            .put("parityScore", String.format(Locale.US, "%.1f", structuralScore).toDouble())
            .put("a11yParityScore", String.format(Locale.US, "%.1f", a11yParity).toDouble())
            .put("titleMatched", titleMatch)
            .put("baselineTitle", baseTitle)
            .put("candidateTitle", candTitle)
            .put("metrics", deltas)
            .put("driftNotes", driftNotes)
    }

    private fun extractMetric(obj: JSONObject, key: String): Int? {
        if (obj.has(key) && !obj.isNull(key)) return obj.optInt(key)
        val counts = obj.optJSONObject("counts")
        if (counts != null && counts.has(key)) return counts.optInt(key)
        val metrics = obj.optJSONObject("metrics")
        if (metrics != null && metrics.has(key)) return metrics.optInt(key)
        return null
    }
}
