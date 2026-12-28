package io.rustlemaples.miprint.document

expect fun readZipEntries(bytes: ByteArray): Map<String, ByteArray>

expect fun decodeTextAuto(bytes: ByteArray): String
