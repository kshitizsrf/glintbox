package com.glintbox.app.ui.tools

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glintbox.app.R
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.components.IconBadge
import com.glintbox.app.ui.components.Panel
import com.glintbox.app.ui.components.PrimaryButton
import com.glintbox.app.util.SupportStore

/** Optional tips. Says plainly that nothing is unlocked by paying. */
@Composable
fun SupportScreen(vm: MainViewModel, onBack: () -> Unit) {
    val activity = LocalActivity.current
    val state by vm.support.state.collectAsStateWithLifecycle()
    var thanked by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.support.connect() }
    LaunchedEffect(Unit) { vm.support.thanks.collect { thanked = true } }

    if (thanked) {
        AlertDialog(
            onDismissRequest = { thanked = false },
            icon = { IconBadge(Icons.Rounded.Favorite, tint = Color(0xFFE53935), container = Color(0x22E53935)) },
            title = { Text(stringResource(R.string.support_thanks_title)) },
            text = { Text(stringResource(R.string.support_thanks_body)) },
            confirmButton = { TextButton(onClick = { thanked = false }) { Text(stringResource(R.string.action_i_agree)) } },
        )
    }

    ToolScreen(title = stringResource(R.string.support_title), onBack = onBack) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconBadge(Icons.Rounded.LocalCafe, size = 64.dp)
            Text(stringResource(R.string.support_heading), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.support_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            when (val s = state) {
                SupportStore.State.Loading -> Text(stringResource(R.string.working), color = MaterialTheme.colorScheme.onSurfaceVariant)
                SupportStore.State.Unavailable -> Panel(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.support_unavailable), style = MaterialTheme.typography.bodyMedium)
                }
                is SupportStore.State.Ready -> s.products.forEach { product ->
                    Panel(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(product.name, style = MaterialTheme.typography.titleMedium)
                                if (product.description.isNotBlank()) {
                                    Text(product.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            PrimaryButton(
                                text = product.oneTimePurchaseOfferDetails?.formattedPrice.orEmpty(),
                                onClick = { activity?.let { vm.support.buy(it, product) } },
                            )
                        }
                    }
                }
            }
            Text(
                stringResource(R.string.support_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
