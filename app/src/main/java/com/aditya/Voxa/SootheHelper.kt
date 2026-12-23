package com.aditya.Voxa

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object SootheHelper {

    private const val PREFS_NAME = "voxa_soothe_prefs"
    private const val KEY_CUSTOM_PLAYLISTS = "custom_playlists_json"
    private const val KEY_USER_TRACKS = "user_tracks_json"

    const val PLAYLIST_DEEP_SLEEP = "deep_sleep"
    const val PLAYLIST_LOFI_MELODIES = "lofi_melodies"
    const val PLAYLIST_RAIN_NATURE = "rain_nature"
    const val PLAYLIST_INNER_CALM = "inner_calm"
    const val PLAYLIST_STUDY_FOCUS = "study_focus"
    const val PLAYLIST_MY_SONGS = "my_songs"

    enum class InstrumentMode {
        LOFI_CHORDS,        // Warm 4-chord electric piano progression + soft vinyl air
        KALIMBA_ARPEGGIO,   // Plucked wooden kalimba / music-box melodies
        RAIN_THUNDER,       // Stereo raindrops + rolling distant thunder swells
        OCEAN_SURF,         // Slow rhythmic crashing waves + coastal air
        CAMPFIRE_NIGHT,     // Warm crackling hearth + soft night breeze
        TIBETAN_BOWLS,      // Harmonic singing bowl strikes + deep resonance
        FLUTE_MEDITATION,   // Breathy bamboo flute pentatonic phrases
        DEEP_SLEEP_PAD,     // Slow evolving warm sub-chords + delta pulse
        ALPHA_STUDY_FLOW    // Soft Rhodes pulse + brown noise focus bed
    }

    data class SoothePlaylist(
        val id: String,
        val title: String,
        val subtitle: String,
        val youtubeSearchQuery: String = "",
        val isCustom: Boolean = false
    )

    data class SootheTrack(
        val id: String,
        val title: String,
        val subtitle: String,
        val playlistId: String,
        val iconGlyph: String = "♪",
        val durationSec: Int = 240,
        val isUserAudio: Boolean = false,
        val uriString: String? = null,
        val mode: InstrumentMode = InstrumentMode.LOFI_CHORDS,
        val rootHz: Double = 220.0,
        val tempoBpm: Double = 64.0,
        val noiseMix: Float = 0.22f,
        val seed: Int = 1
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val builtInPlaylists: List<SoothePlaylist> = listOf(
        SoothePlaylist(
            PLAYLIST_LOFI_MELODIES,
            "Lo-Fi & Melodies",
            "Warm chords, kalimba & soft piano",
            "lofi hip hop sleep study relaxing beats"
        ),
        SoothePlaylist(
            PLAYLIST_RAIN_NATURE,
            "Rain & Nature",
            "Rain, thunder, ocean waves & campfire",
            "heavy rain thunderstorm ocean waves sleep sounds"
        ),
        SoothePlaylist(
            PLAYLIST_DEEP_SLEEP,
            "Deep Sleep",
            "Slow night pads & soothing lullabies",
            "deep sleep relaxing delta music calm night"
        ),
        SoothePlaylist(
            PLAYLIST_INNER_CALM,
            "Inner Calm",
            "Bamboo flute, singing bowls & stillness",
            "bansuri flute tibetan singing bowl meditation calm"
        ),
        SoothePlaylist(
            PLAYLIST_STUDY_FOCUS,
            "Study & Focus",
            "Alpha flow, brown noise & lock-in beats",
            "deep focus ambient study music no lyrics"
        ),
        SoothePlaylist(
            PLAYLIST_MY_SONGS,
            "My Songs",
            "Your imported tracks from phone storage",
            "relaxing sleep songs calm acoustic playlist"
        )
    )

    private val cachedBuiltInTracks: List<SootheTrack> by lazy { buildDistinctCatalog() }

    fun getAllPlaylists(context: Context): List<SoothePlaylist> {
        return builtInPlaylists + loadCustomPlaylists(context)
    }

    fun getTracksForPlaylist(context: Context, playlistId: String): List<SootheTrack> {
        val userTracks = loadUserTracks(context).filter { it.playlistId == playlistId }
        val builtIns = cachedBuiltInTracks.filter { it.playlistId == playlistId }
        return userTracks + builtIns
    }

    fun getTotalTrackCount(context: Context): Int {
        return cachedBuiltInTracks.size + loadUserTracks(context).size
    }

    fun createCustomPlaylist(context: Context, name: String): SoothePlaylist? {
        val clean = name.trim()
        if (clean.isBlank()) return null
        val existing = loadCustomPlaylists(context).toMutableList()
        val created = SoothePlaylist(
            id = "custom_${System.currentTimeMillis()}",
            title = clean,
            subtitle = "Custom playlist",
            youtubeSearchQuery = "$clean relaxing music",
            isCustom = true
        )
        existing.add(created)
        saveCustomPlaylists(context, existing)
        return created
    }

    fun deleteCustomPlaylist(context: Context, playlistId: String) {
        saveCustomPlaylists(context, loadCustomPlaylists(context).filterNot { it.id == playlistId })
        saveUserTracks(context, loadUserTracks(context).filterNot { it.playlistId == playlistId })
    }

    fun addUserTrack(
        context: Context,
        playlistId: String,
        title: String,
        uriString: String
    ): SootheTrack {
        val cleanTitle = title.trim().substringBeforeLast('.').ifBlank { "My Song" }
        val current = loadUserTracks(context).toMutableList()
        val item = SootheTrack(
            id = "user_${System.currentTimeMillis()}_${current.size}",
            title = cleanTitle,
            subtitle = "Imported Song • Local Audio",
            playlistId = playlistId,
            iconGlyph = "♫",
            durationSec = 0,
            isUserAudio = true,
            uriString = uriString
        )
        current.add(0, item)
        saveUserTracks(context, current)
        return item
    }

    fun removeUserTrack(context: Context, trackId: String) {
        saveUserTracks(context, loadUserTracks(context).filterNot { it.id == trackId })
    }

    private fun loadCustomPlaylists(context: Context): List<SoothePlaylist> {
        val raw = prefs(context).getString(KEY_CUSTOM_PLAYLISTS, "[]") ?: "[]"
        val list = mutableListOf<SoothePlaylist>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    SoothePlaylist(
                        id = o.optString("id"),
                        title = o.optString("title", "Playlist"),
                        subtitle = o.optString("subtitle", "Custom playlist"),
                        youtubeSearchQuery = o.optString("title", "calm music") + " relaxing music",
                        isCustom = true
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list
    }

    private fun saveCustomPlaylists(context: Context, list: List<SoothePlaylist>) {
        val arr = JSONArray()
        for (p in list) {
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("title", p.title)
                put("subtitle", p.subtitle)
            })
        }
        prefs(context).edit().putString(KEY_CUSTOM_PLAYLISTS, arr.toString()).apply()
    }

    private fun loadUserTracks(context: Context): List<SootheTrack> {
        val raw = prefs(context).getString(KEY_USER_TRACKS, "[]") ?: "[]"
        val list = mutableListOf<SootheTrack>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    SootheTrack(
                        id = o.optString("id"),
                        title = o.optString("title", "Custom Song"),
                        subtitle = o.optString("subtitle", "Imported Song"),
                        playlistId = o.optString("playlistId", PLAYLIST_MY_SONGS),
                        iconGlyph = "♫",
                        isUserAudio = true,
                        uriString = o.optString("uri", "")
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list
    }

    private fun saveUserTracks(context: Context, list: List<SootheTrack>) {
        val arr = JSONArray()
        for (t in list) {
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("title", t.title)
                put("subtitle", t.subtitle)
                put("playlistId", t.playlistId)
                put("uri", t.uriString.orEmpty())
            })
        }
        prefs(context).edit().putString(KEY_USER_TRACKS, arr.toString()).apply()
    }

    /**
     * 105 genuinely distinct offline tracks with varied instruments, keys,
     * chord progressions, rhythms, and real track durations (3m–5m).
     */
    private fun buildDistinctCatalog(): List<SootheTrack> {
        val list = mutableListOf<SootheTrack>()

        // 1. Lo-Fi & Melodies (21 distinct tracks: alternating Lo-Fi Rhodes Chords & Kalimba Arpeggios)
        val lofiSpecs = listOf(
            Triple("Tokyo 2 AM Keys", InstrumentMode.LOFI_CHORDS, 220.0),
            Triple("Rainy Window Kalimba", InstrumentMode.KALIMBA_ARPEGGIO, 261.6),
            Triple("Velvet Coffee Shop", InstrumentMode.LOFI_CHORDS, 196.0),
            Triple("Paper Lantern Music Box", InstrumentMode.KALIMBA_ARPEGGIO, 293.7),
            Triple("Midnight Hostel Lo-Fi", InstrumentMode.LOFI_CHORDS, 174.6),
            Triple("Moonbeam Harp Notes", InstrumentMode.KALIMBA_ARPEGGIO, 329.6),
            Triple("Slow Vinyl Nostalgia", InstrumentMode.LOFI_CHORDS, 246.9),
            Triple("Dewdrop Chime Waltz", InstrumentMode.KALIMBA_ARPEGGIO, 277.2),
            Triple("Amber Streetlight Rhodes", InstrumentMode.LOFI_CHORDS, 185.0),
            Triple("Cedar Lullaby Plucks", InstrumentMode.KALIMBA_ARPEGGIO, 349.2),
            Triple("Late Night Balcony", InstrumentMode.LOFI_CHORDS, 207.7),
            Triple("Glass Wind Chimes", InstrumentMode.KALIMBA_ARPEGGIO, 392.0),
            Triple("Warm Cassette Chords", InstrumentMode.LOFI_CHORDS, 164.8),
            Triple("Snowfall Glocken", InstrumentMode.KALIMBA_ARPEGGIO, 311.1),
            Triple("Subway Rain Piano", InstrumentMode.LOFI_CHORDS, 233.1),
            Triple("Dreamer's Cradle", InstrumentMode.KALIMBA_ARPEGGIO, 246.9),
            Triple("Dusk Over Manali", InstrumentMode.LOFI_CHORDS, 196.0),
            Triple("Firefly Pluck Suite", InstrumentMode.KALIMBA_ARPEGGIO, 369.9),
            Triple("Soft Tape Echo", InstrumentMode.LOFI_CHORDS, 220.0),
            Triple("Willow Breeze Melody", InstrumentMode.KALIMBA_ARPEGGIO, 293.7),
            Triple("3 AM Lo-Fi Drift", InstrumentMode.LOFI_CHORDS, 174.6)
        )
        lofiSpecs.forEachIndexed { i, (title, mode, root) ->
            val styleTag = if (mode == InstrumentMode.LOFI_CHORDS) "Warm Rhodes Chords" else "Plucked Kalimba Melody"
            val bpm = 52.0 + (i % 7) * 5.5
            list.add(
                SootheTrack(
                    id = "lofi_$i",
                    title = title,
                    subtitle = "$styleTag • ${bpm.toInt()} BPM",
                    playlistId = PLAYLIST_LOFI_MELODIES,
                    iconGlyph = if (mode == InstrumentMode.LOFI_CHORDS) "🎹" else "♫",
                    durationSec = 195 + (i % 5) * 25,
                    mode = mode,
                    rootHz = root,
                    tempoBpm = bpm,
                    noiseMix = if (mode == InstrumentMode.LOFI_CHORDS) 0.14f else 0.06f,
                    seed = 100 + i * 17
                )
            )
        }

        // 2. Rain & Nature (21 tracks: Rain+Thunder, Ocean Surf, Campfire Crackles)
        val natureSpecs = listOf(
            Triple("Heavy Monsoon Roof", InstrumentMode.RAIN_THUNDER, 90.0),
            Triple("Midnight Ocean Waves", InstrumentMode.OCEAN_SURF, 75.0),
            Triple("Cabin Campfire Crackle", InstrumentMode.CAMPFIRE_NIGHT, 110.0),
            Triple("Distant Rolling Thunder", InstrumentMode.RAIN_THUNDER, 68.0),
            Triple("Quiet Beach Low Tide", InstrumentMode.OCEAN_SURF, 88.0),
            Triple("Himalayan Pine Hearth", InstrumentMode.CAMPFIRE_NIGHT, 125.0),
            Triple("Windowpane Drizzle", InstrumentMode.RAIN_THUNDER, 115.0),
            Triple("Harbor Fog Swells", InstrumentMode.OCEAN_SURF, 70.0),
            Triple("Winter Fireplace Glow", InstrumentMode.CAMPFIRE_NIGHT, 95.0),
            Triple("Bamboo Forest Rain", InstrumentMode.RAIN_THUNDER, 102.0),
            Triple("Pacific Night Surf", InstrumentMode.OCEAN_SURF, 80.0),
            Triple("Bonfire by the Lake", InstrumentMode.CAMPFIRE_NIGHT, 108.0),
            Triple("Tin Roof Downpour", InstrumentMode.RAIN_THUNDER, 96.0),
            Triple("Calm Cove Ripples", InstrumentMode.OCEAN_SURF, 92.0),
            Triple("Warm Embers & Breeze", InstrumentMode.CAMPFIRE_NIGHT, 118.0),
            Triple("City Midnight Storm", InstrumentMode.RAIN_THUNDER, 74.0),
            Triple("Deep Sea Horizon", InstrumentMode.OCEAN_SURF, 65.0),
            Triple("Mountain Tent Fire", InstrumentMode.CAMPFIRE_NIGHT, 100.0),
            Triple("Soft Garden Shower", InstrumentMode.RAIN_THUNDER, 122.0),
            Triple("Moonlit Shoreline", InstrumentMode.OCEAN_SURF, 84.0),
            Triple("Starry Night Hearth", InstrumentMode.CAMPFIRE_NIGHT, 112.0)
        )
        natureSpecs.forEachIndexed { i, (title, mode, root) ->
            val (tag, icon) = when (mode) {
                InstrumentMode.RAIN_THUNDER -> "Rain & Distant Thunder" to "🌧"
                InstrumentMode.OCEAN_SURF -> "Rhythmic Ocean Waves" to "🌊"
                else -> "Crackling Campfire" to "🔥"
            }
            list.add(
                SootheTrack(
                    id = "nature_$i",
                    title = title,
                    subtitle = tag,
                    playlistId = PLAYLIST_RAIN_NATURE,
                    iconGlyph = icon,
                    durationSec = 240 + (i % 4) * 30,
                    mode = mode,
                    rootHz = root,
                    tempoBpm = 40.0 + (i % 5) * 6.0,
                    noiseMix = 0.78f,
                    seed = 300 + i * 23
                )
            )
        }

        // 3. Deep Sleep (21 tracks: Deep Sleep Pads + Soft Lullaby Kalimba + Rain blends)
        val sleepNames = listOf(
            "Midnight Velvet Pad", "Zero Gravity Drift", "Lunar Horizon", "Slow Breathing 4-7-8",
            "Cloud Blanket Harmonics", "Silent Observatory", "Deep Delta Cocoon", "Moonlit Pillow",
            "Starlight Slumber", "Northern Aurora Hum", "Heavy Eyelids", "Peaceful Twilight",
            "Warm Obsidian Drift", "Floating on Water", "Distant Nebula", "Soft Nightfall",
            "Quiet Valley Mist", "Cobalt Dreamscape", "Sleeping Forest", "Gentle Eclipse",
            "Endless Rest"
        )
        val sleepRoots = listOf(98.0, 110.0, 123.5, 130.8, 146.8, 164.8, 174.0)
        sleepNames.forEachIndexed { i, title ->
            val mode = when (i % 3) {
                0 -> InstrumentMode.DEEP_SLEEP_PAD
                1 -> InstrumentMode.LOFI_CHORDS
                else -> InstrumentMode.TIBETAN_BOWLS
            }
            val sub = when (mode) {
                InstrumentMode.DEEP_SLEEP_PAD -> "Warm Delta Sleep Pad"
                InstrumentMode.LOFI_CHORDS -> "Ultra-Slow Sleep Chords"
                else -> "Soft Night Bowls"
            }
            list.add(
                SootheTrack(
                    id = "sleep_$i",
                    title = title,
                    subtitle = "$sub • Deep Rest",
                    playlistId = PLAYLIST_DEEP_SLEEP,
                    iconGlyph = "🌙",
                    durationSec = 270 + (i % 4) * 30,
                    mode = mode,
                    rootHz = sleepRoots[i % sleepRoots.size],
                    tempoBpm = 38.0 + (i % 4) * 4.0,
                    noiseMix = 0.22f + (i % 3) * 0.08f,
                    seed = 500 + i * 31
                )
            )
        }

        // 4. Inner Calm (21 tracks: Bamboo Flute + Tibetan Singing Bowls)
        val calmSpecs = listOf(
            Triple("Himalayan Bansuri Air", InstrumentMode.FLUTE_MEDITATION, 293.7),
            Triple("Tibetan Singing Bowl 432", InstrumentMode.TIBETAN_BOWLS, 216.0),
            Triple("Evening Temple Flute", InstrumentMode.FLUTE_MEDITATION, 261.6),
            Triple("Sacred Stillness Bell", InstrumentMode.TIBETAN_BOWLS, 174.0),
            Triple("Rishikesh River Breeze", InstrumentMode.FLUTE_MEDITATION, 329.6),
            Triple("Heart Resonance 528", InstrumentMode.TIBETAN_BOWLS, 264.0),
            Triple("Bamboo Grove Song", InstrumentMode.FLUTE_MEDITATION, 246.9),
            Triple("Monastery Dawn Chime", InstrumentMode.TIBETAN_BOWLS, 198.0),
            Triple("Lotus Breath Melody", InstrumentMode.FLUTE_MEDITATION, 220.0),
            Triple("Golden Silence Drone", InstrumentMode.TIBETAN_BOWLS, 136.1),
            Triple("Mountain Mist Flute", InstrumentMode.FLUTE_MEDITATION, 349.2),
            Triple("Zen Garden Bowls", InstrumentMode.TIBETAN_BOWLS, 256.0),
            Triple("Quiet Gratitude", InstrumentMode.FLUTE_MEDITATION, 277.2),
            Triple("Deep Release 396 Hz", InstrumentMode.TIBETAN_BOWLS, 198.0),
            Triple("Sunset Flute Drift", InstrumentMode.FLUTE_MEDITATION, 311.1),
            Triple("Crystal Bowl Halo", InstrumentMode.TIBETAN_BOWLS, 285.0),
            Triple("Peaceful Courtyard", InstrumentMode.FLUTE_MEDITATION, 261.6),
            Triple("Still Soul Harmonics", InstrumentMode.TIBETAN_BOWLS, 174.0),
            Triple("Morning Prana Air", InstrumentMode.FLUTE_MEDITATION, 293.7),
            Triple("Calm Waters Bowl", InstrumentMode.TIBETAN_BOWLS, 216.0),
            Triple("Inner Sanctuary", InstrumentMode.FLUTE_MEDITATION, 220.0)
        )
        calmSpecs.forEachIndexed { i, (title, mode, root) ->
            val tag = if (mode == InstrumentMode.FLUTE_MEDITATION) "Bamboo Flute Phrases" else "Singing Bowl Resonance"
            list.add(
                SootheTrack(
                    id = "calm_$i",
                    title = title,
                    subtitle = tag,
                    playlistId = PLAYLIST_INNER_CALM,
                    iconGlyph = if (mode == InstrumentMode.FLUTE_MEDITATION) "🪶" else "🔔",
                    durationSec = 225 + (i % 5) * 25,
                    mode = mode,
                    rootHz = root,
                    tempoBpm = 46.0 + (i % 5) * 5.0,
                    noiseMix = 0.08f,
                    seed = 700 + i * 29
                )
            )
        }

        // 5. Study & Focus (21 tracks: Alpha Study Flow + Warm Brown Focus + Minimal Chords)
        val focusNames = listOf(
            "Late Night Code Flow", "Exam Lock-In Pulse", "Library Rain & Keys", "Alpha Clarity 10 Hz",
            "Warm Brown Focus Bed", "Clean Desk Minimal", "Deep Work Sprint", "Zero Distraction Air",
            "Coffee & Algorithms", "Quiet Momentum", "Midnight Revision", "Logic Stream Keys",
            "Calm Concentration", "Minimalist Study Pad", "Paper & Ink", "Steady Focus 9 Hz",
            "Brain Fog Clear", "Hostel Desk Ambient", "Balanced Mind Flow", "Crisp Morning Study",
            "Locked-In Horizon"
        )
        val focusRoots = listOf(146.8, 164.8, 174.6, 196.0, 220.0, 246.9)
        focusNames.forEachIndexed { i, title ->
            val mode = if (i % 2 == 0) InstrumentMode.ALPHA_STUDY_FLOW else InstrumentMode.LOFI_CHORDS
            list.add(
                SootheTrack(
                    id = "focus_$i",
                    title = title,
                    subtitle = if (mode == InstrumentMode.ALPHA_STUDY_FLOW) "Alpha Focus Bed" else "Minimal Study Chords",
                    playlistId = PLAYLIST_STUDY_FOCUS,
                    iconGlyph = "🎧",
                    durationSec = 240 + (i % 4) * 30,
                    mode = mode,
                    rootHz = focusRoots[i % focusRoots.size],
                    tempoBpm = 62.0 + (i % 5) * 6.0,
                    noiseMix = 0.34f,
                    seed = 900 + i * 19
                )
            )
        }

        return list
    }
}