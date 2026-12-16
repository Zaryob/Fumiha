package io.github.zaryob.fumiha.data

import java.io.Reader
import java.io.Writer

fun LibraryBackup.writeTo(output: Writer): Unit = output.use { writer ->
    writer.write(toJson())
}

fun LibraryBackup.Companion.readFrom(input: Reader): LibraryBackup = input.use { reader ->
    fromJson(reader.readText())
}
