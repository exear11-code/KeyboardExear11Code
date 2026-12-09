package com.exear11code.keyboard.dictionary

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.min

data class DictionaryMatch(
    val word: String,
    val source: String,
    val score: Int
)

object ExearDictionary {

    // Mapa directo de palabras comunes sin tilde -> forma correcta RAE / ARG
    private val accentCorrections: Map<String, String> = mapOf(
        "tambien" to "también",
        "despues" to "después",
        "ademas" to "además",
        "asi" to "así",
        "mas" to "más",
        "solo" to "solo",
        "aun" to "aún",
        "todavia" to "todavía",
        "quizas" to "quizás",
        "ojala" to "ojalá",
        "facil" to "fácil",
        "dificil" to "difícil",
        "rapido" to "rápido",
        "rapida" to "rápida",
        "ultimo" to "último",
        "ultima" to "última",
        "unico" to "único",
        "unica" to "única",
        "proximo" to "próximo",
        "proxima" to "próxima",
        "numero" to "número",
        "pagina" to "página",
        "musica" to "música",
        "telefono" to "teléfono",
        "camion" to "camión",
        "corazon" to "corazón",
        "razon" to "razón",
        "cancion" to "canción",
        "accion" to "acción",
        "opcion" to "opción",
        "version" to "versión",
        "funcion" to "función",
        "reunion" to "reunión",
        "atencion" to "atención",
        "solucion" to "solución",
        "situacion" to "situación",
        "informacion" to "información",
        "comunicacion" to "comunicación",
        "educacion" to "educación",
        "configuracion" to "configuración",
        "aplicacion" to "aplicación",
        "conexion" to "conexión",
        "direccion" to "dirección",
        "ubicacion" to "ubicación",
        "sesion" to "sesión",
        "decision" to "decisión",
        "revision" to "revisión",
        "proteccion" to "protección",
        "produccion" to "producción",
        "construccion" to "construcción",
        "explicacion" to "explicación",
        "preparacion" to "preparación",
        "administracion" to "administración",
        "organizacion" to "organización",
        "sabado" to "sábado",
        "miercoles" to "miércoles",
        "dia" to "día",
        "dias" to "días",
        "tio" to "tío",
        "tia" to "tía",
        "mio" to "mío",
        "mia" to "mía",
        "frio" to "frío",
        "vacio" to "vacío",
        "pais" to "país",
        "raiz" to "raíz",
        "maiz" to "maíz",
        "baul" to "baúl",
        "ataud" to "ataúd",
        "cafe" to "café",
        "bebe" to "bebé",
        "sofa" to "sofá",
        "mama" to "mamá",
        "papa" to "papá",
        "aqui" to "aquí",
        "alli" to "allí",
        "alla" to "allá",
        "aca" to "acá",
        "atras" to "atrás",
        "detras" to "detrás",
        "jamon" to "jamón",
        "limon" to "limón",
        "melon" to "melón",
        "avion" to "avión",
        "estacion" to "estación",
        "habitacion" to "habitación",
        "television" to "televisión",
        "computacion" to "computación",
        "electronica" to "electrónica",
        "tecnologia" to "tecnología",
        "energia" to "energía",
        "economia" to "economía",
        "garantia" to "garantía",
        "policia" to "policía",
        "compania" to "compañía",
        "alegria" to "alegría",
        "historia" to "historia",
        "arbol" to "árbol",
        "azucar" to "azúcar",
        "carcel" to "cárcel",
        "cesped" to "césped",
        "credito" to "crédito",
        "debito" to "débito",
        "codigo" to "código",
        "medico" to "médico",
        "publico" to "público",
        "practico" to "práctico",
        "basico" to "básico",
        "clasico" to "clásico",
        "logico" to "lógico",
        "magico" to "mágico",
        "tecnico" to "técnico",
        "fisico" to "físico",
        "quimico" to "químico",
        "grafico" to "gráfico",
        "automatico" to "automático",
        "fantastico" to "fantástico",
        "espectaculo" to "espectáculo",
        "vehiculo" to "vehículo",
        "articulo" to "artículo",
        "titulo" to "título",
        "capitulo" to "capítulo",
        "calculo" to "cálculo",
        "circulo" to "círculo",
        "triangulo" to "triángulo",
        "rectangulo" to "rectángulo",
        "angulo" to "ángulo",
        "sabia" to "sabía",
        "tenia" to "tenía",
        "habia" to "había",
        "podia" to "podía",
        "queria" to "quería",
        "estaba" to "estaba",
        "estaria" to "estaría",
        "seria" to "sería",
        "haria" to "haría",
        "tendria" to "tendría",
        "podria" to "podría",
        "deberia" to "debería",
        "tucuman" to "Tucumán",
        "cordoba" to "Córdoba",
        "chabon" to "chabón",
        "bajon" to "bajón",
        "choripan" to "choripán",
        "sanguche" to "sánguche",
        "remis" to "remís",
        "buenisimo" to "buenísimo",
        "malisimo" to "malísimo",
        "quechua" to "quechua",
        "tika" to "t'ika",
        "riti" to "rit'i",
        "sacha" to "sach'a",
        "qumir" to "q'umir",
        "qillu" to "q'illu"
    )

    // Errores tipográficos frecuentes en español
    private val commonTypos: Map<String, String> = mapOf(
        "qe" to "que",
        "qeu" to "que",
        "k" to "que",
        "xq" to "porque",
        "porqe" to "porque",
        "proque" to "porque",
        "praa" to "para",
        "paara" to "para",
        "haver" to "haber",
        "aser" to "hacer",
        "acer" to "hacer",
        "estava" to "estaba",
        "iva" to "iba",
        "ay" to "hay",
        "ovio" to "obvio",
        "obio" to "obvio",
        "grasias" to "gracias",
        "grcias" to "gracias",
        "buenoo" to "bueno",
        "holaa" to "hola",
        "dalee" to "dale",
        "trabjo" to "trabajo",
        "traabjo" to "trabajo",
        "mensjae" to "mensaje",
        "msj" to "mensaje",
        "tmb" to "también",
        "dsp" to "después",
        "q" to "que",
        "bn" to "bien",
        "kn" to "con",
        "hl" to "hola",
        "vlv" to "vuelvo",
        "ns" to "nos",
        "stoy" to "estoy",
        "etsoy" to "estoy",
        "kiero" to "quiero",
        "qiero" to "quiero",
        "tenog" to "tengo",
        "tneog" to "tengo",
        "puedo" to "puedo",
        "peudo" to "puedo",
        "ahroa" to "ahora",
        "ahoar" to "ahora",
        "siemrpe" to "siempre",
        "nuca" to "nunca",
        "todso" to "todos",
        "nadie" to "nadie",
        "alguno" to "alguno",
        "ninguno" to "ninguno",
        "verda" to "verdad",
        "vedad" to "verdad",
        "mañna" to "mañana",
        "manana" to "mañana",
        "año" to "año",
        "español" to "español",
        "niño" to "niño",
        "niña" to "niña",
        "señor" to "señor",
        "señora" to "señora",
        "sueño" to "sueño",
        "otoño" to "otoño",
        "pequeño" to "pequeño",
        "compañero" to "compañero",
        "enseñar" to "enseñar",
        "nesecito" to "necesito",
        "nesesito" to "necesito",
        "exelente" to "excelente",
        "conoser" to "conocer",
        "empesar" to "empezar",
        "mensage" to "mensaje",
        "diferensia" to "diferencia",
        "desicion" to "decisión",
        "desición" to "decisión",
        "ocacion" to "ocasión",
        "ocación" to "ocasión",
        "atravez" to "a través",
        "derrepente" to "de repente",
        "enseguida" to "enseguida",
        "aver" to "a ver",
        "haci" to "así",
        "hasí" to "así",
        "tambiem" to "también",
        "tampoko" to "tampoco",
        "porfavor" to "por favor",
        "alfin" to "al fin",
        "ojala" to "ojalá",
        "qizas" to "quizás",
        "quisas" to "quizás",
        "quizas" to "quizás",
        "tubiera" to "tuviera",
        "estubo" to "estuvo",
        "andubo" to "anduvo",
        "tubimos" to "tuvimos",
        "despues" to "después"
    )

    // Vocabulario base Español (RAE)
    private val raeWords: List<String> = listOf(
        "el", "la", "los", "las", "un", "una", "unos", "unas", "de", "del", "al", "a", "ante", "bajo",
        "con", "contra", "desde", "durante", "en", "entre", "hacia", "hasta", "mediante", "para", "por",
        "según", "sin", "sobre", "tras", "y", "e", "o", "u", "ni", "pero", "sino", "aunque", "porque",
        "pues", "como", "cuando", "donde", "mientras", "si", "que", "quien", "cual", "cuyo", "yo", "tú",
        "vos", "usted", "él", "ella", "nosotros", "nosotras", "ustedes", "ellos", "ellas", "me", "te",
        "se", "nos", "le", "les", "lo", "mi", "tu", "su", "nuestro", "nuestra", "este", "esta", "esto",
        "estos", "estas", "ese", "esa", "eso", "esos", "esas", "aquel", "aquella", "aquello",
        "ser", "estar", "haber", "tener", "hacer", "poder", "decir", "ir", "ver", "dar", "saber",
        "querer", "llegar", "pasar", "deber", "poner", "parecer", "quedar", "creer", "hablar", "llevar",
        "dejar", "seguir", "encontrar", "llamar", "venir", "pensar", "salir", "volver", "tomar", "conocer",
        "vivir", "sentir", "tratar", "mirar", "contar", "empezar", "esperar", "buscar", "existir", "entrar",
        "trabajar", "escribir", "perder", "producir", "ocurrir", "entender", "pedir", "recibir", "recordar",
        "terminar", "permitir", "aparecer", "conseguir", "comenzar", "servir", "sacar", "necesitar",
        "mantener", "resultar", "leer", "caer", "cambiar", "presentar", "crear", "abrir", "considerar",
        "oír", "acabar", "convertir", "ganar", "formar", "traer", "partir", "morir", "aceptar", "realizar",
        "suponer", "comprender", "lograr", "explicar", "preguntar", "tocar", "reconocer", "estudiar",
        "alcanzar", "nacer", "dirigir", "correr", "utilizar", "pagar", "ayudar", "gustar", "jugar",
        "escuchar", "cumplir", "ofrecer", "descubrir", "levantar", "intentar", "usar", "decidir", "repetir",
        "olvidar", "elegir", "comprar", "vender", "enviar", "recibir", "guardar", "borrar", "copiar", "pegar",
        "hola", "buenos", "días", "buenas", "tardes", "noches", "gracias", "perdón", "disculpa", "favor",
        "bien", "mal", "mejor", "peor", "mucho", "poco", "todo", "nada", "algo", "alguien", "nadie",
        "siempre", "nunca", "ahora", "hoy", "ayer", "mañana", "luego", "antes", "después", "pronto",
        "tarde", "temprano", "aquí", "allí", "cerca", "lejos", "arriba", "abajo", "dentro", "fuera",
        "casa", "calle", "ciudad", "país", "mundo", "tiempo", "año", "mes", "semana", "día", "hora",
        "minuto", "segundo", "vez", "momento", "vida", "persona", "gente", "hombre", "mujer", "niño",
        "amigo", "amiga", "familia", "padre", "madre", "hijo", "hija", "hermano", "hermana", "trabajo",
        "oficina", "escuela", "universidad", "estudio", "libro", "papel", "mesa", "silla", "puerta",
        "ventana", "coche", "auto", "camino", "viaje", "dinero", "precio", "cuenta", "número", "nombre",
        "palabra", "texto", "mensaje", "correo", "carta", "llamada", "teléfono", "celular", "pantalla",
        "teclado", "computadora", "programa", "sistema", "datos", "archivo", "carpeta", "imagen", "foto",
        "video", "música", "sonido", "voz", "luz", "color", "blanco", "negro", "rojo", "azul", "verde",
        "amarillo", "grande", "pequeño", "nuevo", "viejo", "bueno", "malo", "largo", "corto", "alto",
        "bajo", "fuerte", "débil", "claro", "oscuro", "fácil", "difícil", "posible", "imposible",
        "seguro", "cierto", "verdad", "mentira", "problema", "solución", "pregunta", "respuesta", "idea",
        "razón", "forma", "manera", "caso", "parte", "lugar", "punto", "nivel", "grupo", "equipo",
        "estado", "gobierno", "ley", "derecho", "orden", "servicio", "salud", "agua", "comida", "pan",
        "carne", "fruta", "café", "té", "leche", "vino", "cerveza", "fuego", "tierra", "aire", "cielo",
        "sol", "luna", "estrella", "mar", "río", "montaña", "árbol", "flor", "animal", "perro", "gato",
        "estoy", "estás", "está", "estamos", "están", "tengo", "tienes", "tiene", "tenemos", "tienen",
        "puedo", "puedes", "puede", "podemos", "pueden", "quiero", "quieres", "quiere", "queremos",
        "voy", "vas", "va", "vamos", "van", "hago", "haces", "hace", "hacemos", "hacen",
        "digo", "dices", "dice", "decimos", "dicen", "creo", "crees", "cree", "creemos", "creen",
        "pienso", "siento", "necesito", "espero", "busco", "encuentro", "entiendo", "comprendo",
        "perfecto", "genial", "excelente", "increíble", "hermoso", "lindo", "feliz", "triste", "cansado"
    )

    // Vocabulario Argentino (coloquial, inofensivo y regional)
    private val argentineWords: List<String> = listOf(
        "che", "boludo", "boluda", "pelotudo", "pelotuda", "laburo", "laburar", "quilombo", "bondi",
        "birra", "asado", "mate", "matecito", "facha", "fachero", "fachera", "groso", "grosa", "piola",
        "copado", "copada", "chabón", "chabona", "pibe", "piba", "guita", "mango", "mangos", "morfar",
        "morfi", "fiaca", "bajón", "posta", "zarpado", "zarpada", "bardo", "bardear", "chamuyo",
        "chamuyar", "garpar", "flaco", "flaca", "mina", "gil", "salame", "ortiba", "careta", "flashero",
        "flashera", "flashear", "manija", "trucho", "trucha", "afanar", "chorear", "pucho", "fernet",
        "empanada", "empanadas", "milanesa", "mila", "alfajor", "bondiola", "choripán", "chori",
        "locro", "humita", "tamal", "tamales", "achilata", "sánguche", "Tucumán", "tucumano",
        "tucumana", "Tafí", "colectivo", "subte", "remís", "chango", "changuito", "guagua", "ñato",
        "ñata", "macana", "macanudo", "bárbaro", "joya", "dale", "cheto", "cheta", "grasa", "bizarro",
        "re", "recontra", "buenísimo", "malísimo", "tremendo", "terrible", "bancar", "bancame",
        "aguante", "pinta", "pintó", "colgar", "colgado", "colgada", "picante", "birrita", "asadito",
        "mateada", "peña", "chacarera", "zamba", "bombo", "poncho", "gaucho", "criollo", "truco",
        "envido", "retruco", "andás", "querés", "podés", "tenés", "venís", "decís", "hacés", "sabés",
        "estás", "sos", "mirá", "escuchá", "tomá", "traé", "poné", "salí", "volvé", "contame",
        "decime", "pasame", "mandame", "avisame", "fijate", "sentate", "quedate", "bancate", "dejame"
    )

    // Vocabulario Quechua (Noroeste / Santiagueño / General)
    private val quechuaWords: List<String> = listOf(
        "inti", "intiy", "killa", "yaku", "allpa", "pacha", "pachamama", "runa", "wawa", "warmi",
        "qhari", "misi", "allqo", "tata", "mama", "yaya", "ñaña", "pana", "tura", "wayna", "sipas",
        "kusi", "sumaq", "munay", "kuyay", "ranti", "mikuy", "upyay", "puñuy", "puriy", "riy",
        "hamuy", "rimay", "qillqay", "yachay", "llamkay", "takiy", "tusuy", "supay", "upa", "upallay",
        "qhella", "chiri", "ruphay", "wayra", "para", "rit'i", "urqu", "mayu", "sach'a", "t'ika",
        "ruru", "sara", "papa", "kachi", "miski", "puka", "yuraq", "yana", "q'umir", "anqas", "q'illu",
        "chaska", "amaru", "kuntur", "puma", "llama", "wikuña", "charango", "quena", "tinku", "ayni",
        "minka", "chakana", "yanantin", "allinllachu", "allillanmi", "sulpayki", "añay", "tinkunakama",
        "tupananchiskama", "llulla", "suwa", "kawsay", "sonqo", "sunqu", "ñawi", "maki", "chaki",
        "uma", "simi", "rinri", "senqa", "kiru", "tullu", "yawar", "nina", "unu", "rumi", "quri",
        "qullqi", "wiraqocha", "apu", "chasqui", "quipu", "chuño", "mote", "charqui", "chicha", "aloja",
        "añapa", "patay", "mistol", "chañar", "chuy", "uta", "chuychuy", "wayra", "wasi", "llacta"
    )

    private val allEntries: List<Pair<String, String>> by lazy {
        val seen = HashSet<String>()
        val list = ArrayList<Pair<String, String>>(1200)
        fun addAll(words: List<String>, tag: String) {
            for (w in words) {
                val lower = w.lowercase()
                if (seen.add(lower)) {
                    list.add(w to tag)
                }
            }
        }
        addAll(argentineWords, "ARG")
        addAll(quechuaWords, "QUE")
        addAll(raeWords, "RAE")
        list
    }

    private val exactLowerSet: Set<String> by lazy {
        allEntries.map { it.first.lowercase() }.toHashSet()
    }

    private val normalizedIndex: Map<String, Pair<String, String>> by lazy {
        val map = HashMap<String, Pair<String, String>>(allEntries.size * 2)
        for (entry in allEntries) {
            val norm = normalize(entry.first)
            if (!map.containsKey(norm)) {
                map[norm] = entry
            }
        }
        map
    }

    fun normalize(input: String): String {
        val nfd = Normalizer.normalize(input.lowercase(), Normalizer.Form.NFD)
        val sb = StringBuilder(nfd.length)
        for (ch in nfd) {
            if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt() && ch != '\'' && ch != '’') {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun findExactAccentOrTypoCorrection(word: String): String? {
        if (word.length < 2) return null
        val lower = word.lowercase()
        val directTypo = commonTypos[lower]
        if (directTypo != null) return matchCase(word, directTypo)

        val directAccent = accentCorrections[lower]
        if (directAccent != null && directAccent != lower) return matchCase(word, directAccent)

        if (exactLowerSet.contains(lower)) return null

        val norm = normalize(lower)
        val indexed = normalizedIndex[norm]?.first
        if (indexed != null && indexed.lowercase() != lower) {
            return matchCase(word, indexed)
        }
        return null
    }

    fun autoCorrectOnCommit(word: String): String? {
        if (word.length < 2 || word.any { it.isDigit() }) return null
        val lower = word.lowercase()

        findExactAccentOrTypoCorrection(word)?.let { return it }

        if (exactLowerSet.contains(lower)) return null

        val norm = normalize(word)
        if (normalizedIndex.containsKey(norm)) return null

        if (norm.length >= 4) {
            val best = findBestOrthographicMatch(norm)
            if (best != null) {
                return matchCase(word, best)
            }
        }
        return null
    }

    private fun findBestOrthographicMatch(normInput: String): String? {
        var bestWord: String? = null
        var bestScore = Int.MAX_VALUE
        for ((candidate, _) in allEntries) {
            val wNorm = normalize(candidate)
            if (abs(wNorm.length - normInput.length) > 2) continue
            val d = damerauLevenshtein(normInput, wNorm)
            if (d == 0 || d > 2) continue
            val orthoScore = orthographicCost(normInput, wNorm, d)
            if (orthoScore <= 2 && orthoScore < bestScore) {
                bestScore = orthoScore
                bestWord = candidate
            }
        }
        return bestWord
    }

    private fun orthographicCost(a: String, b: String, rawDist: Int): Int {
        if (rawDist == 1) {
            return if (abs(a.length - b.length) == 1 && hasOnlySilentHOrRepeatDiff(a, b)) 1 else 2
        }
        if (a.length == b.length) {
            var diffs = 0
            var phoneticDiffs = 0
            for (i in a.indices) {
                if (a[i] != b[i]) {
                    diffs++
                    if (isSpanishPhoneticPair(a[i], b[i])) phoneticDiffs++
                }
            }
            if (diffs == phoneticDiffs && diffs <= 2) return 2
        }
        return 99
    }

    private fun hasOnlySilentHOrRepeatDiff(a: String, b: String): Boolean {
        val longer = if (a.length > b.length) a else b
        val shorter = if (a.length > b.length) b else a
        for (i in longer.indices) {
            val without = longer.removeRange(i, i + 1)
            if (without == shorter) {
                val ch = longer[i]
                if (ch == 'h') return true
                if (i > 0 && longer[i - 1] == ch) return true
                if (i + 1 < longer.length && longer[i + 1] == ch) return true
            }
        }
        return false
    }

    private fun isSpanishPhoneticPair(c1: Char, c2: Char): Boolean {
        val pairs = setOf(
            'b' to 'v', 'v' to 'b',
            'c' to 's', 's' to 'c',
            'c' to 'z', 'z' to 'c',
            's' to 'z', 'z' to 's',
            'g' to 'j', 'j' to 'g',
            'i' to 'y', 'y' to 'i',
            'k' to 'q', 'q' to 'k',
            'k' to 'c', 'c' to 'k'
        )
        return (c1 to c2) in pairs
    }

    fun suggestCorrections(word: String, limit: Int = 3): List<DictionaryMatch> {
        val clean = word.trim()
        if (clean.length < 2) return emptyList()
        val norm = normalize(clean)
        val results = ArrayList<DictionaryMatch>()

        findExactAccentOrTypoCorrection(clean)?.let { corr ->
            results.add(DictionaryMatch(corr, "✓", 0))
        }

        // Prefix matches
        for ((w, tag) in allEntries) {
            if (results.size >= limit) break
            val wNorm = normalize(w)
            if (wNorm.startsWith(norm) && wNorm != norm) {
                val cased = matchCase(clean, w)
                if (results.none { it.word.equals(cased, ignoreCase = true) }) {
                    results.add(DictionaryMatch(cased, tag, 1))
                }
            }
        }

        if (results.size < limit && norm.length >= 3) {
            val fuzzy = ArrayList<DictionaryMatch>()
            val maxDist = if (norm.length <= 4) 1 else 2
            for ((w, tag) in allEntries) {
                val wNorm = normalize(w)
                if (abs(wNorm.length - norm.length) > maxDist) continue
                val d = damerauLevenshtein(norm, wNorm)
                if (d in 1..maxDist) {
                    val cased = matchCase(clean, w)
                    if (results.none { it.word.equals(cased, ignoreCase = true) }) {
                        fuzzy.add(DictionaryMatch(cased, tag, d))
                    }
                }
            }
            fuzzy.sortBy { it.score }
            for (f in fuzzy) {
                if (results.size >= limit) break
                if (results.none { it.word.equals(f.word, ignoreCase = true) }) {
                    results.add(f)
                }
            }
        }

        return results.take(limit)
    }

    /**
     * Coincidencia rápida para escritura gestual (Swipe / Glide typing).
     */
    fun matchSwipePath(pathChars: List<Char>, extraWords: List<String> = emptyList(), limit: Int = 3): List<String> {
        if (pathChars.size < 2) return emptyList()
        val first = pathChars.first().lowercaseChar()
        val last = pathChars.last().lowercaseChar()
        val pathStr = pathChars.joinToString("") { it.lowercaseChar().toString() }

        val pool = LinkedHashSet<String>(allEntries.size + extraWords.size)
        for (ew in extraWords) if (ew.length >= 2) pool.add(ew)
        for ((w, _) in allEntries) if (w.length >= 2) pool.add(w)

        val scored = ArrayList<Pair<String, Int>>()
        for (candidate in pool) {
            val norm = normalize(candidate)
            if (norm.length < 2) continue
            val cFirst = norm.first()
            val cLast = norm.last()

            if (cFirst != first && !isQwertyNeighbor(cFirst, first)) continue
            if (cLast != last && !isQwertyNeighbor(cLast, last)) continue

            // Check ordered subsequence match
            var pIdx = 0
            var matched = 0
            for (ch in norm) {
                val found = pathStr.indexOf(ch, pIdx)
                if (found >= 0) {
                    matched++
                    pIdx = found
                }
            }
            val coverage = (matched * 100) / norm.length
            if (coverage < 65) continue

            var score = coverage
            if (cFirst == first) score += 25
            if (cLast == last) score += 25
            score -= abs(norm.length - compressedLength(pathStr)) * 4
            scored.add(candidate to score)
        }

        scored.sortByDescending { it.second }
        return scored.map { it.first }.distinctBy { it.lowercase() }.take(limit)
    }

    private fun compressedLength(s: String): Int {
        if (s.isEmpty()) return 0
        var count = 1
        for (i in 1 until s.length) {
            if (s[i] != s[i - 1]) count++
        }
        return count
    }

    private fun isQwertyNeighbor(a: Char, b: Char): Boolean {
        if (a == b) return true
        val rows = listOf("qwertyuiop", "asdfghjklñ", "zxcvbnm")
        var ra = -1; var ca = -1; var rb = -1; var cb = -1
        for (r in rows.indices) {
            val ia = rows[r].indexOf(a)
            if (ia >= 0) { ra = r; ca = ia }
            val ib = rows[r].indexOf(b)
            if (ib >= 0) { rb = r; cb = ib }
        }
        if (ra < 0 || rb < 0) return false
        return abs(ra - rb) <= 1 && abs(ca - cb) <= 1
    }

    private fun damerauLevenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j
        for (i in 1..m) {
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    dp[i][j] = min(dp[i][j], dp[i - 2][j - 2] + cost)
                }
            }
        }
        return dp[m][n]
    }

    private fun matchCase(original: String, replacement: String): String {
        if (original.isEmpty()) return replacement
        return when {
            original.all { it.isUpperCase() } && original.length > 1 -> replacement.uppercase()
            original.first().isUpperCase() -> replacement.replaceFirstChar { it.uppercase() }
            else -> replacement
        }
    }
}
