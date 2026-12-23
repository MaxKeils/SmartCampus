package ru.smartcampus.domain

private val separators = Regex("""[\s\p{Z}№·.,\p{Pd}]+""")
private val roomPrefix = Regex("""^ауд(?:итория)?(?=\d)""")

fun normalizeQuery(raw: String): String = raw.lowercase()
    .replace(separators, "")
    .replace(roomPrefix, "")
    .replace('a', 'а')
    .replace('b', 'б')
    .replace('v', 'в')
    .replace('ё', 'е')

fun searchPlaces(
    places: List<Place>,
    aliases: Map<String, List<String>>,
    query: String,
    filter: String,
): List<Place> {
    val text = normalizeQuery(query)
    if (text.isEmpty() && filter.isEmpty()) return emptyList()
    return places.filter { place ->
        if (filter.isNotEmpty() && (place.kind == PlaceKind.City || place.building != filter)) {
            return@filter false
        }
        normalizeQuery(place.name).contains(text) ||
            aliases[place.id].orEmpty().any { normalizeQuery(it).contains(text) }
    }
}

fun List<Recent>.withSelection(recent: Recent): List<Recent> {
    val key = normalizeQuery(recent.query)
    if (key.isEmpty()) return this
    val retained = filterNot { it.filter == recent.filter && normalizeQuery(it.query) == key }
    return (listOf(recent.copy(query = recent.query.trim())) + retained).take(4)
}
