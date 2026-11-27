package com.phonecam.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.phonecam.app.R
import com.phonecam.app.settings.PairingCode
import com.phonecam.app.ui.theme.AddressTextStyle

/**
 * The code to type once in the OBS source for Wi-Fi. A new code (after a confirmation) locks
 * out every PC that knew the old one.
 */
@Composable
fun PairingCodeBlock(code: String, onRegenerate: () -> Unit, modifier: Modifier = Modifier) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Overline(stringResource(R.string.home_pairing_code))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = PairingCode.display(code),
                style = AddressTextStyle,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { confirming = true }) {
                Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.cd_new_pairing_code))
            }
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.pairing_new_title)) },
            text = { Text(stringResource(R.string.pairing_new_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onRegenerate()
                }) { Text(stringResource(R.string.pairing_new_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
