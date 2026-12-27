package com.airmesh.mesh

import java.text.Normalizer
import kotlin.math.abs

/** How long a password would withstand somebody who tries out one after the other. */
enum class Strength {
    /** Does not have enough characters yet. */
    SHORT,

    /** One of those that somebody would try first. */
    WEAK,
    FAIR,
    STRONG,
    EXCELLENT;

    val isEnough: Boolean get() = this >= FAIR
}

/**
 * Rules for passwords. A password is the private key of its account, see [Identity.of], and nobody can
 * lock out those who try to guess it. So it has to be hard to guess.
 */
object Password {
    const val MIN_LENGTH = 8

    /** The same characters whatever keyboard they come from. Spaces around them would not be seen. */
    internal fun normalize(password: String): String = Normalizer.normalize(password, Normalizer.Form.NFKC).trim()

    fun strength(password: String, name: String): Strength {
        val text = normalize(password)
        if (text.codePointCount(0, text.length) < MIN_LENGTH) return Strength.SHORT
        val bits = guessingBits(text, name)
        return when {
            bits < 22 -> Strength.WEAK
            bits < 38 -> Strength.FAIR
            bits < 56 -> Strength.STRONG
            else -> Strength.EXCELLENT
        }
    }

    /**
     * How often somebody would have to double the number of their attempts. Only an estimate: it knows
     * what people come up with first, but not everything.
     */
    private fun guessingBits(text: String, name: String): Double {
        val names = spell(name).split(' ').filter { it.length > 2 }
        var rest = spell(text)
        for (word in (names + common).sortedByDescending { it.length }) rest = rest.replace(word, "$WORD")
        rest = rest.replace(year, "$YEAR")
        val period = (1..rest.length / 2).firstOrNull { p -> rest.indices.all { it < p || rest[it] == rest[it - p] } }
        if (period != null) return pieces(rest.take(period)) + REPEATED
        // A capital at the beginning is what everybody does.
        val changes = ("a" + text.filter(Char::isLetter).drop(1)).zipWithNext { a, b -> a.isUpperCase() != b.isUpperCase() }
        return pieces(rest) + 1.5 * changes.count { it }
    }

    private fun pieces(text: String): Double =
        kinds.findAll(text).sumOf { piece ->
            val it = piece.value
            when {
                it[0] == WORD -> 8.0
                it[0] == YEAR -> 6.6
                looksLikeWord(it) -> 2 + 2.2 * it.length
                else -> it.indices.sumOf { i -> if (i > 0 && areNeighbours(it[i - 1], it[i])) 1.0 else bitsOf(it[i]) }
            }
        }

    private fun bitsOf(char: Char): Double = when {
        char.isDigit() -> 3.3
        char.isLetter() -> 4.7
        char == ' ' -> 1.0
        else -> 5.0
    }

    /** Words are easier to guess than letters picked at random. */
    private fun looksLikeWord(piece: String): Boolean =
        piece.length > 3 && piece.all(Char::isLetter) && piece.count { it in "aeiouy" } * 4 in piece.length..3 * piece.length

    /** Case, accents and the choice between Greek and Latin letters do not make a word a better password. */
    private fun spell(text: String): String =
        UserName.key(text).map { latin[it] ?: it.toString() }.joinToString("").replace('w', 'o').replace('u', 'y')

    /** In the alphabet, in counting or on the keyboard. */
    private fun areNeighbours(a: Char, b: Char): Boolean =
        abs(a - b) <= 1 || keyboard.any { row -> a in row && b in row && abs(row.indexOf(a) - row.indexOf(b)) == 1 }

    // Not letters, digits or anything a keyboard has.
    private const val WORD = '\u0001'
    private const val YEAR = '\u0002'
    private const val REPEATED = 2.0

    private val kinds = Regex("\\p{L}+|\\p{N}+|$WORD|$YEAR|[^\\p{L}\\p{N}$WORD$YEAR]+")
    private val year = Regex("(19|20)\\d\\d")
    private val keyboard = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm", "1234567890")

    private val latin = mapOf(
        'α' to "a", 'β' to "v", 'γ' to "g", 'δ' to "d", 'ε' to "e", 'ζ' to "z", 'η' to "i", 'θ' to "th",
        'ι' to "i", 'κ' to "k", 'λ' to "l", 'μ' to "m", 'ν' to "n", 'ξ' to "ks", 'ο' to "o", 'π' to "p",
        'ρ' to "r", 'σ' to "s", 'τ' to "t", 'υ' to "y", 'φ' to "f", 'χ' to "x", 'ψ' to "ps", 'ω' to "o",
    )

    /** What people think of first. */
    private val common: List<String> by lazy {
        """
        password passw0rd p@ssword p@ssw0rd pass kodikos kwdikos synthima mystiko secret private public welcome
        letmein login admin user master shadow sunshine flower princess dragon monkey tiger superman batman
        football basketball baseball soccer hockey pokemon naruto minecraft fortnite starwars matrix hello
        iloveyou love sagapo sagapao s'agapo agapi agapimou mprostamou malaka malakas gamato gamao skata poutsa
        kalimera kalispera kalinixta kalinychta geiasou geia opa ela
        airmesh bluetooth android samsung xiaomi huawei iphone google facebook instagram tiktok youtube
        ellada ellas hellas greece athina athens thessaloniki patra kriti kypros larisa volos rodos kerkyra
        olympiakos olymbiakos panathinaikos paok aris aek ofi pao gate13 gate7 gate4 gavros
        qwerty azerty asdf zxcv abc123 a1b2c3 1q2w3e ςερτυθιοπ ασδφγηξκλ ζχψωβνμ
        giorgos giorgo george dimitris dimitri jimmy giannis yannis yiannis john nikos nikolas nick kostas kosta
        konstantinos panagiotis panos takis xristos christos chris vasilis vasilhs bill thanasis thanos athanasios
        mixalis michalis michael vaggelis vangelis evaggelos spyros spiros antonis tony tasos anastasios thodoris
        theodoros andreas andrew xaris haris xaralampos babis alexandros alexis alex manolis emmanouil ilias
        stavros petros peter sotiris stelios paylos pavlos lefteris eleftherios grigoris stratos fotis aggelos
        angelos kyriakos pantelis marios stefanos orestis filippos iasonas jason odysseas axilleas leonidas
        periklis sokratis aristotelis platonas david daniel james robert thomas joseph charles matthew anthony mark
        maria mary eleni elena helen katerina aikaterini kate vasiliki vaso sofia aggeliki angeliki georgia
        dimitra konstantina ntina evaggelia lia anastasia natasa panagiota giota ioanna joanna xristina christina
        eirini irini despoina despina foteini alexandra zoi xrysoula athina antonia kalliopi popi niki rafaela
        anna evi marina olga stella elpida theodora dora vicky jessica jennifer sarah laura emma
        """.split(Regex("\\s+")).filter { it.isNotEmpty() }.map(::spell).distinct()
    }
}
