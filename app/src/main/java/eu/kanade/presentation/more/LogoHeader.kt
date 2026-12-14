package eu.kanade.presentation.more

import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.tachiyomi.R
import mihon.app.di.appGraph

@Composable
fun LogoHeader(
    iconPadding: PaddingValues = PaddingValues(),
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // SY -->
        val background = MaterialTheme.colorScheme.background
        val dark = isSystemInDarkTheme()
        val lightMonochrome = !dark &&
            LocalContext.current.appGraph.uiPreferences.appTheme.get() == AppTheme.MONOCHROME
        // Channels at or above 0.96 are white or close enough that the rounded lockup reads cleanly.
        val onWhite = background.red >= 0.96f && background.green >= 0.96f && background.blue >= 0.96f
        val logo = when {
            lightMonochrome || dark -> R.drawable.mikihon_logo_dark
            onWhite -> R.drawable.mikihon_logo_on_white
            else -> R.drawable.mikihon_logo
        }
        Image(
            painter = painterResource(logo),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            colorFilter = if (lightMonochrome) InvertMonochrome else null,
            modifier = Modifier
                .padding(iconPadding)
                .height(72.dp),
        )
        // SY <--

        HorizontalDivider()
    }
}

// SY -->
private val InvertMonochrome = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)
// SY <--
