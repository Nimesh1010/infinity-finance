package com.postclock.core

import java.time.ZoneId
import java.util.Locale

enum class Platform(val label: String, val packageName: String, val webUrl: String) {
    FACEBOOK("Facebook", "com.facebook.katana", "https://www.facebook.com/"),
    YOUTUBE("YouTube", "com.google.android.youtube", "https://studio.youtube.com/"),
    TIKTOK("TikTok", "com.zhiliaoapp.musically", "https://www.tiktok.com/upload"),
    INSTAGRAM("Instagram", "com.instagram.android", "https://www.instagram.com/"),
    LINKEDIN("LinkedIn", "com.linkedin.android", "https://www.linkedin.com/feed/"),
    PINTEREST("Pinterest", "com.pinterest", "https://www.pinterest.com/pin-creation-tool/"),
    X("X", "com.twitter.android", "https://x.com/compose/post");
}

/** Every platform format the creator can choose independently. A quote on an image is a photo. */
enum class Format(val platform: Platform, val label: String, val noun: String, val verb: String = "post") {
    FB_PHOTO(Platform.FACEBOOK, "Photo / quote graphic", "Facebook photo"),
    FB_TEXT(Platform.FACEBOOK, "Text post", "Facebook text post"),
    FB_REEL(Platform.FACEBOOK, "Reel / video", "Facebook Reel", "upload"),
    FB_STORY(Platform.FACEBOOK, "Story", "Facebook Story"),
    YT_SHORT(Platform.YOUTUBE, "Short", "YouTube Short", "upload"),
    YT_LONG(Platform.YOUTUBE, "Long video", "YouTube video", "upload"),
    YT_LIVE(Platform.YOUTUBE, "Scheduled live", "YouTube live stream", "go live with"),
    TT_VIDEO(Platform.TIKTOK, "Video", "TikTok video", "upload"),
    TT_PHOTO(Platform.TIKTOK, "Photo post", "TikTok photo post"),
    IG_REEL(Platform.INSTAGRAM, "Reel", "Instagram Reel", "upload"),
    IG_PHOTO(Platform.INSTAGRAM, "Photo", "Instagram photo"),
    IG_CAROUSEL(Platform.INSTAGRAM, "Carousel", "Instagram carousel"),
    IG_STORY(Platform.INSTAGRAM, "Story", "Instagram Story"),
    LI_TEXT(Platform.LINKEDIN, "Text", "LinkedIn text post"),
    LI_IMAGE(Platform.LINKEDIN, "Image", "LinkedIn image post"),
    LI_DOCUMENT(Platform.LINKEDIN, "Document", "LinkedIn document post"),
    LI_VIDEO(Platform.LINKEDIN, "Video", "LinkedIn video", "upload"),
    PIN_IMAGE(Platform.PINTEREST, "Image Pin", "Pinterest image Pin"),
    PIN_VIDEO(Platform.PINTEREST, "Video Pin", "Pinterest video Pin", "upload"),
    X_TEXT(Platform.X, "Text", "X post"),
    X_IMAGE(Platform.X, "Image", "X image post"),
    X_VIDEO(Platform.X, "Video", "X video post", "upload");

    val isStory: Boolean get() = this == FB_STORY || this == IG_STORY
    val isLongVideo: Boolean get() = this == YT_LONG
    val isLive: Boolean get() = this == YT_LIVE
    val isImage: Boolean get() = this == FB_PHOTO || this == IG_PHOTO || this == PIN_IMAGE || this == LI_IMAGE || this == X_IMAGE || this == TT_PHOTO

    /** Stories were not measured; a clearly labelled estimate borrows the feed format's data. */
    fun feedProxy(): Format? = when (this) { FB_STORY -> FB_PHOTO; IG_STORY -> IG_PHOTO; else -> null }

    fun reminderText(topics: Set<Topic>): String {
        val n = if (isImage && Topic.BUSINESS_QUOTES in topics) noun.replace("photo post", "quote image").replace("photo", "quote image").replace("image Pin", "quote image Pin").replace("image post", "quote image") else noun
        return "Time to $verb your $n"
    }

    fun displayNoun(topics: Set<Topic>): String = reminderText(topics).substringAfter("your ")

    /** "Time to upload your TikTok video for the United States". */
    fun reminderText(topics: Set<Topic>, markets: List<String>): String =
        if (markets.isEmpty()) reminderText(topics) else "${reminderText(topics)} for ${Countries.joinNames(markets)}"

    companion object {
        fun of(platform: Platform) = entries.filter { it.platform == platform }
    }
}

enum class Topic(val label: String) {
    BUSINESS_QUOTES("Business quotes"), COMEDY("Comedy"), PSYCH_EDU("Psychology / education"),
    NEWS("News"), LIFESTYLE("Lifestyle"), PRODUCTS("Products"), CUSTOM("Custom")
}

enum class AudienceType(val label: String) {
    GENERAL("General viewers"), STUDENTS("Students"), WORKING_ADULTS("Working adults"), BUSINESS_OWNERS("Business owners")
}

/** Editorial (unmeasured) format suggestions — always labelled separately from measured timing. */
object EditorialSuggestions {
    private val byTopic = mapOf(
        Topic.BUSINESS_QUOTES to listOf(Format.FB_PHOTO, Format.IG_PHOTO, Format.PIN_IMAGE),
        Topic.COMEDY to listOf(Format.YT_SHORT, Format.FB_REEL, Format.IG_REEL, Format.TT_VIDEO),
        Topic.PSYCH_EDU to listOf(Format.YT_SHORT, Format.YT_LONG, Format.IG_CAROUSEL, Format.TT_VIDEO),
        Topic.NEWS to listOf(Format.X_TEXT, Format.FB_TEXT, Format.YT_SHORT),
        Topic.LIFESTYLE to listOf(Format.IG_REEL, Format.IG_STORY, Format.TT_VIDEO, Format.PIN_IMAGE),
        Topic.PRODUCTS to listOf(Format.IG_CAROUSEL, Format.PIN_IMAGE, Format.FB_PHOTO, Format.TT_VIDEO),
        Topic.CUSTOM to emptyList()
    )
    private val byAudience = mapOf(
        AudienceType.GENERAL to emptyList(),
        AudienceType.STUDENTS to listOf(Format.TT_VIDEO, Format.IG_REEL),
        AudienceType.WORKING_ADULTS to listOf(Format.LI_TEXT),
        AudienceType.BUSINESS_OWNERS to listOf(Format.LI_TEXT, Format.LI_DOCUMENT)
    )

    fun suggest(topics: Set<Topic>, audiences: Set<AudienceType>): List<Format> {
        val out = LinkedHashSet<Format>()
        topics.forEach { out.addAll(byTopic[it].orEmpty()) }
        audiences.forEach { out.addAll(byAudience[it].orEmpty()) }
        if (Topic.BUSINESS_QUOTES in topics && (AudienceType.BUSINESS_OWNERS in audiences || AudienceType.WORKING_ADULTS in audiences)) out.add(Format.LI_IMAGE)
        return out.toList()
    }
}

data class Country(val code: String, val name: String, val zones: List<String>) {
    val multiZone get() = zones.size > 1
}

/** Supplies zones per country. Android adds ICU lookups for countries outside the curated list. */
interface ZoneDirectory {
    fun zonesFor(code: String): List<String>
    fun allCountryCodes(): List<String>
}

object CuratedZones : ZoneDirectory {
    val map: Map<String, List<String>> = mapOf(
        "LK" to listOf("Asia/Colombo"),
        "GB" to listOf("Europe/London"),
        "US" to listOf("America/New_York", "America/Chicago", "America/Denver", "America/Phoenix", "America/Los_Angeles", "America/Anchorage", "Pacific/Honolulu"),
        "CA" to listOf("America/Toronto", "America/Winnipeg", "America/Regina", "America/Edmonton", "America/Vancouver", "America/Halifax", "America/St_Johns"),
        "AU" to listOf("Australia/Sydney", "Australia/Melbourne", "Australia/Brisbane", "Australia/Adelaide", "Australia/Darwin", "Australia/Perth", "Australia/Hobart", "Australia/Eucla"),
        "NZ" to listOf("Pacific/Auckland"),
        "IN" to listOf("Asia/Kolkata"), "PK" to listOf("Asia/Karachi"), "BD" to listOf("Asia/Dhaka"), "NP" to listOf("Asia/Kathmandu"),
        "MV" to listOf("Indian/Maldives"), "AF" to listOf("Asia/Kabul"), "IR" to listOf("Asia/Tehran"), "MM" to listOf("Asia/Yangon"),
        "AE" to listOf("Asia/Dubai"), "SA" to listOf("Asia/Riyadh"), "QA" to listOf("Asia/Qatar"), "KW" to listOf("Asia/Kuwait"),
        "OM" to listOf("Asia/Muscat"), "BH" to listOf("Asia/Bahrain"), "IL" to listOf("Asia/Jerusalem"), "JO" to listOf("Asia/Amman"),
        "TR" to listOf("Europe/Istanbul"), "EG" to listOf("Africa/Cairo"), "ZA" to listOf("Africa/Johannesburg"), "NG" to listOf("Africa/Lagos"),
        "KE" to listOf("Africa/Nairobi"), "GH" to listOf("Africa/Accra"), "MA" to listOf("Africa/Casablanca"),
        "PH" to listOf("Asia/Manila"), "SG" to listOf("Asia/Singapore"), "MY" to listOf("Asia/Kuala_Lumpur"), "TH" to listOf("Asia/Bangkok"),
        "VN" to listOf("Asia/Ho_Chi_Minh"), "ID" to listOf("Asia/Jakarta", "Asia/Makassar", "Asia/Jayapura"), "JP" to listOf("Asia/Tokyo"),
        "KR" to listOf("Asia/Seoul"), "CN" to listOf("Asia/Shanghai"), "HK" to listOf("Asia/Hong_Kong"), "TW" to listOf("Asia/Taipei"),
        "DE" to listOf("Europe/Berlin"), "FR" to listOf("Europe/Paris"), "IT" to listOf("Europe/Rome"), "ES" to listOf("Europe/Madrid"),
        "NL" to listOf("Europe/Amsterdam"), "BE" to listOf("Europe/Brussels"), "IE" to listOf("Europe/Dublin"), "PT" to listOf("Europe/Lisbon"),
        "CH" to listOf("Europe/Zurich"), "AT" to listOf("Europe/Vienna"), "SE" to listOf("Europe/Stockholm"), "NO" to listOf("Europe/Oslo"),
        "DK" to listOf("Europe/Copenhagen"), "FI" to listOf("Europe/Helsinki"), "PL" to listOf("Europe/Warsaw"), "GR" to listOf("Europe/Athens"),
        "RU" to listOf("Europe/Moscow", "Asia/Yekaterinburg", "Asia/Novosibirsk", "Asia/Vladivostok"),
        "BR" to listOf("America/Sao_Paulo", "America/Manaus", "America/Rio_Branco"),
        "MX" to listOf("America/Mexico_City", "America/Tijuana", "America/Cancun"),
        "AR" to listOf("America/Argentina/Buenos_Aires"), "CO" to listOf("America/Bogota"), "CL" to listOf("America/Santiago"), "PE" to listOf("America/Lima")
    )
    override fun zonesFor(code: String) = map[code].orEmpty()
    override fun allCountryCodes() = map.keys.toList()
}

object Countries {
    @Volatile var catalog: CountryCatalog? = null
    fun install(c: CountryCatalog) { catalog = c }

    fun name(code: String): String = when (code) {
        "ACCOUNT" -> "All markets (account-wide)"
        else -> catalog?.get(code)?.name ?: when (code) {
            "GB" -> "United Kingdom"; "US" -> "United States"; "AE" -> "United Arab Emirates"
            else -> Locale("", code).getDisplayCountry(Locale.ENGLISH).ifBlank { code }
        }
    }

    private val THE = setOf("United States", "United Kingdom", "United Arab Emirates", "Philippines", "Netherlands", "Bahamas", "Gambia",
        "Maldives", "Central African Republic", "Dominican Republic", "Comoros", "Seychelles", "Caribbean Netherlands", "US Outlying Islands")

    /** "the United States", "Sri Lanka", "the Cayman Islands". */
    fun withArticle(code: String): String {
        val n = name(code)
        return if (n in THE || n.endsWith("Islands")) "the $n" else n
    }

    fun joinNames(codes: List<String>): String {
        val n = codes.filter { it != "ACCOUNT" }.map { withArticle(it) }
        return when (n.size) {
            0 -> "all your markets"
            1 -> n[0]
            else -> n.dropLast(1).joinToString(", ") + " and " + n.last()
        }
    }

    fun list(dir: ZoneDirectory): List<Country> =
        dir.allCountryCodes().mapNotNull { c -> dir.zonesFor(c).takeIf { it.isNotEmpty() }?.let { Country(c, name(c), it) } }
            .sortedBy { it.name }

    /** Friendly city/zone name for an IANA id, e.g. America/New_York -> Eastern (New York). */
    fun city(zoneId: String): String = ZoneLabels.label(zoneId)

    fun zoneLabel(zoneId: String): String = "${city(zoneId)} · ${zoneId}"

    fun localPlusOverseas(home: String): List<String> = when (home) {
        "LK" -> listOf("LK", "GB", "AU", "AE")
        "IN" -> listOf("IN", "AE", "US", "GB")
        "PK" -> listOf("PK", "AE", "SA", "GB")
        "BD" -> listOf("BD", "AE", "SA", "MY")
        "PH" -> listOf("PH", "US", "AE", "SA")
        "NP" -> listOf("NP", "AE", "QA", "MY")
        else -> listOf(home, "US", "GB").distinct()
    }

    val englishSpeaking = listOf("US", "GB", "CA", "AU")

    fun safeZone(id: String?, fallback: String = "UTC"): ZoneId = try { ZoneId.of(id ?: fallback) } catch (e: Exception) { ZoneId.of(fallback) }
}
