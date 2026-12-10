package com.example.data.geo

/**
 * High-resolution topological polygon boundaries for Ukraine's national border,
 * Black Sea / Sea of Azov basins, all 26 administrative regions (24 oblasts, AR Crimea, Kyiv City),
 * and the 5 major river systems.
 */
object OblastPolygonsData {

    private fun p(lat: Double, lon: Double) = LatLon(lat, lon)

    // Shared topological junction tripoints across oblasts
    private val jPolBlrVol = p(51.508, 23.615)
    private val jVolRivBlr = p(51.925, 25.055)
    private val jRivZhyBlr = p(51.622, 27.385)
    private val jZhyKyvBlr = p(51.452, 29.420)
    private val jKyvChnBlr = p(51.502, 30.562)
    private val jChnSumRu = p(52.102, 33.480)
    private val jSumKhaRu = p(50.452, 35.420)
    private val jKhaLuhRu = p(49.915, 38.040)

    private val jVolLvivPol = p(50.472, 24.090)
    private val jVolRivLviv = p(50.320, 25.085)
    private val jLvivTerRiv = p(50.105, 25.350)
    private val jRivTerKhm = p(50.080, 26.220)
    private val jRivKhmZhy = p(50.382, 27.250)

    private val jLvivZakPol = p(49.002, 22.562)
    private val jLvivIfrZak = p(48.780, 23.620)
    private val jLvivIfrTer = p(49.420, 24.750)
    private val jIfrTerChv = p(48.620, 25.460)
    private val jTerKhmChv = p(48.550, 26.420)
    private val jZakIfrRom = p(47.940, 24.550)
    private val jIfrChvRom = p(47.742, 24.920)

    private val jZhyVinKhm = p(49.550, 27.950)
    private val jKhmVinChv = p(48.470, 27.350)
    private val jZhyKyvVin = p(49.700, 29.550)
    private val jKyvChkVin = p(49.380, 29.920)
    private val jVinOdeMda = p(48.130, 28.480)
    private val jVinKirOde = p(48.100, 29.740)
    private val jVinChkKir = p(48.920, 29.850)

    private val jKyvChnPol = p(50.560, 31.780)
    private val jKyvChkPol = p(49.750, 31.480)
    private val jChnPolSum = p(50.620, 32.950)
    private val jChkPolKir = p(49.120, 32.880)
    private val jPolSumKha = p(50.140, 34.950)
    private val jPolKhaDni = p(49.180, 35.120)
    private val jPolKirDni = p(48.880, 33.680)

    private val jKirOdeMyk = p(47.980, 30.250)
    private val jKirMykDni = p(47.920, 32.950)
    private val jOdeMykSea = p(46.612, 31.180)
    private val jMykKheDni = p(47.420, 33.420)
    private val jMykKheSea = p(46.620, 31.880)

    private val jKhaDniDon = p(48.560, 36.780)
    private val jKhaLuhDon = p(49.060, 37.820)
    private val jDniZapDon = p(47.720, 36.680)
    private val jDniKheZap = p(47.550, 34.480)
    private val jKheZapSea = p(46.460, 35.120)

    /** High-resolution outer border of Ukraine including Perekop, Arabat Spit, Kerch, Budjak & Carpathians. */
    val nationalBorder: List<LatLon> = listOf(
        // Volyn - Belarus
        jPolBlrVol, p(51.62, 23.63), p(51.77, 23.69), p(51.89, 23.82), p(51.97, 24.16), p(51.96, 24.64),
        // Rivne - Belarus
        jVolRivBlr, p(51.95, 25.44), p(51.97, 26.02), p(51.93, 26.64), p(51.81, 27.06),
        // Zhytomyr - Belarus
        jRivZhyBlr, p(51.65, 27.84), p(51.63, 28.42), p(51.57, 28.98),
        // Kyiv - Belarus
        jZhyKyvBlr, p(51.49, 29.82), p(51.52, 30.25), jKyvChnBlr,
        // Chernihiv north salient
        p(51.76, 30.72), p(52.04, 30.98), p(52.24, 31.42), p(52.38, 32.12), p(52.37, 32.78), p(52.27, 33.24), jChnSumRu,
        // Sumy east border
        p(52.26, 33.76), p(52.18, 34.10), p(51.92, 34.36), p(51.65, 34.62), p(51.38, 34.95), p(51.12, 35.25), p(50.85, 35.42), jSumKhaRu,
        // Kharkiv north-east
        p(50.44, 35.92), p(50.38, 36.48), p(50.34, 37.05), p(50.18, 37.62), jKhaLuhRu,
        // Luhansk east salient
        p(49.98, 38.45), p(49.92, 39.02), p(49.68, 39.65), p(49.38, 40.15), p(49.12, 40.22),
        p(48.72, 40.02), p(48.32, 39.88), p(48.02, 39.62), p(47.82, 39.12),
        // Donetsk land & Azov coast (Novoazovsk -> Mariupol -> Berdiansk)
        p(47.52, 38.65), p(47.22, 38.28), p(47.09, 38.08), p(47.06, 37.62), p(47.02, 37.38),
        p(46.94, 37.14), p(46.84, 36.88),
        // Zaporizhzhia & Kherson Azov coast (Berdiansk -> Prymorsk -> Kyrylivka -> Henichesk)
        p(46.72, 36.78), p(46.67, 36.32), p(46.54, 35.72), p(46.36, 35.35), jKheZapSea,
        p(46.17, 34.82),
        // Arabat Spit -> Kerch Peninsula -> Crimean south coast -> Tarkhankut -> Perekop
        p(45.75, 35.15), p(45.30, 35.46), p(45.40, 35.85), p(45.42, 36.38), p(45.34, 36.64),
        p(45.14, 36.44), p(45.02, 35.98), p(44.96, 35.38), p(44.82, 34.96), p(44.62, 34.48),
        p(44.46, 34.16), p(44.39, 33.76), p(44.48, 33.48), p(44.61, 33.42), p(44.78, 33.52),
        p(45.08, 33.54), p(45.22, 33.24), p(45.34, 32.52), p(45.54, 32.72), p(45.76, 33.14),
        p(45.92, 33.55), p(46.14, 33.66),
        // Kherson Black Sea coast (Karkinit -> Dzharilgach -> Tendrivska -> Kinburn)
        p(46.09, 33.28), p(46.06, 32.85), p(46.16, 32.28), p(46.28, 31.92), p(46.52, 31.62),
        jMykKheSea, p(46.62, 31.52), jOdeMykSea,
        // Odesa Black Sea coast & Budjak (Chornomorsk -> Zatoka -> Danube delta -> Reni)
        p(46.46, 30.76), p(46.16, 30.52), p(45.92, 30.22), p(45.64, 29.74), p(45.42, 29.74),
        p(45.24, 29.42), p(45.34, 28.82), p(45.46, 28.22),
        // Moldova / Transnistria border
        p(45.78, 28.62), p(46.08, 29.02), p(46.35, 29.45), p(46.52, 29.92),
        p(46.88, 29.62), p(47.18, 29.22), p(47.48, 29.02), p(47.78, 28.88),
        jVinOdeMda, p(48.24, 28.18), p(48.42, 27.78), p(48.45, 27.35),
        // Chernivtsi - Romania
        p(48.22, 27.25), p(48.10, 26.62), p(47.92, 25.85), p(47.74, 25.15), jIfrChvRom,
        // Zakarpattia - Romania / Hungary / Slovakia
        jZakIfrRom, p(47.94, 24.18), p(47.96, 23.85), p(48.08, 23.35), p(48.15, 22.82),
        p(48.42, 22.15), p(48.62, 22.22), p(48.86, 22.38), jLvivZakPol,
        // Lviv & Volyn - Poland
        p(49.28, 22.72), p(49.62, 22.92), p(49.95, 23.22), p(50.25, 23.58),
        jVolLvivPol, p(50.72, 24.08), p(51.05, 23.86), p(51.28, 23.72)
    )

    /** Black Sea & Sea of Azov water polygon covering the southern maritime basin. */
    val seaBasinPolygon: List<LatLon> = listOf(
        p(44.0, 27.5), p(45.46, 28.22), p(45.34, 28.82), p(45.24, 29.42), p(45.42, 29.74),
        p(45.64, 29.74), p(45.92, 30.22), p(46.16, 30.52), p(46.46, 30.76), jOdeMykSea,
        p(46.62, 31.52), jMykKheSea, p(46.52, 31.62), p(46.28, 31.92), p(46.16, 32.28),
        p(46.06, 32.85), p(46.09, 33.28), p(46.14, 33.66), p(45.92, 33.55), p(45.76, 33.14),
        p(45.54, 32.72), p(45.34, 32.52), p(45.22, 33.24), p(45.08, 33.54), p(44.78, 33.52),
        p(44.61, 33.42), p(44.48, 33.48), p(44.39, 33.76), p(44.46, 34.16), p(44.62, 34.48),
        p(44.82, 34.96), p(44.96, 35.38), p(45.02, 35.98), p(45.14, 36.44), p(45.34, 36.64),
        p(45.42, 36.38), p(45.40, 35.85), p(45.30, 35.46), p(45.75, 35.15), p(46.17, 34.82),
        jKheZapSea, p(46.36, 35.35), p(46.54, 35.72), p(46.67, 36.32), p(46.72, 36.78),
        p(46.84, 36.88), p(46.94, 37.14), p(47.02, 37.38), p(47.06, 37.62), p(47.09, 38.08),
        p(47.22, 38.28), p(47.22, 39.20), p(46.50, 39.00), p(45.60, 38.20), p(45.15, 36.90),
        p(44.0, 38.5)
    )

    val dniproRiver = RiverPath(
        name = "Дніпро",
        points = listOf(
            p(51.50, 30.56), p(51.20, 30.52), p(50.90, 30.48), p(50.45, 30.53),
            p(50.12, 30.78), p(49.75, 31.48), p(49.44, 32.08), p(49.12, 32.88),
            p(48.88, 33.68), p(48.52, 34.62), p(48.46, 35.06), p(48.15, 35.15),
            p(47.82, 35.11), p(47.55, 34.48), p(47.18, 33.82), p(46.78, 33.35),
            p(46.63, 32.62), p(46.52, 32.28)
        )
    )

    val majorRivers: List<RiverPath> = listOf(
        dniproRiver,
        RiverPath(
            name = "Десна",
            points = listOf(
                p(52.10, 33.35), p(51.85, 33.05), p(51.62, 32.55),
                p(51.49, 31.30), p(51.18, 30.95), p(50.56, 30.56)
            )
        ),
        RiverPath(
            name = "Дністер",
            points = listOf(
                p(49.28, 22.95), p(49.45, 23.48), p(49.18, 24.45),
                p(48.72, 25.45), p(48.55, 26.55), p(48.44, 27.78),
                p(48.18, 28.45), p(46.42, 30.12), p(46.15, 30.45)
            )
        ),
        RiverPath(
            name = "Південний Буг",
            points = listOf(
                p(49.42, 27.00), p(49.23, 28.46), p(48.68, 29.25),
                p(48.05, 30.85), p(47.56, 31.32), p(46.97, 31.98), p(46.65, 31.85)
            )
        ),
        RiverPath(
            name = "Сіверський Донець",
            points = listOf(
                p(50.28, 36.92), p(49.84, 36.68), p(49.46, 36.85),
                p(49.18, 37.28), p(48.92, 38.48), p(48.62, 39.48)
            )
        )
    )

    val oblasts: List<OblastBoundary> = listOf(
        OblastBoundary(
            id = "volyn",
            nameRu = "Волынская область",
            nameUk = "Волинська область",
            shortCode = "ВЛН",
            capitalName = "Луцьк",
            center = p(51.08, 24.82),
            polygon = listOf(
                jPolBlrVol, p(51.62, 23.63), p(51.77, 23.69), p(51.89, 23.82), p(51.97, 24.16), p(51.96, 24.64),
                jVolRivBlr, p(51.52, 25.25), p(51.18, 25.45), p(50.75, 25.62), jVolRivLviv,
                p(50.42, 24.55), jVolLvivPol, p(50.72, 24.08), p(51.05, 23.86), p(51.28, 23.72)
            ),
            aliases = listOf("волын", "волин", "volyn", "луцк", "луцьк")
        ),
        OblastBoundary(
            id = "rivne",
            nameRu = "Ровненская область",
            nameUk = "Рівненська область",
            shortCode = "РВН",
            capitalName = "Рівне",
            center = p(51.05, 26.35),
            polygon = listOf(
                jVolRivBlr, p(51.95, 25.44), p(51.97, 26.02), p(51.93, 26.64), p(51.81, 27.06),
                jRivZhyBlr, p(51.28, 27.25), p(50.85, 27.12), jRivKhmZhy, p(50.25, 26.78),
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
                jRivZhyBlr, p(51.65, 27.84), p(51.63, 28.42), p(51.57, 28.98), jZhyKyvBlr,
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
            shortCode = "КИЇВ",
            capitalName = "Київ",
            center = p(50.22, 30.48),
            polygon = listOf(
                jZhyKyvBlr, p(51.49, 29.82), p(51.52, 30.25), jKyvChnBlr,
                p(51.18, 30.65), p(50.82, 31.12), jKyvChnPol, p(50.22, 32.02),
                jKyvChkPol, p(49.55, 31.12), p(49.30, 30.48), jKyvChkVin,
                jZhyKyvVin, p(50.15, 29.42), p(50.65, 29.55), p(51.10, 29.45)
            ),
            aliases = listOf("киевск", "київськ", "kyiv oblast")
        ),
        OblastBoundary(
            id = "kyiv_city",
            nameRu = "г. Киев",
            nameUk = "м. Київ",
            shortCode = "КВ",
            capitalName = "Київ",
            center = p(50.45, 30.52),
            polygon = listOf(
                p(50.59, 30.44), p(50.58, 30.62), p(50.48, 30.78), p(50.35, 30.72),
                p(50.29, 30.56), p(50.34, 30.36), p(50.45, 30.26), p(50.55, 30.32)
            ),
            aliases = listOf("киев", "київ", "киева", "києва", "kyiv", "kiev")
        ),
        OblastBoundary(
            id = "chernihiv",
            nameRu = "Черниговская область",
            nameUk = "Чернігівська область",
            shortCode = "ЧРН",
            capitalName = "Чернігів",
            center = p(51.35, 31.88),
            polygon = listOf(
                jKyvChnBlr, p(51.76, 30.72), p(52.04, 30.98), p(52.24, 31.42),
                p(52.38, 32.12), p(52.37, 32.78), p(52.27, 33.24), jChnSumRu,
                p(51.68, 33.08), p(51.15, 33.10), jChnPolSum, p(50.48, 32.42),
                jKyvChnPol, p(50.82, 31.12), p(51.18, 30.65)
            ),
            aliases = listOf("чернигов", "чернігів", "chernihiv")
        ),
        OblastBoundary(
            id = "sumy",
            nameRu = "Сумская область",
            nameUk = "Сумська область",
            shortCode = "СУМ",
            capitalName = "Суми",
            center = p(51.05, 34.18),
            polygon = listOf(
                jChnSumRu, p(52.26, 33.76), p(52.18, 34.10), p(51.92, 34.36),
                p(51.65, 34.62), p(51.38, 34.95), p(51.12, 35.25), p(50.85, 35.42),
                jSumKhaRu, jPolSumKha, p(50.28, 34.12), jChnPolSum,
                p(51.15, 33.10), p(51.68, 33.08)
            ),
            aliases = listOf("сумск", "сумськ", "сумы", "суми", "sumy")
        ),
        OblastBoundary(
            id = "lviv",
            nameRu = "Львовская область",
            nameUk = "Львівська область",
            shortCode = "ЛЬВ",
            capitalName = "Львів",
            center = p(49.72, 23.85),
            polygon = listOf(
                jVolLvivPol, p(50.42, 24.55), jVolRivLviv, jLvivTerRiv,
                p(49.72, 25.15), jLvivIfrTer, p(49.15, 24.22), jLvivIfrZak,
                jLvivZakPol, p(49.28, 22.72), p(49.62, 22.92), p(49.95, 23.22),
                p(50.25, 23.58)
            ),
            aliases = listOf("львов", "львів", "lviv")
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
                p(47.94, 24.18), p(47.96, 23.85), p(48.08, 23.35), p(48.15, 22.82),
                p(48.42, 22.15), p(48.62, 22.22), p(48.86, 22.38)
            ),
            aliases = listOf("закарпат", "zakarpattia")
        ),
        OblastBoundary(
            id = "ivano_frankivsk",
            nameRu = "Ивано-Франковская область",
            nameUk = "Івано-Франківська область",
            shortCode = "ІФ",
            capitalName = "Івано-Франківськ",
            center = p(48.72, 24.58),
            polygon = listOf(
                jLvivIfrZak, p(49.15, 24.22), jLvivIfrTer, p(49.18, 25.05),
                jIfrTerChv, p(48.28, 25.12), jIfrChvRom, jZakIfrRom,
                p(48.35, 24.25)
            ),
            aliases = listOf("ивано-франков", "івано-франків", "прикарпат")
        ),
        OblastBoundary(
            id = "ternopil",
            nameRu = "Тернопольская область",
            nameUk = "Тернопільська область",
            shortCode = "ТРН",
            capitalName = "Тернопіль",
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
            capitalName = "Хмельницький",
            center = p(49.48, 26.95),
            polygon = listOf(
                jRivTerKhm, p(50.25, 26.78), jRivKhmZhy, p(49.95, 27.62),
                jZhyVinKhm, p(49.05, 27.65), jKhmVinChv, p(48.48, 26.92),
                jTerKhmChv, p(49.05, 26.25), p(49.55, 26.25)
            ),
            aliases = listOf("хмельниц", "хмельниць")
        ),
        OblastBoundary(
            id = "chernivtsi",
            nameRu = "Черновицкая область",
            nameUk = "Чернівецька область",
            shortCode = "ЧРВ",
            capitalName = "Чернівці",
            center = p(48.26, 25.95),
            polygon = listOf(
                jIfrTerChv, jTerKhmChv, p(48.48, 26.92), jKhmVinChv,
                p(48.22, 27.25), p(48.10, 26.62), p(47.92, 25.85), p(47.74, 25.15),
                jIfrChvRom, p(48.28, 25.12)
            ),
            aliases = listOf("черновиц", "чернівець", "буковин")
        ),
        OblastBoundary(
            id = "vinnytsia",
            nameRu = "Винницкая область",
            nameUk = "Вінницька область",
            shortCode = "ВНЦ",
            capitalName = "Вінниця",
            center = p(48.92, 28.58),
            polygon = listOf(
                jZhyVinKhm, p(49.82, 28.75), jZhyKyvVin, jKyvChkVin,
                p(49.15, 29.92), jVinChkKir, p(48.48, 29.85), jVinKirOde,
                jVinOdeMda, p(48.24, 28.18), p(48.42, 27.78), jKhmVinChv, p(49.05, 27.65)
            ),
            aliases = listOf("винниц", "вінниц", "vinnytsia")
        ),
        OblastBoundary(
            id = "cherkasy",
            nameRu = "Черкасская область",
            nameUk = "Черкаська область",
            shortCode = "ЧРК",
            capitalName = "Черкаси",
            center = p(49.28, 31.35),
            polygon = listOf(
                jKyvChkVin, p(49.30, 30.48), p(49.55, 31.12), jKyvChkPol,
                p(49.75, 32.15), p(49.45, 32.65), jChkPolKir, p(48.98, 32.15),
                p(48.62, 31.12), p(48.72, 30.22), jVinChkKir, p(49.15, 29.92)
            ),
            aliases = listOf("черкас", "черкасс", "cherkasy")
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
            aliases = listOf("полтав", "poltava")
        ),
        OblastBoundary(
            id = "kharkiv",
            nameRu = "Харьковская область",
            nameUk = "Харківська область",
            shortCode = "ХРК",
            capitalName = "Харків",
            center = p(49.65, 36.45),
            polygon = listOf(
                jSumKhaRu, p(50.44, 35.92), p(50.38, 36.48), p(50.34, 37.05),
                p(50.18, 37.62), jKhaLuhRu, p(49.45, 37.98), jKhaLuhDon,
                jKhaDniDon, p(48.88, 36.02), jPolKhaDni, p(49.72, 35.15),
                jPolSumKha
            ),
            aliases = listOf("харьков", "харків", "kharkiv")
        ),
        OblastBoundary(
            id = "luhansk",
            nameRu = "Луганская область",
            nameUk = "Луганська область",
            shortCode = "ЛУГ",
            capitalName = "Луганськ",
            center = p(49.02, 38.95),
            polygon = listOf(
                jKhaLuhRu, p(49.98, 38.45), p(49.92, 39.02), p(49.68, 39.65),
                p(49.38, 40.15), p(49.12, 40.22), p(48.72, 40.02), p(48.32, 39.88),
                p(48.02, 39.62), p(47.82, 39.12), p(48.32, 38.52), jKhaLuhDon,
                p(49.45, 37.98)
            ),
            aliases = listOf("луган", "luhansk")
        ),
        OblastBoundary(
            id = "donetsk",
            nameRu = "Донецкая область",
            nameUk = "Донецька область",
            shortCode = "ДОН",
            capitalName = "Донецьк",
            center = p(48.02, 37.58),
            polygon = listOf(
                jKhaLuhDon, p(48.32, 38.52), p(47.82, 39.12), p(47.52, 38.65),
                p(47.22, 38.28), p(47.09, 38.08), p(47.06, 37.62), p(47.02, 37.38),
                p(46.94, 37.14), p(46.84, 36.88), p(47.15, 36.85), jDniZapDon,
                p(48.12, 36.75), jKhaDniDon
            ),
            aliases = listOf("донецк", "донецьк", "donetsk")
        ),
        OblastBoundary(
            id = "dnipro",
            nameRu = "Днепропетровская область",
            nameUk = "Дніпропетровська область",
            shortCode = "ДНП",
            capitalName = "Дніпро",
            center = p(48.42, 34.85),
            polygon = listOf(
                jPolKirDni, jPolKhaDni, p(48.88, 36.02), jKhaDniDon,
                p(48.12, 36.75), jDniZapDon, p(47.78, 35.65), jDniKheZap,
                jMykKheDni, jKirMykDni, p(48.35, 33.42)
            ),
            aliases = listOf("днепропетров", "дніпропетров", "днепр", "дніпр")
        ),
        OblastBoundary(
            id = "kirovohrad",
            nameRu = "Кировоградская область",
            nameUk = "Кіровоградська область",
            shortCode = "КРП",
            capitalName = "Кропивницький",
            center = p(48.52, 31.85),
            polygon = listOf(
                jVinChkKir, p(48.72, 30.22), p(48.62, 31.12), p(48.98, 32.15),
                jChkPolKir, jPolKirDni, p(48.35, 33.42), jKirMykDni,
                p(47.95, 31.82), jKirOdeMyk, jVinKirOde, p(48.48, 29.85)
            ),
            aliases = listOf("кировоград", "кіровоград", "кропивниц")
        ),
        OblastBoundary(
            id = "odesa",
            nameRu = "Одесская область",
            nameUk = "Одеська область",
            shortCode = "ОДС",
            capitalName = "Одеса",
            center = p(46.85, 29.95),
            polygon = listOf(
                jVinOdeMda, jVinKirOde, jKirOdeMyk, p(47.25, 30.88),
                jOdeMykSea, p(46.46, 30.76), p(46.16, 30.52), p(45.92, 30.22),
                p(45.64, 29.74), p(45.42, 29.74), p(45.24, 29.42), p(45.34, 28.82),
                p(45.46, 28.22), p(45.78, 28.62), p(46.08, 29.02), p(46.35, 29.45),
                p(46.52, 29.92), p(46.88, 29.62), p(47.18, 29.22), p(47.48, 29.02),
                p(47.78, 28.88)
            ),
            aliases = listOf("одес", "одесс", "odesa")
        ),
        OblastBoundary(
            id = "mykolaiv",
            nameRu = "Николаевская область",
            nameUk = "Миколаївська область",
            shortCode = "МИК",
            capitalName = "Миколаїв",
            center = p(47.48, 31.78),
            polygon = listOf(
                jKirOdeMyk, p(47.95, 31.82), jKirMykDni, jMykKheDni,
                p(47.08, 32.85), jMykKheSea, p(46.62, 31.52), jOdeMykSea,
                p(47.25, 30.88)
            ),
            aliases = listOf("николаев", "миколаїв", "mykolaiv")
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
                p(46.17, 34.82), p(45.95, 34.48), p(46.14, 33.66), p(46.09, 33.28),
                p(46.06, 32.85), p(46.16, 32.28), p(46.28, 31.92), p(46.52, 31.62),
                jMykKheSea, p(47.08, 32.85)
            ),
            aliases = listOf("херсон", "kherson")
        ),
        OblastBoundary(
            id = "zaporizhzhia",
            nameRu = "Запорожская область",
            nameUk = "Запорізька область",
            shortCode = "ЗПР",
            capitalName = "Запоріжжя",
            center = p(47.35, 35.65),
            polygon = listOf(
                jDniKheZap, p(47.78, 35.65), jDniZapDon, p(47.15, 36.85),
                p(46.84, 36.88), p(46.72, 36.78), p(46.67, 36.32), p(46.54, 35.72),
                p(46.36, 35.35), jKheZapSea, p(47.02, 34.62)
            ),
            aliases = listOf("запорож", "запоріж", "zaporizhzhia")
        ),
        OblastBoundary(
            id = "crimea",
            nameRu = "АР Крым",
            nameUk = "АР Крим",
            shortCode = "КРМ",
            capitalName = "Сімферополь",
            center = p(45.28, 34.25),
            polygon = listOf(
                p(46.14, 33.66), p(45.95, 34.48), p(46.17, 34.82),
                p(45.75, 35.15), p(45.30, 35.46), p(45.40, 35.85), p(45.42, 36.38), p(45.34, 36.64),
                p(45.14, 36.44), p(45.02, 35.98), p(44.96, 35.38), p(44.82, 34.96), p(44.62, 34.48),
                p(44.46, 34.16), p(44.39, 33.76), p(44.48, 33.48), p(44.61, 33.42), p(44.78, 33.52),
                p(45.08, 33.54), p(45.22, 33.24), p(45.34, 32.52), p(45.54, 32.72), p(45.76, 33.14),
                p(45.92, 33.55)
            ),
            aliases = listOf("крым", "крим", "crimea", "севастопол")
        )
    )

    fun findOblastById(id: String): OblastBoundary? = oblasts.find { it.id == id }
}
