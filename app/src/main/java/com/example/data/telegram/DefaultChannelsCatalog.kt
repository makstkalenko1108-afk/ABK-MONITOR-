package com.example.data.telegram

import com.example.data.local.TelegramChannelEntity
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelSyncStatus

/**
 * Curated catalog of 36 high-signal public Telegram monitoring channels covering
 * national air defense dispatches, Shahed/UAV trajectories, missile/aviation alerts,
 * and dedicated regional monitoring sectors.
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
        // === NATIONAL & STRATEGIC RADARS ===
        ch("kpszsu", "Повітряні Сили ЗСУ", ChannelCategory.NATIONAL, null, 1.5f),
        ch("vanek_nikolaev", "Николаевский Ванёк", ChannelCategory.NATIONAL, "mykolaiv", 1.4f),
        ch("war_monitor", "war_monitor", ChannelCategory.NATIONAL, null, 1.35f),
        ch("monitorwar_ua", "MonitorWar", ChannelCategory.NATIONAL, null, 1.3f),
        ch("radar_raketaa", "Радар Ракета", ChannelCategory.UAV_MISSILE, null, 1.3f),
        ch("raketa_trevoga", "Ракета / Тревога", ChannelCategory.UAV_MISSILE, null, 1.25f),
        ch("air_alert_ua", "Повітряна Тривога", ChannelCategory.NATIONAL, null, 1.3f),
        ch("monitoring_ua_radar", "Мониторинг Радар UA", ChannelCategory.UAV_MISSILE, null, 1.2f),
        ch("povitryana_tryvoga_ua", "Карта Тривог", ChannelCategory.NATIONAL, null, 1.2f),
        ch("shahed_monitor", "Шахед Монитор", ChannelCategory.UAV_MISSILE, null, 1.25f),
        ch("shahed_radar", "Шахед Радар", ChannelCategory.UAV_MISSILE, null, 1.2f),
        ch("mig_alert", "МиГ-31К / Авиация", ChannelCategory.UAV_MISSILE, null, 1.2f),
        ch("operatyvnyi_inform", "Оперативний Інформ", ChannelCategory.NATIONAL, null, 1.15f),
        ch("truexanewsua", "Труха Украина", ChannelCategory.NATIONAL, null, 1.05f),

        // === REGIONAL SECTORS (for precise local city targeting) ===
        ch("kyiv_operativ", "Киев Оперативный", ChannelCategory.REGIONAL, "kyiv_city", 1.15f),
        ch("kyiv_radar_monitor", "Радар Киев / Область", ChannelCategory.REGIONAL, "kyiv_oblast", 1.2f),
        ch("kharkiv_life", "Харьков Life", ChannelCategory.REGIONAL, "kharkiv", 1.15f),
        ch("tlknews", "ТЛК Харьков Монитор", ChannelCategory.REGIONAL, "kharkiv", 1.2f),
        ch("odesa_radar_ua", "Одесса Радар", ChannelCategory.REGIONAL, "odesa", 1.2f),
        ch("xydessa", "Хуёвая Одесса / Монитор", ChannelCategory.REGIONAL, "odesa", 1.1f),
        ch("dnipro_oblast_radar", "Днепр / Кривой Рог Монитор", ChannelCategory.REGIONAL, "dnipro", 1.2f),
        ch("svoi_kr", "Свои Кривой Рог", ChannelCategory.REGIONAL, "dnipro", 1.15f),
        ch("zp_radar", "Запорожье Радар", ChannelCategory.REGIONAL, "zaporizhzhia", 1.2f),
        ch("lviv_radar_ua", "Львов Радар", ChannelCategory.REGIONAL, "lviv", 1.15f),
        ch("poltava_radar", "Полтава / Кременчуг Монитор", ChannelCategory.REGIONAL, "poltava", 1.15f),
        ch("sumy_radar_ua", "Сумы Монитор", ChannelCategory.REGIONAL, "sumy", 1.15f),
        ch("chernihiv_radar", "Чернигов Радар", ChannelCategory.REGIONAL, "chernihiv", 1.15f),
        ch("vinnytsia_radar", "Винница Монитор", ChannelCategory.REGIONAL, "vinnytsia", 1.15f),
        ch("cherkasy_radar", "Черкассы Монитор", ChannelCategory.REGIONAL, "cherkasy", 1.15f),
        ch("zhytomyr_radar", "Житомир Монитор", ChannelCategory.REGIONAL, "zhytomyr", 1.1f),
        ch("khmelnytskyi_radar", "Хмельницкий / Старкон Радар", ChannelCategory.REGIONAL, "khmelnytskyi", 1.15f),
        ch("kropyvnytskyi_radar", "Кропивницкий Радар", ChannelCategory.REGIONAL, "kirovohrad", 1.1f),
        ch("mykolaiv_radar", "Николаев Монитор", ChannelCategory.REGIONAL, "mykolaiv", 1.15f),
        ch("rivne_radar", "Ровно / Луцк Монитор", ChannelCategory.REGIONAL, "rivne", 1.1f),
        ch("ternopil_radar", "Тернополь / Франковск Радар", ChannelCategory.REGIONAL, "ternopil", 1.1f),
        ch("kramatorsk_monitor", "Донбасс Монитор", ChannelCategory.REGIONAL, "donetsk", 1.15f)
    )
}
