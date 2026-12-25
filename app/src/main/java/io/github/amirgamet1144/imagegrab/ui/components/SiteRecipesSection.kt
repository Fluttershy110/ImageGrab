package io.github.amirgamet1144.imagegrab.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.local.SiteRecipeRepository
import io.github.amirgamet1144.imagegrab.domain.model.RecipeParseResult
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens

private const val SAMPLE_RECIPE_JSON = """{
  "name": "Example Gallery",
  "domainPattern": "*.example.com",
  "imageSelector": "div.gallery img",
  "originalAttr": "data-original",
  "nextPageSelector": "a.next-page",
  "headers": {
    "Accept-Language": "en-US,en;q=0.9"
  },
  "enabled": true
}"""

@Composable
fun SiteRecipesSection() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val tokens = LocalStyleTokens.current
    val recipes by SiteRecipeRepository.recipesFlow.collectAsStateWithLifecycle()
    var showImportDialog by remember { mutableStateOf(false) }
    var pasteJsonText by remember { mutableStateOf("") }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull().orEmpty()
        when (val res = SiteRecipeRepository.importJson(raw)) {
            is RecipeParseResult.Success -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.recipes_imported_toast, res.recipes.size),
                    Toast.LENGTH_SHORT
                ).show()
            }
            is RecipeParseResult.Error -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.recipes_import_error_toast, res.message),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(SiteRecipeRepository.exportJson().toByteArray(Charsets.UTF_8))
                out.flush()
            } != null
        }.getOrDefault(false)
        Toast.makeText(
            context,
            context.getString(if (ok) R.string.recipes_exported_toast else R.string.recipes_export_failed_toast),
            Toast.LENGTH_SHORT
        ).show()
    }

    StyledCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("site_recipes_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.recipes_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = stringResource(R.string.recipes_section_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        pasteJsonText = ""
                        showImportDialog = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("recipes_paste_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.recipes_import_paste_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { importFileLauncher.launch(arrayOf("application/json", "text/plain")) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("recipes_import_file_btn")
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.recipes_import_file_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (recipes.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(SiteRecipeRepository.exportJson()))
                            Toast.makeText(context, context.getString(R.string.recipes_copied_toast), Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("recipes_copy_btn")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.recipes_copy_json_btn))
                    }
                    TextButton(
                        onClick = { exportFileLauncher.launch("imagegrab-site-recipes.json") },
                        modifier = Modifier.testTag("recipes_export_btn")
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.recipes_export_file_btn))
                    }
                }
            }

            if (recipes.isEmpty()) {
                Text(
                    text = stringResource(R.string.recipes_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            } else {
                recipes.forEach { recipe ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = recipe.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = recipe.domainPattern,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = recipe.enabled,
                            onCheckedChange = { SiteRecipeRepository.toggleEnabled(recipe.id, it) }
                        )
                        IconButton(
                            onClick = { SiteRecipeRepository.delete(recipe.id) },
                            modifier = Modifier.testTag("recipe_delete_${recipe.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.content_desc_delete),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text(stringResource(R.string.recipes_import_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pasteJsonText,
                        onValueChange = { pasteJsonText = it },
                        label = { Text(stringResource(R.string.recipes_json_hint)) },
                        minLines = 5,
                        maxLines = 9,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        shape = RoundedCornerShape(tokens.inputCorner),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recipes_json_input")
                    )
                    TextButton(onClick = { pasteJsonText = SAMPLE_RECIPE_JSON }) {
                        Text(stringResource(R.string.recipes_insert_sample_btn))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (val res = SiteRecipeRepository.importJson(pasteJsonText)) {
                            is RecipeParseResult.Success -> {
                                showImportDialog = false
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.recipes_imported_toast, res.recipes.size),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            is RecipeParseResult.Error -> {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.recipes_import_error_toast, res.message),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    enabled = pasteJsonText.isNotBlank()
                ) {
                    Text(stringResource(R.string.recipes_import_confirm_btn))
                }
            }
        )
    }
}
