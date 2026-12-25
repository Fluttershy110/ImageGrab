package io.github.amirgamet1144.imagegrab.data.local

import android.content.Context
import io.github.amirgamet1144.imagegrab.domain.model.RecipeParseResult
import io.github.amirgamet1144.imagegrab.domain.model.SiteRecipe
import io.github.amirgamet1144.imagegrab.domain.model.SiteRecipeValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Local file-backed repository for declarative JSON SiteRecipes (filesDir/site_recipes.json).
 */
object SiteRecipeRepository {

    private const val FILE_NAME = "site_recipes.json"
    private val lock = Any()
    private var storageFile: File? = null

    private val _recipes = MutableStateFlow<List<SiteRecipe>>(emptyList())
    val recipesFlow: StateFlow<List<SiteRecipe>> = _recipes.asStateFlow()

    fun init(context: Context) {
        synchronized(lock) {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            storageFile = file
            if (file.exists()) {
                val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
                val parsed = SiteRecipeValidator.parseJson(raw)
                if (parsed is RecipeParseResult.Success) {
                    _recipes.value = parsed.recipes
                }
            }
        }
    }

    fun currentRecipes(): List<SiteRecipe> = _recipes.value

    fun matchingRecipeForUrl(url: String): SiteRecipe? {
        if (url.isBlank()) return null
        return _recipes.value.firstOrNull { SiteRecipeValidator.matchesDomain(it, url) }
    }

    fun importJson(rawJson: String): RecipeParseResult {
        val result = SiteRecipeValidator.parseJson(rawJson)
        if (result is RecipeParseResult.Success) {
            synchronized(lock) {
                val byId = LinkedHashMap<String, SiteRecipe>()
                _recipes.value.forEach { byId[it.id] = it }
                result.recipes.forEach { byId[it.id] = it }
                val updated = byId.values.toList()
                _recipes.value = updated
                persistLocked(updated)
            }
        }
        return result
    }

    fun toggleEnabled(id: String, enabled: Boolean) {
        synchronized(lock) {
            val updated = _recipes.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
            _recipes.value = updated
            persistLocked(updated)
        }
    }

    fun delete(id: String) {
        synchronized(lock) {
            val updated = _recipes.value.filterNot { it.id == id }
            _recipes.value = updated
            persistLocked(updated)
        }
    }

    fun exportJson(): String = SiteRecipeValidator.exportJson(_recipes.value)

    private fun persistLocked(list: List<SiteRecipe>) {
        val file = storageFile ?: return
        runCatching {
            file.writeText(SiteRecipeValidator.exportJson(list), Charsets.UTF_8)
        }
    }
}
