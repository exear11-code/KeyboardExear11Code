package com.exear11code.keyboard.tools

import kotlin.random.Random

enum class PuteadaLang(val id: String, val label: String) {
    ARGENTINO("arg", "🇦🇷 Puteada Argentina"),
    QUECHUA("que", "🏔️ Puteada en Quechua"),
    INGLES("en", "🇺🇸 Puteada en Inglés"),
    PORTUGUES("pt", "🇧🇷 Puteada en Portugués")
}

object PuteadaGenerator {

    private val argFrases = listOf(
        "Che, pedazo de pelotudo a cuerda, dejá de romper las pelotas.",
        "La concha de la lora, ¿tan boludo podés ser?",
        "Andate bien a la mierda, salame cósmico con título.",
        "La puta madre que lo parió, qué quilombo de mierda armaste.",
        "Sos más pesado que collar de sandías, cabeza de termo.",
        "Dejá de hacerte el vivo, forro pinchado de cuarta.",
        "Qué ganas de hinchar las pelotas al pedo que tenés, gil.",
        "Cerrá el orto un segundo y ponete a laburar, vago de mierda."
    )

    private val quechuaFrases = listOf(
        "¡Upallay, qhella supaypa churin! (¡Callate, vago hijo del diablo!)",
        "¡Qhella, upa, ama llulla! Mové las patas de una vez.",
        "¡Supaypa wawan, cara de upa! Dejá de hacer macanas.",
        "¡Uta qhella! Ni el supay te aguanta lo vago que sos.",
        "¡Chuy, qhella runa! Andá a laburar y dejá el ayni tranquilo.",
        "¡Upallay y rajá de acá, suwa y llulla de supay!"
    )

    private val inglesFrases = listOf(
        "What the actual fuck are you doing, you absolute dumbass?",
        "Shut the fuck up and stop wasting my fucking time, asshole.",
        "Are you fucking kidding me right now? Piece of shit.",
        "Get your shit together, you useless motherfucker.",
        "Bullshit! Go fuck yourself and leave me the hell alone.",
        "Holy shit, how can someone be this goddamn stupid?"
    )

    private val portuguesFrases = listOf(
        "Vai tomar no cu, seu filho da puta do caralho!",
        "Que porra é essa que você tá fazendo, seu babaca de merda?",
        "Cala a boca, seu arrombado preguiçoso do caralho!",
        "Puta que pariu, você é burro pra caralho mesmo, hein?",
        "Vai se foder, seu otário sem noção!",
        "Caralho, para de encher o saco, seu bosta!"
    )

    fun generar(lang: PuteadaLang = PuteadaLang.ARGENTINO): String {
        return when (lang) {
            PuteadaLang.ARGENTINO -> argFrases[Random.nextInt(argFrases.size)]
            PuteadaLang.QUECHUA -> quechuaFrases[Random.nextInt(quechuaFrases.size)]
            PuteadaLang.INGLES -> inglesFrases[Random.nextInt(inglesFrases.size)]
            PuteadaLang.PORTUGUES -> portuguesFrases[Random.nextInt(portuguesFrases.size)]
        }
    }
}
