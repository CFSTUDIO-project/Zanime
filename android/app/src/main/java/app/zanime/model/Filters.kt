package app.zanime.model

/**
 * The filter values offered in search, spelled as the catalog source spells them.
 * Adult genres are never offered. CI checks these names against the live source.
 */
object CatalogFilters {
    val genres = listOf(
        "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Horror", "Mahou Shoujo", "Mecha", "Music",
        "Mystery", "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller",
    )
    val tags = listOf(
        "Isekai", "Reincarnation", "Villainess", "Dungeon", "Survival", "Martial Arts", "Historical",
        "Crime", "Tragedy", "Parody",
    )
    val animeFormats = listOf("TV", "TV_SHORT", "MOVIE", "OVA", "ONA", "SPECIAL")
    val comicFormats = listOf("MANGA", "NOVEL", "ONE_SHOT")
    val countries = listOf("JP", "KR", "CN")
}
