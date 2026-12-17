<p align="center">
  <img width="100px" height="100px" src="docs/icon.png" alt="Anixart Desktop">
</p>

### Anixart Desktop

Неофициальный клиент Anixart, разработанный нативно для Windows.
Упрощённая Lite-версия приложения Anixart.

### Установщик

Нужна 64-битная Windows 10 или 11.

При первом запуске Windows может показать SmartScreen — нажмите «Подробнее», затем «Выполнить в любом случае». Сверить файл можно по контрольной сумме из `BUILD_INFO.txt`.

<p align="center">
  <a href="https://github.com/Mosqu1tto/anixart-desktop/releases/latest">[ СКАЧАТЬ ]</a>
</p>

### Функции приложения

- Вход в общий аккаунт Anixart: QR-код с телефона или почта с паролем
- Каталог, поиск, расписание выхода серий и топы
- Закладки, списки и история просмотра
- Просмотр во встроенном плеере с выбором озвучки и качества
- Улучшение картинки [Anime4K](https://github.com/bloc97/Anime4K) прямо в плеере
- Загрузка серий на компьютер и просмотр без интернета
- Профиль со статистикой и друзьями
- Лента каналов, записи, комментарии и ответы
- Оценки релизов и коллекции
- Альтернативное соединение, если провайдер блокирует сервер Anixart

### Скриншоты

![Главная](docs/main.jpg)

<details>
<summary>Ещё скриншоты</summary>

![Релиз](docs/release.jpg)
![Профиль](docs/profile.jpg)
![Лента](docs/feed.jpg)
![Оценки](docs/ratings.jpg)

</details>

### Стек

- **Kotlin Multiplatform** + **Compose Multiplatform** (десктоп, JVM)
- **libmpv** — встроенный видеоплеер (через JNA)
- **Ktor** и `java.net.http` — сеть
- **Coil 3** — загрузка и кэш обложек
- **Anime4K** — улучшение картинки через GLSL-шейдеры mpv

### Зачем? Почему?

Делалось для домашнего пользования и для тех, кто всё время проводит за ПК. Фанатский проект, не связан с командой Anixart.

<p align="center">
  <img src="https://img.shields.io/github/v/release/Mosqu1tto/anixart-desktop?style=flat-square&color=000000" alt="release">
  <img src="https://img.shields.io/github/last-commit/Mosqu1tto/anixart-desktop?display_timestamp=committer&style=flat-square&color=000000" alt="last commit">
</p>
