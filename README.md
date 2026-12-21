# Tune

Музыка из YouTube в вашей медиатеке на Android. Слушайте сразу или сохраняйте
песни с обложкой и играйте их без интернета. Интерфейс в стиле iOS 26 с настоящим
Liquid Glass, написан на Kotlin и Jetpack Compose. Работает на телефонах,
планшетах и экранах автомобилей.

## Скачать

Последняя версия: **[Tune 1.3.4](https://github.com/UmarTuranov/tune/releases/tag/v1.3.4)**

| Файл | Для каких устройств |
|---|---|
| [tune-1.3.4-arm64-v8a.apk](https://github.com/UmarTuranov/tune/releases/download/v1.3.4/tune-1.3.4-arm64-v8a.apk) | почти все телефоны и планшеты последних лет |
| [tune-1.3.4-armeabi-v7a.apk](https://github.com/UmarTuranov/tune/releases/download/v1.3.4/tune-1.3.4-armeabi-v7a.apk) | старые 32-битные устройства |

Все версии лежат на странице [Releases](https://github.com/UmarTuranov/tune/releases).
Нужен Android 8.0 или новее, а эффект стекла работает с Android 12.
Обновлять вручную не нужно: приложение само находит новую версию,
скачивает её в фоне и предлагает установить.

## Возможности

- **Поиск и загрузка.** Ищите песню по названию прямо в приложении или вставьте ссылку.
  Ещё быстрее нажать в YouTube «Поделиться» → Tune: песня сохранится сама.
  Форматы AAC, MP3 и Opus, с обложкой. Загрузка идёт в фоне и показывает уведомление с прогрессом.
- **Слушать без скачивания.** Можно включить песню из поиска или рекомендаций сразу,
  а сохранить потом одной кнопкой.
- **Для тебя.** Миксы YouTube по песням из вашей медиатеки. Добавляйте по одной
  или нажмите «Добавить всё».
- **Медиатека.** Поиск, перемешивание, избранное, переименование, удаление
  и счётчик прослушиваний.
- **Плейлисты.** Свои плейлисты и умный плейлист «Избранное».
- **Плеер.**
  - Цвета берутся из обложки, фон живой.
  - Эквалайзер, кроссфейд между треками, плавные пауза и запуск.
  - Играет в фоне, управляется из шторки и с экрана блокировки.
- **Планшеты и автомобили.** Слева боковая панель вкладок, справа постоянный плеер.
  Контент растягивается на весь экран без пустых полей.

## Скриншоты

### Телефон

| Медиатека | Плеер | Для тебя | Поиск | Плейлисты |
|:---:|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/phone/library.png" width="160"> | <img src="docs/screenshots/phone/player.png" width="160"> | <img src="docs/screenshots/phone/for-you.png" width="160"> | <img src="docs/screenshots/phone/search.png" width="160"> | <img src="docs/screenshots/phone/playlists.png" width="160"> |

### Планшет

<img src="docs/screenshots/tablet/library.png" width="820">

| Для тебя | Плеер на весь экран |
|:---:|:---:|
| <img src="docs/screenshots/tablet/for-you.png" width="400"> | <img src="docs/screenshots/tablet/player.png" width="400"> |

## Технологии

Jetpack Compose · [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) (backdrop) ·
[youtubedl-android](https://github.com/JunkFood02/youtubedl-android) (yt-dlp и FFmpeg прямо на телефоне) ·
Media3 · Room · WorkManager · Coil

Стеклянные компоненты в `ui/glass` взяты из каталога AndroidLiquidGlass и доработаны (Apache-2.0).

## Сборка

```bash
./gradlew :app:assembleDebug
```

Нужны Android SDK 36 и JDK 17.

## Выпуск новой версии

```bash
scripts/release.sh 1.3.4 "Что изменилось"
```

Скрипт выполняет четыре шага:

1. поднимает версию;
2. собирает подписанные APK для arm64-v8a и armeabi-v7a;
3. ставит тег;
4. публикует релиз на GitHub.

Установленные приложения предложат обновление при следующем запуске.

Ключи подписи хранятся в `~/.gradle/gradle.properties` и в репозиторий не попадают:
`TUNE_STORE_FILE`, `TUNE_STORE_PASSWORD`, `TUNE_KEY_ALIAS`, `TUNE_KEY_PASSWORD`.

## Важно

Скачивание с YouTube может нарушать его условия использования. Используйте приложение только в личных целях.
