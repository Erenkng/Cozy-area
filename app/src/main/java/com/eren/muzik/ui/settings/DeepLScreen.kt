package com.eren.muzik.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.translate.DeepLProblem
import com.eren.muzik.translate.DeepLUsage
import com.eren.muzik.ui.library.LibraryViewModel
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

/** Kullanıcının kendi DeepL anahtarı: anlatım, yapıştır, dene ve kaydet, sil. Anahtar ekranda hiç açık yazılmaz. */
@Composable
fun DeepLScreen(library: LibraryViewModel, onBack: () -> Unit) = PageColumn(stringResource(R.string.deepl_title), onBack) {
    val hasKey by library.hasDeepL.collectAsStateWithLifecycle()
    val masked by produceState<String?>(null, hasKey) { value = library.maskedDeepL() }
    val usage by produceState<DeepLUsage?>(null, hasKey) { value = if (hasKey == true) library.deepLUsage() else null }
    val browser = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<DeepLProblem?>(null) }
    fun save() {
        if (testing) return
        testing = true
        problem = null
        scope.launch {
            problem = library.saveDeepL(text)
            if (problem == null) text = ""
            testing = false
        }
    }
    Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(18.dp)) {
        Text(stringResource(R.string.deepl_intro), style = MaterialTheme.typography.bodyLarge)
        if (hasKey == true) {
            Column(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(24.dp)).padding(18.dp, 14.dp), Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.deepl_on), style = MaterialTheme.typography.labelLarge)
                        Text(masked.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(library::deleteDeepL) { Text(stringResource(R.string.delete)) }
                }
                usage?.takeIf { it.limit > 0 }?.let {
                    val numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag("tr"))
                    LinearProgressIndicator({ it.used.toFloat() / it.limit }, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary, trackColor = Color.White.copy(alpha = 0.12f))
                    Text(stringResource(R.string.deepl_used, numbers.format(it.used), numbers.format(it.limit)), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        listOf(
            R.string.deepl_step_1 to "https://www.deepl.com/pro-api", R.string.deepl_step_2 to "https://www.deepl.com/your-account/keys", R.string.deepl_step_3 to null,
        ).forEachIndexed { index, (step, link) ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(28.dp).background(Color.White.copy(alpha = 0.1f), CircleShape), Alignment.Center) { Text("${index + 1}", style = MaterialTheme.typography.labelLarge) }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(step))
                    if (link != null) TextButton({ browser.openUri(link) }) { Text(stringResource(R.string.open_page)) }
                }
            }
        }
        OutlinedTextField(
            text, { text = it; problem = null }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.key_field)) }, singleLine = true, isError = problem != null,
            visualTransformation = PasswordVisualTransformation(),
            // Parola alanı: klavye öneri olarak saklamaz.
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { save() },
            shape = MaterialTheme.shapes.large,
        )
        problem?.let {
            Text(
                stringResource(
                    when (it) {
                        DeepLProblem.BAD_KEY -> R.string.deepl_bad
                        DeepLProblem.NO_KEY -> R.string.deepl_empty
                        else -> R.string.deepl_offline
                    },
                ),
                color = MaterialTheme.colorScheme.error,
            )
        }
        Button(::save, Modifier.fillMaxWidth().height(52.dp), !testing && text.isNotBlank(), CircleShape, ButtonDefaults.buttonColors(Color.White, Color.Black)) {
            Text(stringResource(if (testing) R.string.key_testing else R.string.key_test))
        }
        Text(stringResource(R.string.deepl_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
