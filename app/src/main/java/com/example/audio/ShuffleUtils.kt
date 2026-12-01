package com.example.audio

import com.example.model.Song
import kotlin.random.Random

/**
 * Smart Spotify-style artist-spread shuffle algorithm.
 *
 * Prevents back-to-back or tight clusters from the same artist by enforcing
 * an adaptive artist cooldown window (aiming for 15 songs apart, relaxing down
 * through 12 -> 10 -> 8 -> 6 -> 5 -> 3 -> 1 only when the playlist's artist
 * distribution mathematically requires it), while also preventing frequent
 * artists from clumping at the tail of the queue.
 */
object ShuffleUtils {

    private const val MAX_ARTIST_COOLDOWN = 15
    private val COOLDOWN_TIERS = intArrayOf(15, 12, 10, 8, 6, 5, 3, 1)
    private val ARTIST_SPLIT_REGEX = Regex("""\s*(?:,|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b)\s*""", RegexOption.IGNORE_CASE)
    private val ARTIST_SPLIT_WITH_AMP_REGEX = Regex("""\s*(?:,|&|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b)\s*""", RegexOption.IGNORE_CASE)

    internal fun extractArtistKeys(song: Song): Set<String> {
        val keys = LinkedHashSet<String>()
        if (song.artists.isNotEmpty()) {
            song.artists.forEach { credit ->
                val norm = credit.name.trim().lowercase()
                if (norm.isNotEmpty()) keys.add(norm)
            }
        }
        val rawArtist = song.artist.trim().lowercase()
        if (rawArtist.isNotEmpty()) {
            val regex = if (song.artists.isEmpty()) ARTIST_SPLIT_WITH_AMP_REGEX else ARTIST_SPLIT_REGEX
            val tokens = rawArtist.split(regex).map { it.trim() }.filter { it.isNotEmpty() }
            if (tokens.isNotEmpty()) {
                keys.addAll(tokens)
            } else {
                keys.add(rawArtist)
            }
        }
        return keys
    }

    /**
     * Shuffles [tracks] using Fisher-Yates randomization followed by smart
     * artist-cooldown scheduling (avoiding same artists within 5–15 songs).
     */
    fun artistSpreadShuffle(tracks: List<Song>, random: Random = Random.Default): List<Song> {
        return artistSpreadShuffle(
            tracks = tracks,
            avoidTailHistory = emptyList(),
            avoidLeadingSongId = null,
            random = random
        )
    }

    /**
     * Shuffles [tracks] as a complete permutation while also respecting [avoidTailHistory]
     * (e.g., the tail of the previous cycle or the currently playing seed track) and
     * avoiding [avoidLeadingSongId] at position 0 when multiple tracks exist.
     */
    fun artistSpreadShuffle(
        tracks: List<Song>,
        avoidTailHistory: List<Song> = emptyList(),
        avoidLeadingSongId: Int? = null,
        random: Random = Random.Default
    ): List<Song> {
        if (tracks.isEmpty()) return emptyList()
        if (tracks.size == 1) return tracks

        data class IndexedTrack(val song: Song, val keys: Set<String>)

        val pool = tracks.shuffled(random).mapTo(ArrayList(tracks.size)) {
            IndexedTrack(it, extractArtistKeys(it))
        }

        val remainingCountByArtist = HashMap<String, Int>()
        pool.forEach { entry ->
            entry.keys.forEach { key ->
                remainingCountByArtist[key] = (remainingCountByArtist[key] ?: 0) + 1
            }
        }

        val recentPlacedKeys = ArrayDeque<Set<String>>(MAX_ARTIST_COOLDOWN + 1)
        avoidTailHistory.takeLast(MAX_ARTIST_COOLDOWN).forEach { song ->
            recentPlacedKeys.addLast(extractArtistKeys(song))
        }

        val result = ArrayList<Song>(tracks.size)

        while (pool.isNotEmpty()) {
            val remainingTotal = pool.size
            if (remainingTotal == 1) {
                result.add(pool.removeAt(0).song)
                break
            }

            val isFirstSlot = result.isEmpty()
            val candidateDistances = IntArray(remainingTotal)
            val eligibleMask = BooleanArray(remainingTotal) { true }

            var anyNonLeadingSong = false
            if (isFirstSlot && avoidLeadingSongId != null) {
                for (i in pool.indices) {
                    if (pool[i].song.id != avoidLeadingSongId) {
                        anyNonLeadingSong = true
                        break
                    }
                }
            }

            for (i in pool.indices) {
                if (isFirstSlot && avoidLeadingSongId != null && anyNonLeadingSong && pool[i].song.id == avoidLeadingSongId) {
                    eligibleMask[i] = false
                }
                val keys = pool[i].keys
                var minDistance = Int.MAX_VALUE
                if (keys.isNotEmpty() && recentPlacedKeys.isNotEmpty()) {
                    var distance = 1
                    for (histIdx in recentPlacedKeys.size - 1 downTo 0) {
                        val histKeys = recentPlacedKeys[histIdx]
                        if (keys.any { it in histKeys }) {
                            minDistance = distance
                            break
                        }
                        distance++
                    }
                }
                candidateDistances[i] = minDistance
            }

            // Anti-tail-clumping: if an artist has enough remaining tracks that delaying them
            // further would compress their remaining gap below ~6 songs, allow them as soon
            // as they clear their safe spacing window (instead of letting 15-song cooldowns
            // starve them into the tail of the playlist).
            var maxUrgentCount = 0
            val urgentIndices = ArrayList<Int>()
            for (i in pool.indices) {
                if (!eligibleMask[i]) continue
                val maxArtistRemaining = pool[i].keys.maxOfOrNull { remainingCountByArtist[it] ?: 0 } ?: 1
                if (maxArtistRemaining > 1) {
                    val safeGap = ((remainingTotal - 1) / (maxArtistRemaining - 1)).coerceIn(1, 6)
                    if ((maxArtistRemaining - 1) * safeGap + 1 >= remainingTotal && candidateDistances[i] >= safeGap) {
                        if (maxArtistRemaining > maxUrgentCount) {
                            maxUrgentCount = maxArtistRemaining
                            urgentIndices.clear()
                            urgentIndices.add(i)
                        } else if (maxArtistRemaining == maxUrgentCount) {
                            urgentIndices.add(i)
                        }
                    }
                }
            }

            val finalPool = if (urgentIndices.isNotEmpty()) {
                urgentIndices
            } else {
                val tierIndices = ArrayList<Int>()
                for (gap in COOLDOWN_TIERS) {
                    tierIndices.clear()
                    for (i in pool.indices) {
                        if (eligibleMask[i] && candidateDistances[i] > gap) {
                            tierIndices.add(i)
                        }
                    }
                    if (tierIndices.isNotEmpty()) break
                }

                if (tierIndices.isEmpty()) {
                    var bestDistance = -1
                    for (i in pool.indices) {
                        if (!eligibleMask[i]) continue
                        if (candidateDistances[i] > bestDistance) {
                            bestDistance = candidateDistances[i]
                            tierIndices.clear()
                            tierIndices.add(i)
                        } else if (candidateDistances[i] == bestDistance) {
                            tierIndices.add(i)
                        }
                    }
                }

                if (tierIndices.isEmpty()) {
                    for (i in pool.indices) tierIndices.add(i)
                }
                tierIndices
            }
            val chosenPoolIndex = finalPool[random.nextInt(finalPool.size)]
            val chosen = pool.removeAt(chosenPoolIndex)

            chosen.keys.forEach { key ->
                val prev = remainingCountByArtist[key] ?: 0
                if (prev <= 1) {
                    remainingCountByArtist.remove(key)
                } else {
                    remainingCountByArtist[key] = prev - 1
                }
            }

            result.add(chosen.song)
            recentPlacedKeys.addLast(chosen.keys)
            while (recentPlacedKeys.size > MAX_ARTIST_COOLDOWN) {
                recentPlacedKeys.removeFirst()
            }
        }

        return result
    }
}
