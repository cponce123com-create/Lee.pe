package pe.lee.core.domain.audiobook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NarrationScriptTest {
    private fun script(vararg paragraphs: BookParagraph, title: String = "Capítulo 1") =
        NarrationScript.of(BookChapter(title, paragraphs.toList()))

    @Test
    fun separatesTheCharacterFromTheNarrator() {
        val lines = script(BookParagraph("—Ya volvió. —Tomás dejó la caja—. ¿Trajiste las llaves?")).drop(1)

        assertEquals(listOf("Ya volvió.", "Tomás dejó la caja", "¿Trajiste las llaves?"), lines.map { it.text })
        assertEquals(listOf(NarrationRole.DIALOGUE, NarrationRole.NARRATOR, NarrationRole.DIALOGUE), lines.map { it.role })
        assertTrue(lines[0].pauseMs < lines.last().pauseMs)
    }

    @Test
    fun announcesTheTitleOnlyOnce() {
        val heading = BookParagraph("Capítulo 1", ParagraphKind.HEADING)
        assertEquals(listOf("Capítulo 1", "Hola."), script(heading, BookParagraph("Hola.")).map { it.text })
        assertEquals(listOf("Capítulo 1", "Hola."), script(BookParagraph("Hola.")).map { it.text })
    }

    @Test
    fun givesLettersTheirOwnRoleAndLongerPauses() {
        val lines = script(
            BookParagraph("Abrió el sobre."),
            BookParagraph("Querida Inés:", ParagraphKind.QUOTE),
            BookParagraph("Aquí sigue lloviendo.", ParagraphKind.QUOTE),
            BookParagraph("Guardó la hoja."),
            BookParagraph("", ParagraphKind.BREAK),
        ).drop(1)

        assertEquals(listOf("NARRATOR", "QUOTE", "QUOTE", "NARRATOR"), lines.map { it.role.name })
        assertTrue(lines[0].pauseMs > lines[1].pauseMs)
        assertEquals(2000, lines.last().pauseMs)
    }

    @Test
    fun keepsEveryWordWhenLinesAreSplit() {
        val sentence = "Una frase corta. "
        val endless = "palabra ".repeat(200).trim()
        val clauses = List(40) { "y después volvió" }.joinToString(", ")
        listOf(sentence.repeat(60).trim(), endless, clauses).forEach { text ->
            val lines = script(BookParagraph(text)).drop(1)
            assertEquals(text, lines.joinToString(" ") { it.text })
            assertTrue(lines.all { it.text.length <= 460 })
        }
    }

    @Test
    fun readsNumbersAsWords() {
        val expected = mapOf(
            0L to "cero", 21L to "veintiuno", 45L to "cuarenta y cinco", 100L to "cien", 101L to "ciento uno",
            999L to "novecientos noventa y nueve",
            1000L to "mil", 1995L to "mil novecientos noventa y cinco", 21_000L to "veintiún mil", 1_000_000L to "un millón",
            2_500_030L to "dos millones quinientos mil treinta", -3L to "menos tres",
        )
        expected.forEach { (number, words) -> assertEquals(words, SpanishNumbers.words(number)) }
        assertEquals("treinta y un", SpanishNumbers.words(31, beforeNoun = true))
        assertEquals(19, SpanishNumbers.roman("XIX"))
        assertEquals(null, SpanishNumbers.roman("HOLA"))
    }

    @Test
    fun expandsFiguresFoundInBooks() {
        val expected = mapOf(
            "A las 8:19 en 2026" to "A las ocho y diecinueve en dos mil veintiséis",
            "Costó S/ 1.250,50" to "Costó mil doscientos cincuenta con cincuenta soles",
            "Monto: S/ 3’412.750,00." to "Monto: tres millones cuatrocientos doce mil setecientos cincuenta soles.",
            "Costó S/ 25" to "Costó veinticinco soles",
            "Son 21 días, un 5%" to "Son veintiún días, un cinco por ciento",
            "Siglo XXI, Capítulo IV" to "Siglo veintiuno, Capítulo cuatro",
            "Llama al 064331020" to "Llama al cero seis cuatro tres tres uno cero dos cero",
            "Eran 105 000 palabras" to "Eran ciento cinco mil palabras",
            "Sin cifras" to "Sin cifras",
        )
        expected.forEach { (written, spoken) -> assertEquals(spoken, SpanishSpeech.numbers(written)) }
    }

    @Test
    fun keepsLatinAmericanPronunciation() {
        val expected = mapOf(
            "corazón" to "corasón", "gracias" to "grasias", "feliz" to "felís", "luz" to "lus", "López" to "Lópes", "Perez" to "Péres",
            "excelente" to "exelente", "escena" to "esena", "casa" to "casa", "Cecilia" to "Sesilia", "acción" to "acsión",
            "chacra" to "chacra",
        )
        expected.forEach { (word, spoken) -> assertEquals(spoken, SpanishSpeech.seseo(word)) }
    }

    @Test
    fun leavesOnlyMarksTheVoiceUnderstands() {
        assertEquals("Y si perdemos el barco?", SpanishSpeech.prepare("¿Y si perdemos el barco?"))
        assertEquals("Querida Inés.", SpanishSpeech.prepare("Querida Inés:"))
        assertEquals("No sé.", SpanishSpeech.prepare("«No sé…»"))
        assertEquals("parte uno. Mar y Sal.", SpanishSpeech.prepare("PARTE I. Mar & Sal"))
        assertEquals("El señor Mora sonrió.", SpanishSpeech.prepare("El Sr. Mora sonrió"))
    }

    @Test
    fun aSingleVoiceReadsDialogueInOneBreath() {
        val chapter = BookChapter(
            "Capítulo 1",
            listOf(
                BookParagraph("CAPÍTULO I", ParagraphKind.HEADING),
                BookParagraph("El regreso", ParagraphKind.HEADING),
                BookParagraph("—¿Quién es? —dijo Tomás."),
                BookParagraph("—Soy yo —respondió Inés—. Abre la puerta, que está lloviendo."),
                BookParagraph("", ParagraphKind.BREAK),
                BookParagraph("Nadie."),
            ),
        )
        val lines = NarrationScript.of(chapter, oneVoice = true)

        assertEquals(
            listOf(
                "capítulo uno. El regreso.",
                "Quién es? dijo Tomás. Soy yo, respondió Inés. Abre la puerta, que está lloviendo.",
                "Nadie.",
            ),
            lines.map { SpanishSpeech.prepare(it.text) },
        )
        assertEquals(2000, lines[1].pauseMs)
    }

    @Test
    fun respellsForeignNames() {
        val expected = mapOf(
            "John" to "Yon.", "Burthon" to "Burton.", "Webber" to "Uéber.", "Auschwitz" to "Áushvits.", "O’Connor" to "Okónor.",
            "Ruth" to "Rut.", "canwass-bach" to "canuas baj.", "kilómetro" to "kilómetro.", "leer" to "leer.", "Áncash" to "Áncash.",
            "NIETZSCHE" to "niche.",
        )
        expected.forEach { (written, spoken) -> assertEquals(spoken, SpanishSpeech.prepare(written)) }
    }

    @Test
    fun findsTheDifficultWordsAndAppliesCorrections() {
        val chapter = BookChapter("Uno", listOf(BookParagraph("Ayer vino Dussel con Margot. Luego Dussel leyó. Margot salió.")))
        val words = Pronunciation.difficultWords(listOf(chapter), mapOf("margot" to "margó"))

        assertEquals(listOf("Margot" to "margó", "Dussel" to "dúsel"), words.map { it.written to it.spoken })
        assertEquals(listOf(2, 2), words.map { it.count })
        assertEquals("Dúsel y margó.", SpanishSpeech.prepare("Dussel y Margot", mapOf("margot" to "margó")))
        val long = BookChapter("Dos", listOf(BookParagraph("Margot salió. Al día siguiente Margot volvió con flores.")))
        assertEquals("Al día siguiente Margot volvió con flores.", Pronunciation.example(listOf(long), "margot"))
        assertTrue(Pronunciation.mentions(chapter, setOf("margot")))
        assertTrue(!Pronunciation.mentions(chapter, setOf("peter")))
    }
}
