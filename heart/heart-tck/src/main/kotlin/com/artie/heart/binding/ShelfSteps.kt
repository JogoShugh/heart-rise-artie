package com.artie.heart.binding

import com.artie.heart.fixtures.Shelf
import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given

/** The shelves a scenario sets up in the shelf server. */
class ShelfSteps(private val store: ShelfStore) {

    @Given("these shelves in the shelf server")
    fun shelves(table: DataTable) {
        store.shelves.clear()
        table.asMaps().forEach { row ->
            val id = row.getValue("id").toLong()
            val tags = row.getValue("tags").split(",").map { it.trim() }.filter { it.isNotEmpty() }
            store.shelves[id] = Shelf(id, row.getValue("label"), row.getValue("price").toInt(), tags, version = 1)
        }
    }
}
