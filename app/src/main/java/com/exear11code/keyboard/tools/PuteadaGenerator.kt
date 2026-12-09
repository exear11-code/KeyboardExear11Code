package com.exear11code.keyboard.tools

import kotlin.random.Random

object PuteadaGenerator {

    private val aperturas = listOf(
        "Che,",
        "La puta madre,",
        "La concha de la lora,",
        "Pero mirá vos,",
        "Hijo de supay,",
        "Pedazo de qhella,",
        "Atendeme una cosa,"
    )

    private val nucleosArgentinos = listOf(
        "pedazo de pelotudo a cuerda",
        "boludo cósmico con título",
        "salame de primera selección",
        "forro pinchado",
        "cabeza de termo",
        "gil de cuarta",
        "chabón más lento que caracol con fiaca",
        "inútil de mierda"
    )

    private val rematesQuechua = listOf(
        "andá a laburar, qhella de supay.",
        "cerrá el pico y upallay un rato.",
        "tenés más cara de upa que un lunes sin mate.",
        "ni el supay te aguanta lo qhella que sos.",
        "rajá de acá, upa y llulla.",
        "mové las patas, qhella, que no hacés ni ayni."
    )

    private val frasesDirectas = listOf(
        "¡La puta que lo parió, qué quilombo de supay!",
        "¡Dejá de hacerte el vivo, pedazo de boludo qhella!",
        "¡La concha de la lora, upallay y dejame laburar!",
        "¡Sos más pesado que collar de sandías, cara de upa!",
        "¡Andate bien a la mierda, hijo de supay y qhella!"
    )

    fun generar(): String {
        return if (Random.nextInt(100) < 35) {
            frasesDirectas.random()
        } else {
            "${aperturas.random()} ${nucleosArgentinos.random()}, ${rematesQuechua.random()}"
        }
    }
}
