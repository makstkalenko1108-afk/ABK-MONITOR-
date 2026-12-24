package com.example.data.geo

/**
 * Visual-only urban microdistricts, historical neighborhoods, and residential massifs
 * inside major Ukrainian cities for map orientation when zooming in.
 *
 * IMPORTANT: Strictly for visual map labels ONLY — intentionally kept separate from
 * [RaionBoundariesData] and [CityGazetteerData] so they never affect air-raid alerts,
 * alert audio, or target georeferencing.
 */
data class CityMicrodistrict(
    val id: String,
    val cityId: String,
    val nameUk: String,
    val center: LatLon,
    /** Minimum radar zoom at which this neighborhood label becomes eligible to render. */
    val minZoom: Float,
    /** True for large urban massifs/districts shown slightly more prominently than small neighborhoods. */
    val isMajor: Boolean = false
)

object CityMicrodistrictsData {

    val microdistricts: List<CityMicrodistrict> = listOf(
        // === КИЇВ (major districts & small historical neighborhoods) ===
        CityMicrodistrict("md_kyiv_podil", "kyiv_city", "Поділ", LatLon(50.4665, 30.5175), 6.5f, true),
        CityMicrodistrict("md_kyiv_obolon", "kyiv_city", "Оболонь", LatLon(50.5112, 30.4988), 5.5f, true),
        CityMicrodistrict("md_kyiv_troieshchyna", "kyiv_city", "Троєщина", LatLon(50.5135, 30.6062), 5.5f, true),
        CityMicrodistrict("md_kyiv_pechersk", "kyiv_city", "Печерськ", LatLon(50.4318, 30.5416), 6.5f, true),
        CityMicrodistrict("md_kyiv_solomianka", "kyiv_city", "Солом'янка", LatLon(50.4255, 30.4685), 6.5f, true),
        CityMicrodistrict("md_kyiv_holosiievo", "kyiv_city", "Голосієво", LatLon(50.3910, 30.5065), 6.0f, true),
        CityMicrodistrict("md_kyiv_teremky", "kyiv_city", "Теремки", LatLon(50.3672, 30.4545), 6.5f, true),
        CityMicrodistrict("md_kyiv_pozniaky", "kyiv_city", "Позняки", LatLon(50.3982, 30.6350), 6.0f, true),
        CityMicrodistrict("md_kyiv_osokorky", "kyiv_city", "Осокорки", LatLon(50.3865, 30.6075), 6.5f, true),
        CityMicrodistrict("md_kyiv_darnytsia", "kyiv_city", "Дарниця", LatLon(50.4495, 30.6355), 6.0f, true),
        CityMicrodistrict("md_kyiv_sviatoshyn", "kyiv_city", "Святошин", LatLon(50.4575, 30.3855), 6.0f, true),
        CityMicrodistrict("md_kyiv_borshchahivka", "kyiv_city", "Борщагівка", LatLon(50.4278, 30.3835), 6.0f, true),
        CityMicrodistrict("md_kyiv_akademmistechko", "kyiv_city", "Академмістечко", LatLon(50.4658, 30.3545), 6.8f, true),
        CityMicrodistrict("md_kyiv_vynohradar", "kyiv_city", "Виноградар", LatLon(50.5082, 30.4158), 6.8f, true),
        CityMicrodistrict("md_kyiv_nyvky", "kyiv_city", "Нивки", LatLon(50.4682, 30.4022), 7.2f, true),
        CityMicrodistrict("md_kyiv_syrets", "kyiv_city", "Сирець", LatLon(50.4785, 30.4408), 7.2f, true),
        CityMicrodistrict("md_kyiv_kharkivskyi", "kyiv_city", "Харківський", LatLon(50.4038, 30.6655), 6.8f, true),
        CityMicrodistrict("md_kyiv_lisovyi", "kyiv_city", "Лісовий", LatLon(50.4758, 30.6355), 6.8f, true),
        CityMicrodistrict("md_kyiv_voskresenka", "kyiv_city", "Воскресенка", LatLon(50.4832, 30.5945), 7.0f, true),
        CityMicrodistrict("md_kyiv_berezniaky", "kyiv_city", "Березняки", LatLon(50.4275, 30.6085), 7.2f, true),
        CityMicrodistrict("md_kyiv_rusanivka", "kyiv_city", "Русанівка", LatLon(50.4392, 30.5965), 7.5f, false),
        // Small historic Kyiv neighborhoods (including user-named Совки & Лук'янівка)
        CityMicrodistrict("md_kyiv_sovky", "kyiv_city", "Совки", LatLon(50.4055, 30.4835), 8.2f, false),
        CityMicrodistrict("md_kyiv_lukianivka", "kyiv_city", "Лук'янівка", LatLon(50.4622, 30.4818), 8.0f, false),
        CityMicrodistrict("md_kyiv_lypky", "kyiv_city", "Липки", LatLon(50.4438, 30.5342), 9.0f, false),
        CityMicrodistrict("md_kyiv_tatarka", "kyiv_city", "Татарка", LatLon(50.4678, 30.4848), 9.2f, false),
        CityMicrodistrict("md_kyiv_shuliavka", "kyiv_city", "Шулявка", LatLon(50.4535, 30.4445), 7.8f, false),
        CityMicrodistrict("md_kyiv_kpi", "kyiv_city", "КПІ", LatLon(50.4498, 30.4612), 9.8f, false),
        CityMicrodistrict("md_kyiv_dorohozhychi", "kyiv_city", "Дорогожичі", LatLon(50.4738, 30.4498), 8.8f, false),
        CityMicrodistrict("md_kyiv_kurenivka", "kyiv_city", "Куренівка", LatLon(50.4875, 30.4648), 7.8f, false),
        CityMicrodistrict("md_kyiv_priorka", "kyiv_city", "Пріорка", LatLon(50.5038, 30.4492), 9.2f, false),
        CityMicrodistrict("md_kyiv_minskyi", "kyiv_city", "Мінський масив", LatLon(50.5255, 30.4685), 8.5f, false),
        CityMicrodistrict("md_kyiv_vozdvyzhenka", "kyiv_city", "Воздвиженка", LatLon(50.4608, 30.5112), 10.5f, false),
        CityMicrodistrict("md_kyiv_zvirynets", "kyiv_city", "Звіринець", LatLon(50.4182, 30.5565), 9.2f, false),
        CityMicrodistrict("md_kyiv_vydubychi", "kyiv_city", "Видубичі", LatLon(50.4025, 30.5612), 8.8f, false),
        CityMicrodistrict("md_kyiv_korchuvate", "kyiv_city", "Корчувате", LatLon(50.3698, 30.5568), 8.2f, false),
        CityMicrodistrict("md_kyiv_demiivka", "kyiv_city", "Деміївка", LatLon(50.4055, 30.5172), 8.6f, false),
        CityMicrodistrict("md_kyiv_saperna", "kyiv_city", "Саперна слобідка", LatLon(50.4028, 30.5348), 9.6f, false),
        CityMicrodistrict("md_kyiv_batiieva", "kyiv_city", "Батиєва гора", LatLon(50.4275, 30.4955), 9.8f, false),
        CityMicrodistrict("md_kyiv_karavaievi", "kyiv_city", "Караваєві Дачі", LatLon(50.4368, 30.4488), 8.8f, false),
        CityMicrodistrict("md_kyiv_chokolivka", "kyiv_city", "Чоколівка", LatLon(50.4215, 30.4445), 8.6f, false),
        CityMicrodistrict("md_kyiv_vidradnyi", "kyiv_city", "Відрадний", LatLon(50.4342, 30.4188), 8.0f, false),
        CityMicrodistrict("md_kyiv_zhuliany", "kyiv_city", "Жуляни", LatLon(50.3982, 30.4368), 7.8f, false),
        CityMicrodistrict("md_kyiv_feofaniia", "kyiv_city", "Феофанія", LatLon(50.3442, 30.4908), 8.5f, false),
        CityMicrodistrict("md_kyiv_kytaiv", "kyiv_city", "Китаїв", LatLon(50.3672, 30.5425), 9.6f, false),
        CityMicrodistrict("md_kyiv_koncha_zaspa", "kyiv_city", "Конча-Заспа", LatLon(50.2895, 30.5782), 7.8f, false),
        CityMicrodistrict("md_kyiv_pushcha", "kyiv_city", "Пуща-Водиця", LatLon(50.5475, 30.3515), 7.4f, false),
        CityMicrodistrict("md_kyiv_bykivnia", "kyiv_city", "Биківня", LatLon(50.4702, 30.6922), 8.2f, false),
        CityMicrodistrict("md_kyiv_dvrz", "kyiv_city", "ДВРЗ", LatLon(50.4518, 30.6745), 8.6f, false),
        CityMicrodistrict("md_kyiv_chervonyi_khutir", "kyiv_city", "Червоний Хутір", LatLon(50.4095, 30.6968), 8.4f, false),
        CityMicrodistrict("md_kyiv_bortnychi", "kyiv_city", "Бортничі", LatLon(50.3822, 30.6952), 7.6f, false),
        CityMicrodistrict("md_kyiv_livoberezhna", "kyiv_city", "Лівобережна", LatLon(50.4522, 30.5985), 8.2f, false),
        CityMicrodistrict("md_kyiv_mykilska", "kyiv_city", "Микільська слобідка", LatLon(50.4578, 30.5935), 9.5f, false),
        CityMicrodistrict("md_kyiv_nova_darnytsia", "kyiv_city", "Нова Дарниця", LatLon(50.4272, 30.6518), 8.2f, false),
        CityMicrodistrict("md_kyiv_petrivka", "kyiv_city", "Почайна", LatLon(50.4875, 30.4962), 9.0f, false),
        CityMicrodistrict("md_kyiv_vitriani_hory", "kyiv_city", "Вітряні гори", LatLon(50.5062, 30.4368), 9.4f, false),
        CityMicrodistrict("md_kyiv_tsentr", "kyiv_city", "Хрещатик", LatLon(50.4472, 30.5225), 9.0f, false),

        // === ХАРКІВ ===
        CityMicrodistrict("md_kha_saltivka", "kharkiv", "Салтівка", LatLon(50.0258, 36.3325), 5.8f, true),
        CityMicrodistrict("md_kha_oleksiivka", "kharkiv", "Олексіївка", LatLon(50.0568, 36.1975), 6.2f, true),
        CityMicrodistrict("md_kha_pavlove_pole", "kharkiv", "Павлове Поле", LatLon(50.0322, 36.2248), 6.8f, true),
        CityMicrodistrict("md_kha_kholodna_hora", "kharkiv", "Холодна Гора", LatLon(49.9835, 36.1835), 6.4f, true),
        CityMicrodistrict("md_kha_novi_budynky", "kharkiv", "Нові Будинки", LatLon(49.9565, 36.3175), 6.6f, true),
        CityMicrodistrict("md_kha_khtz", "kharkiv", "ХТЗ", LatLon(49.9462, 36.3645), 6.4f, true),
        CityMicrodistrict("md_kha_rohan", "kharkiv", "Рогань", LatLon(49.9082, 36.4165), 7.2f, false),
        CityMicrodistrict("md_kha_odeska", "kharkiv", "Одеська", LatLon(49.9465, 36.2598), 7.4f, false),
        CityMicrodistrict("md_kha_moskalivka", "kharkiv", "Москалівка", LatLon(49.9742, 36.2175), 8.2f, false),
        CityMicrodistrict("md_kha_zhuravlivka", "kharkiv", "Журавлівка", LatLon(50.0112, 36.2655), 8.0f, false),
        CityMicrodistrict("md_kha_piatykhatky", "kharkiv", "П'ятихатки", LatLon(50.0952, 36.2528), 7.0f, false),
        CityMicrodistrict("md_kha_shatylivka", "kharkiv", "Шатилівка", LatLon(50.0205, 36.2275), 9.0f, false),
        CityMicrodistrict("md_kha_bavariia", "kharkiv", "Баварія", LatLon(49.9568, 36.1538), 7.2f, false),
        CityMicrodistrict("md_kha_zaliutyne", "kharkiv", "Залютине", LatLon(49.9852, 36.1432), 7.8f, false),
        CityMicrodistrict("md_kha_lysa_hora", "kharkiv", "Лиса Гора", LatLon(50.0022, 36.1785), 8.6f, false),
        CityMicrodistrict("md_kha_sortuvalka", "kharkiv", "Сортувалка", LatLon(50.0218, 36.1765), 8.2f, false),
        CityMicrodistrict("md_kha_osnovianka", "kharkiv", "Основа", LatLon(49.9368, 36.2315), 7.6f, false),
        CityMicrodistrict("md_kha_ivanivka", "kharkiv", "Іванівка", LatLon(50.0018, 36.2085), 8.8f, false),

        // === ОДЕСА ===
        CityMicrodistrict("md_ode_kotovskoho", "odesa", "Пос. Котовського", LatLon(46.5785, 30.7855), 5.8f, true),
        CityMicrodistrict("md_ode_tairova", "odesa", "Таїрова", LatLon(46.4045, 30.7155), 6.0f, true),
        CityMicrodistrict("md_ode_cheremushky", "odesa", "Черемушки", LatLon(46.4328, 30.7065), 6.5f, true),
        CityMicrodistrict("md_ode_moldavanka", "odesa", "Молдаванка", LatLon(46.4712, 30.7128), 7.4f, false),
        CityMicrodistrict("md_ode_peresyp", "odesa", "Пересип", LatLon(46.5085, 30.7288), 7.0f, true),
        CityMicrodistrict("md_ode_arkadiia", "odesa", "Аркадія", LatLon(46.4288, 30.7618), 7.6f, false),
        CityMicrodistrict("md_ode_fontan", "odesa", "Великий Фонтан", LatLon(46.4045, 30.7458), 7.2f, false),
        CityMicrodistrict("md_ode_lanzheron", "odesa", "Ланжерон", LatLon(46.4755, 30.7618), 8.6f, false),
        CityMicrodistrict("md_ode_luzanivka", "odesa", "Лузанівка", LatLon(46.5512, 30.7532), 7.8f, false),
        CityMicrodistrict("md_ode_slobidka", "odesa", "Слобідка", LatLon(46.4945, 30.6928), 7.6f, false),
        CityMicrodistrict("md_ode_buhaivka", "odesa", "Бугаївка", LatLon(46.4638, 30.6925), 8.6f, false),
        CityMicrodistrict("md_ode_zastava", "odesa", "Застава", LatLon(46.4648, 30.6645), 7.8f, false),
        CityMicrodistrict("md_ode_chornomorka", "odesa", "Чорноморка", LatLon(46.3455, 30.6885), 7.2f, false),
        CityMicrodistrict("md_ode_prymorskyi", "odesa", "Приморський", LatLon(46.4848, 30.7388), 8.2f, false),

        // === ДНІПРО ===
        CityMicrodistrict("md_dni_peremoha", "dnipro", "Перемога", LatLon(48.4192, 35.0695), 6.2f, true),
        CityMicrodistrict("md_dni_topolia", "dnipro", "Тополя", LatLon(48.4045, 35.0258), 6.4f, true),
        CityMicrodistrict("md_dni_sokil", "dnipro", "Сокіл", LatLon(48.4075, 35.0432), 8.0f, false),
        CityMicrodistrict("md_dni_parus", "dnipro", "Парус", LatLon(48.4818, 34.9225), 6.8f, true),
        CityMicrodistrict("md_dni_pokrovskyi", "dnipro", "Покровський", LatLon(48.4785, 34.9415), 7.6f, false),
        CityMicrodistrict("md_dni_chervonyi_kamin", "dnipro", "Червоний Камінь", LatLon(48.4815, 34.9565), 7.8f, false),
        CityMicrodistrict("md_dni_livoberezhnyi", "dnipro", "Лівобережний", LatLon(48.5268, 35.0285), 6.4f, true),
        CityMicrodistrict("md_dni_klochko", "dnipro", "Клочко", LatLon(48.5162, 35.0528), 7.6f, false),
        CityMicrodistrict("md_dni_amur", "dnipro", "Амур", LatLon(48.4978, 35.0338), 7.2f, false),
        CityMicrodistrict("md_dni_pivnichnyi", "dnipro", "Північний", LatLon(48.4932, 35.1258), 7.2f, false),
        CityMicrodistrict("md_dni_prydniprovsk", "dnipro", "Придніпровськ", LatLon(48.4025, 35.1258), 6.4f, true),
        CityMicrodistrict("md_dni_ihren", "dnipro", "Ігрень", LatLon(48.4585, 35.1885), 7.0f, false),
        CityMicrodistrict("md_dni_nahirka", "dnipro", "Нагірка", LatLon(48.4565, 35.0608), 8.2f, false),
        CityMicrodistrict("md_dni_soniachnyi", "dnipro", "Сонячний", LatLon(48.4792, 35.0752), 8.0f, false),
        CityMicrodistrict("md_dni_robocha", "dnipro", "Робоча", LatLon(48.4562, 34.9968), 7.6f, false),
        CityMicrodistrict("md_dni_kalynova", "dnipro", "Калинова", LatLon(48.5105, 35.0652), 7.8f, false),
        CityMicrodistrict("md_dni_mandrykivka", "dnipro", "Мандриківка", LatLon(48.4368, 35.0725), 8.8f, false),

        // === ЗАПОРІЖЖЯ ===
        CityMicrodistrict("md_zap_baburka", "zaporizhzhia", "Бабурка", LatLon(47.8265, 35.0255), 6.2f, true),
        CityMicrodistrict("md_zap_borodinskyi", "zaporizhzhia", "Бородінський", LatLon(47.8825, 35.0842), 6.8f, true),
        CityMicrodistrict("md_zap_osypenkivskyi", "zaporizhzhia", "Осипенківський", LatLon(47.8822, 35.0365), 7.0f, false),
        CityMicrodistrict("md_zap_kosmos", "zaporizhzhia", "Космос", LatLon(47.7895, 35.1885), 6.6f, true),
        CityMicrodistrict("md_zap_pisky", "zaporizhzhia", "Піски", LatLon(47.7725, 35.1665), 6.8f, true),
        CityMicrodistrict("md_zap_shevchenkivskyi", "zaporizhzhia", "Шевченківський", LatLon(47.8245, 35.2285), 6.6f, true),
        CityMicrodistrict("md_zap_voznesenivka", "zaporizhzhia", "Вознесенівка", LatLon(47.8445, 35.1335), 7.6f, false),
        CityMicrodistrict("md_zap_oleksandrivskyi", "zaporizhzhia", "Олександрівський", LatLon(47.8135, 35.1815), 7.8f, false),
        CityMicrodistrict("md_zap_zavodskyi", "zaporizhzhia", "Павло-Кічкас", LatLon(47.8885, 35.1485), 7.0f, false),
        CityMicrodistrict("md_zap_khortytsia", "zaporizhzhia", "о. Хортиця", LatLon(47.8245, 35.0865), 6.2f, true),
        CityMicrodistrict("md_zap_verkhnia_khortytsia", "zaporizhzhia", "Верхня Хортиця", LatLon(47.8758, 35.0082), 7.6f, false),

        // === ЛЬВІВ ===
        CityMicrodistrict("md_lvi_sykhiv", "lviv", "Сихів", LatLon(49.7928, 24.0585), 6.0f, true),
        CityMicrodistrict("md_lvi_levandivka", "lviv", "Левандівка", LatLon(49.8405, 23.9565), 6.8f, true),
        CityMicrodistrict("md_lvi_riasne", "lviv", "Рясне", LatLon(49.8745, 23.9385), 6.8f, true),
        CityMicrodistrict("md_lvi_pasichna", "lviv", "Пасічна", LatLon(49.8185, 24.0752), 7.8f, false),
        CityMicrodistrict("md_lvi_maiorivka", "lviv", "Майорівка", LatLon(49.8162, 24.0955), 8.2f, false),
        CityMicrodistrict("md_lvi_lychakiv", "lviv", "Личаків", LatLon(49.8365, 24.0605), 7.4f, false),
        CityMicrodistrict("md_lvi_zboishcha", "lviv", "Збоїща", LatLon(49.8768, 24.0412), 7.6f, false),
        CityMicrodistrict("md_lvi_naukova", "lviv", "Наукова", LatLon(49.8045, 23.9985), 7.4f, false),
        CityMicrodistrict("md_lvi_novyi_lviv", "lviv", "Новий Львів", LatLon(49.8122, 24.0358), 8.0f, false),
        CityMicrodistrict("md_lvi_stare_misto", "lviv", "Старе місто", LatLon(49.8418, 24.0315), 8.2f, false),
        CityMicrodistrict("md_lvi_kryvchytsi", "lviv", "Кривчиці", LatLon(49.8485, 24.0865), 8.4f, false),
        CityMicrodistrict("md_lvi_biiohorshcha", "lviv", "Білогорща", LatLon(49.8485, 23.9225), 8.2f, false),
        CityMicrodistrict("md_lvi_kulparkiv", "lviv", "Кульпарків", LatLon(49.8185, 23.9885), 8.2f, false),
        CityMicrodistrict("md_lvi_holosko", "lviv", "Голоско", LatLon(49.8695, 24.0185), 8.2f, false),

        // === МИКОЛАЇВ ===
        CityMicrodistrict("md_myk_namyv", "mykolaiv", "Намив", LatLon(46.9495, 31.9465), 6.8f, true),
        CityMicrodistrict("md_myk_lisky", "mykolaiv", "Ліски", LatLon(46.9565, 31.9585), 7.8f, false),
        CityMicrodistrict("md_myk_varvarivka", "mykolaiv", "Варварівка", LatLon(46.9895, 31.9335), 6.8f, true),
        CityMicrodistrict("md_myk_soliani", "mykolaiv", "Соляні", LatLon(47.0015, 31.9958), 7.2f, false),
        CityMicrodistrict("md_myk_pivnichnyi", "mykolaiv", "Північний", LatLon(47.0225, 32.0085), 7.4f, false),
        CityMicrodistrict("md_myk_matviivka", "mykolaiv", "Матвіївка", LatLon(47.0435, 31.9615), 7.2f, false),
        CityMicrodistrict("md_myk_korabelnyi", "mykolaiv", "Корабельний", LatLon(46.8795, 32.0435), 6.6f, true),
        CityMicrodistrict("md_myk_ternivka", "mykolaiv", "Тернівка", LatLon(47.0585, 32.0425), 7.2f, false),
        CityMicrodistrict("md_myk_yutz", "mykolaiv", "ЮТЗ", LatLon(46.9355, 32.0385), 7.8f, false),
        CityMicrodistrict("md_myk_vodopii", "mykolaiv", "Водопій", LatLon(46.9545, 32.0285), 8.2f, false),

        // === ХЕРСОН ===
        CityMicrodistrict("md_khe_tavriiskyi", "kherson", "Таврійський", LatLon(46.6785, 32.6085), 6.8f, true),
        CityMicrodistrict("md_khe_shumenskyi", "kherson", "Шуменський", LatLon(46.6475, 32.5625), 7.0f, true),
        CityMicrodistrict("md_khe_ostriv", "kherson", "Острів", LatLon(46.6185, 32.5785), 7.2f, false),
        CityMicrodistrict("md_khe_khbk", "kherson", "ХБК", LatLon(46.6535, 32.6485), 7.6f, false),
        CityMicrodistrict("md_khe_mlyny", "kherson", "Млини", LatLon(46.6325, 32.5965), 8.6f, false),
        CityMicrodistrict("md_khe_zhytloselyshche", "kherson", "Житлоселище", LatLon(46.6465, 32.5885), 8.4f, false),
        CityMicrodistrict("md_khe_antonivka", "kherson", "Антонівка", LatLon(46.6795, 32.7185), 6.8f, false),
        CityMicrodistrict("md_khe_zabalka", "kherson", "Забалка", LatLon(46.6385, 32.5915), 8.8f, false),

        // === КРИВИЙ РІГ ===
        CityMicrodistrict("md_kr_inhulets", "kryvyi_rih", "Інгулець", LatLon(47.6845, 33.1755), 6.2f, true),
        CityMicrodistrict("md_kr_saksahan", "kryvyi_rih", "Саксаганський", LatLon(47.9265, 33.4045), 6.8f, true),
        CityMicrodistrict("md_kr_terny", "kryvyi_rih", "Терни", LatLon(48.0745, 33.4955), 6.4f, true),
        CityMicrodistrict("md_kr_dovhyntsivskyi", "kryvyi_rih", "Довгинцівський", LatLon(47.9045, 33.4485), 7.0f, false),
        CityMicrodistrict("md_kr_sotsmisto", "kryvyi_rih", "Соцмісто", LatLon(47.9015, 33.3945), 7.8f, false),
        CityMicrodistrict("md_kr_95", "kryvyi_rih", "95-й квартал", LatLon(47.9115, 33.3925), 8.8f, false),
        CityMicrodistrict("md_kr_damanskyi", "kryvyi_rih", "Даманський", LatLon(48.1035, 33.4795), 7.2f, false),
        CityMicrodistrict("md_kr_karachuny", "kryvyi_rih", "Карачуни", LatLon(47.9105, 33.3295), 7.6f, false),
        CityMicrodistrict("md_kr_zarichnyi", "kryvyi_rih", "Зарічний", LatLon(48.0125, 33.4895), 7.2f, false),

        // === ВІННИЦЯ ===
        CityMicrodistrict("md_vin_vyshenka", "vinnytsia", "Вишенька", LatLon(49.2255, 28.4145), 7.0f, true),
        CityMicrodistrict("md_vin_zamostia", "vinnytsia", "Замостя", LatLon(49.2425, 28.4985), 7.2f, false),
        CityMicrodistrict("md_vin_stare_misto", "vinnytsia", "Старе місто", LatLon(49.2185, 28.4965), 7.6f, false),
        CityMicrodistrict("md_vin_podillia", "vinnytsia", "Поділля", LatLon(49.2185, 28.4365), 8.0f, false),
        CityMicrodistrict("md_vin_tiazhyliv", "vinnytsia", "Тяжилів", LatLon(49.2365, 28.5455), 7.6f, false),
        CityMicrodistrict("md_vin_sabariw", "vinnytsia", "Сабарів", LatLon(49.1935, 28.4645), 8.2f, false),

        // === ПОЛТАВА ===
        CityMicrodistrict("md_pol_almasnyi", "poltava", "Алмазний", LatLon(49.5825, 34.4965), 7.4f, false),
        CityMicrodistrict("md_pol_levada", "poltava", "Левада", LatLon(49.5785, 34.5815), 7.4f, false),
        CityMicrodistrict("md_pol_sady", "poltava", "Сади", LatLon(49.5865, 34.4825), 8.0f, false),
        CityMicrodistrict("md_pol_brailky", "poltava", "Браїлки", LatLon(49.6085, 34.5245), 7.8f, false),
        CityMicrodistrict("md_pol_podil", "poltava", "Поділ", LatLon(49.5825, 34.5685), 8.4f, false),

        // === ЧЕРКАСИ ===
        CityMicrodistrict("md_chk_mytnytsia", "cherkasy", "Митниця", LatLon(49.4495, 32.0675), 7.4f, true),
        CityMicrodistrict("md_chk_pivdenno_zakhid", "cherkasy", "Південно-Західний", LatLon(49.4195, 32.0255), 7.4f, false),
        CityMicrodistrict("md_chk_dakhnivka", "cherkasy", "Дахнівка", LatLon(49.4955, 31.9815), 7.6f, false),
        CityMicrodistrict("md_chk_kazbet", "cherkasy", "Казбет", LatLon(49.4575, 32.0365), 8.2f, false),

        // === ЧЕРНІГІВ ===
        CityMicrodistrict("md_chn_masany", "chernihiv", "Масани", LatLon(51.5195, 31.2365), 7.4f, true),
        CityMicrodistrict("md_chn_podusivka", "chernihiv", "Подусівка", LatLon(51.4915, 31.2365), 7.6f, false),
        CityMicrodistrict("md_chn_bobrovytsia", "chernihiv", "Бобровиця", LatLon(51.5175, 31.3445), 7.6f, false),
        CityMicrodistrict("md_chn_sherstianka", "chernihiv", "Шерстянка", LatLon(51.4815, 31.2645), 8.2f, false),
        CityMicrodistrict("md_chn_liskovytsia", "chernihiv", "Лісковиця", LatLon(51.4775, 31.2815), 8.6f, false),

        // === СУМИ ===
        CityMicrodistrict("md_sum_khimhorodok", "sumy", "Хімгородок", LatLon(50.8925, 34.8195), 7.6f, false),
        CityMicrodistrict("md_sum_kurska", "sumy", "Курський", LatLon(50.9355, 34.8015), 7.6f, false),
        CityMicrodistrict("md_sum_romenska", "sumy", "Роменський", LatLon(50.8995, 34.7745), 7.8f, false),
        CityMicrodistrict("md_sum_kharkivska", "sumy", "Харківський", LatLon(50.9035, 34.8425), 7.8f, false),

        // === ЖИТОМИР ===
        CityMicrodistrict("md_zhy_korbuniovka", "zhytomyr", "Корбутівка", LatLon(50.2445, 28.6135), 7.4f, true),
        CityMicrodistrict("md_zhy_kroshnia", "zhytomyr", "Крошня", LatLon(50.2895, 28.6515), 7.4f, true),
        CityMicrodistrict("md_zhy_polova", "zhytomyr", "Польова", LatLon(50.2455, 28.7055), 7.6f, false),
        CityMicrodistrict("md_zhy_malovanka", "zhytomyr", "Мальованка", LatLon(50.2605, 28.6195), 8.0f, false),

        // === ІВАНО-ФРАНКІВСЬК ===
        CityMicrodistrict("md_ifr_pasichna", "ivano_frankivsk", "Пасічна", LatLon(48.9405, 24.6965), 7.4f, true),
        CityMicrodistrict("md_ifr_kaskad", "ivano_frankivsk", "Каскад", LatLon(48.9325, 24.7565), 7.8f, false),
        CityMicrodistrict("md_ifr_bam", "ivano_frankivsk", "БАМ", LatLon(48.9025, 24.7025), 7.8f, false),
        CityMicrodistrict("md_ifr_opryshivtsi", "ivano_frankivsk", "Опришівці", LatLon(48.8885, 24.7165), 8.0f, false),

        // === ТЕРНОПІЛЬ ===
        CityMicrodistrict("md_ter_sonyachnyi", "ternopil", "Сонячний (БАМ)", LatLon(49.5585, 25.6355), 7.6f, true),
        CityMicrodistrict("md_ter_druzhba", "ternopil", "Дружба", LatLon(49.5465, 25.5685), 7.6f, true),
        CityMicrodistrict("md_ter_skhidnyi", "ternopil", "Східний", LatLon(49.5435, 25.6225), 7.8f, false),

        // === ХМЕЛЬНИЦЬКИЙ ===
        CityMicrodistrict("md_khm_ozerna", "khmelnytskyi", "Озерна", LatLon(49.4525, 27.0015), 7.4f, true),
        CityMicrodistrict("md_khm_hrechany", "khmelnytskyi", "Гречани", LatLon(49.4315, 26.9425), 7.6f, false),
        CityMicrodistrict("md_khm_rakove", "khmelnytskyi", "Ракове", LatLon(49.4105, 27.0415), 7.6f, false),
        CityMicrodistrict("md_khm_pivdenno_zakhid", "khmelnytskyi", "Південно-Захід", LatLon(49.4135, 26.9685), 7.8f, false),

        // === РІВНЕ ===
        CityMicrodistrict("md_riv_iuvileinyi", "rivne", "Ювілейний", LatLon(50.6195, 26.1995), 7.6f, true),
        CityMicrodistrict("md_riv_pivnichnyi", "rivne", "Північний", LatLon(50.6355, 26.2715), 7.6f, true),
        CityMicrodistrict("md_riv_basiv_kut", "rivne", "Басів Кут", LatLon(50.5945, 26.2455), 8.0f, false),

        // === ЛУЦЬК ===
        CityMicrodistrict("md_lut_40", "lutsk", "40-й квартал", LatLon(50.7685, 25.3685), 7.6f, true),
        CityMicrodistrict("md_lut_lpkz", "lutsk", "ЛПЗ", LatLon(50.7205, 25.3185), 7.8f, false),
        CityMicrodistrict("md_lut_vyshkiv", "lutsk", "Вишків", LatLon(50.7795, 25.3245), 8.0f, false),

        // === УЖГОРОД ===
        CityMicrodistrict("md_uzh_minai", "uzhhorod", "Минай", LatLon(48.5915, 22.2755), 7.8f, false),
        CityMicrodistrict("md_uzh_radvanka", "uzhhorod", "Радванка", LatLon(48.6135, 22.3235), 8.0f, false),
        CityMicrodistrict("md_uzh_bozdosh", "uzhhorod", "Боздош", LatLon(48.6225, 22.2665), 8.0f, false),

        // === ЧЕРНІВЦІ ===
        CityMicrodistrict("md_chv_sadhora", "chernivtsi", "Садгора", LatLon(48.3525, 25.9555), 7.4f, true),
        CityMicrodistrict("md_chv_hrawiton", "chernivtsi", "Гравітон", LatLon(48.2735, 25.9925), 7.8f, false),
        CityMicrodistrict("md_chv_roscha", "chernivtsi", "Роша", LatLon(48.2715, 25.9085), 7.8f, false),

        // === КРОПИВНИЦЬКИЙ ===
        CityMicrodistrict("md_kro_kushchivka", "kropyvnytskyi", "Кущівка", LatLon(48.5325, 32.2685), 7.8f, false),
        CityMicrodistrict("md_kro_balashivka", "kropyvnytskyi", "Балашівка", LatLon(48.5085, 32.2125), 7.8f, false),
        CityMicrodistrict("md_kro_kovalivka", "kropyvnytskyi", "Ковалівка", LatLon(48.5175, 32.2815), 8.0f, false),

        // === КРЕМЕНЧУК ===
        CityMicrodistrict("md_kre_kriukiv", "kremenchuk", "Крюків", LatLon(49.0445, 33.4285), 7.4f, true),
        CityMicrodistrict("md_kre_molodizhnyi", "kremenchuk", "Молодіжний", LatLon(49.1125, 33.4435), 7.4f, true),
        CityMicrodistrict("md_kre_rakivka", "kremenchuk", "Раківка", LatLon(49.0185, 33.4555), 7.8f, false)
    )

    /** Sorted so larger districts / lower minZoom appear first when decluttering on screen. */
    val sortedForDisplay: List<CityMicrodistrict> = microdistricts.sortedWith(
        compareBy<CityMicrodistrict> { it.minZoom }.thenByDescending { it.isMajor }
    )
}
