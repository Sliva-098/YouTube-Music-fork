# YouTube Music Fork

Лёгкий Android-клиент для YouTube Music с «Моей волной», фоновым воспроизведением и офлайн-скачиванием.

[![Download APK](https://img.shields.io/badge/Скачать-APK%20v1.0.0-FF0033?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Sliva-098/YouTube-Music-fork/releases/latest)
[![Android 9+](https://img.shields.io/badge/Android-9.0%2B-1E1E24?style=for-the-badge)](https://github.com/Sliva-098/YouTube-Music-fork/releases)

---

<p align="center">
  <img src="docs/media/showcase.gif" alt="Превью" width="230" />
</p>

| Плеер и «Волна по треку» | «Моя волна» | Настройка потока |
| :---: | :---: | :---: |
| <img src="docs/media/player.png" alt="Плеер" width="220" /> | <img src="docs/media/wave.png" alt="Моя волна" width="220" /> | <img src="docs/media/wave_settings.png" alt="Настройка волны" width="220" /> |
| Свайп обложек, тексты песен и запуск похожих в 1 тап | Персональный поток и 8 живых фонов под ритм | Фильтры по настроению, занятию, жанру и языку |

---

## Что умеет

- **Фоновая работа** — играет с выключенным экраном, управление из шторки и с наушников.
- **«Моя волна» и «Волна по треку»** — бесконечный поток под вкус, настройки настроения и подбор похожих по одной песне.
- **Офлайн-режим** — скачивание треков в папку `Music/YTMusicFork` и полное удаление с устройства.
- **Google-аккаунт и гость** — синхронизация лайков с YouTube Music или локальный режим без входа.
- **5 тем и 8 визуалов** — включая чистую AMOLED-тему без анимаций для экономии батареи.
- **Чистый звук** — Opus 160–256 kbps с поддержкой системного эквалайзера и Dolby Atmos.

## Установка

1. Скачай `YTMusicFork-v1.0.0.apk` в разделе **[Releases](https://github.com/Sliva-098/YouTube-Music-fork/releases/latest)**.
2. Установи APK на телефон (Android 9.0+).
3. Выбери вход через Google или гостевой режим.

> **Для Xiaomi (HyperOS / MIUI), Honor, Oppo и Realme:**  
> Система может останавливать музыку в фоне через ~20 минут. Открой в приложении **Профиль → Фоновая работа (для Xiaomi / HyperOS)** и выбери **«Без ограничений»**.

<details>
<summary>Сборка из исходников</summary>

```bash
git clone https://github.com/Sliva-098/YouTube-Music-fork.git
cd YouTube-Music-fork
gradle assembleRelease
```

</details>
