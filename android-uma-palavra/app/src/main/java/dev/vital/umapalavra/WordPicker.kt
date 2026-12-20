package dev.vital.umapalavra

import java.text.Normalizer
import java.util.Locale

/**
 * Escolhe a única palavra que vale a pena ensinar numa frase.
 *
 * Isso não precisa de modelo nenhum. O que faz uma palavra valer a pena é
 * ela ser conteúdo (substantivo, verbo, adjetivo), não ser das primeiras
 * centenas que todo mundo já sabe, e a pessoa ainda não ter guardado ela.
 */
object WordPicker {

    /**
     * Palavras que não carregam significado sozinhas, ou que qualquer um que
     * fale um inglês de sobrevivência já conhece. Nenhuma delas vale acender.
     */
    private val SKIP: Set<String> = buildSet {
        addAll(
            """
            a as o os um uma uns umas de do da dos das em no na nos nas por para pelo pela
            com sem sobre entre ate apos antes depois durante contra desde
            e ou mas porem porque pois que se quando onde como quanto qual quais
            eu tu ele ela nos vos eles elas voce voces me te lhe nos lhes se si mim ti
            meu minha meus minhas teu tua seus suas seu sua nosso nossa dele dela deles delas
            este esta estes estas esse essa esses essas aquele aquela aqueles aquelas isso isto aquilo
            ser estar ter haver ir vir dar fazer poder dever querer saber ver
            sou es e somos sao estou esta estamos estao tenho tem temos tem
            era eram foi foram sera serao seja sejam fui fomos
            vou vai vamos vao tive teve tinha tinham
            nao sim talvez ja ainda sempre nunca mais menos muito pouco tao tanto
            aqui ali la aqui agora hoje entao assim bem mal so apenas tambem
            do que por que pra pro tá ta né ne vc oi ola tchau obrigado obrigada
            """.trimIndent().split(Regex("\\s+"))
        )
    }

    /**
     * Do lado inglês, as palavras que não valem uma ficha: artigo, pronome,
     * preposição, verbo auxiliar. Sem esse filtro "ficou" vira "was", e
     * ninguém precisa aprender "was" numa barra de teclado.
     */
    private val EN_SKIP: Set<String> = buildSet {
        addAll(
            """
            the a an this that these those
            i you he she it we they me him her us them my your his its our their
            be am is are was were been being have has had do does did done
            will would shall should can could may might must
            to of in on at by for with from into over under about as and or but if so than then
            there here what which who whom when where why how
            not no yes very too also just only
            """.trimIndent().split(Regex("\\s+"))
        )
    }

    /** Tokens que nem chegam a ser palavra. */
    private val TOKEN = Regex("[\\p{L}\\p{M}']+")

    private fun fold(s: String): String =
        Normalizer.normalize(s.lowercase(Locale("pt", "BR")), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")

    /**
     * @param sentence a frase em português como a pessoa escreveu
     * @param alreadyKnown palavras que ela já guardou, para não repetir
     * @return a palavra escolhida, do jeito que aparece na frase, ou null
     */
    fun candidates(sentence: String, alreadyKnown: Set<String> = emptySet()): List<String> {
        val known = alreadyKnown.map { fold(it) }.toSet()

        val found = TOKEN.findAll(sentence)
            .map { it.value }
            .filter { it.length >= 4 }
            .filter { fold(it) !in SKIP }
            .distinctBy { fold(it) }
            .toList()

        // A mais longa costuma ser a mais substantiva; empate fica com a
        // última, que é a que a pessoa acabou de escrever.
        return found
            .filter { fold(it) !in known }
            .sortedWith(compareByDescending<String> { it.length }.thenByDescending { found.indexOf(it) })
    }

    fun pick(sentence: String, alreadyKnown: Set<String> = emptySet()): String? =
        candidates(sentence, alreadyKnown).firstOrNull()

    /**
     * Quanto vale a pena ensinar este par. Negativo quer dizer "não ensine".
     *
     * A régua é a distância entre as duas grafias. "contrato" → "contract"
     * não ensina nada a quem fala português: a pessoa já acerta sozinha.
     * "amanhã" → "tomorrow" ensina. Cognato é justamente o que mais engana
     * numa heurística ingênua, porque costuma ser palavra longa.
     */
    fun learningScore(portuguese: String, english: String): Double {
        val pt = fold(portuguese)
        val en = fold(english)
        if (pt.isEmpty() || en.isEmpty()) return -1.0
        if (en in EN_SKIP || en.length < 3) return -1.0

        val apart = levenshtein(pt, en).toDouble() / maxOf(pt.length, en.length)

        // Palavra de conteúdo costuma ser mais longa; isso evita premiar
        // demais uma tradução curtinha só por ser diferente.
        val body = 0.55 + 0.45 * minOf(portuguese.length, 11) / 11.0
        return apart * body
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
            }
            previous = current
        }
        return previous[b.length]
    }

    /**
     * Acha onde a palavra traduzida caiu dentro da frase em inglês, para
     * acender só ela. Devolve null quando o ML Kit escolheu outra forma
     * (plural, conjugação) e o trecho não bate.
     */
    fun locate(englishSentence: String, englishWord: String): IntRange? {
        val word = englishWord.trim()
        if (word.isEmpty()) return null

        val hay = englishSentence.lowercase(Locale.US)
        val needle = word.lowercase(Locale.US)

        var from = 0
        while (from <= hay.length - needle.length) {
            val at = hay.indexOf(needle, from)
            if (at < 0) break
            val beforeOk = at == 0 || !hay[at - 1].isLetter()
            val afterOk = at + needle.length >= hay.length || !hay[at + needle.length].isLetter()
            if (beforeOk && afterOk) return at until (at + needle.length)
            from = at + 1
        }
        return null
    }
}
