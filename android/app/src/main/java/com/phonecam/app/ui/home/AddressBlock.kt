package com.phonecam.app.ui.home

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonecam.app.R
import com.phonecam.app.ui.theme.AddressTextStyle

/**
 * The address to type in OBS, the focal point while waiting. [onCopied] runs only on
 * Android 12 and older: from Android 13 the system shows its own "copied" confirmation.
 */
@Composable
fun AddressBlock(address: String, port: Int, onCopied: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Overline(stringResource(R.string.home_type_in_obs))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Never cut: a truncated IP is worse than none. The text shrinks to fit the panel
            // (long addresses like 192.168.137.150, large system font) down to 14 sp.
            BasicText(
                text = address,
                style = AddressTextStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = AddressTextStyle.fontSize),
            )
            IconButton(onClick = {
                copyToClipboard(context, "$address:$port")
                if (Build.VERSION.SDK_INT <= 32) onCopied()
            }) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.cd_copy_address))
            }
        }
        Text(
            text = stringResource(R.string.home_port_wifi, port),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun Overline(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText("Phone Cam address", text))
}
