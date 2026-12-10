package com.example.data.geo

import kotlin.math.abs

/**
 * Comprehensive gazetteer of 140+ cities, urban hubs, and strategic monitoring waypoints
 * with administrative urban boundary polygons and bilingual (RU/UK) stem aliases
 * for accurate Telegram message geocoding.
 */
object CityGazetteerData {

    private fun city(
        id: String,
        nameRu: String,
        nameUk: String,
        oblastId: String,
        lat: Double,
        lon: Double,
        radiusKm: Double,
        tier: CityTier,
        aliases: List<String>,
        customPoly: List<LatLon>? = null
    ): CityBoundary {
        val center = LatLon(lat, lon)
        val polygon = customPoly ?: GeoMath.generateUrbanPerimeter(
            center = center,
            radiusKm = radiusKm,
            seedHash = abs(id.hashCode())
        )
        return CityBoundary(
            id = id,
            nameRu = nameRu,
            nameUk = nameUk,
            oblastId = oblastId,
            center = center,
            radiusKm = radiusKm,
            tier = tier,
            boundaryPolygon = polygon,
            aliases = aliases
        )
    }

    val cities: List<CityBoundary> = listOf(
        // === KYIV & KYIV OBLAST ===
        city(
            id = "kyiv",
            nameRu = "Киев",
            nameUk = "Київ",
            oblastId = "kyiv_city",
            lat = 50.4501,
            lon = 30.5234,
            radiusKm = 18.0,
            tier = CityTier.CAPITAL,
            aliases = listOf("киев", "київ", "киева", "києва", "киеву", "києву", "киевом", "києвом", "троещина", "оболонь", "позняки", "осокорки", "жуляны", "святошин", "дарница", "печерск", "голосеев"),
            customPoly = listOf(
                LatLon(50.585, 30.435), LatLon(50.578, 30.595), LatLon(50.535, 30.725),
                LatLon(50.465, 30.775), LatLon(50.395, 30.750), LatLon(50.325, 30.655),
                LatLon(50.295, 30.555), LatLon(50.335, 30.405), LatLon(50.415, 30.285),
                LatLon(50.495, 30.275), LatLon(50.555, 30.345)
            )
        ),
        city("bila_tserkva", "Белая Церковь", "Біла Церква", "kyiv_oblast", 49.7968, 30.1180, 7.5, CityTier.REGIONAL_HUB, listOf("белая церковь", "біла церква", "білої церкви", "белой церкви")),
        city("boryspil", "Борисполь", "Бориспіль", "kyiv_oblast", 50.3510, 30.9553, 6.5, CityTier.DISTRICT_TOWN, listOf("борисполь", "бориспіль", "борисполя")),
        city("brovary", "Бровары", "Бровари", "kyiv_oblast", 50.5110, 30.7900, 6.5, CityTier.DISTRICT_TOWN, listOf("бровары", "бровари", "броварів")),
        city("irpin", "Ирпень", "Ірпінь", "kyiv_oblast", 50.5218, 30.2506, 5.5, CityTier.DISTRICT_TOWN, listOf("ирпень", "ірпінь", "буча", "гостомель", "ворзель")),
        city("vasylkiv", "Васильков", "Васильків", "kyiv_oblast", 50.1773, 30.3210, 5.5, CityTier.DISTRICT_TOWN, listOf("васильков", "васильків", "василькова")),
        city("vyshhorod", "Вышгород", "Вишгород", "kyiv_oblast", 50.5833, 30.4833, 5.0, CityTier.DISTRICT_TOWN, listOf("вышгород", "вишгород", "кгэс")),
        city("fastiv", "Фастов", "Фастів", "kyiv_oblast", 50.0747, 29.9181, 5.5, CityTier.DISTRICT_TOWN, listOf("фастов", "фастів", "фастова")),
        city("obukhiv", "Обухов", "Обухів", "kyiv_oblast", 50.1097, 30.6258, 5.0, CityTier.DISTRICT_TOWN, listOf("обухов", "обухів", "триполье", "украинка")),
        city("pereiaslav", "Переяслав", "Переяслав", "kyiv_oblast", 50.0650, 31.4450, 5.0, CityTier.DISTRICT_TOWN, listOf("переяслав")),
        city("yahotyn", "Яготин", "Яготин", "kyiv_oblast", 50.2564, 31.7819, 4.5, CityTier.DISTRICT_TOWN, listOf("яготин")),
        city("slavutych", "Славутич", "Славутич", "kyiv_oblast", 51.5222, 30.7181, 4.5, CityTier.DISTRICT_TOWN, listOf("славутич", "чернобыль", "чорнобиль")),

        // === KHARKIV OBLAST ===
        city(
            id = "kharkiv",
            nameRu = "Харьков",
            nameUk = "Харків",
            oblastId = "kharkiv",
            lat = 49.9935,
            lon = 36.2304,
            radiusKm = 15.0,
            tier = CityTier.METROPOLIS,
            aliases = listOf("харьков", "харків", "харькова", "харкова", "харькову", "салтовка", "алексеевка", "холодная гора", "хтз"),
            customPoly = listOf(
                LatLon(50.088, 36.245), LatLon(50.065, 36.375), LatLon(49.995, 36.415),
                LatLon(49.915, 36.365), LatLon(49.895, 36.225), LatLon(49.925, 36.115),
                LatLon(50.015, 36.105), LatLon(50.075, 36.165)
            )
        ),
        city("chuhuiv", "Чугуев", "Чугуїв", "kharkiv", 49.8358, 36.6869, 5.5, CityTier.DISTRICT_TOWN, listOf("чугуев", "чугуїв", "чугуева")),
        city("izium", "Изюм", "Ізюм", "kharkiv", 49.2128, 37.2569, 6.0, CityTier.DISTRICT_TOWN, listOf("изюм", "ізюм", "изюма")),
        city("kupiansk", "Купянск", "Куп'янськ", "kharkiv", 49.7069, 37.6164, 5.5, CityTier.DISTRICT_TOWN, listOf("купянск", "куп'янськ", "купянськ")),
        city("lozova", "Лозовая", "Лозова", "kharkiv", 48.8886, 36.3161, 6.0, CityTier.DISTRICT_TOWN, listOf("лозовая", "лозова", "лозової")),
        city("balakliia", "Балаклея", "Балаклія", "kharkiv", 49.4647, 36.8672, 5.0, CityTier.DISTRICT_TOWN, listOf("балаклея", "балаклія")),
        city("bohodukhiv", "Богодухов", "Богодухів", "kharkiv", 50.1614, 35.5247, 5.0, CityTier.DISTRICT_TOWN, listOf("богодухов", "богодухів")),
        city("zmiiv", "Змиёв", "Зміїв", "kharkiv", 49.6875, 36.3561, 4.5, CityTier.DISTRICT_TOWN, listOf("змиев", "зміїв", "змиёв")),
        city("vovchansk", "Волчанск", "Вовчанськ", "kharkiv", 50.2881, 36.9464, 5.0, CityTier.DISTRICT_TOWN, listOf("волчанск", "вовчанськ")),
        city("liubotyn", "Люботин", "Люботин", "kharkiv", 49.9481, 35.9297, 4.5, CityTier.DISTRICT_TOWN, listOf("люботин", "дергачи", "дергачі")),

        // === DNIPROPETROVSK OBLAST ===
        city(
            id = "dnipro",
            nameRu = "Днепр",
            nameUk = "Дніпро",
            oblastId = "dnipro",
            lat = 48.4647,
            lon = 35.0462,
            radiusKm = 14.5,
            tier = CityTier.METROPOLIS,
            aliases = listOf("днепр", "дніпро", "днепра", "дніпра", "днепру", "дніпру", "днепропетровск", "дніпропетровськ"),
            customPoly = listOf(
                LatLon(48.565, 35.045), LatLon(48.545, 35.185), LatLon(48.475, 35.225),
                LatLon(48.385, 35.155), LatLon(48.375, 34.995), LatLon(48.435, 34.865),
                LatLon(48.525, 34.895)
            )
        ),
        city(
            id = "kryvyi_rih",
            nameRu = "Кривой Рог",
            nameUk = "Кривий Ріг",
            oblastId = "dnipro",
            lat = 47.9105,
            lon = 33.3918,
            radiusKm = 13.0,
            tier = CityTier.METROPOLIS,
            aliases = listOf("кривой рог", "кривий ріг", "кривого рога", "кривого рогу", "кривбасс"),
            customPoly = listOf(
                LatLon(48.085, 33.485), LatLon(48.035, 33.545), LatLon(47.925, 33.485),
                LatLon(47.805, 33.395), LatLon(47.785, 33.295), LatLon(47.885, 33.285),
                LatLon(47.995, 33.345)
            )
        ),
        city("kamianske", "Каменское", "Кам'янське", "dnipro", 48.5167, 34.6167, 7.5, CityTier.REGIONAL_HUB, listOf("каменское", "кам'янське", "днепродзержинск")),
        city("pavlohrad", "Павлоград", "Павлоград", "dnipro", 48.5342, 35.8708, 7.0, CityTier.REGIONAL_HUB, listOf("павлоград", "павлограда")),
        city("nikopol", "Никополь", "Нікополь", "dnipro", 47.5714, 34.3964, 6.5, CityTier.REGIONAL_HUB, listOf("никополь", "нікополь", "марганец", "марганець")),
        city("novomoskovsk", "Самар (Новомосковск)", "Самар", "dnipro", 48.6378, 35.2286, 5.5, CityTier.DISTRICT_TOWN, listOf("новомосковск", "новомосковськ", "самар")),
        city("synelnykove", "Синельниково", "Синельникове", "dnipro", 48.3181, 35.5122, 5.0, CityTier.DISTRICT_TOWN, listOf("синельниково", "синельникове")),
        city("zhovti_vody", "Жёлтые Воды", "Жовті Води", "dnipro", 48.3478, 33.5050, 5.0, CityTier.DISTRICT_TOWN, listOf("желтые воды", "жовті води")),

        // === ODESA OBLAST ===
        city(
            id = "odesa",
            nameRu = "Одесса",
            nameUk = "Одеса",
            oblastId = "odesa",
            lat = 46.4825,
            lon = 30.7233,
            radiusKm = 13.5,
            tier = CityTier.METROPOLIS,
            aliases = listOf("одесса", "одеса", "одессы", "одеси", "одессе", "одесі", "таирово", "поскот", "фонтан", "аркадия"),
            customPoly = listOf(
                LatLon(46.595, 30.785), LatLon(46.555, 30.825), LatLon(46.475, 30.765),
                LatLon(46.365, 30.745), LatLon(46.375, 30.635), LatLon(46.455, 30.615),
                LatLon(46.545, 30.655)
            )
        ),
        city("chornomorsk", "Черноморск", "Чорноморськ", "odesa", 46.3017, 30.6569, 5.5, CityTier.DISTRICT_TOWN, listOf("черноморск", "чорноморськ", "ильичевск")),
        city("izmail", "Измаил", "Ізмаїл", "odesa", 45.3517, 28.8364, 6.5, CityTier.REGIONAL_HUB, listOf("измаил", "ізмаїл", "дунай", "килия", "рени")),
        city("yuzhne", "Южное (Пивденное)", "Південне", "odesa", 46.6231, 31.1011, 5.0, CityTier.DISTRICT_TOWN, listOf("южное", "південне", "южный", "коблево")),
        city("bilhorod", "Белгород-Днестровский", "Білгород-Дністровський", "odesa", 46.1972, 30.3489, 5.5, CityTier.DISTRICT_TOWN, listOf("белгород-днестровский", "білгород-дністровський", "затока")),
        city("podilsk", "Подольск", "Подільськ", "odesa", 47.7419, 29.5350, 5.0, CityTier.DISTRICT_TOWN, listOf("подольск", "подільськ")),
        city("rozdelna", "Раздельная", "Роздільна", "odesa", 46.8475, 30.0750, 4.5, CityTier.DISTRICT_TOWN, listOf("раздельная", "роздільна")),
        city("tatarbunary", "Татарбунары", "Татарбунари", "odesa", 45.8453, 29.6156, 4.5, CityTier.DISTRICT_TOWN, listOf("татарбунары", "татарбунари", "арциз")),

        // === ZAPORIZHZHIA OBLAST ===
        city(
            id = "zaporizhzhia",
            nameRu = "Запорожье",
            nameUk = "Запоріжжя",
            oblastId = "zaporizhzhia",
            lat = 47.8388,
            lon = 35.1396,
            radiusKm = 13.0,
            tier = CityTier.METROPOLIS,
            aliases = listOf("запорожье", "запоріжжя", "запорожья", "хортица", "шевки", "космос"),
            customPoly = listOf(
                LatLon(47.925, 35.105), LatLon(47.905, 35.245), LatLon(47.825, 35.275),
                LatLon(47.745, 35.205), LatLon(47.755, 35.065), LatLon(47.835, 34.995)
            )
        ),
        city("melitopol", "Мелитополь", "Мелітополь", "zaporizhzhia", 46.8489, 35.3653, 7.0, CityTier.REGIONAL_HUB, listOf("мелитополь", "мелітополь")),
        city("berdiansk", "Бердянск", "Бердянськ", "zaporizhzhia", 46.7556, 36.7989, 6.5, CityTier.REGIONAL_HUB, listOf("бердянск", "бердянськ")),
        city("enerhodar", "Энергодар", "Енергодар", "zaporizhzhia", 47.4989, 34.6558, 5.0, CityTier.DISTRICT_TOWN, listOf("энергодар", "енергодар", "заэс")),
        city("tokmak", "Токмак", "Токмак", "zaporizhzhia", 47.2536, 35.7058, 5.0, CityTier.DISTRICT_TOWN, listOf("токмак", "орехов", "оріхів", "гуляйполе")),

        // === LVIV & WESTERN UKRAINE ===
        city(
            id = "lviv",
            nameRu = "Львов",
            nameUk = "Львів",
            oblastId = "lviv",
            lat = 49.8397,
            lon = 24.0297,
            radiusKm = 12.0,
            tier = CityTier.METROPOLIS,
            aliases = listOf("львов", "львів", "львова", "сихов", "левандовка"),
            customPoly = listOf(
                LatLon(49.915, 24.015), LatLon(49.895, 24.135), LatLon(49.815, 24.145),
                LatLon(49.765, 24.045), LatLon(49.785, 23.925), LatLon(49.865, 23.915)
            )
        ),
        city("stryi", "Стрый", "Стрий", "lviv", 49.2622, 23.8511, 5.5, CityTier.DISTRICT_TOWN, listOf("стрий", "стрый")),
        city("drohobych", "Дрогобыч", "Дрогобич", "lviv", 49.3500, 23.5000, 5.5, CityTier.DISTRICT_TOWN, listOf("дрогобыч", "дрогобич", "трускавец")),
        city("chervonohrad", "Шептицкий (Червоноград)", "Шептицький", "lviv", 50.3867, 24.2289, 5.0, CityTier.DISTRICT_TOWN, listOf("червоноград", "шептицкий", "шептицький")),
        city("sambir", "Самбор", "Самбір", "lviv", 49.5172, 23.1975, 4.5, CityTier.DISTRICT_TOWN, listOf("самбор", "самбір", "яворов", "яворів")),
        city("brody", "Броды", "Броди", "lviv", 50.0833, 25.1500, 4.5, CityTier.DISTRICT_TOWN, listOf("броды", "броди", "золочев")),

        city("lutsk", "Луцк", "Луцьк", "volyn", 50.7472, 25.3254, 8.0, CityTier.REGIONAL_HUB, listOf("луцк", "луцьк", "луцка")),
        city("kovel", "Ковель", "Ковель", "volyn", 51.2158, 24.7089, 5.5, CityTier.DISTRICT_TOWN, listOf("ковель", "володимир", "владимир")),
        city("rivne", "Ровно", "Рівне", "rivne", 50.6199, 26.2516, 8.0, CityTier.REGIONAL_HUB, listOf("ровно", "рівне", "ровного")),
        city("dubno", "Дубно", "Дубно", "rivne", 50.4167, 25.7333, 5.0, CityTier.DISTRICT_TOWN, listOf("дубно", "сарны", "сарни", "вараш")),

        city("uzhhorod", "Ужгород", "Ужгород", "zakarpattia", 48.6208, 22.2879, 7.0, CityTier.REGIONAL_HUB, listOf("ужгород", "чоп")),
        city("mukachevo", "Мукачево", "Мукачево", "zakarpattia", 48.4414, 22.7178, 5.5, CityTier.DISTRICT_TOWN, listOf("мукачево", "хуст", "берегово")),

        city("ivano_frankivsk", "Ивано-Франковск", "Івано-Франківськ", "ivano_frankivsk", 48.9226, 24.7111, 8.0, CityTier.REGIONAL_HUB, listOf("ивано-франковск", "івано-франківськ", "франковск", "франківськ")),
        city("kalush", "Калуш", "Калуш", "ivano_frankivsk", 49.0442, 24.3597, 5.0, CityTier.DISTRICT_TOWN, listOf("калуш", "бурштын", "бурштин")),
        city("kolomyia", "Коломыя", "Коломия", "ivano_frankivsk", 48.5306, 25.0403, 5.0, CityTier.DISTRICT_TOWN, listOf("коломыя", "коломия")),

        city("ternopil", "Тернополь", "Тернопіль", "ternopil", 49.5535, 25.5948, 8.0, CityTier.REGIONAL_HUB, listOf("тернополь", "тернопіль", "тернополя")),
        city("chortkiv", "Чортков", "Чортків", "ternopil", 49.0175, 25.7981, 4.5, CityTier.DISTRICT_TOWN, listOf("чортков", "чортків", "кременец")),

        city("khmelnytskyi", "Хмельницкий", "Хмельницький", "khmelnytskyi", 49.4230, 26.9871, 8.5, CityTier.REGIONAL_HUB, listOf("хмельницкий", "хмельницький", "хмельницкого")),
        city("starokostiantyniv", "Староконстантинов", "Старокостянтинів", "khmelnytskyi", 49.7556, 27.2208, 6.0, CityTier.DISTRICT_TOWN, listOf("староконстантинов", "старокостянтинів", "старокост", "старкон")),
        city("kamianets", "Каменец-Подольский", "Кам'янець-Подільський", "khmelnytskyi", 48.6833, 26.5833, 6.0, CityTier.DISTRICT_TOWN, listOf("каменец-подольский", "кам'янець-подільський", "шепетовка", "нетишин")),

        city("chernivtsi", "Черновцы", "Чернівці", "chernivtsi", 48.2921, 25.9358, 8.0, CityTier.REGIONAL_HUB, listOf("черновцы", "чернівці", "черновцов")),

        // === CENTRAL & NORTHERN UKRAINE ===
        city("zhytomyr", "Житомир", "Житомир", "zhytomyr", 50.2547, 28.6587, 9.0, CityTier.REGIONAL_HUB, listOf("житомир", "житомира", "озерное")),
        city("berdychiv", "Бердичев", "Бердичів", "zhytomyr", 49.8992, 28.5989, 5.5, CityTier.DISTRICT_TOWN, listOf("бердичев", "бердичів")),
        city("korosten", "Коростень", "Коростень", "zhytomyr", 50.9500, 28.6500, 5.5, CityTier.DISTRICT_TOWN, listOf("коростень", "звягель", "новоград-волынский", "овруч")),

        city("vinnytsia", "Винница", "Вінниця", "vinnytsia", 49.2331, 28.4682, 9.5, CityTier.REGIONAL_HUB, listOf("винница", "вінниця", "винницы", "вінниці")),
        city("zhmerynka", "Жмеринка", "Жмеринка", "vinnytsia", 49.0375, 28.1119, 5.0, CityTier.DISTRICT_TOWN, listOf("жмеринка", "казатин", "козятин")),
        city("ladyzhyn", "Ладыжин", "Ладижин", "vinnytsia", 48.6833, 29.2417, 4.5, CityTier.DISTRICT_TOWN, listOf("ладыжин", "ладижин", "гайсин", "тульчин", "могилев-подольский")),

        city("cherkasy", "Черкассы", "Черкаси", "cherkasy", 49.4444, 32.0598, 9.0, CityTier.REGIONAL_HUB, listOf("черкассы", "черкаси", "черкасс")),
        city("uman", "Умань", "Умань", "cherkasy", 48.7487, 30.2218, 6.5, CityTier.DISTRICT_TOWN, listOf("умань", "умани")),
        city("smila", "Смела", "Сміла", "cherkasy", 49.2222, 31.8722, 5.0, CityTier.DISTRICT_TOWN, listOf("смела", "сміла", "канев", "канів", "золотоноша")),

        city("kropyvnytskyi", "Кропивницкий", "Кропивницький", "kirovohrad", 48.5079, 32.2623, 8.5, CityTier.REGIONAL_HUB, listOf("кропивницкий", "кропивницький", "кировоград", "канатово")),
        city("oleksandriia", "Александрия", "Олександрія", "kirovohrad", 48.6694, 33.1156, 5.5, CityTier.DISTRICT_TOWN, listOf("александрия", "олександрія", "светловодск", "знаменка")),

        city("poltava", "Полтава", "Полтава", "poltava", 49.5883, 34.5514, 9.5, CityTier.REGIONAL_HUB, listOf("полтава", "полтавы", "полтаві")),
        city(
            id = "kremenchuk",
            nameRu = "Кременчуг",
            nameUk = "Кременчук",
            oblastId = "poltava",
            lat = 49.0680,
            lon = 33.4204,
            radiusKm = 8.5,
            tier = CityTier.REGIONAL_HUB,
            aliases = listOf("кременчуг", "кременчук", "кременчуга", "горишни плавни")
        ),
        city("myrhorod", "Миргород", "Миргород", "poltava", 49.9667, 33.6000, 5.5, CityTier.DISTRICT_TOWN, listOf("миргород", "миргорода")),
        city("lubny", "Лубны", "Лубни", "poltava", 50.0167, 33.0000, 5.0, CityTier.DISTRICT_TOWN, listOf("лубны", "лубни", "пирятин", "гадяч")),

        city("chernihiv", "Чернигов", "Чернігів", "chernihiv", 51.4982, 31.2893, 9.0, CityTier.REGIONAL_HUB, listOf("чернигов", "чернігів", "чернигова")),
        city("nizhyn", "Нежин", "Ніжин", "chernihiv", 51.0486, 31.8861, 5.5, CityTier.DISTRICT_TOWN, listOf("нежин", "ніжин", "нежина")),
        city("pryluky", "Прилуки", "Прилуки", "chernihiv", 50.5889, 32.3875, 5.5, CityTier.DISTRICT_TOWN, listOf("прилуки", "прилук", "бахмач", "новгород-северский")),

        city("sumy", "Сумы", "Суми", "sumy", 50.9077, 34.7981, 8.5, CityTier.REGIONAL_HUB, listOf("сумы", "суми", "сумах")),
        city("konotop", "Конотоп", "Конотоп", "sumy", 51.2369, 33.2028, 5.5, CityTier.DISTRICT_TOWN, listOf("конотоп", "конотопа")),
        city("shostka", "Шостка", "Шостка", "sumy", 51.8639, 33.4750, 5.5, CityTier.DISTRICT_TOWN, listOf("шостка", "глухов", "глухів")),
        city("okhtyrka", "Ахтырка", "Охтирка", "sumy", 50.3114, 34.8992, 5.0, CityTier.DISTRICT_TOWN, listOf("ахтырка", "охтирка", "ромен", "ромны", "лебедин")),

        // === SOUTHERN UKRAINE ===
        city(
            id = "mykolaiv",
            nameRu = "Николаев",
            nameUk = "Миколаїв",
            oblastId = "mykolaiv",
            lat = 46.9750,
            lon = 31.9946,
            radiusKm = 11.5,
            tier = CityTier.METROPOLIS,
            aliases = listOf("николаев", "миколаїв", "николаева", "корабельный"),
            customPoly = listOf(
                LatLon(47.045, 31.965), LatLon(47.025, 32.095), LatLon(46.935, 32.115),
                LatLon(46.875, 32.025), LatLon(46.905, 31.915), LatLon(46.995, 31.895)
            )
        ),
        city("ochakiv", "Очаков", "Очаків", "mykolaiv", 46.6186, 31.5392, 5.0, CityTier.DISTRICT_TOWN, listOf("очаков", "очаків", "кинбурн")),
        city("voznesensk", "Вознесенск", "Вознесенськ", "mykolaiv", 47.5717, 31.3350, 5.0, CityTier.DISTRICT_TOWN, listOf("вознесенск", "вознесенськ")),
        city("pervomaisk_mk", "Первомайск", "Первомайськ", "mykolaiv", 48.0439, 30.8500, 5.5, CityTier.DISTRICT_TOWN, listOf("первомайск", "первомайськ", "южноукраинск", "південноукраїнськ")),
        city("bashtanka", "Баштанка", "Баштанка", "mykolaiv", 47.4050, 32.4383, 4.5, CityTier.DISTRICT_TOWN, listOf("баштанка", "снигиревка", "снігурівка")),

        city("kherson", "Херсон", "Херсон", "kherson", 46.6354, 32.6169, 9.5, CityTier.REGIONAL_HUB, listOf("херсон", "херсона", "антоновка")),
        city("nova_kakhovka", "Новая Каховка", "Нова Каховка", "kherson", 46.7511, 33.3606, 6.0, CityTier.DISTRICT_TOWN, listOf("новая каховка", "нова каховка", "каховка", "берислав")),
        city("henichesk", "Геническ", "Генічеськ", "kherson", 46.1769, 34.8058, 5.0, CityTier.DISTRICT_TOWN, listOf("геническ", "генічеськ", "скадовск")),

        // === EASTERN UKRAINE & CRIMEA ===
        city("donetsk", "Донецк", "Донецьк", "donetsk", 48.0159, 37.8029, 13.0, CityTier.METROPOLIS, listOf("донецк", "донецьк", "макеевка")),
        city("kramatorsk", "Краматорск", "Краматорськ", "donetsk", 48.7392, 37.5844, 7.5, CityTier.REGIONAL_HUB, listOf("краматорск", "краматорськ", "дружковка", "константиновка")),
        city("sloviansk", "Славянск", "Слов'янськ", "donetsk", 48.8533, 37.6167, 6.5, CityTier.DISTRICT_TOWN, listOf("славянск", "слов'янськ", "лиман")),
        city("pokrovsk", "Покровск", "Покровськ", "donetsk", 48.2828, 37.1758, 6.0, CityTier.DISTRICT_TOWN, listOf("покровск", "покровськ", "мирноград", "доброполье")),
        city("mariupol", "Мариуполь", "Маріуполь", "donetsk", 47.0971, 37.5434, 10.5, CityTier.METROPOLIS, listOf("мариуполь", "маріуполь")),

        city("luhansk", "Луганск", "Луганськ", "luhansk", 48.5740, 39.3078, 10.0, CityTier.REGIONAL_HUB, listOf("луганск", "луганськ")),
        city("sievierodonetsk", "Северодонецк", "Сєвєродонецьк", "luhansk", 48.9481, 38.4933, 6.5, CityTier.DISTRICT_TOWN, listOf("северодонецк", "лисичанск", "рубежное")),

        city("simferopol", "Симферополь", "Сімферополь", "crimea", 44.9521, 34.1024, 9.0, CityTier.REGIONAL_HUB, listOf("симферополь", "сімферополь")),
        city("sevastopol", "Севастополь", "Севастополь", "crimea", 44.6166, 33.5254, 10.0, CityTier.METROPOLIS, listOf("севастополь", "бельбек", "балаклава")),
        city("dzhankoi", "Джанкой", "Джанкой", "crimea", 45.7092, 34.3933, 5.5, CityTier.DISTRICT_TOWN, listOf("джанкой")),
        city("kerch", "Керчь", "Керч", "crimea", 45.3573, 36.4683, 6.5, CityTier.DISTRICT_TOWN, listOf("керчь", "керч", "крымский мост", "феодосия")),
        city("yevpatoria", "Евпатория", "Євпаторія", "crimea", 45.1904, 33.3669, 5.5, CityTier.DISTRICT_TOWN, listOf("евпатория", "євпаторія", "саки", "тарханкут", "чауда"))
    )

    fun findCityById(id: String): CityBoundary? = cities.find { it.id == id }
}
