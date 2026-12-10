package com.example.data.geo

/**
 * High-precision topological polygon boundaries for all 26 administrative regions
 * (24 oblasts, AR Crimea, and Kyiv City) plus the Dnipro River path.
 * Adjacent regions share exact boundary junction coordinates so borders interlock cleanly.
 */
object OblastPolygonsData {

    private fun p(lat: Double, lon: Double) = LatLon(lat, lon)

    // Shared topological tripoints & border chains (West -> East, North -> South)
    private val jPolBlrVol = p(51.51, 23.62)
    private val jVolRivBlr = p(51.92, 25.05)
    private val jRivZhyBlr = p(51.62, 27.38)
    private val jZhyKyvBlr = p(51.45, 29.42)
    private val jKyvChnBlr = p(51.50, 30.56) // Dnipro near Slavutych/Chornobyl
    private val jChnSumRu = p(52.10, 33.48)
    private val jSumKhaRu = p(50.45, 35.42)
    private val jKhaLuhRu = p(49.91, 38.04)

    private val jVolLvivPol = p(50.47, 24.09)
    private val jVolRivLviv = p(50.32, 25.08)
    private val jLvivTerRiv = p(50.10, 25.35)
    private val jRivTerKhm = p(50.08, 26.22)
    private val jRivKhmZhy = p(50.38, 27.25)

    private val jLvivZakPol = p(49.00, 22.56)
    private val jLvivIfrZak = p(48.78, 23.62)
    private val jLvivIfrTer = p(49.42, 24.75)
    private val jIfrTerChv = p(48.62, 25.46)
    private val jTerKhmChv = p(48.55, 26.42)
    private val jZakIfrRom = p(47.94, 24.55)
    private val jIfrChvRom = p(47.74, 24.92)

    private val jZhyVinKhm = p(49.55, 27.95)
    private val jKhmVinChv = p(48.47, 27.35)
    private val jZhyKyvVin = p(49.70, 29.55)
    private val jKyvChkVin = p(49.38, 29.92)
    private val jVinOdeMda = p(48.13, 28.48)
    private val jVinKirOde = p(48.10, 29.74)
    private val jVinChkKir = p(48.92, 29.85)

    private val jKyvChnPol = p(50.56, 31.78)
    private val jKyvChkPol = p(49.75, 31.48)
    private val jChnPolSum = p(50.62, 32.95)
    private val jChkPolKir = p(49.12, 32.88)
    private val jPolSumKha = p(50.14, 34.95)
    private val jPolKhaDni = p(49.18, 35.12)
    private val jPolKirDni = p(48.88, 33.68)

    private val jKirOdeMyk = p(47.98, 30.25)
    private val jKirMykDni = p(47.92, 32.95)
    private val jOdeMykSea = p(46.61, 31.18)
    private val jMykKheDni = p(47.42, 33.42)
    private val jMykKheSea = p(46.62, 31.88)

    private val jKhaDniDon = p(48.56, 36.78)
    private val jKhaLuhDon = p(49.06, 37.82)
    private val jDniZapDon = p(47.72, 36.68)
    private val jDniKheZap = p(47.55, 34.48)
    private val jKheZapSea = p(46.46, 35.12)

    val dniproRiver = RiverPath(
        name = "Днепр",
        points = listOf(
            p(51.50, 30.56), p(51.20, 30.52), p(50.90, 30.48), p(50.45, 30.53),
            p(50.12, 30.78), p(49.75, 31.48), p(49.44, 32.08), p(49.12, 32.88),
            p(48.88, 33.68), p(48.52, 34.62), p(48.46, 35.06), p(48.15, 35.15),
            p(47.82, 35.11), p(47.55, 34.48), p(47.18, 33.82), p(46.78, 33.35),
            p(46.63, 32.62), p(46.52, 32.28)
        )
    )

    val oblasts: List<OblastBoundary> = listOf(
        OblastBoundary(
            id = "volyn",
            nameRu = "Волынская область",
            nameUk = "Волинська область",
            shortCode = "ВЛН",
            capitalName = "Луцк",
            center = p(51.05, 24.85),
            polygon = listOf(
                jPolBlrVol, p(51.78, 23.72), p(51.96, 24.18), jVolRivBlr,
                p(51.52, 25.25), p(51.18, 25.45), p(50.75, 25.62), jVolRivLviv,
                p(50.42, 24.55), jVolLvivPol, p(50.85, 24.08), p(51.22, 23.75)
            ),
            aliases = listOf("волын", "волин", "volyn", "луцк", "луцьк")
        ),
        OblastBoundary(
            id = "rivne",
            nameRu = "Ровненская область",
            nameUk = "Рівненська область",
            shortCode = "РВН",
            capitalName = "Ровно",
            center = p(51.05, 26.35),
            polygon = listOf(
                jVolRivBlr, p(51.94, 25.68), p(51.95, 26.42), p(51.78, 27.05), jRivZhyBlr,
                p(51.28, 27.25), p(50.85, 27.12), jRivKhmZhy, p(50.25, 26.78),
                jRivTerKhm, p(50.14, 25.72), jLvivTerRiv, jVolRivLviv,
                p(50.75, 25.62), p(51.18, 25.45), p(51.52, 25.25)
            ),
            aliases = listOf("ровен", "рівнен", "ровно", "рівне", "rivne")
        ),
        OblastBoundary(
            id = "zhytomyr",
            nameRu = "Житомирская область",
            nameUk = "Житомирська область",
            shortCode = "ЖТМ",
            capitalName = "Житомир",
            center = p(50.65, 28.45),
            polygon = listOf(
                jRivZhyBlr, p(51.65, 28.12), p(51.58, 28.88), jZhyKyvBlr,
                p(51.10, 29.45), p(50.65, 29.55), p(50.15, 29.42), jZhyKyvVin,
                p(49.82, 28.75), jZhyVinKhm, p(49.95, 27.62), jRivKhmZhy,
                p(50.85, 27.12), p(51.28, 27.25)
            ),
            aliases = listOf("житомир", "zhytomyr", "житомиру")
        ),
        OblastBoundary(
            id = "kyiv_oblast",
            nameRu = "Киевская область",
            nameUk = "Київська область",
            shortCode = "КИЕВ",
            capitalName = "Киев",
            center = p(50.28, 30.48),
            polygon = listOf(
                jZhyKyvBlr, p(51.48, 30.02), jKyvChnBlr, p(51.18, 30.65),
                p(50.82, 31.12), jKyvChnPol, p(50.22, 32.02), jKyvChkPol,
                p(49.55, 31.12), p(49.30, 30.48), jKyvChkVin, jZhyKyvVin,
                p(50.15, 29.42), p(50.65, 29.55), p(51.10, 29.45)
            ),
            aliases = listOf("киевск", "київськ", "kyiv oblast", "обухов", "боярка", "ирпень", "буча", "бровары", "борисполь")
        ),
        OblastBoundary(
            id = "kyiv_city",
            nameRu = "г. Киев",
            nameUk = "м. Київ",
            shortCode = "КВ",
            capitalName = "Киев",
            center = p(50.45, 30.52),
            polygon = listOf(
                p(50.59, 30.44), p(50.58, 30.62), p(50.48, 30.78), p(50.35, 30.72),
                p(50.29, 30.56), p(50.34, 30.36), p(50.45, 30.26), p(50.55, 30.32)
            ),
            aliases = listOf("киев", "київ", "киева", "києва", "киевщина", "kyiv", "kiev", "столица")
        ),
        OblastBoundary(
            id = "chernihiv",
            nameRu = "Черниговская область",
            nameUk = "Чернігівська область",
            shortCode = "ЧРН",
            capitalName = "Чернигов",
            center = p(51.35, 31.88),
            polygon = listOf(
                jKyvChnBlr, p(51.95, 30.92), p(52.28, 31.62), p(52.38, 32.48),
                p(52.32, 33.15), jChnSumRu, p(51.68, 33.08), p(51.15, 33.10),
                jChnPolSum, p(50.48, 32.42), jKyvChnPol, p(50.82, 31.12),
                p(51.18, 30.65)
            ),
            aliases = listOf("чернигов", "чернігів", "chernihiv", "нежин", "прилуки")
        ),
        OblastBoundary(
            id = "sumy",
            nameRu = "Сумская область",
            nameUk = "Сумська область",
            shortCode = "СУМ",
            capitalName = "Сумы",
            center = p(51.05, 34.18),
            polygon = listOf(
                jChnSumRu, p(52.25, 33.92), p(51.92, 34.38), p(51.38, 34.95),
                p(50.85, 35.42), jSumKhaRu, jPolSumKha, p(50.28, 34.12),
                jChnPolSum, p(51.15, 33.10), p(51.68, 33.08)
            ),
            aliases = listOf("сумск", "сумськ", "сумы", "суми", "sumy", "конотоп", "шостка", "ахтырка")
        ),
        OblastBoundary(
            id = "lviv",
            nameRu = "Львовская область",
            nameUk = "Львівська область",
            shortCode = "ЛЬВ",
            capitalName = "Львов",
            center = p(49.72, 23.85),
            polygon = listOf(
                jVolLvivPol, p(50.42, 24.55), jVolRivLviv, jLvivTerRiv,
                p(49.72, 25.15), jLvivIfrTer, p(49.15, 24.22), jLvivIfrZak,
                jLvivZakPol, p(49.45, 22.82), p(49.85, 23.08), p(50.25, 23.58)
            ),
            aliases = listOf("львов", "львів", "lviv", "стрий", "дрохобич", "самбор")
        ),
        OblastBoundary(
            id = "zakarpattia",
            nameRu = "Закарпатская область",
            nameUk = "Закарпатська область",
            shortCode = "ЗКР",
            capitalName = "Ужгород",
            center = p(48.42, 23.22),
            polygon = listOf(
                jLvivZakPol, jLvivIfrZak, p(48.35, 24.25), jZakIfrRom,
                p(47.96, 23.85), p(48.12, 22.92), p(48.42, 22.15), p(48.78, 22.36)
            ),
            aliases = listOf("закарпат", "ужгород", "мукачево", "zakarpattia")
        ),
        OblastBoundary(
            id = "ivano_frankivsk",
            nameRu = "Ивано-Франковская область",
            nameUk = "Івано-Франківська область",
            shortCode = "ИФ",
            capitalName = "Ивано-Франковск",
            center = p(48.72, 24.58),
            polygon = listOf(
                jLvivIfrZak, p(49.15, 24.22), jLvivIfrTer, p(49.18, 25.05),
                jIfrTerChv, p(48.28, 25.12), jIfrChvRom, jZakIfrRom,
                p(48.35, 24.25)
            ),
            aliases = listOf("ивано-франков", "івано-франків", "франковск", "калуш", "коломыя")
        ),
        OblastBoundary(
            id = "ternopil",
            nameRu = "Тернопольская область",
            nameUk = "Тернопільська область",
            shortCode = "ТРН",
            capitalName = "Тернополь",
            center = p(49.42, 25.62),
            polygon = listOf(
                jLvivTerRiv, p(50.14, 25.72), jRivTerKhm, p(49.55, 26.25),
                p(49.05, 26.25), jTerKhmChv, jIfrTerChv, p(49.18, 25.05),
                jLvivIfrTer, p(49.72, 25.15)
            ),
            aliases = listOf("тернопол", "тернопіль", "ternopil")
        ),
        OblastBoundary(
            id = "khmelnytskyi",
            nameRu = "Хмельницкая область",
            nameUk = "Хмельницька область",
            shortCode = "ХМЛ",
            capitalName = "Хмельницкий",
            center = p(49.48, 26.95),
            polygon = listOf(
                jRivTerKhm, p(50.25, 26.78), jRivKhmZhy, p(49.95, 27.62),
                jZhyVinKhm, p(49.05, 27.65), jKhmVinChv, p(48.48, 26.92),
                jTerKhmChv, p(49.05, 26.25), p(49.55, 26.25)
            ),
            aliases = listOf("хмельниц", "хмельниць", "староконстантинов", "старокостянтинів", "каменец")
        ),
        OblastBoundary(
            id = "chernivtsi",
            nameRu = "Черновицкая область",
            nameUk = "Чернівецька область",
            shortCode = "ЧРВ",
            capitalName = "Черновцы",
            center = p(48.26, 25.95),
            polygon = listOf(
                jIfrTerChv, jTerKhmChv, p(48.48, 26.92), jKhmVinChv,
                p(48.22, 27.25), p(48.10, 26.62), p(47.92, 25.85), jIfrChvRom,
                p(48.28, 25.12)
            ),
            aliases = listOf("черновиц", "чернівець", "черновцы", "чернівці", "буковин")
        ),
        OblastBoundary(
            id = "vinnytsia",
            nameRu = "Винницкая область",
            nameUk = "Вінницька область",
            shortCode = "ВНЦ",
            capitalName = "Винница",
            center = p(48.92, 28.58),
            polygon = listOf(
                jZhyVinKhm, p(49.82, 28.75), jZhyKyvVin, jKyvChkVin,
                p(49.15, 29.92), jVinChkKir, p(48.48, 29.85), jVinKirOde,
                jVinOdeMda, p(48.42, 27.78), jKhmVinChv, p(49.05, 27.65)
            ),
            aliases = listOf("винниц", "вінниц", "vinnytsia", "жмеринка", "гайсин", "ладыжин")
        ),
        OblastBoundary(
            id = "cherkasy",
            nameRu = "Черкасская область",
            nameUk = "Черкаська область",
            shortCode = "ЧРК",
            capitalName = "Черкассы",
            center = p(49.28, 31.35),
            polygon = listOf(
                jKyvChkVin, p(49.30, 30.48), p(49.55, 31.12), jKyvChkPol,
                p(49.75, 32.15), p(49.45, 32.65), jChkPolKir, p(48.98, 32.15),
                p(48.62, 31.12), p(48.72, 30.22), jVinChkKir, p(49.15, 29.92)
            ),
            aliases = listOf("черкас", "черкасс", "cherkasy", "умань", "смела", "канев")
        ),
        OblastBoundary(
            id = "poltava",
            nameRu = "Полтавская область",
            nameUk = "Полтавська область",
            shortCode = "ПЛТ",
            capitalName = "Полтава",
            center = p(49.68, 33.78),
            polygon = listOf(
                jKyvChnPol, p(50.48, 32.42), jChnPolSum, p(50.28, 34.12),
                jPolSumKha, p(49.72, 35.15), jPolKhaDni, jPolKirDni,
                jChkPolKir, p(49.45, 32.65), p(49.75, 32.15), jKyvChkPol,
                p(50.22, 32.02)
            ),
            aliases = listOf("полтав", "poltava", "кременчуг", "кременчук", "миргород", "лубны")
        ),
        OblastBoundary(
            id = "kharkiv",
            nameRu = "Харьковская область",
            nameUk = "Харківська область",
            shortCode = "ХРК",
            capitalName = "Харьков",
            center = p(49.65, 36.45),
            polygon = listOf(
                jSumKhaRu, p(50.42, 36.25), p(50.32, 37.35), jKhaLuhRu,
                p(49.45, 37.98), jKhaLuhDon, jKhaDniDon, p(48.88, 36.02),
                jPolKhaDni, p(49.72, 35.15), jPolSumKha
            ),
            aliases = listOf("харьков", "харків", "kharkiv", "чугуев", "изюм", "купянск", "лозовая")
        ),
        OblastBoundary(
            id = "luhansk",
            nameRu = "Луганская область",
            nameUk = "Луганська область",
            shortCode = "ЛУГ",
            capitalName = "Луганск",
            center = p(49.02, 38.95),
            polygon = listOf(
                jKhaLuhRu, p(49.98, 38.88), p(49.68, 39.85), p(49.25, 40.22),
                p(48.62, 39.95), p(48.05, 39.65), p(47.82, 39.12), p(48.32, 38.52),
                jKhaLuhDon, p(49.45, 37.98)
            ),
            aliases = listOf("луган", "luhansk", "северодонецк", "лисичанск")
        ),
        OblastBoundary(
            id = "donetsk",
            nameRu = "Донецкая область",
            nameUk = "Донецька область",
            shortCode = "ДОН",
            capitalName = "Донецк",
            center = p(48.02, 37.58),
            polygon = listOf(
                jKhaLuhDon, p(48.32, 38.52), p(47.82, 39.12), p(47.25, 38.32),
                p(47.06, 37.68), p(46.98, 37.22), p(47.15, 36.85), jDniZapDon,
                p(48.12, 36.75), jKhaDniDon
            ),
            aliases = listOf("донецк", "донецьк", "donetsk", "краматорск", "славянск", "покровск", "мариуполь")
        ),
        OblastBoundary(
            id = "dnipro",
            nameRu = "Днепропетровская область",
            nameUk = "Дніпропетровська область",
            shortCode = "ДНП",
            capitalName = "Днепр",
            center = p(48.42, 34.85),
            polygon = listOf(
                jPolKirDni, jPolKhaDni, p(48.88, 36.02), jKhaDniDon,
                p(48.12, 36.75), jDniZapDon, p(47.78, 35.65), jDniKheZap,
                jMykKheDni, jKirMykDni, p(48.35, 33.42)
            ),
            aliases = listOf("днепр", "дніпр", "кривой рог", "кривий ріг", "павлоград", "никополь", "каменское")
        ),
        OblastBoundary(
            id = "kirovohrad",
            nameRu = "Кировоградская область",
            nameUk = "Кіровоградська область",
            shortCode = "КРП",
            capitalName = "Кропивницкий",
            center = p(48.52, 31.85),
            polygon = listOf(
                jVinChkKir, p(48.72, 30.22), p(48.62, 31.12), p(48.98, 32.15),
                jChkPolKir, jPolKirDni, p(48.35, 33.42), jKirMykDni,
                p(47.95, 31.82), jKirOdeMyk, jVinKirOde, p(48.48, 29.85)
            ),
            aliases = listOf("кировоград", "кіровоград", "кропивниц", "александрия", "светловодск")
        ),
        OblastBoundary(
            id = "odesa",
            nameRu = "Одесская область",
            nameUk = "Одеська область",
            shortCode = "ОДС",
            capitalName = "Одесса",
            center = p(46.85, 29.95),
            polygon = listOf(
                jVinOdeMda, jVinKirOde, jKirOdeMyk, p(47.25, 30.88),
                jOdeMykSea, p(46.46, 30.76), p(46.12, 30.48), p(45.62, 29.72),
                p(45.32, 29.62), p(45.22, 28.85), p(45.45, 28.22), p(46.08, 29.02),
                p(46.52, 29.92), p(47.18, 29.22), p(47.72, 28.95)
            ),
            aliases = listOf("одес", "одесс", "odesa", "измаил", "черноморск", "южное", "белгород-днестровский", "затока")
        ),
        OblastBoundary(
            id = "mykolaiv",
            nameRu = "Николаевская область",
            nameUk = "Миколаївська область",
            shortCode = "НИК",
            capitalName = "Николаев",
            center = p(47.48, 31.78),
            polygon = listOf(
                jKirOdeMyk, p(47.95, 31.82), jKirMykDni, jMykKheDni,
                p(47.08, 32.85), jMykKheSea, p(46.61, 31.52), jOdeMykSea,
                p(47.25, 30.88)
            ),
            aliases = listOf("николаев", "миколаїв", "mykolaiv", "очаков", "вознесенск", "первомайск", "южноукраинск")
        ),
        OblastBoundary(
            id = "kherson",
            nameRu = "Херсонская область",
            nameUk = "Херсонська область",
            shortCode = "ХРС",
            capitalName = "Херсон",
            center = p(46.68, 33.48),
            polygon = listOf(
                jMykKheDni, jDniKheZap, p(47.02, 34.62), jKheZapSea,
                p(46.12, 34.82), p(46.18, 33.68), p(46.06, 32.85), p(46.25, 31.95),
                jMykKheSea, p(47.08, 32.85)
            ),
            aliases = listOf("херсон", "kherson", "каховка", "геническ", "берислав", "скадовск")
        ),
        OblastBoundary(
            id = "zaporizhzhia",
            nameRu = "Запорожская область",
            nameUk = "Запорізька область",
            shortCode = "ЗПР",
            capitalName = "Запорожье",
            center = p(47.35, 35.65),
            polygon = listOf(
                jDniKheZap, p(47.78, 35.65), jDniZapDon, p(47.15, 36.85),
                p(46.76, 36.82), p(46.62, 36.12), jKheZapSea, p(47.02, 34.62)
            ),
            aliases = listOf("запорож", "запоріж", "zaporizhzhia", "мелитополь", "бердянск", "токмак", "энергодар")
        ),
        OblastBoundary(
            id = "crimea",
            nameRu = "АР Крым",
            nameUk = "АР Крим",
            shortCode = "КРМ",
            capitalName = "Симферополь",
            center = p(45.28, 34.25),
            polygon = listOf(
                p(46.14, 33.68), p(45.92, 34.55), p(45.36, 35.58), p(45.38, 36.52),
                p(45.02, 36.42), p(44.95, 35.38), p(44.62, 34.42), p(44.38, 33.76),
                p(44.62, 33.36), p(45.22, 33.25), p(45.38, 32.52), p(45.78, 33.12)
            ),
            aliases = listOf("крым", "крим", "crimea", "симферополь", "севастополь", "джанкой", "керчь", "феодосия", "саки")
        )
    )

    fun findOblastById(id: String): OblastBoundary? = oblasts.find { it.id == id }
}
