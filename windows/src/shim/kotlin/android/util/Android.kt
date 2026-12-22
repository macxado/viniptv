package android.util

/* Las dos únicas clases de Android que usa el código común. */
typealias JsonReader = com.google.gson.stream.JsonReader
typealias JsonToken = com.google.gson.stream.JsonToken
object Log { fun i(tag: String, s: String) = System.err.println("[$tag] $s") }
