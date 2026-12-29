package pe.lee.core.domain.audiobook

/** Writes foreign names the way a Spanish reader would say them: the voice only knows how Spanish is spelled. */
internal object ForeignWords {
    private val KNOWN = listOf(
        // English
        "john yon", "jhon yon", "johnny yoni", "jack yak", "jackson yakson", "james yeims", "jane yein", "jean yin", "jeff yef",
        "jefferson yéferson", "jennifer yénifer", "jenny yeni", "jerry yerri", "jessica yésica", "jim yim", "jimmy yimi", "joe yo",
        "johnson yonson", "jonathan yónatan", "jones yons", "joseph yósef", "joyce yois", "judy yudi", "george yorch", "charles charls",
        "charlie charli", "michael máikel", "mike maik", "bryan brayan", "brian brayan", "peter píter", "harry jarri", "henry jenri",
        "hugh jiu", "helen jelen", "hamlet jámlet", "howard jáuard", "hudson jadson", "alice alis", "anthony ántoni", "arthur ártur",
        "elizabeth elísabet", "emily émili", "grace greis", "kate keit", "mary meri", "thomas tómas", "william uíliam", "lewis luis",
        "holmes joms", "sherlock shérlok", "watson uatson", "shakespeare shéikspir", "washington uáshinton", "lincoln línkon",
        "newton niuton", "new niu", "churchill chúrchil", "roosevelt rúsvelt", "eisenhower áisenjauer", "wright rait", "white uait",
        "black blak", "green grin", "brown braun", "moore mur", "young yang", "kentucky kentaki", "mississippi misisipi",
        "hollywood jóliwud", "broadway bródguei", "o'connor okónor", "o'brien obraien", "mr míster", "mrs mísis", "miss mis",
        "lady leidi", "whisky uiski", "whiskey uiski", "show shou", "jazz yas", "blues blus", "software sófuer", "hardware járduer",
        "email ímeil", "online onlain", "weekend uíkend", "sandwich sánduich", "baseball béisbol", "facebook féisbuk", "youtube yutub",
        "whatsapp guásap", "google gúgol", "twitter tuíter", "wifi guaifai", "bowieknife bouinaif", "tomahawk tómajok",
        "webfish uebfish", "pudding pudin", "canwass canuas", "geisser guéiser", "maelstroom málstrom", "mammuth mamut",
        "nazareth nasaret",
        // German and Dutch
        "anne ane", "annelies anelís", "daan dan", "dussel dúsel", "pfeffer féfer", "kugler kúgler", "kleiman kláiman",
        "koophuis kópjuis", "kraler králer", "voskuijl vóskeil", "gies jis", "hanneli jáneli", "jopie yopi", "waal val",
        "hermann jerman", "holländer jólender", "hollander jólander", "prinsengracht prinsenjrajt", "westertoren vestertoren",
        "merwedeplein mérvedeplein", "westerbork vésterbork", "auschwitz áushvits", "birkenau bírkenau", "mauthausen mautjausen",
        "goebbels guébels", "göring guéring", "goering guéring", "himmler jímler", "hitler jítler", "gestapo guestapo",
        "wehrmacht vérmajt", "führer fiúrer", "reich raij", "nietzsche niche", "goethe guete", "freud froid", "einstein áinstain",
        "bach baj", "mozart mótsart", "beethoven betoven", "wagner vágner", "heidegger jáideguer", "humboldt júmbolt", "weber véber",
        // French
        "jacques shak", "jeanne shan", "françois fransuá", "louis luí", "pierre pier", "rousseau rusó", "voltaire volter",
        "bordeaux bordó", "renault renó", "peugeot peyó", "monsieur mesié", "madame madam", "mademoiselle mademuasel",
        "descartes decart", "foucault fucó", "baudelaire bodler", "flaubert flober", "camus camí", "petitgand petigán",
    ).associate { it.substringBefore(' ') to it.substringAfter(' ') }

    /** Spellings that Spanish never uses. */
    private val FOREIGN = Regex("w|th|ph|ck|gh|tz|tt|ff|mm|pp|ss|bb|dd|gg|zz|sch|ville$")
    private val DOUBLE = Regex("([bdfgmpstz])\\1")
    private val ENDINGS = listOf(
        "sch" to "sh", "tch" to "ch", "ville" to "vil", "th" to "t", "ph" to "f", "ck" to "k", "gh" to "g", "tz" to "ts", "w" to "u",
    )

    fun isForeign(word: String): Boolean = word.lowercase().let { it in KNOWN || FOREIGN.containsMatchIn(it) }

    fun respell(word: String): String {
        val lower = word.lowercase().replace('’', '\'')
        val known = KNOWN[lower]
        if (known == null && !FOREIGN.containsMatchIn(lower)) return word
        val spoken = known ?: guess(lower)
        return if (word.first().isUpperCase()) spoken.replaceFirstChar { it.uppercaseChar() } else spoken
    }

    private fun guess(word: String): String {
        val simple = DOUBLE.replace(ENDINGS.fold(word) { current, (written, spoken) -> current.replace(written, spoken) }, "$1")
        // Ruth, Lizbeth and Yaneth already sound right; Webber or Peggotty need their stress marked.
        val natural = word.endsWith("th") || simple.last() in "aeiouyns"
        return if (natural) simple else SpanishSpeech.stressed(simple, syllableFromEnd = 2)
    }
}
