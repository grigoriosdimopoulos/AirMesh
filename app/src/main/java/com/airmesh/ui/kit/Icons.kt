package com.airmesh.ui.kit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Thin line icons. The shapes come from Lucide (https://lucide.dev), ISC License. */
object Icons {
    val Chat = icon(
        "M2.992 16.342a2 2 0 0 1 .094 1.167l-1.065 3.29a1 1 0 0 0 1.236 1.168l3.413-.998a2 2 0 0 1 " +
        "1.099.092 10 10 0 1 0-4.777-4.719",
    )
    val Radar = icon(
        "M19.07 4.93A10 10 0 0 0 6.99 3.34 M4 6h.01 M2.29 9.62a10 10 0 1 0 19.02-1.27 M16.24 7.76a6 6 0 " +
        "1 0-8.01 8.91 M12 18h.01 M17.99 11.66a6 6 0 0 1-2.22 5.01 M10 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0 " +
        "M13.41 10.59l5.66-5.66",
    )
    val Chart = icon(
        "M5 21v-6 M12 21V3 M19 21V9",
    )
    val Settings = icon(
        "M9.671 4.136a2.34 2.34 0 0 1 4.659 0 2.34 2.34 0 0 0 3.319 1.915 2.34 2.34 0 0 1 2.33 4.033 " +
        "2.34 2.34 0 0 0 0 3.831 2.34 2.34 0 0 1-2.33 4.033 2.34 2.34 0 0 0-3.319 1.915 2.34 2.34 0 0 " +
        "1-4.659 0 2.34 2.34 0 0 0-3.32-1.915 2.34 2.34 0 0 1-2.33-4.033 2.34 2.34 0 0 0 0-3.831A2.34 " +
        "2.34 0 0 1 6.35 6.051a2.34 2.34 0 0 0 3.319-1.915 M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
    )
    val Back = icon(
        "M12 19l-7-7 7-7 M19 12H5",
    )
    val Plus = icon(
        "M5 12h14 M12 5v14",
    )
    val Lock = icon(
        "M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-7a2 2 0 0 1 2 -2z M7 11V7a5 5 0 0 " +
        "1 10 0v4",
    )
    val LockOpen = icon(
        "M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-7a2 2 0 0 1 2 -2z M7 11V7a5 5 0 0 " +
        "1 9.9-1",
    )
    val Shield = icon(
        "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 " +
        "6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z M9 12l2 2 4-4",
    )
    val Bluetooth = icon(
        "M7 7l10 10-5 5V2l5 5L7 17",
    )
    val BluetoothOff = icon(
        "M17 17l-5 5V12l-5 5 M2 2l20 20 M14.5 9.5L17 7l-5-5v4.5",
    )
    val Location = icon(
        "M20 10c0 4.993-5.539 10.193-7.399 11.799a1 1 0 0 1-1.202 0C9.539 20.193 4 14.993 4 10a8 8 0 0 1 " +
        "16 0 M9 10a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
    )
    val LocationOff = icon(
        "M12.75 7.09a3 3 0 0 1 2.16 2.16 M17.072 17.072c-1.634 2.17-3.527 3.912-4.471 4.727a1 1 0 0 " +
        "1-1.202 0C9.539 20.193 4 14.993 4 10a8 8 0 0 1 1.432-4.568 M2 2l20 20 M8.475 2.818A8 8 0 0 1 20 " +
        "10c0 1.183-.31 2.377-.81 3.533 M9.13 9.13a3 3 0 0 0 3.74 3.74",
    )
    val Bell = icon(
        "M10.268 21a2 2 0 0 0 3.464 0 M3.262 15.326A1 1 0 0 0 4 17h16a1 1 0 0 0 .74-1.673C19.41 13.956 " +
        "18 12.499 18 8A6 6 0 0 0 6 8c0 4.499-1.411 5.956-2.738 7.326",
    )
    val Battery = icon(
        "M11 7l-3 5h4l-3 5 M14.856 6H16a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-2.935 M22 14v-4 M5.14 18H4a2 2 0 " +
        "0 1-2-2V8a2 2 0 0 1 2-2h2.936",
    )
    val Vibrate = icon(
        "M2 8l2 2-2 2 2 2-2 2 M22 8l-2 2 2 2-2 2 2 2 M10 5h4a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-4a2 2 0 0 " +
        "1 -2 -2v-10a2 2 0 0 1 2 -2z",
    )
    val Sparkles = icon(
        "M11.017 2.814a1 1 0 0 1 1.966 0l1.051 5.558a2 2 0 0 0 1.594 1.594l5.558 1.051a1 1 0 0 1 0 " +
        "1.966l-5.558 1.051a2 2 0 0 0-1.594 1.594l-1.051 5.558a1 1 0 0 1-1.966 0l-1.051-5.558a2 2 0 0 " +
        "0-1.594-1.594l-5.558-1.051a1 1 0 0 1 0-1.966l5.558-1.051a2 2 0 0 0 1.594-1.594z M20 2v4 M22 " +
        "4h-4 M2 20a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
    )
    val Eye = icon(
        "M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 " +
        "1-19.876 0 M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
    )
    val Key = icon(
        "M2.586 17.414A2 2 0 0 0 2 18.828V21a1 1 0 0 0 1 1h3a1 1 0 0 0 1-1v-1a1 1 0 0 1 1-1h1a1 1 0 0 0 " +
        "1-1v-1a1 1 0 0 1 1-1h.172a2 2 0 0 0 1.414-.586l.814-.814a6.5 6.5 0 1 0-4-4z M16.4 7.6h.01",
    )
    val Share = icon(
        "M15 5a3 3 0 1 0 6 0a3 3 0 1 0 -6 0 M3 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0 M15 19a3 3 0 1 0 6 0a3 3 " +
        "0 1 0 -6 0 M8.59 13.51L15.42 17.49 M15.41 6.51L8.59 10.49",
    )
    val LogOut = icon(
        "M16 17l5-5-5-5 M21 12H9 M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4",
    )
    val Languages = icon(
        "M5 8l6 6 M4 14l6-6 2-3 M2 5h12 M7 2h1 M22 22l-5-10-5 10 M14 18h6",
    )
    val Paste = icon(
        "M12 14h8 M16 4h2a2 2 0 0 1 2 2v2.37 M17 17l3-3-3-3 M8 4H6a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h12a2 2 0 " +
        "0 0 2-2v-.37 M9 2h6a1 1 0 0 1 1 1v2a1 1 0 0 1 -1 1h-6a1 1 0 0 1 -1 -1v-2a1 1 0 0 1 1 -1z",
    )
    val EyeOff = icon(
        "M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.747 10.747 0 0 1-1.444 2.49 " +
        "M14.084 14.158a3 3 0 0 1-4.242-4.242 M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 " +
        "10.75 10.75 0 0 1 4.446-5.143 M2 2l20 20",
    )
    val Copy = icon(
        "M10 8h10a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2z M4 16c-1.1 " +
        "0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2",
    )
    val Trash = icon(
        "M10 11v6 M14 11v6 M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6 M3 6h18 M8 6V4a2 2 0 0 1 2-2h4a2 2 0 " +
        "0 1 2 2v2",
    )
    val Check = icon(
        "M20 6L9 17l-5-5",
    )
    val Forward = icon(
        "M9 18l6-6-6-6",
    )
    val Users = icon(
        "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2 M16 3.128a4 4 0 0 1 0 7.744 M22 21v-2a4 4 0 0 " +
        "0-3-3.87 M5 7a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
    )
    val Pencil = icon(
        "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 " +
        ".623.622l4.353-1.32a2 2 0 0 0 .83-.497z M15 5l4 4",
    )
    val Route = icon(
        "M10.586 5.414l-5.172 5.172 M18.586 13.414l-5.172 5.172 M6 12h12 M10 20a2 2 0 1 0 4 0a2 2 0 1 0 " +
        "-4 0 M10 4a2 2 0 1 0 4 0a2 2 0 1 0 -4 0 M18 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0 M2 12a2 2 0 1 0 4 " +
        "0a2 2 0 1 0 -4 0",
    )
    val Clock = icon(
        "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0 M12 6v6l4 2",
    )
    val Close = icon(
        "M18 6L6 18 M6 6l12 12",
    )
    val Info = icon(
        "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0 M12 16v-4 M12 8h.01",
    )
    val Feather = icon(
        "M14.086 18.412A2 2 0 0 1 12.67 19H5v-7.672a2 2 0 0 1 .586-1.414L11.75 3.75a6 6 0 1 1 8.49 8.49z " +
        "M16 8L2 22 M17.488 15H9",
    )
    val ArrowUp = icon(
        "M5 12l7-7 7 7 M12 19V5",
    )
    val Alert = icon(
        "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0 M12 8L12 12 M12 16L12.01 16",
    )

    private fun icon(shape: String): ImageVector = ImageVector.Builder(
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(shape),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.6f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}
