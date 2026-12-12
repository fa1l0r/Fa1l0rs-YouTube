# Fa1l0r’s YouTube

Неофициальное приложение для Android TV 12, armeabi-v7a. Проект не связан с Google или YouTube.

[Скачать подписанный APK в Releases](https://github.com/fa1l0r/Fa1l0rs-YouTube/releases/latest). Для перехода с 1.4–1.7 установите APK поверх старой версии. Начиная с 1.7.1 откройте «Обновить приложение» в боковом меню. Вход в GitHub не требуется. Установка подтверждается в Android. Резервный способ доступен через «Настройки» → «Обновления приложения» → «Открыть файл APK или ZIP».

Встроенный клиент получает update.json из последнего выпуска, проверяет размер и SHA-256 APK, идентификатор пакета, версию и совпадение сертификата с установленной сборкой. Отпечаток SHA-256 сертификата `EA961601FB95C6A41AC37B0AC311AB7423177A8D8E65DF6F43C4A305E47763F3`.

## Исходный код и сборка

В каждом выпуске sources.tar.gz содержит исходники интеграции, исходные проекты с подмодулями и сценарии сборки. Изменения интеграции распространяются по GNU GPL v3. Файл tv/install.py применяет изменения к чистым исходникам. Версии инструментов, внешние зависимости и команды приведены в [.github/workflows/fa1l0r.yml](.github/workflows/fa1l0r.yml). Для собственной сборки используйте свой ключ Android. Приватный ключ выпусков не входит в исходники.

- [SmartTube 32.80s](https://github.com/yuliskov/SmartTube/tree/41fbc7c60ee28e6f13cee74ff630dac6df2724bf) и его SharedModules и MediaServiceCore, MIT, copyright 2020-present yuliskov.
- [v2rayNG 2.3.15](https://github.com/2dust/v2rayNG/tree/57907cf354d9769200ed4717b4430d605abe0952), GNU GPL v3. Файлы fmt, dto, enums, extension, util и core адаптируются в tv/install.py.
- [AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite/tree/2ffe5f794a32ba15b122e177b5acffc6f11c4959), LGPL v3, с дополнительным tv/protect.go для VpnService.protect.
- [Xray-core](https://github.com/XTLS/Xray-core/tree/a4a3dff5b20c) под MPL 2.0. Версии модулей Go определены в go.mod и go.sum AndroidLibXrayLite.
- ZXing Core 3.5.3, Apache License 2.0. Локальная генерация QR-кода для входа.

VPN работает для всего устройства. Используйте только доверенные серверы и подписки. При ручном отключении автозапуск приостанавливается до ручного подключения или явного включения автозапуска.
