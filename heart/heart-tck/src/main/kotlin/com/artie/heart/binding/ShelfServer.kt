package com.artie.heart.binding

import com.artie.heart.Acted
import com.artie.heart.HeartResource
import com.artie.heart.Layers
import com.artie.heart.Match
import com.artie.heart.ResourceNotFoundException
import com.artie.heart.fixtures.FindItems
import com.artie.heart.fixtures.Shelf
import com.artie.heart.fixtures.Shelves
import java.util.concurrent.ConcurrentHashMap

/** The shelves a binding's test server holds. */
class ShelfStore {
    val shelves = ConcurrentHashMap<Long, Shelf>()
}

/**
 * Beside the lamp, a type with an act for every method, a QUERY among them (query-acts.feature): a shelf's
 * find-items finds the shelves, itself among them, holding items with every tag asked for, priced at most as asked.
 */
object ShelfServer {
    fun resource(store: ShelfStore): HeartResource<Shelf, String> = HeartResource(
        layers = Layers(Shelves.type(Shelves.profile("store"))),
        load = { id -> store.shelves[id] ?: throw ResourceNotFoundException("no shelf $id") },
        perform = { shelf, _, _ -> Acted(shelf) },
        query = { _, _, input ->
            val asked = input.bind(FindItems::class.java)
            val most = asked.most ?: Int.MAX_VALUE
            store.shelves.values.sortedBy { it.id }
                .filter { shelf -> asked.tags.orEmpty().all { it in shelf.tags } }
                .filter { shelf -> shelf.price <= most }
                .map { Match("/shelves/${it.id}", it.label) }
        },
        // Beside its matches, the answer names their labels, as a garden's names its cells to water.
        alongside = { _, _, matches -> mapOf("labels" to matches.joinToString(", ") { it.title }) },
    )
}
