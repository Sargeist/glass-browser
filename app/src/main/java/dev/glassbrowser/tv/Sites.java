package dev.glassbrowser.tv;

/** The start page: Russian sites by category. {name, address, colour, categories} */
final class Sites {
    static final String[][] CATS = {{"all", "Все", "all"}, {"film", "Кино", "film"}, {"tv", "ТВ", "tv"}, {"news", "Новости", "news"}, {"sport", "Спорт", "ball"}, {"shop", "Сервисы", "bag"}};
    static final String[][] ALL = {
            {"Кинопоиск", "https://hd.kinopoisk.ru/", "#FF5500", "film"},
            {"RUTUBE", "https://rutube.ru/", "#1B2A6B", "film tv"},
            {"VK Видео", "https://vkvideo.ru/", "#0A6CFF", "film tv sport"},
            {"Смотрим", "https://smotrim.ru/", "#3A2BD6", "film tv news"},
            {"Яндекс", "https://ya.ru/", "#D92B1C", "shop"},
            {"Иви", "https://www.ivi.ru/", "#C4123F", "film"},
            {"Okko", "https://okko.tv/", "#5A1FC4", "film sport"},
            {"Wink", "https://wink.ru/", "#E0561A", "film tv"},
            {"PREMIER", "https://premier.one/", "#23262E", "film"},
            {"START", "https://start.ru/", "#B3202A", "film"},
            {"KION", "https://kion.ru/", "#4A2A9C", "film tv"},
            {"Первый канал", "https://www.1tv.ru/live", "#1C4FA0", "tv news"},
            {"НТВ", "https://www.ntv.ru/air/", "#1E7A46", "tv news"},
            {"Матч ТВ", "https://matchtv.ru/on-air", "#C2401A", "tv sport"},
            {"Лента.ру", "https://lenta.ru/", "#2B2E36", "news"},
            {"РБК", "https://www.rbc.ru/", "#147A5C", "news"},
            {"Дзен", "https://dzen.ru/", "#26262B", "news"},
            {"Чемпионат", "https://www.championat.com/", "#17406E", "sport"},
            {"Sports.ru", "https://www.sports.ru/", "#1F5FA8", "sport news"},
            {"Госуслуги", "https://www.gosuslugi.ru/", "#1B59B5", "shop"},
            {"Ozon", "https://www.ozon.ru/", "#0B55E0", "shop"},
            {"Wildberries", "https://www.wildberries.ru/", "#8A1E9C", "shop"},
            {"Авито", "https://www.avito.ru/", "#1E8A54", "shop"},
            {"Википедия", "https://ru.wikipedia.org/", "#3A3F4B", "shop news"},
    };

    /** Ad and tracker hosts that only slow pages down on a TV. */
    static final String[] ADS = {"doubleclick.net", "googlesyndication.com", "googleadservices.com", "google-analytics.com", "googletagmanager.com", "adservice.google.com",
            "mc.yandex.ru", "an.yandex.ru", "yandexadexchange.net", "adfox.ru", "ads.adfox.ru", "top-fwz1.mail.ru", "ad.mail.ru", "rs.mail.ru", "tns-counter.ru", "criteo.com", "criteo.net",
            "taboola.com", "outbrain.com", "adriver.ru", "between-digital.com", "buzzoola.com", "relap.io", "adhigh.net", "scorecardresearch.com", "hotjar.com", "amazon-adsystem.com",
            "adnxs.com", "rubiconproject.com", "pubmatic.com", "smartadserver.com", "mgid.com", "marketgid.com", "luxup.ru", "popads.net", "popcash.net", "exoclick.com", "propellerads.com"};

    static boolean ad(String host) {
        if (host == null) return false;
        for (String a : ADS) if (host.equals(a) || host.endsWith("." + a)) return true;
        return false;
    }
}
