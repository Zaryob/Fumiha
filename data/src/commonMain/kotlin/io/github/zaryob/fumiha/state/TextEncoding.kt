package io.github.zaryob.fumiha.state

/** The ways a plain text file's letters can be said to be written, the one every reader starts with first. */
val textEncodings = listOf("UTF-8", "Windows-1254", "ISO-8859-9")

/** How a text file is read: as was chosen for that book, else as was chosen for all of them before a book had a choice of its own. */
fun textEncoding(ofBook: String?, forAll: String?): String =
    ofBook?.takeIf { it in textEncodings } ?: forAll?.takeIf { it in textEncodings } ?: textEncodings.first()
