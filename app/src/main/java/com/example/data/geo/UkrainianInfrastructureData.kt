package com.example.data.geo

/**
 * Curated strategic bridges, dams, HPPs, TPPs, and major high-voltage substations
 * strictly for airborne target georeferencing in [com.example.data.telegram.TargetGeoParser].
 *
 * Intentionally NOT added to [CityGazetteerData.cities] and NOT rendered as map icons
 * so the radar map stays clean and uncluttered while tracking messages referencing
 * crossings or energy facilities accurately.
 */
enum class InfrastructureKind {
    BRIDGE,
    ENERGY_SUBSTATION,
    POWER_PLANT
}

data class InfrastructureAnchor(
    val id: String,
    val nameUk: String,
    val kind: InfrastructureKind,
    val center: LatLon,
    val oblastId: String,
    val raionId: String,
    val aliases: List<String>
)

object UkrainianInfrastructureData {

    val anchors: List<InfrastructureAnchor> = listOf(
        // === KYIV BRIDGES ===
        InfrastructureAnchor(
            id = "infra_bridge_kyiv_pivnichnyi",
            nameUk = "Північний міст (Київ)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(50.4912, 30.5356),
            oblastId = "kyiv_city",
            raionId = "kyiv_city",
            aliases = listOf(
                "північний міст", "північного мосту", "північним мостом", "північному мості",
                "северный мост", "северного моста", "северным мостом",
                "московський міст", "московського мосту", "московский мост"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_kyiv_patona",
            nameUk = "Міст Патона (Київ)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(50.4275, 30.5825),
            oblastId = "kyiv_city",
            raionId = "kyiv_city",
            aliases = listOf(
                "міст патона", "мосту патона", "мостом патона", "мості патона",
                "мост патона", "моста патона", "мостом патона", "мосту патона",
                "міст ім. патона", "патона"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_kyiv_pivdennyi",
            nameUk = "Південний міст (Київ)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(50.3951, 30.5881),
            oblastId = "kyiv_city",
            raionId = "kyiv_city",
            aliases = listOf(
                "південний міст", "південного мосту", "південним мостом", "південному мості",
                "южный мост", "южного моста", "южным мостом", "южном мосту"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_kyiv_darnytskyi",
            nameUk = "Дарницький міст (Київ)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(50.4158, 30.5854),
            oblastId = "kyiv_city",
            raionId = "kyiv_city",
            aliases = listOf(
                "дарницький міст", "дарницького мосту", "дарницьким мостом", "дарницькому мості",
                "дарницкий мост", "дарницкого моста", "дарницким мостом", "міст кірпи", "мост кирпы"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_kyiv_metro",
            nameUk = "Міст Метро (Київ)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(50.4431, 30.5637),
            oblastId = "kyiv_city",
            raionId = "kyiv_city",
            aliases = listOf(
                "міст метро", "мосту метро", "мостом метро", "мост метро", "моста метро"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_kyiv_podilskyi",
            nameUk = "Подільський міст (Київ)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(50.4728, 30.5359),
            oblastId = "kyiv_city",
            raionId = "kyiv_city",
            aliases = listOf(
                "подільський міст", "подільського мосту", "подільсько-воскресенський міст",
                "подільсько-воскресенського мосту", "подольский мост", "подольско-воскресенский мост"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_kyiv_havanskyi",
            nameUk = "Гаванський міст (Київ)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(50.4726, 30.5179),
            oblastId = "kyiv_city",
            raionId = "kyiv_city",
            aliases = listOf(
                "гаванський міст", "гаванського мосту", "гаванский мост", "гаванского моста"
            )
        ),

        // === DNIPRO BRIDGES ===
        InfrastructureAnchor(
            id = "infra_bridge_dnipro_novyi",
            nameUk = "Новий міст (Дніпро)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(48.4775, 35.0558),
            oblastId = "dnipro",
            raionId = "r_dni_dnipro",
            aliases = listOf(
                "новий міст дніпро", "нового мосту дніпро", "центральний міст дніпро",
                "новый мост днепр", "центральный мост днепр", "новий міст у дніпрі"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_dnipro_amurskyi",
            nameUk = "Амурський міст (Дніпро)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(48.4867, 35.0268),
            oblastId = "dnipro",
            raionId = "r_dni_dnipro",
            aliases = listOf(
                "амурський міст", "амурського мосту", "амурским мостом", "амурский мост",
                "амурского моста", "старий міст дніпро", "старый мост днепр"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_dnipro_kaidatskyi",
            nameUk = "Кайдацький міст (Дніпро)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(48.4979, 34.9660),
            oblastId = "dnipro",
            raionId = "r_dni_dnipro",
            aliases = listOf(
                "кайдацький міст", "кайдацького мосту", "кайдакский мост", "кайдакского моста"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_dnipro_pivdennyi",
            nameUk = "Південний міст (Дніпро)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(48.4106, 35.0985),
            oblastId = "dnipro",
            raionId = "r_dni_dnipro",
            aliases = listOf(
                "південний міст дніпро", "південного мосту дніпро", "южный мост днепр",
                "південний міст у дніпрі"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_dnipro_samarskyi",
            nameUk = "Самарський міст (Дніпро)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(48.4631, 35.1297),
            oblastId = "dnipro",
            raionId = "r_dni_dnipro",
            aliases = listOf(
                "самарський міст", "самарського мосту", "самарский мост", "самарского моста"
            )
        ),

        // === ZAPORIZHZHIA, KREMENCHUK, CHERKASY ===
        InfrastructureAnchor(
            id = "infra_bridge_zap_preobrazhenskoho",
            nameUk = "Міст Преображенського (Запоріжжя)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(47.8453, 35.0853),
            oblastId = "zaporizhzhia",
            raionId = "r_zap_zaporizhzhia",
            aliases = listOf(
                "міст преображенського", "мости преображенського", "моста преображенского",
                "мост преображенского", "преображенського міст"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_zap_arkhovyi",
            nameUk = "Арковий міст (Запоріжжя)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(47.8617, 35.0631),
            oblastId = "zaporizhzhia",
            raionId = "r_zap_zaporizhzhia",
            aliases = listOf(
                "арковий міст", "аркового мосту", "арочный мост", "арочного моста",
                "вантовий міст запоріжжя", "вантовый мост запорожье"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_kremenchuk_kriukivskyi",
            nameUk = "Крюківський міст (Кременчук)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(49.0558, 33.4244),
            oblastId = "poltava",
            raionId = "r_pol_kremenchuk",
            aliases = listOf(
                "крюківський міст", "крюківського мосту", "крюковский мост", "крюковского моста",
                "кременчуцький міст", "кременчугский мост"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_cherkasy_damba",
            nameUk = "Черкаська дамба / міст",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(49.4792, 32.0472),
            oblastId = "cherkasy",
            raionId = "r_chk_cherkasy",
            aliases = listOf(
                "черкаська дамба", "черкаської дамби", "черкасская дамба",
                "черкаський міст", "черкаського мосту", "черкасский мост"
            )
        ),

        // === SOUTH BRIDGES (KHERSON, MYKOLAIV, ODESA, CHERNIHIV, CRIMEA) ===
        InfrastructureAnchor(
            id = "infra_bridge_kherson_antonivskyi",
            nameUk = "Антонівський міст (Херсон)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(46.6695, 32.7204),
            oblastId = "kherson",
            raionId = "r_khe_kherson",
            aliases = listOf(
                "антонівський міст", "антонівського мосту", "антонівським мостом", "антонівському мості",
                "антоновский мост", "антоновского моста", "антоновским мостом", "антонівський залізничний міст"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_kherson_darivskyi",
            nameUk = "Дар'ївський міст (Херсонщина)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(46.7531, 32.7852),
            oblastId = "kherson",
            raionId = "r_khe_kherson",
            aliases = listOf(
                "дар'ївський міст", "дар'ївського мосту", "дарьевский мост", "дарьевского моста"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_mykolaiv_varvarivskyi",
            nameUk = "Варварівський міст (Миколаїв)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(46.9794, 31.9647),
            oblastId = "mykolaiv",
            raionId = "r_myk_mykolaiv",
            aliases = listOf(
                "варварівський міст", "варварівського мосту", "варваровский мост", "варваровского моста",
                "південнобузький міст"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_mykolaiv_inhulskyi",
            nameUk = "Інгульський міст (Миколаїв)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(46.9825, 31.9936),
            oblastId = "mykolaiv",
            raionId = "r_myk_mykolaiv",
            aliases = listOf(
                "інгульський міст", "інгульського мосту", "ингульский мост", "ингульского моста"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_odesa_zatoka",
            nameUk = "Міст у Затоці (Дністровський)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(46.0772, 30.4703),
            oblastId = "odesa",
            raionId = "r_ode_bilhorod",
            aliases = listOf(
                "міст у затоці", "міст в затоці", "затоцький міст", "затокский мост",
                "затока міст", "міст затока", "мост в затоке", "дністровський міст", "днестровский мост"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_odesa_maiaky",
            nameUk = "Міст у Маяках (Одещина)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(46.4094, 30.2589),
            oblastId = "odesa",
            raionId = "r_ode_odesa",
            aliases = listOf(
                "міст у маяках", "міст в маяках", "мост в маяках", "маяцький міст", "маякский мост"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_chernihiv_desna",
            nameUk = "Деснянський міст (Чернігів)",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(51.4718, 31.3075),
            oblastId = "chernihiv",
            raionId = "r_chn_chernihiv",
            aliases = listOf(
                "деснянський міст", "деснянського мосту", "деснянский мост", "автомобільний міст чернігів"
            )
        ),
        InfrastructureAnchor(
            id = "infra_bridge_kerch",
            nameUk = "Керченський (Кримський) міст",
            kind = InfrastructureKind.BRIDGE,
            center = LatLon(45.3000, 36.5125),
            oblastId = "crimea",
            raionId = "r_crm_kerch",
            aliases = listOf(
                "керченський міст", "керченського мосту", "керченский мост", "керченского моста",
                "кримський міст", "кримського мосту", "крымский мост", "крымского моста"
            )
        ),

        // === MAJOR HPPs / PSPPs ===
        InfrastructureAnchor(
            id = "infra_hpp_kyiv",
            nameUk = "Київська ГЕС",
            kind = InfrastructureKind.POWER_PLANT,
            center = LatLon(50.5886, 30.5122),
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_vyshhorod",
            aliases = listOf(
                "київська гес", "київської гес", "київську гес", "київській гес",
                "киевская гэс", "киевской гэс", "киевскую гэс", "вишгородська дамба", "дамба київської гес"
            )
        ),
        InfrastructureAnchor(
            id = "infra_hpp_kaniv",
            nameUk = "Канівська ГЕС",
            kind = InfrastructureKind.POWER_PLANT,
            center = LatLon(49.7664, 31.4728),
            oblastId = "cherkasy",
            raionId = "r_chk_cherkasy",
            aliases = listOf(
                "канівська гес", "канівської гес", "канівську гес",
                "каневская гэс", "каневской гэс", "каневскую гэс", "канівська дамба"
            )
        ),
        InfrastructureAnchor(
            id = "infra_hpp_kremenchuk",
            nameUk = "Кременчуцька ГЕС",
            kind = InfrastructureKind.POWER_PLANT,
            center = LatLon(49.0778, 33.2506),
            oblastId = "kirovohrad",
            raionId = "r_kir_oleksandriia",
            aliases = listOf(
                "кременчуцька гес", "кременчуцької гес", "кременчуцьку гес",
                "кременчугская гэс", "кременчугской гэс", "кременчугскую гэс", "світловодська гес"
            )
        ),
        InfrastructureAnchor(
            id = "infra_hpp_serednodniprovska",
            nameUk = "Середньодніпровська ГЕС",
            kind = InfrastructureKind.POWER_PLANT,
            center = LatLon(48.5458, 34.5419),
            oblastId = "dnipro",
            raionId = "r_dni_kamianske",
            aliases = listOf(
                "середньодніпровська гес", "середньодніпровської гес", "среднеднепровская гэс",
                "дніпродзержинська гес", "кам'янська гес"
            )
        ),
        InfrastructureAnchor(
            id = "infra_hpp_dniprohes",
            nameUk = "ДніпроГЕС",
            kind = InfrastructureKind.POWER_PLANT,
            center = LatLon(47.8694, 35.0869),
            oblastId = "zaporizhzhia",
            raionId = "r_zap_zaporizhzhia",
            aliases = listOf(
                "дніпрогес", "дніпрогесу", "дніпрогесі", "днепрогэс", "днепрогэса", "дніпровська гес",
                "гребля дніпрогес", "плотина днепрогэс"
            )
        ),
        InfrastructureAnchor(
            id = "infra_hpp_dnister",
            nameUk = "Дністровська ГЕС / ГАЕС",
            kind = InfrastructureKind.POWER_PLANT,
            center = LatLon(48.5917, 27.4567),
            oblastId = "chernivtsi",
            raionId = "r_chv_dnistrovskyi",
            aliases = listOf(
                "дністровська гес", "дністровської гес", "дністровську гес",
                "дністровська гаес", "дністровської гаес", "днестровская гэс", "днестровская гаэс"
            )
        ),
        InfrastructureAnchor(
            id = "infra_hpp_kakhovka",
            nameUk = "Каховська ГЕС",
            kind = InfrastructureKind.POWER_PLANT,
            center = LatLon(46.7764, 33.3708),
            oblastId = "kherson",
            raionId = "r_khe_kakhovka",
            aliases = listOf(
                "каховська гес", "каховської гес", "каховская гэс", "каховской гэс"
            )
        ),

        // === MAJOR TPPs ===
        InfrastructureAnchor(
            id = "infra_tpp_trypillia",
            nameUk = "Трипільська ТЕС",
            kind = InfrastructureKind.POWER_PLANT,
            center = LatLon(50.1336, 30.7469),
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_obukhiv",
            aliases = listOf(
                "трипільська тес", "трипільської тес", "трипільську тес", "трипільській тес",
                "трипольская тэс", "трипольской тэс", "трипольскую тэс"
            )
        ),
        InfrastructureAnchor(
            id = "infra_tpp_burshtyn",
            nameUk = "Бурштинська ТЕС",
            kind = InfrastructureKind.POWER_PLANT,
            center = LatLon(49.2089, 24.6661),
            oblastId = "ivano_frankivsk",
            raionId = "r_ifr_ivano",
            aliases = listOf(
                "бурштинська тес", "бурштинської тес", "бурштинську тес",
                "бурштынская тэс", "бурштынской тэс"
            )
        ),
        InfrastructureAnchor(
            id = "infra_tpp_ladyzhyn",
            nameUk = "Ладижинська ТЕС",
            kind = InfrastructureKind.POWER_PLANT,
            center = LatLon(48.7058, 29.2189),
            oblastId = "vinnytsia",
            raionId = "r_vin_haisyn",
            aliases = listOf(
                "ладижинська тес", "ладижинської тес", "ладижинську тес",
                "ладыжинская тэс", "ладыжинской тэс"
            )
        ),
        InfrastructureAnchor(
            id = "infra_tpp_zmiiv",
            nameUk = "Зміївська ТЕС",
            kind = InfrastructureKind.POWER_PLANT,
            center = LatLon(49.5861, 36.5269),
            oblastId = "kharkiv",
            raionId = "r_kha_chuhuiv",
            aliases = listOf(
                "зміївська тес", "зміївської тес", "зміївську тес",
                "змеевская тэс", "змеевской тэс"
            )
        ),
        InfrastructureAnchor(
            id = "infra_tpp_kryvorizka",
            nameUk = "Криворізька ТЕС",
            kind = InfrastructureKind.POWER_PLANT,
            center = LatLon(47.5419, 33.6611),
            oblastId = "dnipro",
            raionId = "r_dni_kryvyi_rih",
            aliases = listOf(
                "криворізька тес", "криворізької тес", "криворізьку тес",
                "криворожская тэс", "криворожской тэс", "зеленодольська тес"
            )
        ),
        InfrastructureAnchor(
            id = "infra_tpp_prydniprovska",
            nameUk = "Придніпровська ТЕС",
            kind = InfrastructureKind.POWER_PLANT,
            center = LatLon(48.4044, 35.1131),
            oblastId = "dnipro",
            raionId = "r_dni_dnipro",
            aliases = listOf(
                "придніпровська тес", "придніпровської тес", "придніпровську тес",
                "приднепровская тэс", "приднепровской тэс"
            )
        ),
        InfrastructureAnchor(
            id = "infra_tpp_dobrotvir",
            nameUk = "Добротвірська ТЕС",
            kind = InfrastructureKind.POWER_PLANT,
            center = LatLon(50.2147, 24.3742),
            oblastId = "lviv",
            raionId = "r_lviv_sheptytskyi",
            aliases = listOf(
                "добротвірська тес", "добротвірської тес", "добротвірську тес",
                "добротворская тэс", "добротворской тэс"
            )
        ),

        // === KEY 330/750 kV SUBSTATIONS ===
        InfrastructureAnchor(
            id = "infra_ps_kyivska_750",
            nameUk = "ПС «Київська» 750 кВ",
            kind = InfrastructureKind.ENERGY_SUBSTATION,
            center = LatLon(50.4715, 29.7440),
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_bucha",
            aliases = listOf(
                "підстанція київська", "пс київська", "пс «київська»", "пс \"київська\"",
                "київська 750", "подстанция киевская", "пс киевская", "макарівська підстанція"
            )
        ),
        InfrastructureAnchor(
            id = "infra_ps_pivnichna_330",
            nameUk = "ПС «Північна» 330 кВ",
            kind = InfrastructureKind.ENERGY_SUBSTATION,
            center = LatLon(50.6186, 30.3917),
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_vyshhorod",
            aliases = listOf(
                "підстанція північна", "пс північна", "пс «північна»",
                "подстанция северная", "пс северная", "північна 330"
            )
        ),
        InfrastructureAnchor(
            id = "infra_ps_zakhidnoukrainska_750",
            nameUk = "ПС «Західноукраїнська» 750 кВ",
            kind = InfrastructureKind.ENERGY_SUBSTATION,
            center = LatLon(49.4067, 24.1656),
            oblastId = "lviv",
            raionId = "r_lviv_stryi",
            aliases = listOf(
                "підстанція західноукраїнська", "пс західноукраїнська", "західноукраїнська 750",
                "подстанция западноукраинская", "пс западноукраинская"
            )
        ),
        InfrastructureAnchor(
            id = "infra_ps_vinnytska_750",
            nameUk = "ПС «Вінницька» 750 кВ",
            kind = InfrastructureKind.ENERGY_SUBSTATION,
            center = LatLon(49.1931, 28.5983),
            oblastId = "vinnytsia",
            raionId = "r_vin_vinnytsia",
            aliases = listOf(
                "підстанція вінницька", "пс вінницька", "вінницька 750",
                "подстанция винницкая", "пс винницкая"
            )
        ),
        InfrastructureAnchor(
            id = "infra_ps_dniprovska_750",
            nameUk = "ПС «Дніпровська» 750 кВ",
            kind = InfrastructureKind.ENERGY_SUBSTATION,
            center = LatLon(48.3592, 34.4322),
            oblastId = "dnipro",
            raionId = "r_dni_kamianske",
            aliases = listOf(
                "підстанція дніпровська", "пс дніпровська", "дніпровська 750",
                "подстанция днепровская", "пс днепровская"
            )
        ),
        InfrastructureAnchor(
            id = "infra_ps_zaporizka_750",
            nameUk = "ПС «Запорізька» 750 кВ",
            kind = InfrastructureKind.ENERGY_SUBSTATION,
            center = LatLon(47.8267, 35.4214),
            oblastId = "zaporizhzhia",
            raionId = "r_zap_zaporizhzhia",
            aliases = listOf(
                "підстанція запорізька", "пс запорізька", "запорізька 750",
                "подстанция запорожская", "пс запорожская"
            )
        ),
        InfrastructureAnchor(
            id = "infra_ps_bilotserkivska_330",
            nameUk = "ПС «Білоцерківська» 330 кВ",
            kind = InfrastructureKind.ENERGY_SUBSTATION,
            center = LatLon(49.8406, 30.1558),
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_bila_tserkva",
            aliases = listOf(
                "підстанція білоцерківська", "пс білоцерківська", "подстанция белоцерковская"
            )
        ),
        InfrastructureAnchor(
            id = "infra_ps_brovarska_330",
            nameUk = "ПС «Броварська» 330 кВ",
            kind = InfrastructureKind.ENERGY_SUBSTATION,
            center = LatLon(50.5269, 30.8639),
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_brovary",
            aliases = listOf(
                "підстанція броварська", "пс броварська", "подстанция броварская"
            )
        ),
        InfrastructureAnchor(
            id = "infra_ps_novokyivska_330",
            nameUk = "ПС «Новокиївська» 330 кВ",
            kind = InfrastructureKind.ENERGY_SUBSTATION,
            center = LatLon(50.2586, 30.3519),
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_obukhiv",
            aliases = listOf(
                "підстанція новокиївська", "пс новокиївська", "новокиївська 330",
                "подстанция новокиевская", "пс новокиевская"
            )
        ),
        InfrastructureAnchor(
            id = "infra_ps_zaliznychne_pivnich",
            nameUk = "ПС «Обухівська» 330 кВ",
            kind = InfrastructureKind.ENERGY_SUBSTATION,
            center = LatLon(50.1189, 30.6531),
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_obukhiv",
            aliases = listOf(
                "підстанція обухівська", "пс обухівська", "подстанция обуховская"
            )
        )
    )

    fun toCityBoundary(anchor: InfrastructureAnchor): CityBoundary = CityBoundary(
        id = anchor.id,
        nameRu = anchor.nameUk,
        nameUk = anchor.nameUk,
        oblastId = anchor.oblastId,
        raionId = anchor.raionId,
        center = anchor.center,
        radiusKm = 1.5,
        tier = CityTier.DISTRICT_TOWN,
        boundaryPolygon = emptyList(),
        aliases = anchor.aliases
    )

    /**
     * Finds all bridges / substations / power plants mentioned in normalized lowercase [lowerText],
     * sorted by position of occurrence in the message. Respects [explicitOblastIds] if provided.
     */
    fun findInfrastructureInText(
        lowerText: String,
        explicitOblastIds: Set<String> = emptySet()
    ): List<Pair<Int, InfrastructureAnchor>> {
        val cleaned = lowerText
            .replace('’', '\'')
            .replace('«', ' ')
            .replace('»', ' ')
            .replace('"', ' ')
            .replace(Regex("""підстанці(?:ю|ї|єю|ям|ях)"""), "підстанція")
            .replace(Regex("""подстанци(?:ю|и|ей|ям|ях)"""), "подстанция")
        val hits = ArrayList<Pair<Int, InfrastructureAnchor>>(4)
        for (anchor in anchors) {
            if (explicitOblastIds.isNotEmpty() && anchor.oblastId !in explicitOblastIds) {
                val compatible = (anchor.oblastId == "kyiv_city" && "kyiv_oblast" in explicitOblastIds) ||
                    (anchor.oblastId == "kyiv_oblast" && "kyiv_city" in explicitOblastIds)
                if (!compatible) continue
            }
            var bestIdx = Int.MAX_VALUE
            for (alias in anchor.aliases) {
                val idx = cleaned.indexOf(alias)
                if (idx >= 0) {
                    val beforeOk = idx == 0 || !cleaned[idx - 1].isLetterOrDigit()
                    val endIdx = idx + alias.length
                    val afterOk = endIdx >= cleaned.length || !cleaned[endIdx].isLetterOrDigit()
                    if (beforeOk && afterOk && idx < bestIdx) {
                        bestIdx = idx
                    }
                }
            }
            if (bestIdx != Int.MAX_VALUE) {
                hits.add(bestIdx to anchor)
            }
        }
        return hits.sortedBy { it.first }
    }
}
