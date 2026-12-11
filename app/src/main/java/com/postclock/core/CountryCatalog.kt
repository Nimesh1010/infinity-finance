package com.postclock.core

import java.text.Normalizer

data class CountryEntry(val iso2: String, val iso3: String, val name: String)

/**
 * Immutable catalogue loaded from assets/countries.tsv (249 ISO codes). Search works on common name,
 * two-letter code, three-letter code and aliases, ignoring case, spaces, accents and punctuation.
 * Selection state lives outside this class (one set for the page country, another for targets).
 */
class CountryCatalog(val all: List<CountryEntry>) {
    private val byCode: Map<String, CountryEntry> = all.associateBy { it.iso2 }

    fun get(code: String): CountryEntry? = byCode[code]
    fun name(code: String): String = byCode[code]?.name ?: code
    val popular: List<CountryEntry> get() = POPULAR.mapNotNull { byCode[it] }

    /** A–Z list; every code appears exactly once. */
    val alphabetical: List<CountryEntry> by lazy { all.sortedBy { normalizeSpaced(it.name) } }

    fun search(query: String): List<CountryEntry> {
        val q = normalize(query)
        if (q.isEmpty()) return alphabetical
        val qs = normalizeSpaced(query)
        val scored = all.mapNotNull { c ->
            val name = normalize(c.name)
            val words = normalizeSpaced(c.name).split(' ')
            val aliases = ALIASES[c.iso2].orEmpty().map { normalize(it) }
            val score = when {
                q == c.iso2.lowercase() || q == c.iso3.lowercase() || q == name || q in aliases -> 0
                name.startsWith(q) || aliases.any { it.startsWith(q) } -> 1
                words.any { it.startsWith(qs) } -> 2
                name.contains(q) || aliases.any { it.contains(q) } -> 3
                else -> return@mapNotNull null
            }
            Triple(c, score, POPULAR.indexOf(c.iso2).let { if (it < 0) 99 else it })
        }
        return scored.sortedWith(compareBy({ it.second }, { it.third }, { normalizeSpaced(it.first.name) })).map { it.first }
    }

    companion object {
        val POPULAR = listOf("US", "LK", "GB", "CA", "AU", "IN")

        val ALIASES: Map<String, List<String>> = mapOf(
            "US" to listOf("USA", "U.S.", "U.S.A.", "America", "United States of America", "States"),
            "GB" to listOf("UK", "U.K.", "Britain", "Great Britain", "England", "Scotland", "Wales", "Northern Ireland"),
            "AE" to listOf("UAE", "U.A.E.", "Emirates", "Dubai", "Abu Dhabi"),
            "LK" to listOf("Ceylon", "Lanka", "SL"),
            "KR" to listOf("Korea", "Republic of Korea"), "KP" to listOf("DPRK"),
            "CI" to listOf("Ivory Coast"), "MM" to listOf("Burma"), "CZ" to listOf("Czech Republic"),
            "TR" to listOf("Turkey", "Turkiye"), "SZ" to listOf("Swaziland"), "NL" to listOf("Holland"),
            "CD" to listOf("DRC", "DR Congo", "Democratic Republic of the Congo"), "CG" to listOf("Republic of the Congo"),
            "VA" to listOf("Vatican", "Holy See"), "MO" to listOf("Macau"), "RU" to listOf("Russian Federation"),
            "CV" to listOf("Cabo Verde"), "TL" to listOf("East Timor"), "MK" to listOf("Macedonia"),
            "PS" to listOf("Palestinian Territories"), "FM" to listOf("Micronesia Federated States"),
            "BA" to listOf("Bosnia and Herzegovina"), "TT" to listOf("Trinidad and Tobago"), "AG" to listOf("Antigua and Barbuda"),
            "KN" to listOf("Saint Kitts and Nevis"), "LC" to listOf("Saint Lucia"), "VC" to listOf("Saint Vincent"),
            "ST" to listOf("Sao Tome and Principe"), "SA" to listOf("KSA"), "NZ" to listOf("Aotearoa"),
            "SX" to listOf("Saint Martin Dutch"), "MF" to listOf("Saint Martin"), "BL" to listOf("Saint Barthelemy"),
            "PM" to listOf("Saint Pierre and Miquelon"), "SH" to listOf("Saint Helena"), "HK" to listOf("Hongkong"),
            "TW" to listOf("Republic of China"), "CN" to listOf("PRC", "Mainland China"), "IR" to listOf("Persia")
        )

        private val MARKS = Regex("\\p{M}+")
        fun normalize(s: String): String =
            Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase().filter { it.isLetterOrDigit() }

        fun normalizeSpaced(s: String): String =
            Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase()
                .map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").trim().replace(Regex(" +"), " ")

        fun parse(tsv: String): CountryCatalog {
            val rows = tsv.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
            val body = if (rows.firstOrNull()?.startsWith("iso2") == true) rows.drop(1) else rows
            return CountryCatalog(body.map { l -> l.split('\t').let { CountryEntry(it[0].trim(), it[1].trim(), it[2].trim()) } })
        }
    }
}

/** Plainly labelled time-zone choices for countries that span several zones. */
object ZoneLabels {
    private val labels = mapOf(
        "America/New_York" to "Eastern (New York)", "America/Chicago" to "Central (Chicago)", "America/Denver" to "Mountain (Denver)",
        "America/Phoenix" to "Mountain, no DST (Phoenix)", "America/Los_Angeles" to "Pacific (Los Angeles)",
        "America/Anchorage" to "Alaska (Anchorage)", "Pacific/Honolulu" to "Hawaii (Honolulu)",
        "America/Toronto" to "Eastern (Toronto)", "America/Winnipeg" to "Central (Winnipeg)", "America/Regina" to "Saskatchewan (Regina)",
        "America/Edmonton" to "Mountain (Edmonton)", "America/Vancouver" to "Pacific (Vancouver)", "America/Halifax" to "Atlantic (Halifax)",
        "America/St_Johns" to "Newfoundland (St John's)",
        "Australia/Sydney" to "Eastern (Sydney)", "Australia/Melbourne" to "Eastern (Melbourne)", "Australia/Brisbane" to "Queensland (Brisbane)",
        "Australia/Adelaide" to "Central (Adelaide)", "Australia/Darwin" to "Northern Territory (Darwin)", "Australia/Perth" to "Western (Perth)",
        "Australia/Hobart" to "Tasmania (Hobart)", "Australia/Eucla" to "Central Western (Eucla)",
        "America/Sao_Paulo" to "Brasília (São Paulo)", "America/Manaus" to "Amazon (Manaus)", "America/Rio_Branco" to "Acre (Rio Branco)",
        "America/Mexico_City" to "Central (Mexico City)", "America/Tijuana" to "Pacific (Tijuana)", "America/Cancun" to "Southeast (Cancún)",
        "Europe/Moscow" to "Moscow", "Asia/Yekaterinburg" to "Yekaterinburg", "Asia/Novosibirsk" to "Novosibirsk", "Asia/Vladivostok" to "Vladivostok",
        "Asia/Jakarta" to "Western (Jakarta)", "Asia/Makassar" to "Central (Makassar)", "Asia/Jayapura" to "Eastern (Jayapura)",
        "Asia/Kolkata" to "India (Kolkata / New Delhi)"
    )
    fun label(zoneId: String): String = labels[zoneId] ?: zoneId.substringAfterLast('/').replace('_', ' ')
}
