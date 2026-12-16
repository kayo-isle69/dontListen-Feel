package com.dontlistenufeel.app.data.importer

import com.dontlistenufeel.app.data.local.TrackEntity
import kotlin.math.abs

object TrackMatcher {
    private val NON_ALNUM = Regex("[^a-z0-9\\s]+")
    private val PARENS_NOISE = Regex("\\((?:feat\\.?|ft\\.?|with)[^)]*\\)", RegexOption.IGNORE_CASE)

    fun rankCandidates(
        stub: ImportedTrackStub,
        candidates: List<TrackEntity>,
    ): List<TrackEntity> = candidates.sortedByDescending { score(stub, it) }

    fun score(stub: ImportedTrackStub, candidate: TrackEntity): Double {
        val targetTitle = normalize(stub.title)
        val candTitle = normalize(candidate.title)
        val targetArtist = normalize(stub.artist)
        val candArtist = normalize(candidate.artist)

        var points = 0.0

        // Title match (0..55)
        points += when {
            candTitle == targetTitle -> 55.0
            candTitle.contains(targetTitle) || targetTitle.contains(candTitle) -> 40.0
            else -> tokenOverlap(targetTitle, candTitle) * 40.0
        }

        // Artist match (0..30)
        points += when {
            candArtist == targetArtist -> 30.0
            candArtist.contains(targetArtist) || targetArtist.contains(candArtist) -> 22.0
            else -> tokenOverlap(targetArtist, candArtist) * 25.0
        }

        // Duration proximity bonus / mismatch penalty (-25..+20)
        if (stub.durationMs > 0L && candidate.durationMs > 0L) {
            val diffSec = abs(stub.durationMs - candidate.durationMs) / 1000L
            points += when {
                diffSec <= 5L -> 20.0
                diffSec <= 15L -> 10.0
                diffSec <= 30L -> 0.0
                diffSec <= 60L -> -10.0
                else -> -25.0
            }
        }

        // Penalize unintended slowed/reverb/live versions unless requested in source title
        val lowerCand = candidate.title.lowercase()
        val lowerTarget = stub.title.lowercase()
        for (noise in listOf("slowed", "reverb", "8d", "nightcore", "karaoke", "instrumental")) {
            if (noise in lowerCand && noise !in lowerTarget) {
                points -= 15.0
            }
        }

        return points
    }

    private fun normalize(raw: String): String =
        raw.replace(PARENS_NOISE, " ")
            .lowercase()
            .replace(NON_ALNUM, " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun tokenOverlap(a: String, b: String): Double {
        val ta = a.split(' ').filter { it.length > 1 }.toSet()
        val tb = b.split(' ').filter { it.length > 1 }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return 0.0
        val overlap = ta.intersect(tb).size.toDouble()
        return overlap / maxOf(ta.size, tb.size).toDouble()
    }
}
