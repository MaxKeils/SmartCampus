package ru.smartcampus.data

import ru.smartcampus.domain.CampusRepository
import ru.smartcampus.domain.Demo
import ru.smartcampus.domain.Failure
import ru.smartcampus.domain.Place
import ru.smartcampus.domain.PlaceKind
import ru.smartcampus.domain.Problem
import ru.smartcampus.domain.searchPlaces

/** Single catalogue shared by search, demo lessons and snapshot validation. */
internal object Directory {
    private fun ground(id: String, name: String) = Place(id, name, "1", 1, PlaceKind.Ground, routable = true)

    private val mappedRooms = BuildConfig.CAMPUS_ROOMS.split(',').map { number ->
        Place("1-$number", "1‑$number", "1", number.first().digitToInt(), routable = true)
    }
    val places = mappedRooms + listOf(
        ground("106", "Аудитория 1‑106"), ground("100", "Аудитория 1‑100А"), ground("128", "Аудитория 1‑128"),
        ground("eat", "Столовая"), ground("med", "Медпункт"), ground("wc", "Туалеты"),
        Place("city0", "Корпус №1", "1", 0, PlaceKind.City),
        Place("city1", "Корпус №2", "2", 0, PlaceKind.City),
        Place("city2", "Драмтеатр", "", 0, PlaceKind.City),
        Place("city3", "Фонтан", "", 0, PlaceKind.City),
    )
    private val byId = places.associateBy { it.id }
    private val aliases = mapOf(
        "eat" to listOf("еда", "обед", "кафе"),
        "med" to listOf("врач", "медицинский пункт"),
        "wc" to listOf("wc", "санузел"),
        "city0" to listOf("Московская, 36", "ВятГУ", "Главный корпус"),
        "city1" to listOf("Московская, 39", "ВятГУ"),
        "city2" to listOf("Драматический театр", "Театр"),
    )

    fun classroom(id: String): Place = requireNotNull(byId[id]?.takeIf { it.kind == PlaceKind.Room })
    fun search(query: String, filter: String) = searchPlaces(places, aliases, query, filter)
}

class LocalCampusRepository internal constructor(private val requests: DemoRequests) : CampusRepository {
    constructor() : this(DemoRequests())

    override val places: List<Place> = Directory.places

    override suspend fun search(query: String, filter: String, demo: Demo): Pair<List<Place>, Problem?> {
        if (!demo.offline) requests.request(Failure.Search, demo)?.let { return emptyList<Place>() to it }
        return Directory.search(query, filter) to null
    }

    override suspend fun route(id: String, demo: Demo): Problem? {
        val place = places.find { it.id == id && it.routable } ?: return Problem.Invalid
        return if (place.kind == PlaceKind.Room) requests.request(Failure.Path, demo) else null
    }
}
