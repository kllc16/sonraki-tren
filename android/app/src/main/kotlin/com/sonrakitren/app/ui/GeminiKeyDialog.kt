package com.sonrakitren.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.sonrakitren.app.scan.cleanGeminiKey

/** Fotoğrafın telefondan çıkacağı burada, gönderilmeden önce söylenir. */
@Composable
fun GeminiKeyDialog(onGetKey: () -> Unit, onDone: (String) -> Unit, onDismiss: () -> Unit) {
  // Anahtar bilerek ekran durumuna kaydedilmez, yalnızca burada durur.
  var typed by remember { mutableStateOf("") }
  val key = cleanGeminiKey(typed)
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Yapay zekâ ile dene") },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(
          "Fotoğraf okunması için Google'ın Gemini servisine gönderilir. Ücretsiz kullanımda Google bunu ürünlerini " +
            "geliştirmek için kullanabilir; fotoğrafta insan ya da özel bir bilgi olmasın."
        )
        Text(
          "Bunun için kendi ücretsiz anahtarın gerekir. Google hesabınla girip \"Create API key\" düğmesine bas, anahtarı kopyala ve buraya yapıştır.",
          Modifier.padding(top = 12.dp),
        )
        TextButton(onGetKey) { Text("Ücretsiz anahtar al") }
        OutlinedTextField(
          value = typed,
          onValueChange = { typed = it },
          label = { Text("Gemini anahtarı") },
          supportingText = { Text(if (typed.isNotBlank() && key == null) "Bu bir anahtara benzemiyor." else "Yalnızca bu telefonda saklanır.") },
          isError = typed.isNotBlank() && key == null,
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions { key?.let(onDone) },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = { TextButton({ key?.let(onDone) }, enabled = key != null) { Text("Gönder") } },
    dismissButton = { TextButton(onDismiss) { Text("Vazgeç") } },
  )
}
