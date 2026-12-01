package com.coremax.app.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.coremax.app.R
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.TechPanel

@Composable
fun MoreScreen(onOpen: (Any) -> Unit, modifier: Modifier = Modifier) {
    CoreScreen(title = "Mais", modifier = modifier) {
        TechPanel {
            val items = SecondaryDestination.entries
            items.forEachIndexed { index, destination ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(destination.route) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(destination.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            destination.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                if (index < items.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
}
