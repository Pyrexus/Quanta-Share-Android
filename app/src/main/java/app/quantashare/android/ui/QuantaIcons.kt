package app.quantashare.android.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Small original line icons; vectors stay crisp at any display density. */
object QuantaIcons {
    val Edit = icon("Edit") { moveTo(4f, 16f); lineTo(4f, 21f); lineTo(9f, 20f); lineTo(21f, 8f); lineTo(16f, 3f); close(); moveTo(13f, 6f); lineTo(18f, 11f) }
    val List = icon("List view") { moveTo(3f, 5f); lineTo(5f, 5f); moveTo(9f, 5f); lineTo(21f, 5f); moveTo(3f, 12f); lineTo(5f, 12f); moveTo(9f, 12f); lineTo(21f, 12f); moveTo(3f, 19f); lineTo(5f, 19f); moveTo(9f, 19f); lineTo(21f, 19f) }
    val Details = icon("Details view") { moveTo(3f, 4f); lineTo(21f, 4f); lineTo(21f, 20f); lineTo(3f, 20f); close(); moveTo(3f, 9f); lineTo(21f, 9f); moveTo(3f, 14f); lineTo(21f, 14f); moveTo(13f, 4f); lineTo(13f, 20f) }
    val SignOut = icon("Sign out") { moveTo(10f, 3f); lineTo(4f, 3f); lineTo(4f, 21f); lineTo(10f, 21f); moveTo(10f, 12f); lineTo(22f, 12f); moveTo(17f, 7f); lineTo(22f, 12f); lineTo(17f, 17f) }
    val Sort = icon("Sort files") { moveTo(4f, 6f); lineTo(20f, 6f); moveTo(4f, 12f); lineTo(15f, 12f); moveTo(4f, 18f); lineTo(10f, 18f) }
    val Cloud = icon("Quanta Cloud") { moveTo(7f, 19f); curveTo(0f, 19f, 0f, 9f, 7f, 9f); curveTo(7f, 1f, 19f, 1f, 19f, 10f); curveTo(26f, 10f, 25f, 19f, 19f, 19f); lineTo(7f, 19f) }
    val Profile = icon("Profile") { moveTo(17f, 7f); curveTo(17f, 13.7f, 7f, 13.7f, 7f, 7f); curveTo(7f, .3f, 17f, .3f, 17f, 7f); moveTo(3f, 22f); lineTo(3f, 19f); curveTo(3f, 11f, 21f, 11f, 21f, 19f); lineTo(21f, 22f) }
    val Folder = icon("Folder") { moveTo(3f, 5f); lineTo(10f, 5f); lineTo(12f, 8f); lineTo(21f, 8f); lineTo(21f, 20f); lineTo(3f, 20f); close() }
    val Grid = icon("Collection") { moveTo(3f, 3f); lineTo(10f, 3f); lineTo(10f, 10f); lineTo(3f, 10f); close(); moveTo(14f, 3f); lineTo(21f, 3f); lineTo(21f, 10f); lineTo(14f, 10f); close(); moveTo(3f, 14f); lineTo(10f, 14f); lineTo(10f, 21f); lineTo(3f, 21f); close(); moveTo(14f, 14f); lineTo(21f, 14f); lineTo(21f, 21f); lineTo(14f, 21f); close() }
    private fun icon(name: String, draw: PathBuilder.() -> Unit): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .apply { path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = draw) }.build()
    val Home = icon("Home") { moveTo(3f, 10f); lineTo(12f, 3f); lineTo(21f, 10f); moveTo(5f, 9f); lineTo(5f, 20f); lineTo(10f, 20f); lineTo(10f, 14f); lineTo(14f, 14f); lineTo(14f, 20f); lineTo(19f, 20f); lineTo(19f, 9f) }
    val Upload = icon("Upload") { moveTo(12f, 16f); lineTo(12f, 3f); moveTo(7f, 8f); lineTo(12f, 3f); lineTo(17f, 8f); moveTo(4f, 15f); lineTo(4f, 20f); lineTo(20f, 20f); lineTo(20f, 15f) }
    val Download = icon("Download") { moveTo(12f, 3f); lineTo(12f, 16f); moveTo(7f, 11f); lineTo(12f, 16f); lineTo(17f, 11f); moveTo(4f, 15f); lineTo(4f, 20f); lineTo(20f, 20f); lineTo(20f, 15f) }
    val Transfers = icon("Transfers") { moveTo(7f, 3f); lineTo(7f, 20f); moveTo(3f, 7f); lineTo(7f, 3f); lineTo(11f, 7f); moveTo(17f, 21f); lineTo(17f, 4f); moveTo(13f, 17f); lineTo(17f, 21f); lineTo(21f, 17f) }
    val Library = icon("Library") { moveTo(4f, 4f); lineTo(4f, 20f); lineTo(9f, 20f); lineTo(9f, 4f); close(); moveTo(13f, 4f); lineTo(16f, 4f); lineTo(21f, 19f); lineTo(17f, 20f); close(); moveTo(4f, 8f); lineTo(9f, 8f) }
    val Settings = icon("Settings") { moveTo(4f, 7f); lineTo(20f, 7f); moveTo(4f, 17f); lineTo(20f, 17f); moveTo(8f, 4f); lineTo(8f, 10f); moveTo(16f, 14f); lineTo(16f, 20f) }
    val File = icon("File") { moveTo(14f, 3f); lineTo(5f, 3f); lineTo(5f, 21f); lineTo(19f, 21f); lineTo(19f, 8f); close(); moveTo(14f, 3f); lineTo(14f, 8f); lineTo(19f, 8f); moveTo(9f, 13f); lineTo(15f, 13f); moveTo(9f, 17f); lineTo(13f, 17f) }
    val Image = icon("Image") { moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 20f); lineTo(4f, 20f); close(); moveTo(4f, 17f); lineTo(10f, 11f); lineTo(14f, 15f); lineTo(17f, 12f); lineTo(20f, 15f); moveTo(15f, 8f); lineTo(15.01f, 8f) }
    val Video = icon("Video") { moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 20f); lineTo(4f, 20f); close(); moveTo(10f, 8f); lineTo(16f, 12f); lineTo(10f, 16f); close() }
    val Audio = icon("Audio") { moveTo(10f, 18f); lineTo(10f, 5f); lineTo(20f, 3f); lineTo(20f, 16f); moveTo(10f, 9f); lineTo(20f, 7f); moveTo(10f, 18f); curveTo(10f, 22f, 3f, 22f, 3f, 18f); curveTo(3f, 14f, 10f, 14f, 10f, 18f); moveTo(20f, 16f); curveTo(20f, 20f, 13f, 20f, 13f, 16f); curveTo(13f, 12f, 20f, 12f, 20f, 16f) }
    val Link = icon("Link") { moveTo(10f, 14f); lineTo(14f, 10f); moveTo(14f, 15f); lineTo(12f, 17f); curveTo(7f, 22f, 1f, 16f, 6f, 11f); lineTo(8f, 9f); moveTo(10f, 9f); lineTo(12f, 7f); curveTo(17f, 2f, 23f, 8f, 18f, 13f); lineTo(16f, 15f) }
    val Copy = icon("Copy") { moveTo(8f, 8f); lineTo(20f, 8f); lineTo(20f, 21f); lineTo(8f, 21f); close(); moveTo(16f, 8f); lineTo(16f, 3f); lineTo(3f, 3f); lineTo(3f, 16f); lineTo(8f, 16f) }
    val Share = icon("Share") { moveTo(7f, 12f); lineTo(18f, 5f); moveTo(7f, 12f); lineTo(18f, 19f); moveTo(7f, 12f); curveTo(7f, 16f, 1f, 16f, 1f, 12f); curveTo(1f, 8f, 7f, 8f, 7f, 12f); moveTo(22f, 4f); curveTo(22f, 8f, 16f, 8f, 16f, 4f); curveTo(16f, 0f, 22f, 0f, 22f, 4f); moveTo(22f, 20f); curveTo(22f, 24f, 16f, 24f, 16f, 20f); curveTo(16f, 16f, 22f, 16f, 22f, 20f) }
    val Arrow = icon("Arrow forward") { moveTo(4f, 12f); lineTo(20f, 12f); moveTo(14f, 6f); lineTo(20f, 12f); lineTo(14f, 18f) }
    val Chevron = icon("Open") { moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f) }
    val Check = icon("Check") { moveTo(4f, 12f); lineTo(9f, 17f); lineTo(20f, 6f) }
    val Close = icon("Close") { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
    val Pause = icon("Pause") { moveTo(8f, 5f); lineTo(8f, 19f); moveTo(16f, 5f); lineTo(16f, 19f) }
    val Play = icon("Resume") { moveTo(7f, 4f); lineTo(20f, 12f); lineTo(7f, 20f); close() }
    val Shield = icon("Shield") { moveTo(12f, 3f); lineTo(20f, 6f); lineTo(20f, 12f); curveTo(20f, 17f, 16f, 20f, 12f, 22f); curveTo(8f, 20f, 4f, 17f, 4f, 12f); lineTo(4f, 6f); close(); moveTo(8f, 12f); lineTo(11f, 15f); lineTo(16f, 9f) }
    val Lock = icon("Lock") { moveTo(7f, 10f); lineTo(7f, 7f); curveTo(7f, 0f, 17f, 0f, 17f, 7f); lineTo(17f, 10f); moveTo(4f, 10f); lineTo(20f, 10f); lineTo(20f, 21f); lineTo(4f, 21f); close(); moveTo(12f, 14f); lineTo(12f, 17f) }
    val Sun = icon("Light theme") { moveTo(16f, 12f); curveTo(16f, 17.3f, 8f, 17.3f, 8f, 12f); curveTo(8f, 6.7f, 16f, 6.7f, 16f, 12f); moveTo(12f, 2f); lineTo(12f, 4f); moveTo(12f, 20f); lineTo(12f, 22f); moveTo(2f, 12f); lineTo(4f, 12f); moveTo(20f, 12f); lineTo(22f, 12f); moveTo(5f, 5f); lineTo(6.5f, 6.5f); moveTo(17.5f, 17.5f); lineTo(19f, 19f); moveTo(5f, 19f); lineTo(6.5f, 17.5f); moveTo(17.5f, 6.5f); lineTo(19f, 5f) }
    val Moon = icon("OLED theme") { moveTo(20f, 14f); curveTo(15f, 16f, 8f, 10f, 10f, 3f); curveTo(0f, 5f, 0f, 19f, 10f, 21f); curveTo(15f, 22f, 19f, 19f, 20f, 14f); close() }
    val System = icon("Device theme") { moveTo(7f, 2f); lineTo(17f, 2f); lineTo(17f, 22f); lineTo(7f, 22f); close(); moveTo(11f, 18f); lineTo(13f, 18f) }
    val Search = icon("Search") { moveTo(16f, 10f); curveTo(16f, 18f, 4f, 18f, 4f, 10f); curveTo(4f, 2f, 16f, 2f, 16f, 10f); moveTo(15f, 15f); lineTo(21f, 21f) }
    val Star = icon("Favorite") { moveTo(12f, 3f); lineTo(15f, 9f); lineTo(22f, 10f); lineTo(17f, 15f); lineTo(18f, 22f); lineTo(12f, 18f); lineTo(6f, 22f); lineTo(7f, 15f); lineTo(2f, 10f); lineTo(9f, 9f); close() }
    val Delete = icon("Remove") { moveTo(3f, 6f); lineTo(21f, 6f); moveTo(9f, 6f); lineTo(9f, 3f); lineTo(15f, 3f); lineTo(15f, 6f); moveTo(5f, 6f); lineTo(6f, 21f); lineTo(18f, 21f); lineTo(19f, 6f); moveTo(10f, 10f); lineTo(10f, 17f); moveTo(14f, 10f); lineTo(14f, 17f) }
    val Wifi = icon("Wi-Fi") { moveTo(2f, 8f); curveTo(8f, 2f, 16f, 2f, 22f, 8f); moveTo(5f, 12f); curveTo(9f, 8f, 15f, 8f, 19f, 12f); moveTo(8f, 16f); curveTo(10f, 14f, 14f, 14f, 16f, 16f); moveTo(12f, 20f); lineTo(12.01f, 20f) }
    val Info = icon("Information") { moveTo(22f, 12f); curveTo(22f, 25.3f, 2f, 25.3f, 2f, 12f); curveTo(2f, -1.3f, 22f, -1.3f, 22f, 12f); moveTo(12f, 11f); lineTo(12f, 17f); moveTo(12f, 7f); lineTo(12.01f, 7f) }
    val Code = icon("Developer docs") { moveTo(7f, 6f); lineTo(1f, 12f); lineTo(7f, 18f); moveTo(17f, 6f); lineTo(23f, 12f); lineTo(17f, 18f); moveTo(14f, 3f); lineTo(10f, 21f) }
    val Motion = icon("Motion") { moveTo(3f, 5f); lineTo(10f, 5f); moveTo(1f, 10f); lineTo(7f, 10f); moveTo(3f, 15f); lineTo(8f, 15f); moveTo(13f, 5f); lineTo(21f, 10f); lineTo(16f, 13f); lineTo(15f, 21f); lineTo(11f, 14f); lineTo(8f, 12f); close() }
    val External = icon("Open in browser") { moveTo(14f, 3f); lineTo(21f, 3f); lineTo(21f, 10f); moveTo(21f, 3f); lineTo(10f, 14f); moveTo(10f, 3f); lineTo(3f, 3f); lineTo(3f, 21f); lineTo(21f, 21f); lineTo(21f, 14f) }
}
