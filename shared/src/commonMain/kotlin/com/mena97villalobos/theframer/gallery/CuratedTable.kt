package com.mena97villalobos.theframer.gallery

/**
 * The artworks of [table], a list that comes with the app: one work a line, its cells divided by " | ". [work] reads
 * the cells of one line in order.
 */
internal fun curatedArtworks(table: String, work: (cells: Iterator<String>) -> Artwork): List<Artwork> =
    table.trim().lines().map { line -> work(line.split(" | ").iterator()) }
