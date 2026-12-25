package com.mena97villalobos.theframer.gallery

private val Children = Regex("""\b(boys?|girls?|child(ren)?|youths?)\b""", RegexOption.IGNORE_CASE)
private val Undressed =
    Regex("""\b(bath(e|es|ing|ers?)|swim(ming|mers?)|nudes?|naked|undress(ed|ing))\b""", RegexOption.IGNORE_CASE)

/**
 * Whether the title speaks of children who bathe or are undressed. Museums have such works and their searches return
 * them; this app leaves them out, because its pictures end up on a living-room wall. The title is all there is to go
 * by. "The Child's Bath" stays: Cassatt's child is being washed in its mother's lap.
 */
internal val Artwork.isOfUndressedChildren: Boolean get() = Children in title && Undressed in title
