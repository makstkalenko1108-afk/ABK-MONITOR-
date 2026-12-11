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

    /** High-resolution outer border of Ukraine including Perekop, Arabat Spit, Kerch, Budjak, Kinburn, Carpathians & Northern salient. */
    val nationalBorder: List<LatLon> = listOf(
        // Volyn - Belarus (Bug river bend -> Shatsk lakes -> Ratne north -> Pripyat marshes)
        jPolBlrVol, p(51.55, 23.62), p(51.63, 23.63), p(51.72, 23.66), p(51.80, 23.72),
        p(51.87, 23.81), p(51.93, 23.96), p(51.97, 24.16), p(51.98, 24.38), p(51.97, 24.58),
        p(51.95, 24.78), p(51.94, 24.94),
        // Rivne - Belarus (Stokhid / Horyn Polissia)
        jVolRivBlr, p(51.94, 25.24), p(51.96, 25.52), p(51.97, 25.82), p(51.96, 26.15),
        p(51.94, 26.42), p(51.91, 26.68), p(51.85, 26.92), p(51.77, 27.14), p(51.69, 27.28),
        // Zhytomyr - Belarus (Olevsk -> Ovruch north)
        jRivZhyBlr, p(51.64, 27.58), p(51.65, 27.88), p(51.65, 28.18), p(51.63, 28.46),
        p(51.60, 28.76), p(51.56, 29.04), p(51.50, 29.26),
        // Kyiv - Belarus (Prypiat / Chornobyl salient)
        jZhyKyvBlr, p(51.47, 29.58), p(51.51, 29.84), p(51.55, 30.08), p(51.54, 30.28),
        p(51.51, 30.44), jKyvChnBlr,
        // Chernihiv north salient (Dnipro -> Slavutych -> Horodnia -> Semenivka -> Hremiach)
        p(51.62, 30.63), p(51.76, 30.71), p(51.90, 30.82), p(52.04, 30.96), p(52.16, 31.14),
        p(52.24, 31.38), p(52.31, 31.66), p(52.36, 31.96), p(52.38, 32.26), p(52.37, 32.58),
        p(52.34, 32.90), p(52.27, 33.18), p(52.19, 33.36), jChnSumRu,
        // Sumy east border (Seredyna-Buda -> Hlukhiv -> Bilopillia -> Yunakivka -> Velyka Pysarivka)
        p(52.24, 33.62), p(52.26, 33.86), p(52.19, 34.06), p(52.06, 34.22), p(51.90, 34.34),
        p(51.74, 34.48), p(51.58, 34.66), p(51.42, 34.88), p(51.26, 35.08), p(51.10, 35.24),
        p(50.92, 35.38), p(50.74, 35.43), p(50.58, 35.43), jSumKhaRu,
        // Kharkiv north-east (Kozacha Lopan -> Vovchansk -> Velykyi Burluk -> Dvorichna)
        p(50.45, 35.66), p(50.44, 35.94), p(50.41, 36.22), p(50.38, 36.52), p(50.35, 36.84),
        p(50.31, 37.14), p(50.22, 37.44), p(50.10, 37.70), p(49.99, 37.90), jKhaLuhRu,
        // Luhansk east salient (Troitske -> Bilokurakyne -> Milove -> Krasnodon -> Dovzhansk)
        p(49.96, 38.28), p(49.98, 38.56), p(49.95, 38.84), p(49.88, 39.16), p(49.76, 39.50),
        p(49.60, 39.84), p(49.42, 40.10), p(49.26, 40.22), p(49.08, 40.20), p(48.90, 40.09),
        p(48.72, 39.99), p(48.50, 39.95), p(48.30, 39.86), p(48.10, 39.70), p(47.92, 39.42),
        p(47.82, 39.14),
        // Donetsk land & Azov coast (Amvrosiivka -> Novoazovsk -> Mariupol -> Bilosarai Spit)
        p(47.66, 38.88), p(47.50, 38.62), p(47.34, 38.42), p(47.18, 38.24), p(47.10, 38.08),
        p(47.07, 37.84), p(47.08, 37.62), p(47.02, 37.42), p(46.91, 37.26), p(46.94, 37.10),
        p(46.84, 36.88),
        // Zaporizhzhia & Kherson Azov coast (Berdiansk Spit -> Prymorsk -> Kyrylivka -> Fedotova -> Henichesk)
        p(46.70, 36.78), p(46.75, 36.56), p(46.68, 36.32), p(46.60, 35.98), p(46.52, 35.64),
        p(46.36, 35.36), p(46.42, 35.22), jKheZapSea, p(46.28, 34.96), p(46.17, 34.82),
        // Arabat Spit -> Kerch Peninsula -> Crimean South Coast -> Sevastopol -> Tarkhankut -> Perekop
        p(45.95, 34.98), p(45.72, 35.14), p(45.48, 35.32), p(45.30, 35.46), p(45.36, 35.68),
        p(45.42, 35.94), p(45.44, 36.22), p(45.41, 36.44), p(45.34, 36.64), p(45.22, 36.56),
        p(45.12, 36.38), p(45.05, 36.12), p(45.02, 35.84), p(44.96, 35.56), p(44.95, 35.34),
        p(44.84, 35.06), p(44.74, 34.76), p(44.62, 34.46), p(44.49, 34.22), p(44.41, 33.96),
        p(44.39, 33.76), p(44.48, 33.54), p(44.58, 33.42), p(44.64, 33.48), p(44.82, 33.54),
        p(45.02, 33.55), p(45.16, 33.42), p(45.22, 33.18), p(45.28, 32.84), p(45.34, 32.52),
        p(45.46, 32.56), p(45.56, 32.78), p(45.66, 32.98), p(45.76, 33.18), p(45.88, 33.42),
        p(45.96, 33.62), p(46.12, 33.66),
        // Kherson Black Sea coast (Karkinit -> Dzharilgach -> Tendrivska Spit -> Kinburn)
        p(46.08, 33.42), p(46.06, 33.10), p(46.06, 32.78), p(46.12, 32.48), p(46.18, 32.16),
        p(46.28, 31.88), p(46.42, 31.66), p(46.54, 31.56), jMykKheSea,
        p(46.63, 31.66), p(46.62, 31.42), jOdeMykSea,
        // Odesa Black Sea coast & Budjak (Pivdenne -> Odesa -> Chornomorsk -> Zatoka -> Prymorske -> Vylkove -> Reni)
        p(46.56, 30.98), p(46.48, 30.78), p(46.34, 30.70), p(46.16, 30.52), p(46.02, 30.36),
        p(45.88, 30.16), p(45.72, 29.92), p(45.58, 29.74), p(45.42, 29.72), p(45.28, 29.56),
        p(45.26, 29.22), p(45.34, 28.86), p(45.40, 28.54), p(45.46, 28.22),
        // Moldova / Transnistria border (Bolhrad -> Tarutyne -> Kuchurhan -> Rozdilna -> Podilsk -> Mohyliv)
        p(45.64, 28.44), p(45.82, 28.68), p(46.02, 28.94), p(46.22, 29.18), p(46.38, 29.52),
        p(46.48, 29.88), p(46.66, 29.96), p(46.84, 29.74), p(47.06, 29.42), p(47.28, 29.16),
        p(47.52, 28.98), p(47.78, 28.88), p(47.98, 28.70), jVinOdeMda,
        p(48.22, 28.26), p(48.36, 27.98), p(48.45, 27.72), p(48.46, 27.36),
        // Chernivtsi - Romania (Khotyn -> Hertsa -> Siret -> Putyla)
        p(48.24, 27.18), p(48.14, 26.76), p(48.06, 26.32), p(47.96, 25.92), p(47.84, 25.52),
        p(47.74, 25.15), jIfrChvRom,
        // Zakarpattia - Romania / Hungary / Slovakia (Rakhiv -> Solotvyno -> Berehove -> Chop -> Uzhhorod)
        jZakIfrRom, p(47.92, 24.34), p(47.95, 24.06), p(47.98, 23.78), p(48.06, 23.44),
        p(48.10, 23.12), p(48.14, 22.82), p(48.26, 22.46), p(48.42, 22.15), p(48.58, 22.18),
        p(48.74, 22.28), p(48.88, 22.40), jLvivZakPol,
        // Lviv & Volyn - Poland (Turka -> Sambir -> Mostyska -> Rava-Ruska -> Sheptytskyi -> Volodymyr -> Shatsk)
        p(49.16, 22.64), p(49.36, 22.76), p(49.58, 22.90), p(49.78, 23.06), p(49.98, 23.24),
        p(50.16, 23.46), p(50.32, 23.76), jVolLvivPol,
        p(50.62, 24.10), p(50.82, 24.04), p(51.02, 23.88), p(51.22, 23.76), p(51.38, 23.66)
    )

    /** International boundary rays radiating outward from Ukraine's border tripoints for geopolitical clarity. */
    val neighborBorderLines: List<List<LatLon>> = listOf(
        // Poland - Belarus (from Bug river tripoint north-west)
        listOf(jPolBlrVol, p(52.08, 23.12), p(52.75, 23.65)),
        // Poland - Slovakia (from Uzhhorod/Lviv tripoint west)
        listOf(jLvivZakPol, p(49.18, 22.05), p(49.40, 21.15)),
        // Slovakia - Hungary (west from Chop)
        listOf(p(48.42, 22.15), p(48.40, 21.35)),
        // Hungary - Romania (south from Zakarpattia)
        listOf(p(47.98, 23.78), p(47.55, 22.90)),
        // Moldova - Romania (Prut river south from Chernivtsi tripoint to Reni/Danube)
        listOf(p(48.24, 27.18), p(47.65, 27.25), p(46.85, 28.05), p(45.46, 28.22)),
        // Belarus - Russia (north-east from Hremiach tripoint)
        listOf(jChnSumRu, p(52.55, 33.15), p(53.05, 32.85))
    )

    /** Black Sea & Sea of Azov water polygon covering the southern maritime basin. */
    val seaBasinPolygon: List<LatLon> = listOf(
        p(44.0, 27.5), p(45.46, 28.22), p(45.40, 28.54), p(45.34, 28.86), p(45.26, 29.22),
        p(45.28, 29.56), p(45.42, 29.72), p(45.58, 29.74), p(45.72, 29.92), p(45.88, 30.16),
        p(46.02, 30.36), p(46.16, 30.52), p(46.34, 30.70), p(46.48, 30.78), p(46.56, 30.98),
        jOdeMykSea, p(46.62, 31.42), p(46.63, 31.66), jMykKheSea, p(46.54, 31.56),
        p(46.42, 31.66), p(46.28, 31.88), p(46.18, 32.16), p(46.12, 32.48), p(46.06, 32.78),
        p(46.06, 33.10), p(46.08, 33.42), p(46.12, 33.66), p(45.96, 33.62), p(45.88, 33.42),
        p(45.76, 33.18), p(45.66, 32.98), p(45.56, 32.78), p(45.46, 32.56), p(45.34, 32.52),
        p(45.28, 32.84), p(45.22, 33.18), p(45.16, 33.42), p(45.02, 33.55), p(44.82, 33.54),
        p(44.64, 33.48), p(44.58, 33.42), p(44.48, 33.54), p(44.39, 33.76), p(44.41, 33.96),
        p(44.49, 34.22), p(44.62, 34.46), p(44.74, 34.76), p(44.84, 35.06), p(44.95, 35.34),
        p(44.96, 35.56), p(45.02, 35.84), p(45.05, 36.12), p(45.12, 36.38), p(45.22, 36.56),
        p(45.34, 36.64), p(45.41, 36.44), p(45.44, 36.22), p(45.42, 35.94), p(45.36, 35.68),
        p(45.30, 35.46), p(45.48, 35.32), p(45.72, 35.14), p(45.95, 34.98), p(46.17, 34.82),
        p(46.28, 34.96), jKheZapSea, p(46.42, 35.22), p(46.36, 35.36), p(46.52, 35.64),
        p(46.60, 35.98), p(46.68, 36.32), p(46.75, 36.56), p(46.72, 36.78), p(46.84, 36.88),
        p(46.94, 37.12), p(46.92, 37.28), p(47.02, 37.42), p(47.08, 37.62), p(47.07, 37.84),
        p(47.10, 38.08), p(47.18, 38.24), p(47.22, 39.20), p(46.50, 39.00), p(45.60, 38.20),
        p(45.15, 36.90), p(44.0, 38.5)
    )

    val dniproRiver = RiverPath(
        name = "Дніпро",
        points = listOf(
            p(51.50, 30.56), p(51.24, 30.52), p(50.96, 30.48), p(50.62, 30.50),
            p(50.45, 30.53), p(50.28, 30.65), p(50.10, 30.80), p(49.88, 31.18),
            p(49.72, 31.48), p(49.55, 31.82), p(49.42, 32.10), p(49.24, 32.56),
            p(49.08, 33.12), p(48.94, 33.54), p(48.72, 34.08), p(48.54, 34.58),
            p(48.46, 35.06), p(48.24, 35.14), p(47.96, 35.14), p(47.76, 35.06),
            p(47.55, 34.48), p(47.34, 34.08), p(47.08, 33.68), p(46.78, 33.35),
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
                jPolBlrVol, p(51.55, 23.62), p(51.63, 23.63), p(51.72, 23.66), p(51.80, 23.72),
                p(51.87, 23.81), p(51.93, 23.96), p(51.97, 24.16), p(51.98, 24.38), p(51.97, 24.58),
                p(51.95, 24.78), p(51.94, 24.94),
                jVolRivBlr, p(51.62, 25.22), p(51.34, 25.38), p(51.02, 25.50), p(50.75, 25.62), jVolRivLviv,
                p(50.42, 24.55), jVolLvivPol, p(50.62, 24.10), p(50.82, 24.04), p(51.02, 23.88),
                p(51.22, 23.76), p(51.38, 23.66)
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
                jVolRivBlr, p(51.94, 25.24), p(51.96, 25.52), p(51.97, 25.82), p(51.96, 26.15),
                p(51.94, 26.42), p(51.91, 26.68), p(51.85, 26.92), p(51.77, 27.14), p(51.69, 27.28),
                jRivZhyBlr, p(51.28, 27.25), p(50.85, 27.12), jRivKhmZhy, p(50.25, 26.78),
                jRivTerKhm, p(50.14, 25.72), jLvivTerRiv, jVolRivLviv,
                p(50.75, 25.62), p(51.02, 25.50), p(51.34, 25.38), p(51.62, 25.22)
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
                jRivZhyBlr, p(51.64, 27.58), p(51.65, 27.88), p(51.65, 28.18), p(51.63, 28.46),
                p(51.60, 28.76), p(51.56, 29.04), p(51.50, 29.26), jZhyKyvBlr,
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
                jZhyKyvBlr, p(51.47, 29.58), p(51.51, 29.84), p(51.55, 30.08), p(51.54, 30.28),
                p(51.51, 30.44), jKyvChnBlr,
                p(51.18, 30.65), p(50.82, 31.12), jKyvChnPol, p(50.22, 32.02),
                jKyvChkPol, p(49.55, 31.12), p(49.30, 30.48), jKyvChkVin,
                jZhyKyvVin, p(50.15, 29.42), p(50.65, 29.55), p(51.10, 29.45)
            ),
            aliases = listOf("киевск", "київськ", "kyiv oblast", "київщина", "киевщина")
        ),
        OblastBoundary(
            id = "kyiv_city",
            nameRu = "г. Киев",
            nameUk = "м. Київ",
            shortCode = "КВ",
            capitalName = "Київ",
            center = p(50.450, 30.523),
            polygon = listOf(
                p(50.592, 30.445), p(50.590, 30.515), p(50.578, 30.605), p(50.562, 30.688),
                p(50.532, 30.755), p(50.482, 30.820), p(50.425, 30.818), p(50.372, 30.775),
                p(50.318, 30.700), p(50.265, 30.635), p(50.215, 30.565), p(50.265, 30.470),
                p(50.325, 30.395), p(50.375, 30.318), p(50.435, 30.242), p(50.495, 30.248),
                p(50.555, 30.295), p(50.582, 30.372)
            ),
            aliases = listOf("м. київ", "г. киев", "киев", "київ", "киева", "києва", "киеву", "києву", "киеве", "києві", "kyiv", "kiev")
        ),
        OblastBoundary(
            id = "chernihiv",
            nameRu = "Черниговская область",
            nameUk = "Чернігівська область",
            shortCode = "ЧРН",
            capitalName = "Чернігів",
            center = p(51.35, 31.88),
            polygon = listOf(
                jKyvChnBlr, p(51.62, 30.63), p(51.76, 30.71), p(51.90, 30.82), p(52.04, 30.96),
                p(52.16, 31.14), p(52.24, 31.38), p(52.31, 31.66), p(52.36, 31.96), p(52.38, 32.26),
                p(52.37, 32.58), p(52.34, 32.90), p(52.27, 33.18), p(52.19, 33.36), jChnSumRu,
                p(51.68, 33.08), p(51.15, 33.10), jChnPolSum, p(50.48, 32.42),
                jKyvChnPol, p(50.82, 31.12), p(51.18, 30.65)
            ),
            aliases = listOf("чернигов", "чернігів", "chernihiv", "чернігівщин")
        ),
        OblastBoundary(
            id = "sumy",
            nameRu = "Сумская область",
            nameUk = "Сумська область",
            shortCode = "СУМ",
            capitalName = "Суми",
            center = p(51.05, 34.18),
            polygon = listOf(
                jChnSumRu, p(52.24, 33.62), p(52.26, 33.86), p(52.19, 34.06), p(52.06, 34.22),
                p(51.90, 34.34), p(51.74, 34.48), p(51.58, 34.66), p(51.42, 34.88), p(51.26, 35.08),
                p(51.10, 35.24), p(50.92, 35.38), p(50.74, 35.43), p(50.58, 35.43),
                jSumKhaRu, jPolSumKha, p(50.28, 34.12), jChnPolSum,
                p(51.15, 33.10), p(51.68, 33.08)
            ),
            aliases = listOf("сумск", "сумськ", "сумы", "суми", "sumy", "сумщин")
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
                jLvivZakPol, p(49.16, 22.64), p(49.36, 22.76), p(49.58, 22.90),
                p(49.78, 23.06), p(49.98, 23.24), p(50.16, 23.46), p(50.32, 23.76)
            ),
            aliases = listOf("львов", "львів", "lviv", "львівщин")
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
                p(47.92, 24.34), p(47.95, 24.06), p(47.98, 23.78), p(48.06, 23.44),
                p(48.10, 23.12), p(48.14, 22.82), p(48.26, 22.46), p(48.42, 22.15),
                p(48.58, 22.18), p(48.74, 22.28), p(48.88, 22.40)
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
                p(48.24, 27.18), p(48.14, 26.76), p(48.06, 26.32), p(47.96, 25.92),
                p(47.84, 25.52), p(47.74, 25.15), jIfrChvRom, p(48.28, 25.12)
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
                jVinOdeMda, p(48.22, 28.26), p(48.36, 27.98), p(48.45, 27.72),
                jKhmVinChv, p(49.05, 27.65)
            ),
            aliases = listOf("винниц", "вінниц", "vinnytsia", "вінниччин", "вінніч", "вінич")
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
            aliases = listOf("черкас", "черкасс", "cherkasy", "черкащин")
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
            aliases = listOf("полтав", "poltava", "полтавщин")
        ),
        OblastBoundary(
            id = "kharkiv",
            nameRu = "Харьковская область",
            nameUk = "Харківська область",
            shortCode = "ХРК",
            capitalName = "Харків",
            center = p(49.65, 36.45),
            polygon = listOf(
                jSumKhaRu, p(50.45, 35.66), p(50.44, 35.94), p(50.41, 36.22),
                p(50.38, 36.52), p(50.35, 36.84), p(50.31, 37.14), p(50.22, 37.44),
                p(50.10, 37.70), p(49.99, 37.90), jKhaLuhRu, p(49.45, 37.98), jKhaLuhDon,
                jKhaDniDon, p(48.88, 36.02), jPolKhaDni, p(49.72, 35.15),
                jPolSumKha
            ),
            aliases = listOf("харьков", "харків", "kharkiv", "харківщин")
        ),
        OblastBoundary(
            id = "luhansk",
            nameRu = "Луганская область",
            nameUk = "Луганська область",
            shortCode = "ЛУГ",
            capitalName = "Луганськ",
            center = p(49.02, 38.95),
            polygon = listOf(
                jKhaLuhRu, p(49.96, 38.28), p(49.98, 38.56), p(49.95, 38.84), p(49.88, 39.16),
                p(49.76, 39.50), p(49.60, 39.84), p(49.42, 40.10), p(49.26, 40.22), p(49.08, 40.20),
                p(48.90, 40.09), p(48.72, 39.99), p(48.50, 39.95), p(48.30, 39.86), p(48.10, 39.70),
                p(47.92, 39.42), p(47.82, 39.14), p(48.32, 38.52), jKhaLuhDon,
                p(49.45, 37.98)
            ),
            aliases = listOf("луган", "luhansk", "луганщин")
        ),
        OblastBoundary(
            id = "donetsk",
            nameRu = "Донецкая область",
            nameUk = "Донецька область",
            shortCode = "ДОН",
            capitalName = "Донецьк",
            center = p(48.02, 37.58),
            polygon = listOf(
                jKhaLuhDon, p(48.32, 38.52), p(47.82, 39.14), p(47.66, 38.88), p(47.50, 38.62),
                p(47.34, 38.42), p(47.18, 38.24), p(47.10, 38.08), p(47.07, 37.84), p(47.08, 37.62),
                p(47.02, 37.42), p(46.91, 37.26), p(46.94, 37.10), p(46.84, 36.88),
                p(47.15, 36.85), jDniZapDon, p(48.12, 36.75), jKhaDniDon
            ),
            aliases = listOf("донецк", "донецьк", "donetsk", "донеччин")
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
            aliases = listOf("днепропетров", "дніпропетров", "днепр", "дніпр", "дніпропетровщин")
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
            aliases = listOf("кировоград", "кіровоград", "кропивниц", "кіровоградщин")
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
                jOdeMykSea, p(46.56, 30.98), p(46.48, 30.78), p(46.34, 30.70),
                p(46.16, 30.52), p(46.02, 30.36), p(45.88, 30.16), p(45.72, 29.92),
                p(45.58, 29.74), p(45.42, 29.72), p(45.28, 29.56), p(45.26, 29.22),
                p(45.34, 28.86), p(45.40, 28.54), p(45.46, 28.22), p(45.64, 28.44),
                p(45.82, 28.68), p(46.02, 28.94), p(46.22, 29.18), p(46.38, 29.52),
                p(46.48, 29.88), p(46.66, 29.96), p(46.84, 29.74), p(47.06, 29.42),
                p(47.28, 29.16), p(47.52, 28.98), p(47.78, 28.88), p(47.98, 28.70)
            ),
            aliases = listOf("одес", "одесс", "odesa", "одещин")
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
                p(47.08, 32.85), jMykKheSea, p(46.63, 31.66), p(46.62, 31.42),
                jOdeMykSea, p(47.25, 30.88)
            ),
            aliases = listOf("николаев", "миколаїв", "mykolaiv", "миколаївщин")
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
                p(46.28, 34.96), p(46.17, 34.82), p(45.95, 34.48), p(46.12, 33.66),
                p(46.08, 33.42), p(46.06, 33.10), p(46.06, 32.78), p(46.12, 32.48),
                p(46.18, 32.16), p(46.28, 31.88), p(46.42, 31.66), p(46.54, 31.56),
                jMykKheSea, p(47.08, 32.85)
            ),
            aliases = listOf("херсон", "kherson", "херсонщин")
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
                p(46.84, 36.88), p(46.70, 36.78), p(46.75, 36.56), p(46.68, 36.32),
                p(46.60, 35.98), p(46.52, 35.64), p(46.36, 35.36), p(46.42, 35.22),
                jKheZapSea, p(47.02, 34.62)
            ),
            aliases = listOf("запорож", "запоріж", "zaporizhzhia", "запорізь")
        ),
        OblastBoundary(
            id = "crimea",
            nameRu = "АР Крым",
            nameUk = "АР Крим",
            shortCode = "КРМ",
            capitalName = "Сімферополь",
            center = p(45.28, 34.25),
            polygon = listOf(
                p(46.12, 33.66), p(45.95, 34.48), p(46.17, 34.82), p(45.95, 34.98),
                p(45.72, 35.14), p(45.48, 35.32), p(45.30, 35.46), p(45.36, 35.68),
                p(45.42, 35.94), p(45.44, 36.22), p(45.41, 36.44), p(45.34, 36.64),
                p(45.22, 36.56), p(45.12, 36.38), p(45.05, 36.12), p(45.02, 35.84),
                p(44.96, 35.56), p(44.95, 35.34), p(44.84, 35.06), p(44.74, 34.76),
                p(44.62, 34.46), p(44.49, 34.22), p(44.41, 33.96), p(44.39, 33.76),
                p(44.48, 33.54), p(44.58, 33.42), p(44.64, 33.48), p(44.82, 33.54),
                p(45.02, 33.55), p(45.16, 33.42), p(45.22, 33.18), p(45.28, 32.84),
                p(45.34, 32.52), p(45.46, 32.56), p(45.56, 32.78), p(45.66, 32.98),
                p(45.76, 33.18), p(45.88, 33.42), p(45.96, 33.62)
            ),
            aliases = listOf("крым", "крим", "crimea", "севастопол")
        )
    )

    fun findOblastById(id: String): OblastBoundary? = oblasts.find { it.id == id }
}
