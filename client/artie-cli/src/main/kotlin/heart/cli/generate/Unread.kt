package heart.cli.generate

/*
 * What a Kotlin script reads. A value kept outside the loops is declared for the statements that read it; when every
 * one of them is read in a loop instead, from the entry the loop is at, the declaration is read by nothing and is left
 * out (walk 11 of frost night).
 */

/** [lines] as code alone: each string's text gone but the references in it, each comment gone. */
internal fun codeOf(lines: List<String>): List<String> = lines.map { line ->
    STRING.replace(line) { string -> TEMPLATE.findAll(string.value).joinToString(" ") { it.value } }
        .substringBefore("//")
}

/** Whether [code], as [codeOf] gives it, reads [name]. */
internal fun reads(code: List<String>, name: String): Boolean {
    val read = Regex("""(?<![\w.])${Regex.escape(name)}\b""")
    return code.any { read.containsMatchIn(it) }
}

/** A string, triple-quoted or not. */
private val STRING = Regex(""""{3}[\s\S]*?"{3}|"(?:[^"\\]|\\.)*"""")

/** A reference in a string: `${volume}`, `$volume`. */
private val TEMPLATE = Regex("""\$\{[^}]*}|\$\w+""")
