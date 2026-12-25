package io.github.amirgamet1144.imagegrab.domain.model

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.select.QueryParser
import java.util.Locale
import java.util.UUID

/**
 * Lightweight, gallery-dl inspired declarative JSON recipe for extracting images
 * and pagination links from custom gallery layouts with zero code execution.
 */
data class SiteRecipe(
    val id: String,
    val name: String,
    val domainPattern: String,
    val imageSelector: String = "",
    val originalAttr: String = "",
    val nextPageSelector: String = "",
    val headers: Map<String, String> = emptyMap(),
    val enabled: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("domainPattern", domainPattern)
        put("imageSelector", imageSelector)
        put("originalAttr", originalAttr)
        put("nextPageSelector", nextPageSelector)
        put("enabled", enabled)
        val headersObj = JSONObject()
        headers.forEach { (k, v) -> headersObj.put(k, v) }
        put("headers", headersObj)
    }
}

sealed interface RecipeParseResult {
    data class Success(val recipes: List<SiteRecipe>) : RecipeParseResult
    data class Error(val message: String) : RecipeParseResult
}

/**
 * Validates declarative SiteRecipe definitions strictly:
 * - No code execution, no eval, no reflection.
 * - Safe domainPattern matching (glob or bounded non-backtracking regex).
 * - Blocks dangerous or CRLF-containing headers.
 */
object SiteRecipeValidator {

    private const val MAX_PATTERN_LEN = 160
    private const val MAX_SELECTOR_LEN = 256
    private const val MAX_HEADERS = 16
    private val BLOCKED_HEADERS = setOf("host", "content-length", "transfer-encoding", "cookie", "connection")
    private val VALID_HEADER_NAME = Regex("""^[A-Za-z0-9\-_]{1,64}$""")
    private val VALID_ATTR_NAME = Regex("""^[A-Za-z0-9\-_:]{1,64}$""")
    // Reject obvious alternation duplication like (a|a)+
    private val UNSAFE_ALTERNATION_PATTERN = Regex("""\(([^()|]+)\|\1\)(?:[+*]|\{\d+,?\d*\})""")

    fun sanitizeHeaders(raw: Map<String, String>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((k, v) in raw) {
            if (out.size >= MAX_HEADERS) break
            val name = k.trim()
            val value = v.trim()
            if (!VALID_HEADER_NAME.matches(name)) continue
            if (name.lowercase(Locale.ROOT) in BLOCKED_HEADERS) continue
            if (value.isEmpty() || value.length > 512) continue
            if (value.any { it == '\r' || it == '\n' || it == '\u0000' }) continue
            out[name] = value
        }
        return out
    }

    fun isSafeDomainPattern(pattern: String): Boolean {
        val p = pattern.trim()
        if (p.isBlank() || p.length > MAX_PATTERN_LEN) return false
        if (p.any { it == '\r' || it == '\n' || it == '\u0000' }) return false
        if (hasNestedQuantifier(p) || UNSAFE_ALTERNATION_PATTERN.containsMatchIn(p)) return false
        return if (looksLikeRegex(p)) {
            runCatching { Regex(p, RegexOption.IGNORE_CASE) }.isSuccess
        } else {
            true
        }
    }

    fun matchesDomain(recipe: SiteRecipe, hostOrUrl: String): Boolean {
        val pattern = recipe.domainPattern.trim()
        if (!recipe.enabled || pattern.isBlank() || !isSafeDomainPattern(pattern)) return false
        val host = hostOrUrl.trim().lowercase(Locale.ROOT)
            .removePrefix("https://").removePrefix("http://")
            .substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
            .removePrefix("www.")
        if (host.isBlank()) return false

        return if (looksLikeRegex(pattern)) {
            runCatching { Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(host) }.getOrDefault(false)
        } else {
            val norm = pattern.lowercase(Locale.ROOT).removePrefix("www.")
            if (norm.startsWith("*.")) {
                val suffix = norm.removePrefix("*.")
                host == suffix || host.endsWith(".$suffix")
            } else {
                host == norm || host.endsWith(".$norm")
            }
        }
    }

    private fun looksLikeRegex(pattern: String): Boolean =
        pattern.contains('^') || pattern.contains('$') || pattern.contains('[') ||
            pattern.contains('(') || pattern.contains('|') || pattern.contains('\\') ||
            (pattern.contains('*') && !pattern.startsWith("*."))

    fun validate(recipe: SiteRecipe): String? {
        if (recipe.name.isBlank() || recipe.name.length > 80) {
            return "Recipe name must be 1–80 characters."
        }
        if (!isSafeDomainPattern(recipe.domainPattern)) {
            return "Invalid or unsafe domainPattern."
        }
        if (recipe.imageSelector.length > MAX_SELECTOR_LEN || hasControl(recipe.imageSelector) ||
            (recipe.imageSelector.isNotBlank() && !isValidCssSelector(recipe.imageSelector))
        ) {
            return "Invalid imageSelector syntax."
        }
        if (recipe.nextPageSelector.length > MAX_SELECTOR_LEN || hasControl(recipe.nextPageSelector) ||
            (recipe.nextPageSelector.isNotBlank() && !isValidCssSelector(recipe.nextPageSelector))
        ) {
            return "Invalid nextPageSelector syntax."
        }
        if (recipe.originalAttr.isNotBlank() && !VALID_ATTR_NAME.matches(recipe.originalAttr.trim())) {
            return "Invalid originalAttr."
        }
        if (recipe.imageSelector.isBlank() && recipe.nextPageSelector.isBlank() && recipe.headers.isEmpty()) {
            return "Recipe must define at least one selector or header."
        }
        return null
    }

    private fun hasControl(s: String): Boolean =
        s.any { it == '\r' || it == '\n' || it == '\u0000' }

    private fun isValidCssSelector(selector: String): Boolean =
        runCatching { QueryParser.parse(selector.trim()) }.isSuccess

    /**
     * O(n) stack-based detector for nested quantifiers such as (a+)+, (a{1,})+, and ((a+))+.
     */
    private fun hasNestedQuantifier(pattern: String): Boolean {
        val stack = ArrayDeque<Boolean>()
        var inCharClass = false
        var i = 0
        while (i < pattern.length) {
            val ch = pattern[i]
            if (ch == '\\') {
                i += 2
                continue
            }
            if (inCharClass) {
                if (ch == ']') inCharClass = false
                i++
                continue
            }
            when (ch) {
                '[' -> inCharClass = true
                '(' -> stack.addLast(false)
                ')' -> {
                    val innerHadQuantifier = if (stack.isNotEmpty()) stack.removeLast() else false
                    val nextIdx = i + 1
                    val isQuantified = nextIdx < pattern.length && isQuantifierStart(pattern, nextIdx)
                    if (innerHadQuantifier && isQuantified) return true
                    if (stack.isNotEmpty() && (innerHadQuantifier || isQuantified)) {
                        stack[stack.lastIndex] = true
                    }
                }
                '+', '*' -> {
                    if (stack.isNotEmpty()) stack[stack.lastIndex] = true
                }
                '{' -> {
                    if (isQuantifierStart(pattern, i) && stack.isNotEmpty()) {
                        stack[stack.lastIndex] = true
                    }
                }
            }
            i++
        }
        return false
    }

    private fun isQuantifierStart(pattern: String, index: Int): Boolean {
        val ch = pattern[index]
        if (ch == '+' || ch == '*') return true
        if (ch != '{') return false
        var j = index + 1
        var sawDigit = false
        while (j < pattern.length && pattern[j].isDigit()) {
            sawDigit = true
            j++
        }
        if (!sawDigit) return false
        if (j < pattern.length && pattern[j] == ',') {
            j++
            while (j < pattern.length && pattern[j].isDigit()) j++
        }
        return j < pattern.length && pattern[j] == '}'
    }

    fun parseJson(rawJson: String): RecipeParseResult {
        val trimmed = rawJson.trim()
        if (trimmed.isBlank()) return RecipeParseResult.Error("Empty JSON")
        return try {
            val list = mutableListOf<SiteRecipe>()
            val array = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                JSONArray().put(JSONObject(trimmed))
            }
            for (i in 0 until array.length().coerceAtMost(100)) {
                val obj = array.optJSONObject(i) ?: continue
                val headersMap = LinkedHashMap<String, String>()
                obj.optJSONObject("headers")?.let { hObj ->
                    val keys = hObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        headersMap[k] = hObj.optString(k, "")
                    }
                }
                val recipe = SiteRecipe(
                    id = obj.optString("id").trim().ifBlank { "rcp_${UUID.randomUUID().toString().take(8)}" },
                    name = obj.optString("name").trim(),
                    domainPattern = obj.optString("domainPattern").trim(),
                    imageSelector = obj.optString("imageSelector").trim(),
                    originalAttr = obj.optString("originalAttr").trim(),
                    nextPageSelector = obj.optString("nextPageSelector").trim(),
                    headers = sanitizeHeaders(headersMap),
                    enabled = obj.optBoolean("enabled", true)
                )
                val err = validate(recipe)
                if (err != null) {
                    return RecipeParseResult.Error("Recipe #${i + 1}: $err")
                }
                list.add(recipe)
            }
            if (list.isEmpty()) RecipeParseResult.Error("No valid recipes found.")
            else RecipeParseResult.Success(list)
        } catch (t: Throwable) {
            RecipeParseResult.Error(t.localizedMessage ?: "Invalid JSON")
        }
    }

    fun exportJson(recipes: List<SiteRecipe>): String {
        val arr = JSONArray()
        recipes.forEach { arr.put(it.toJson()) }
        return arr.toString(2)
    }
}
