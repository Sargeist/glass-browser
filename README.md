# Glass Browser

Браузер для Android TV под пульт: русские сайты на главном экране, курсор на стрелках, блокировка рекламы, встроенный VPN с российскими серверами (список с vpnobratno.info, OpenVPN на чистой Java).

- Движок: системный Chromium (Android WebView).
- Обновления: приложение читает `version.json` из ветки `main` и ставит APK, указанный в нём.
- Сборка: JDK 17, `gradle assembleRelease -PksFile=<путь к keystore.properties>`. Ключи подписи в репозиторий не кладутся.

Выпуск новой версии: поднять `versionCode` и `versionName` в `app/build.gradle`, собрать, заменить `GlassBrowser.apk` и `version.json`.
