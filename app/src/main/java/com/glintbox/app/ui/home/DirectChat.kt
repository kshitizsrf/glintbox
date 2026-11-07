package com.glintbox.app.ui.home

import android.content.Context
import android.telephony.TelephonyManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.glintbox.app.R
import com.glintbox.app.util.Intents

/** Calling codes for the countries most of our users are in; anything else starts with "+". */
private val CallingCodes = mapOf(
    "in" to "91", "pk" to "92", "bd" to "880", "np" to "977", "lk" to "94",
    "id" to "62", "br" to "55", "ng" to "234", "ke" to "254", "za" to "27", "eg" to "20",
    "ae" to "971", "sa" to "966", "gb" to "44", "us" to "1", "ca" to "1", "mx" to "52",
)

private fun defaultPrefix(context: Context): String {
    val iso = runCatching {
        (context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager)?.simCountryIso
    }.getOrNull()?.lowercase().orEmpty()
    return CallingCodes[iso]?.let { "+$it " } ?: "+"
}

/** Open a chat with any number without adding it to contacts. */
@Composable
fun DirectChatDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val initial = remember { defaultPrefix(context) }
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
    }
    val digits = field.text.filter(Char::isDigit)
    val valid = digits.length in 8..15
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun open() {
        if (valid && Intents.openChat(context, digits)) onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.direct_chat_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.direct_chat_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = field,
                    onValueChange = { v -> field = v.copy(text = v.text.filter { it.isDigit() || it == '+' || it == ' ' }) },
                    label = { Text(stringResource(R.string.direct_chat_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { open() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = ::open, enabled = valid) { Text(stringResource(R.string.action_open_chat)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
