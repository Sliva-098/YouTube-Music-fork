package com.ytmusic.fork.data.wave

enum class WaveMood(val label: String, val ruKeywords: List<String>, val enKeywords: List<String>) {
    ANY("Любое", emptyList(), emptyList()),
    ENERGETIC(
        "Энергичное",
        listOf("энергичная музыка", "драйвовые треки", "заряд энергии микс", "мощный бит"),
        listOf("high energy music", "hype workout hits", "adrenaline electronic", "upbeat bass boost")
    ),
    UPBEAT(
        "Бодрое",
        listOf("бодрая музыка", "бодрые хиты", "для хорошего настроения", "позитивный микс"),
        listOf("feel good upbeat hits", "energetic pop vibes", "morning boost music", "uplifting indie pop")
    ),
    HAPPY(
        "Весёлое",
        listOf("весёлая музыка", "танцевальные хиты", "летние треки", "клубный позитив"),
        listOf("happy dance pop", "summer party hits", "feel good dance", "joyful pop songs")
    ),
    CALM(
        "Спокойное",
        listOf("спокойная музыка", "чилл треки", "расслабляющая музыка", "вечерний чилл"),
        listOf("chill acoustic vibes", "calm ambient chillout", "relaxing indie chill", "soft evening chill")
    ),
    SAD(
        "Грустное",
        listOf("грустная музыка", "лирические треки", "меланхоличный инди", "душевные песни"),
        listOf("melancholic indie songs", "sad emotional ballads", "late night sad vibes", "heartbreak indie")
    ),
    DARK(
        "Мрачное",
        listOf("мрачный фонк", "пост панк русский", "дарквейв атмосфера", "ночной андеграунд"),
        listOf("dark phonk drift", "darkwave synth", "moody dark electronic", "goth post punk")
    ),
    FOCUS(
        "Фокус",
        listOf("музыка для фокуса", "глубокая концентрация", "лоу фай для работы", "инструментальный фокус"),
        listOf("deep focus electronic", "lofi study beats", "coding synthwave focus", "minimal focus music")
    )
}

enum class WaveActivity(val label: String, val ruKeywords: List<String>, val enKeywords: List<String>) {
    ANY("Любое", emptyList(), emptyList()),
    WORKOUT(
        "Тренировка",
        listOf("музыка для тренировки", "спортзал фонк рэп", "бег энергичная музыка"),
        listOf("gym workout music", "hard training phonk", "running high bpm")
    ),
    DRIVING(
        "В дороге",
        listOf("музыка в машину", "ночная трасса треки", "басс в авто"),
        listOf("night drive synthwave", "car bass music", "road trip hits")
    ),
    WORK(
        "Работа / Учёба",
        listOf("музыка для работы", "спокойный бит учёба", "эмбиент концентрация"),
        listOf("work productivity beats", "deep work ambient", "study lofi hip hop")
    ),
    PARTY(
        "Вечеринка",
        listOf("вечеринка хиты", "клубная музыка", "танцевальный микс"),
        listOf("club dance party", "edm festival bangers", "house party hits")
    ),
    WALK(
        "Прогулка",
        listOf("музыка для прогулки", "городской вайб", "атмосферный инди"),
        listOf("city walk indie vibes", "aesthetic walk playlist", "sunset chill pop")
    ),
    SLEEP(
        "Перед сном",
        listOf("музыка для сна", "спокойный эмбиент ночь", "тихая акустика"),
        listOf("sleep ambient music", "soft piano night", "dreamy chillout")
    )
}

enum class WaveCharacter(
    val label: String,
    val description: String,
    val mmrLambda: Double,
    val noveltyBonus: Double,
    val affinityWeight: Double
) {
    BALANCED(
        label = "Сбалансированное",
        description = "Микс вкуса и свежих открытий",
        mmrLambda = 0.60,
        noveltyBonus = 2.6,
        affinityWeight = 0.85
    ),
    DISCOVERY(
        label = "Открытия",
        description = "Максимум новых незнакомых треков",
        mmrLambda = 0.38,
        noveltyBonus = 4.8,
        affinityWeight = 0.35
    ),
    POPULAR(
        label = "Популярное",
        description = "Чарты и главные хиты сейчас",
        mmrLambda = 0.65,
        noveltyBonus = 2.0,
        affinityWeight = 0.55
    ),
    FAVORITES(
        label = "Любимое",
        description = "Опора на ваши лайки и любимых артистов",
        mmrLambda = 0.78,
        noveltyBonus = 0.6,
        affinityWeight = 1.45
    ),
    NEW_RELEASES(
        label = "Новинки",
        description = "Свежие релизы 2025–2026 года",
        mmrLambda = 0.48,
        noveltyBonus = 4.0,
        affinityWeight = 0.50
    )
}

enum class WaveLanguage(val label: String) {
    ANY("Любой"),
    RUSSIAN("Русский"),
    FOREIGN("Иностранный"),
    INSTRUMENTAL("Без слов")
}

enum class WaveGenre(val label: String, val ruKeywords: List<String>, val enKeywords: List<String>) {
    ANY("Любой", emptyList(), emptyList()),
    PHONK_ELECTRONIC(
        "Фонк / Электро",
        listOf("фонк", "электронная музыка", "хаус техно"),
        listOf("phonk", "electronic house", "drum and bass", "synthwave")
    ),
    HIPHOP(
        "Рэп / Хип-хоп",
        listOf("русский рэп", "хип хоп новинки", "трэп биты"),
        listOf("hip hop trap", "rap hits", "boom bap")
    ),
    POP(
        "Поп",
        listOf("русский поп", "поп хиты", "современная поп музыка"),
        listOf("pop hits", "alt pop", "dance pop")
    ),
    ROCK(
        "Рок / Метал",
        listOf("русский рок", "альтернативный рок", "пост панк"),
        listOf("alternative rock", "modern metal", "indie rock")
    ),
    INDIE(
        "Инди",
        listOf("русское инди", "инди поп", "инди электроника"),
        listOf("indie pop", "dream pop", "bedroom pop")
    ),
    LOFI_CHILL(
        "Лоу-фай / Чилл",
        listOf("лоу фай", "чиллхоп", "эмбиент"),
        listOf("lofi hip hop", "chillhop", "downtempo chill")
    ),
    JAZZ_CLASSICAL(
        "Джаз / Классика",
        listOf("джаз музыка", "неоклассика пианино"),
        listOf("modern jazz", "neoclassical piano", "nu jazz")
    )
}

enum class WaveFreshness(val label: String, val cooldownHours: Long) {
    NORMAL("24 часа", 24L),
    STRICT("7 дней", 168L),
    ULTRA("Без повторов (30д)", 720L)
}

data class WaveConfig(
    val mood: WaveMood = WaveMood.ANY,
    val activity: WaveActivity = WaveActivity.ANY,
    val character: WaveCharacter = WaveCharacter.BALANCED,
    val language: WaveLanguage = WaveLanguage.ANY,
    val genre: WaveGenre = WaveGenre.ANY,
    val freshness: WaveFreshness = WaveFreshness.STRICT
) {
    fun summaryText(): String {
        val parts = mutableListOf<String>()
        if (mood != WaveMood.ANY) parts.add(mood.label)
        if (activity != WaveActivity.ANY) parts.add(activity.label)
        if (genre != WaveGenre.ANY) parts.add(genre.label)
        if (language != WaveLanguage.ANY) parts.add(language.label)
        if (character != WaveCharacter.BALANCED || parts.isEmpty()) {
            parts.add(character.label)
        }
        return parts.joinToString(" • ")
    }

    val hasActiveFilters: Boolean
        get() = mood != WaveMood.ANY ||
            activity != WaveActivity.ANY ||
            genre != WaveGenre.ANY ||
            language != WaveLanguage.ANY ||
            character != WaveCharacter.BALANCED
}
