package com.example.data.telegram

import com.example.data.local.TelegramChannelEntity
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelSyncStatus

/**
 * Каталог публічних Telegram-каналів моніторингу ППО та траєкторій БпЛА / ракет по всій Україні.
 */
object DefaultChannelsCatalog {

    private fun ch(
        username: String,
        title: String,
        category: ChannelCategory,
        regionHint: String? = null,
        weight: Float = 1.0f,
        enabled: Boolean = true
    ) = TelegramChannelEntity(
        username = username.lowercase().removePrefix("@"),
        title = title,
        category = category.name,
        regionHint = regionHint,
        reliabilityWeight = weight,
        isEnabled = enabled,
        isBuiltIn = true,
        syncStatus = ChannelSyncStatus.IDLE.name,
        lastSyncMillis = 0L,
        lastPostMillis = 0L,
        parsedMessagesCount = 0,
        latencyMs = 0L
    )

    val builtInChannels: List<TelegramChannelEntity> = listOf(
        // === ОСНОВНИЙ ДЖЕРЕЛЬНИЙ КАНАЛ ТРИВОГ ТА РАДАРУ ===
        ch("ukrainealarmsignal", "UkraineAlarmSignal (@UkraineAlarmSignal)", ChannelCategory.NATIONAL, null, 2.5f, enabled = false),
        ch("abk_monitor", "ABK_MONITOR", ChannelCategory.NATIONAL, null, 2.0f),
        ch("contact_monitor", "Contact Monitor (@contact_monitor)", ChannelCategory.NATIONAL, null, 1.75f, enabled = true),

        // === НАЦІОНАЛЬНІ ТА СТРАТЕГІЧНІ РАДАРИ ===
        ch("kpszsu", "Повітряні Сили ЗСУ", ChannelCategory.NATIONAL, null, 1.5f),
        ch("vanek_nikolaev", "Миколаївський Ваньок", ChannelCategory.NATIONAL, "mykolaiv", 1.4f),
        ch("monitorwarr", "MonitorWar (резерв)", ChannelCategory.NATIONAL, null, 1.45f, enabled = true),
        ch("war_monitor", "war_monitor", ChannelCategory.NATIONAL, null, 1.35f),
        ch("monitor1654", "Monitor 1654", ChannelCategory.NATIONAL, null, 1.35f, enabled = true),
        ch("povitryanatrivogaaa", "Повітряна Тривога / Моніторинг", ChannelCategory.NATIONAL, null, 1.30f, enabled = true),
        ch("monitorwar_ua", "MonitorWar", ChannelCategory.NATIONAL, null, 1.3f),
        ch("radar_raketaa", "Радар Ракета", ChannelCategory.UAV_MISSILE, null, 1.3f),
        ch("raketa_trevoga", "Ракета / Тривога", ChannelCategory.UAV_MISSILE, null, 1.25f),
        ch("air_alert_ua", "Повітряна Тривога (вимк.)", ChannelCategory.NATIONAL, null, 1.0f, enabled = false),
        ch("etryvoga", "Дзеркало тривог (вимк.)", ChannelCategory.NATIONAL, null, 1.0f, enabled = false),
        ch("monitoring_ua_radar", "Моніторинг Радар UA", ChannelCategory.UAV_MISSILE, null, 1.2f),
        ch("povitryana_tryvoga_ua", "Карта Тривог (вимк.)", ChannelCategory.NATIONAL, null, 1.0f, enabled = false),
        ch("shahed_monitor", "Шахед Монітор", ChannelCategory.UAV_MISSILE, null, 1.25f),
        ch("shahed_radar", "Шахед Радар", ChannelCategory.UAV_MISSILE, null, 1.2f),
        ch("mig_alert", "МіГ-31К / Авіація", ChannelCategory.UAV_MISSILE, null, 1.2f),
        ch("operatyvnyi_inform", "Оперативний Інформ", ChannelCategory.NATIONAL, null, 1.15f),
        ch("truexanewsua", "Труха Україна", ChannelCategory.NATIONAL, null, 1.05f),

        // === РЕГІОНАЛЬНІ СЕКТОРИ ===
        ch("chyste_nebo_kyiv", "Чисте небо Київська область", ChannelCategory.REGIONAL, "kyiv_oblast", 1.70f, enabled = true),
        ch("kyiv_operativ", "Київ Оперативний", ChannelCategory.REGIONAL, "kyiv_city", 1.15f),
        ch("kyiv_radar_monitor", "Радар Київ / Область", ChannelCategory.REGIONAL, "kyiv_oblast", 1.2f),
        ch("kharkiv_life", "Харків Life", ChannelCategory.REGIONAL, "kharkiv", 1.15f),
        ch("tlknews", "ТЛК Харків Монітор", ChannelCategory.REGIONAL, "kharkiv", 1.2f),
        ch("odesa_radar_ua", "Одеса Радар", ChannelCategory.REGIONAL, "odesa", 1.2f),
        ch("xydessa", "Одеса Монітор", ChannelCategory.REGIONAL, "odesa", 1.1f),
        ch("dnipro_oblast_radar", "Дніпро / Кривий Ріг Монітор", ChannelCategory.REGIONAL, "dnipro", 1.2f),
        ch("svoi_kr", "Свої Кривий Ріг", ChannelCategory.REGIONAL, "dnipro", 1.15f),
        ch("zp_radar", "Запоріжжя Радар", ChannelCategory.REGIONAL, "zaporizhzhia", 1.2f),
        ch("lviv_radar_ua", "Львів Радар", ChannelCategory.REGIONAL, "lviv", 1.15f),
        ch("poltava_radar", "Полтава / Кременчук Монітор", ChannelCategory.REGIONAL, "poltava", 1.15f),
        ch("sumy_radar_ua", "Суми Монітор", ChannelCategory.REGIONAL, "sumy", 1.15f),
        ch("chernihiv_radar", "Чернігів Радар", ChannelCategory.REGIONAL, "chernihiv", 1.15f),
        ch("vinnytsia_radar", "Вінниця Монітор", ChannelCategory.REGIONAL, "vinnytsia", 1.15f),
        ch("cherkasy_radar", "Черкаси Монітор", ChannelCategory.REGIONAL, "cherkasy", 1.15f),
        ch("zhytomyr_radar", "Житомир Монітор", ChannelCategory.REGIONAL, "zhytomyr", 1.1f),
        ch("khmelnytskyi_radar", "Хмельницький / Старкон Радар", ChannelCategory.REGIONAL, "khmelnytskyi", 1.15f),
        ch("kropyvnytskyi_radar", "Кропивницький Радар", ChannelCategory.REGIONAL, "kirovohrad", 1.1f),
        ch("mykolaiv_radar", "Миколаїв Монітор", ChannelCategory.REGIONAL, "mykolaiv", 1.15f),
        ch("rivne_radar", "Рівне / Луцьк Монітор", ChannelCategory.REGIONAL, "rivne", 1.1f),
        ch("ternopil_radar", "Тернопіль / Франківськ Радар", ChannelCategory.REGIONAL, "ternopil", 1.1f),
        ch("kramatorsk_monitor", "Донбас Монітор", ChannelCategory.REGIONAL, "donetsk", 1.15f)
    )
}
