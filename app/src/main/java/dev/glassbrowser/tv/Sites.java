package dev.glassbrowser.tv;

/** The start page: Russian sites by category. {name, address, logo, tile colour, glow, categories} */
final class Sites {
    static final String[][] CATS = {{"all", "Все сайты"}, {"film", "Кино и сериалы"}, {"tv", "ТВ и прямой эфир"}, {"news", "Новости"}, {"sport", "Спорт"}, {"shop", "Сервисы"}};
    static final String[][] ALL = {
            {"Кинопоиск", "https://hd.kinopoisk.ru/", "kinopoisk", "#000000", "#FF6A00", "film"},
            {"RUTUBE", "https://rutube.ru/", "rutube", "#FFFFFF", "#ED143B", "film tv"},
            {"VK Видео", "https://vkvideo.ru/", "vk", "#FFFFFF", "#FF2B42", "film tv sport"},
            {"Смотрим", "https://smotrim.ru/", "smotrim", "#1A0B2A", "#8A3BE0", "film tv news"},
            {"Иви", "https://www.ivi.ru/", "ivi", "#FFFFFF", "#F41A56", "film"},
            {"Okko", "https://okko.tv/", "okko", "#0E0618", "#6A2BFF", "film sport"},
            {"Wink", "https://wink.ru/", "wink", "#FFFFFF", "#FF5015", "film tv"},
            {"PREMIER", "https://premier.one/", "premier", "#141414", "#FFDD2D", "film"},
            {"START", "https://start.ru/", "start", "#FF0019", "#FF0019", "film"},
            {"KION", "https://kion.ru/", "kion", "#1C0820", "#D0105A", "film tv"},
            {"Первый канал", "https://www.1tv.ru/live", "ort", "#FFFFFF", "#0A5AA8", "tv news"},
            {"НТВ", "https://www.ntv.ru/air/", "ntv", "#FFFFFF", "#01C43A", "tv news"},
            {"Матч ТВ", "https://matchtv.ru/on-air", "match", "#000000", "#D9A441", "tv sport"},
            {"Лента.ру", "https://lenta.ru/", "lenta", "#000000", "#C9C9D2", "news"},
            {"РБК", "https://www.rbc.ru/", "rbc", "#FFFFFF", "#2A8088", "news"},
            {"Дзен", "https://dzen.ru/", "dzen", "#202022", "#C9C9D2", "news"},
            {"Чемпионат", "https://www.championat.com/", "champ", "#FFFFFF", "#FF4B12", "sport"},
            {"Sports.ru", "https://www.sports.ru/", "sports", "#161616", "#2BF0A8", "sport news"},
            {"Яндекс", "https://ya.ru/", "ya", "#FC401D", "#FC401D", "shop"},
            {"Госуслуги", "https://www.gosuslugi.ru/", "gos", "#FFFFFF", "#0D4CD3", "shop"},
            {"Ozon", "https://www.ozon.ru/", "ozon", "#FFFFFF", "#025BFF", "shop"},
            {"Wildberries", "https://www.wildberries.ru/", "wb", "#FF00FF", "#C800FF", "shop"},
            {"Авито", "https://www.avito.ru/", "avito", "#FFFFFF", "#04E061", "shop"},
            {"Википедия", "https://ru.wikipedia.org/", "wiki", "#FFFFFF", "#C9C9D2", "shop news"},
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
