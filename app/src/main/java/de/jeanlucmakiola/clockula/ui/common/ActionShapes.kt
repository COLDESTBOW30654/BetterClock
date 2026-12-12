package de.jeanlucmakiola.clockula.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.graphics.shapes.RoundedPolygon

/**
 * Named shapes for the top-bar actions, drawn when the Shapes action style is
 * on (floret's `ActionButton`). The same action keeps the same shape as in the
 * sibling apps: Delete a pentagon, the overflow a puffy cloud.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal object ActionShapes {
    /** Delete — a pentagon, set apart from the softer shapes. */
    val Delete: RoundedPolygon get() = MaterialShapes.Pentagon

    /** The overflow menu — a puffy cloud. */
    val More: RoundedPolygon get() = MaterialShapes.Puffy

    /** The world clock's home zone — a 4-sided cookie. */
    val Home: RoundedPolygon get() = MaterialShapes.Cookie4Sided

    /** Clockula's own top-bar actions, as Appearance → Buttons previews them. */
    val Preview: List<Pair<ImageVector, RoundedPolygon>>
        get() = listOf(
            Icons.Rounded.Home to Home,
            Icons.Rounded.Delete to Delete,
            Icons.Rounded.MoreVert to More,
        )
}
