package com.digitaldope.support.ui.theme

import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Monochrome icons drawn in code, so no large icon library is needed. Tinted by the caller. */
object DdaIcons {
    val Apps: ImageVector by lazy {
        icon("Apps") {
            moveTo(3f, 3f); lineTo(10f, 3f); lineTo(10f, 10f); lineTo(3f, 10f); close()
            moveTo(14f, 3f); lineTo(21f, 3f); lineTo(21f, 10f); lineTo(14f, 10f); close()
            moveTo(3f, 14f); lineTo(10f, 14f); lineTo(10f, 21f); lineTo(3f, 21f); close()
            moveTo(14f, 14f); lineTo(21f, 14f); lineTo(21f, 21f); lineTo(14f, 21f); close()
        }
    }
    private fun icon(name: String, build: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd, pathBuilder = build)
            .build()


    val Home: ImageVector by lazy {
        icon("Home") {
            moveTo(12f, 3f); lineTo(3f, 10.5f); lineTo(3f, 21f); lineTo(9f, 21f); lineTo(9f, 14.5f)
            lineTo(15f, 14.5f); lineTo(15f, 21f); lineTo(21f, 21f); lineTo(21f, 10.5f); close()
        }
    }

    val Chat: ImageVector by lazy {
        icon("Chat") {
            moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 16f); lineTo(9f, 16f); lineTo(5f, 20f); lineTo(5f, 16f); lineTo(4f, 16f); close()
        }
    }

    val Screen: ImageVector by lazy {
        icon("Screen") {
            moveTo(3f, 4f); lineTo(21f, 4f); lineTo(21f, 16f); lineTo(3f, 16f); close()
            moveTo(5f, 6f); lineTo(5f, 14f); lineTo(19f, 14f); lineTo(19f, 6f); close()
            moveTo(9f, 18f); lineTo(15f, 18f); lineTo(15f, 20f); lineTo(9f, 20f); close()
        }
    }

    val File: ImageVector by lazy {
        icon("File") {
            moveTo(6f, 2f); lineTo(14f, 2f); lineTo(20f, 8f); lineTo(20f, 22f); lineTo(6f, 22f); close()
        }
    }

    val Ticket: ImageVector by lazy {
        icon("Ticket") {
            moveTo(3f, 7f); lineTo(21f, 7f); lineTo(21f, 10f); lineTo(19.5f, 12f); lineTo(21f, 14f); lineTo(21f, 17f)
            lineTo(3f, 17f); lineTo(3f, 14f); lineTo(4.5f, 12f); lineTo(3f, 10f); close()
        }
    }

    val Note: ImageVector by lazy {
        icon("Note") {
            moveTo(5f, 3f); lineTo(19f, 3f); lineTo(19f, 21f); lineTo(5f, 21f); close()
            moveTo(8f, 8f); lineTo(16f, 8f); lineTo(16f, 9.6f); lineTo(8f, 9.6f); close()
            moveTo(8f, 12f); lineTo(16f, 12f); lineTo(16f, 13.6f); lineTo(8f, 13.6f); close()
            moveTo(8f, 16f); lineTo(13f, 16f); lineTo(13f, 17.6f); lineTo(8f, 17.6f); close()
        }
    }

    val Person: ImageVector by lazy {
        icon("Person") {
            moveTo(16f, 7.5f); arcTo(4f, 4f, 0f, false, true, 8f, 7.5f); arcTo(4f, 4f, 0f, false, true, 16f, 7.5f); close()
            moveTo(4f, 21f); curveTo(4f, 15.5f, 7.5f, 13.5f, 12f, 13.5f); curveTo(16.5f, 13.5f, 20f, 15.5f, 20f, 21f); close()
        }
    }

    val Send: ImageVector by lazy {
        icon("Send") {
            moveTo(3f, 11f); lineTo(21f, 3f); lineTo(13f, 21f); lineTo(11f, 13f); close()
        }
    }

    val Plus: ImageVector by lazy {
        icon("Plus") {
            moveTo(11f, 5f); lineTo(13f, 5f); lineTo(13f, 11f); lineTo(19f, 11f); lineTo(19f, 13f); lineTo(13f, 13f)
            lineTo(13f, 19f); lineTo(11f, 19f); lineTo(11f, 13f); lineTo(5f, 13f); lineTo(5f, 11f); lineTo(11f, 11f); close()
        }
    }

    val Check: ImageVector by lazy {
        icon("Check") {
            moveTo(9f, 16.2f); lineTo(4.8f, 12f); lineTo(3.4f, 13.4f); lineTo(9f, 19f); lineTo(21f, 7f); lineTo(19.6f, 5.6f); close()
        }
    }

    val Back: ImageVector by lazy {
        icon("Back") {
            moveTo(20f, 11f); lineTo(7.8f, 11f); lineTo(13.4f, 5.4f); lineTo(12f, 4f); lineTo(4f, 12f); lineTo(12f, 20f)
            lineTo(13.4f, 18.6f); lineTo(7.8f, 13f); lineTo(20f, 13f); close()
        }
    }

    val Trash: ImageVector by lazy {
        icon("Trash") {
            moveTo(3f, 6f); lineTo(21f, 6f); lineTo(21f, 7.8f); lineTo(3f, 7.8f); close()
            moveTo(9f, 6f); lineTo(9f, 3.8f); lineTo(15f, 3.8f); lineTo(15f, 6f); lineTo(13.4f, 6f); lineTo(13.4f, 5.4f)
            lineTo(10.6f, 5.4f); lineTo(10.6f, 6f); close()
            moveTo(5f, 9f); lineTo(19f, 9f); lineTo(17.8f, 21f); lineTo(6.2f, 21f); close()
            moveTo(9.2f, 11f); lineTo(10.4f, 11f); lineTo(10.4f, 19f); lineTo(9.2f, 19f); close()
            moveTo(13.6f, 11f); lineTo(14.8f, 11f); lineTo(14.8f, 19f); lineTo(13.6f, 19f); close()
        }
    }

    val Group: ImageVector by lazy {
        icon("Group") {
            moveTo(12.5f, 8f); arcTo(3.5f, 3.5f, 0f, false, true, 5.5f, 8f); arcTo(3.5f, 3.5f, 0f, false, true, 12.5f, 8f); close()
            moveTo(1.5f, 20f); curveTo(1.5f, 15.5f, 4.5f, 14f, 9f, 14f); curveTo(12.5f, 14f, 15f, 15.5f, 15f, 20f); close()
            moveTo(19.5f, 8.5f); arcTo(3f, 3f, 0f, false, true, 13.5f, 8.5f); arcTo(3f, 3f, 0f, false, true, 19.5f, 8.5f); close()
            moveTo(15.8f, 14.3f); curveTo(19.8f, 14.4f, 22.5f, 15.8f, 22.5f, 20f); lineTo(15.8f, 20f); close()
        }
    }


    val Phone: ImageVector by lazy {
        icon("Phone") {
            moveTo(6.6f, 10.8f); curveTo(8f, 13.5f, 10.5f, 16f, 13.2f, 17.4f)
            lineTo(15.4f, 15.2f); curveTo(15.7f, 14.9f, 16.1f, 14.8f, 16.5f, 14.9f)
            curveTo(17.7f, 15.3f, 19f, 15.5f, 20.3f, 15.5f); curveTo(20.9f, 15.5f, 21.4f, 16f, 21.4f, 16.6f)
            lineTo(21.4f, 20.1f); curveTo(21.4f, 20.7f, 20.9f, 21.2f, 20.3f, 21.2f)
            curveTo(10.4f, 21.2f, 2.4f, 13.2f, 2.4f, 3.3f); curveTo(2.4f, 2.7f, 2.9f, 2.2f, 3.5f, 2.2f)
            lineTo(7f, 2.2f); curveTo(7.6f, 2.2f, 8.1f, 2.7f, 8.1f, 3.3f)
            curveTo(8.1f, 4.6f, 8.3f, 5.9f, 8.7f, 7.1f); curveTo(8.8f, 7.5f, 8.7f, 7.9f, 8.4f, 8.2f)
            close()
        }
    }



    val Bolt: ImageVector by lazy {
        icon("Bolt") {
            moveTo(13f, 2f); lineTo(4f, 14f); lineTo(11f, 14f); lineTo(10f, 22f)
            lineTo(20f, 10f); lineTo(13f, 10f); close()
        }
    }

    val Game: ImageVector by lazy {
        icon("Game") {
            moveTo(4f, 7f); lineTo(20f, 7f); lineTo(20f, 17f); lineTo(4f, 17f); close()
            moveTo(6f, 10f); lineTo(8f, 10f); lineTo(8f, 11f); lineTo(9f, 11f); lineTo(9f, 13f); lineTo(8f, 13f); lineTo(8f, 14f); lineTo(6f, 14f); lineTo(6f, 13f); lineTo(5f, 13f); lineTo(5f, 11f); lineTo(6f, 11f); close()
            moveTo(15f, 10.5f); arcTo(1f, 1f, 0f, false, true, 17f, 10.5f); arcTo(1f, 1f, 0f, false, true, 15f, 10.5f); close()
            moveTo(17f, 12.5f); arcTo(1f, 1f, 0f, false, true, 19f, 12.5f); arcTo(1f, 1f, 0f, false, true, 17f, 12.5f); close()
        }
    }

}