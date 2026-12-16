package com.codelink.app

/** Keeps the selected terminal's deltas while no Activity is displaying them. */
class OutputCache {
    private var selected = ""
    private var text = ""

    fun accept(id: String, chunk: String, reset: Boolean) {
        text = if (reset || selected != id) chunk else text + chunk
        selected = id
        if (text.length > 120_000) text = text.takeLast(100_000)
    }

    fun text(): String = text

    fun clear() {
        selected = ""
        text = ""
    }
}
