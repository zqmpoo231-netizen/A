package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight Material-style 24dp vector icons replacing material-icons-extended
 * to keep APK size compact while preserving crisp visual iconography.
 */
object MiraIcons {

    private val fillBrush = SolidColor(Color.Black)

    private inline fun vec(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()

    private fun ImageVector.Builder.fillPath(pathData: ImageVector.Builder.() -> Unit) {
        path(
            fill = fillBrush,
            pathFillType = PathFillType.NonZero
        ) { }
    }

    val AutoAwesome: ImageVector by lazy {
        vec("AutoAwesome") {
            path(fill = fillBrush) {
                moveTo(19f, 9f)
                lineTo(20.25f, 6.25f)
                lineTo(23f, 5f)
                lineTo(20.25f, 3.75f)
                lineTo(19f, 1f)
                lineTo(17.75f, 3.75f)
                lineTo(15f, 5f)
                lineTo(17.75f, 6.25f)
                close()
                moveTo(19f, 15f)
                lineTo(17.75f, 17.75f)
                lineTo(15f, 19f)
                lineTo(17.75f, 20.25f)
                lineTo(19f, 23f)
                lineTo(20.25f, 20.25f)
                lineTo(23f, 19f)
                lineTo(20.25f, 17.75f)
                close()
                moveTo(11.5f, 9.5f)
                lineTo(9f, 4f)
                lineTo(6.5f, 9.5f)
                lineTo(1f, 12f)
                lineTo(6.5f, 14.5f)
                lineTo(9f, 20f)
                lineTo(11.5f, 14.5f)
                lineTo(17f, 12f)
                close()
            }
        }
    }

    val Mic: ImageVector by lazy {
        vec("Mic") {
            path(fill = fillBrush) {
                moveTo(12f, 14f)
                curveTo(13.66f, 14f, 15f, 12.66f, 15f, 11f)
                verticalLineTo(5f)
                curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
                reflectiveCurveTo(9f, 3.34f, 9f, 5f)
                verticalLineTo(11f)
                curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
                close()
                moveTo(17f, 11f)
                curveTo(17f, 13.76f, 14.76f, 16f, 12f, 16f)
                reflectiveCurveTo(7f, 13.76f, 7f, 11f)
                horizontalLineTo(5f)
                curveTo(5f, 14.53f, 7.61f, 17.43f, 11f, 17.92f)
                verticalLineTo(21f)
                horizontalLineTo(13f)
                verticalLineTo(17.92f)
                curveTo(16.39f, 17.43f, 19f, 14.53f, 19f, 11f)
                close()
            }
        }
    }

    val MicOff: ImageVector by lazy {
        vec("MicOff") {
            path(fill = fillBrush) {
                moveTo(19f, 11f)
                horizontalLineTo(17f)
                curveTo(17f, 11.74f, 16.84f, 12.44f, 16.54f, 13.07f)
                lineTo(17.97f, 14.5f)
                curveTo(18.62f, 13.48f, 19f, 12.28f, 19f, 11f)
                close()
                moveTo(15f, 11.17f)
                verticalLineTo(5f)
                curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
                curveTo(10.34f, 2f, 9f, 3.34f, 9f, 5f)
                verticalLineTo(5.17f)
                close()
                moveTo(4.27f, 3f)
                lineTo(3f, 4.27f)
                lineTo(9f, 10.27f)
                verticalLineTo(11f)
                curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
                curveTo(12.23f, 14f, 12.44f, 13.97f, 12.65f, 13.92f)
                lineTo(14.31f, 15.58f)
                curveTo(13.6f, 15.91f, 12.82f, 16.1f, 12f, 16.1f)
                curveTo(9.24f, 16.1f, 7f, 13.86f, 7f, 11.1f)
                horizontalLineTo(5f)
                curveTo(5f, 14.52f, 7.61f, 17.43f, 11f, 17.92f)
                verticalLineTo(21f)
                horizontalLineTo(13f)
                verticalLineTo(17.92f)
                curveTo(13.91f, 17.79f, 14.77f, 17.48f, 15.54f, 17.02f)
                lineTo(19.73f, 21.21f)
                lineTo(21f, 19.94f)
                close()
            }
        }
    }

    val CallEnd: ImageVector by lazy {
        vec("CallEnd") {
            path(fill = fillBrush) {
                moveTo(12f, 9f)
                curveTo(10.4f, 9f, 8.85f, 9.25f, 7.4f, 9.72f)
                verticalLineTo(12.82f)
                curveTo(7.4f, 13.21f, 7.17f, 13.56f, 6.84f, 13.72f)
                curveTo(5.86f, 14.21f, 4.97f, 14.84f, 4.17f, 15.57f)
                curveTo(3.99f, 15.75f, 3.74f, 15.85f, 3.47f, 15.85f)
                curveTo(3.19f, 15.85f, 2.94f, 15.74f, 2.76f, 15.56f)
                lineTo(0.29f, 13.08f)
                curveTo(0.11f, 12.9f, 0f, 12.65f, 0f, 12.37f)
                curveTo(0f, 12.09f, 0.11f, 11.84f, 0.29f, 11.66f)
                curveTo(3.34f, 8.77f, 7.46f, 7f, 12f, 7f)
                reflectiveCurveTo(20.66f, 8.77f, 23.71f, 11.66f)
                curveTo(23.89f, 11.84f, 24f, 12.09f, 24f, 12.37f)
                curveTo(24f, 12.65f, 23.89f, 12.9f, 23.71f, 13.08f)
                lineTo(21.23f, 15.56f)
                curveTo(21.05f, 15.74f, 20.8f, 15.85f, 20.52f, 15.85f)
                curveTo(20.25f, 15.85f, 20f, 15.74f, 19.82f, 15.56f)
                curveTo(19.03f, 14.83f, 18.13f, 14.2f, 17.16f, 13.71f)
                curveTo(16.83f, 13.55f, 16.6f, 13.2f, 16.6f, 12.81f)
                verticalLineTo(9.71f)
                curveTo(15.15f, 9.25f, 13.6f, 9f, 12f, 9f)
                close()
            }
        }
    }

    val Hearing: ImageVector by lazy {
        vec("Hearing") {
            path(fill = fillBrush) {
                moveTo(17f, 20f)
                curveTo(17f, 21.1f, 16.1f, 22f, 15f, 22f)
                reflectiveCurveTo(13f, 21.1f, 13f, 20f)
                reflectiveCurveTo(13.9f, 18f, 15f, 18f)
                reflectiveCurveTo(17f, 18.9f, 17f, 20f)
                close()
                moveTo(9f, 2f)
                curveTo(5.69f, 2f, 3f, 4.69f, 3f, 8f)
                horizontalLineTo(5f)
                curveTo(5f, 5.79f, 6.79f, 4f, 9f, 4f)
                reflectiveCurveTo(13f, 5.79f, 13f, 8f)
                curveTo(13f, 9.48f, 12.19f, 10.77f, 11f, 11.46f)
                curveTo(9.81f, 12.15f, 9f, 13.43f, 9f, 14.9f)
                verticalLineTo(17f)
                horizontalLineTo(11f)
                verticalLineTo(14.9f)
                curveTo(11f, 14.18f, 11.39f, 13.52f, 12.01f, 13.17f)
                curveTo(13.8f, 12.14f, 15f, 10.21f, 15f, 8f)
                curveTo(15f, 4.69f, 12.31f, 2f, 9f, 2f)
                close()
            }
        }
    }

    val VolumeUp: ImageVector by lazy {
        vec("VolumeUp") {
            path(fill = fillBrush) {
                moveTo(3f, 9f)
                verticalLineTo(15f)
                horizontalLineTo(7f)
                lineTo(12f, 20f)
                verticalLineTo(4f)
                lineTo(7f, 9f)
                close()
                moveTo(16.5f, 12f)
                curveTo(16.5f, 10.23f, 15.48f, 8.71f, 14f, 7.97f)
                verticalLineTo(16.02f)
                curveTo(15.48f, 15.29f, 16.5f, 13.77f, 16.5f, 12f)
                close()
                moveTo(14f, 3.23f)
                verticalLineTo(5.29f)
                curveTo(16.89f, 6.15f, 19f, 8.83f, 19f, 12f)
                reflectiveCurveTo(16.89f, 17.85f, 14f, 18.71f)
                verticalLineTo(20.77f)
                curveTo(18.01f, 19.86f, 21f, 16.28f, 21f, 12f)
                reflectiveCurveTo(18.01f, 4.14f, 14f, 3.23f)
                close()
            }
        }
    }

    val Chat: ImageVector by lazy {
        vec("Chat") {
            path(fill = fillBrush) {
                moveTo(20f, 2f)
                horizontalLineTo(4f)
                curveTo(2.9f, 2f, 2f, 2.9f, 2f, 4f)
                verticalLineTo(22f)
                lineTo(6f, 18f)
                horizontalLineTo(20f)
                curveTo(21.1f, 18f, 22f, 17.1f, 22f, 16f)
                verticalLineTo(4f)
                curveTo(22f, 2.9f, 21.1f, 2f, 20f, 2f)
                close()
                moveTo(6f, 9f)
                horizontalLineTo(18f)
                verticalLineTo(11f)
                horizontalLineTo(6f)
                close()
                moveTo(14f, 14f)
                horizontalLineTo(6f)
                verticalLineTo(12f)
                horizontalLineTo(14f)
                close()
                moveTo(18f, 8f)
                horizontalLineTo(6f)
                verticalLineTo(6f)
                horizontalLineTo(18f)
                close()
            }
        }
    }

    val History: ImageVector by lazy {
        vec("History") {
            path(fill = fillBrush) {
                moveTo(13f, 3f)
                curveTo(8.03f, 3f, 4f, 7.03f, 4f, 12f)
                horizontalLineTo(1f)
                lineTo(4.89f, 15.89f)
                lineTo(4.96f, 16.03f)
                lineTo(9f, 12f)
                horizontalLineTo(6f)
                curveTo(6f, 8.13f, 9.13f, 5f, 13f, 5f)
                reflectiveCurveTo(20f, 8.13f, 20f, 12f)
                reflectiveCurveTo(16.87f, 19f, 13f, 19f)
                curveTo(11.07f, 19f, 9.32f, 18.21f, 8.06f, 16.94f)
                lineTo(6.64f, 18.36f)
                curveTo(8.27f, 19.99f, 10.51f, 21f, 13f, 21f)
                curveTo(17.97f, 21f, 22f, 16.97f, 22f, 12f)
                reflectiveCurveTo(17.97f, 3f, 13f, 3f)
                close()
                moveTo(12f, 8f)
                verticalLineTo(13f)
                lineTo(16.28f, 15.54f)
                lineTo(17f, 14.33f)
                lineTo(13.5f, 12.25f)
                verticalLineTo(8f)
                close()
            }
        }
    }

    val Tune: ImageVector by lazy {
        vec("Tune") {
            path(fill = fillBrush) {
                moveTo(3f, 17f)
                verticalLineTo(19f)
                horizontalLineTo(9f)
                verticalLineTo(17f)
                close()
                moveTo(3f, 5f)
                verticalLineTo(7f)
                horizontalLineTo(13f)
                verticalLineTo(5f)
                close()
                moveTo(13f, 21f)
                verticalLineTo(19f)
                horizontalLineTo(21f)
                verticalLineTo(17f)
                horizontalLineTo(13f)
                verticalLineTo(15f)
                horizontalLineTo(11f)
                verticalLineTo(21f)
                close()
                moveTo(7f, 9f)
                verticalLineTo(11f)
                horizontalLineTo(3f)
                verticalLineTo(13f)
                horizontalLineTo(7f)
                verticalLineTo(15f)
                horizontalLineTo(9f)
                verticalLineTo(9f)
                close()
                moveTo(21f, 13f)
                verticalLineTo(11f)
                horizontalLineTo(11f)
                verticalLineTo(13f)
                close()
                moveTo(15f, 9f)
                horizontalLineTo(17f)
                verticalLineTo(7f)
                horizontalLineTo(21f)
                verticalLineTo(5f)
                horizontalLineTo(17f)
                verticalLineTo(3f)
                horizontalLineTo(15f)
                close()
            }
        }
    }

    val Videocam: ImageVector by lazy {
        vec("Videocam") {
            path(fill = fillBrush) {
                moveTo(17f, 10.5f)
                verticalLineTo(7f)
                curveTo(17f, 6.45f, 16.55f, 6f, 16f, 6f)
                horizontalLineTo(4f)
                curveTo(3.45f, 6f, 3f, 6.45f, 3f, 7f)
                verticalLineTo(17f)
                curveTo(3f, 17.55f, 3.45f, 18f, 4f, 18f)
                horizontalLineTo(16f)
                curveTo(16.55f, 18f, 17f, 17.55f, 17f, 17f)
                verticalLineTo(13.5f)
                lineTo(21f, 17.5f)
                verticalLineTo(6.5f)
                close()
            }
        }
    }

    val VideocamOff: ImageVector by lazy {
        vec("VideocamOff") {
            path(fill = fillBrush) {
                moveTo(21f, 6.5f)
                lineTo(17f, 10.5f)
                verticalLineTo(7f)
                curveTo(17f, 6.45f, 16.55f, 6f, 16f, 6f)
                horizontalLineTo(9.82f)
                lineTo(21f, 17.18f)
                close()
                moveTo(3.27f, 2f)
                lineTo(2f, 3.27f)
                lineTo(4.73f, 6f)
                horizontalLineTo(4f)
                curveTo(3.45f, 6f, 3f, 6.45f, 3f, 7f)
                verticalLineTo(17f)
                curveTo(3f, 17.55f, 3.45f, 18f, 4f, 18f)
                horizontalLineTo(16f)
                curveTo(16.21f, 18f, 16.39f, 17.92f, 16.55f, 17.81f)
                lineTo(19.73f, 21f)
                lineTo(21f, 19.73f)
                close()
            }
        }
    }

    val AddPhotoAlternate: ImageVector by lazy {
        vec("AddPhotoAlternate") {
            path(fill = fillBrush) {
                moveTo(19f, 7f)
                verticalLineTo(9.99f)
                horizontalLineTo(17f)
                verticalLineTo(7f)
                horizontalLineTo(14f)
                verticalLineTo(5f)
                horizontalLineTo(17f)
                verticalLineTo(2f)
                horizontalLineTo(19f)
                verticalLineTo(5f)
                horizontalLineTo(22f)
                verticalLineTo(7f)
                close()
                moveTo(16f, 11f)
                verticalLineTo(8f)
                horizontalLineTo(13f)
                verticalLineTo(5f)
                horizontalLineTo(5f)
                curveTo(3.9f, 5f, 3f, 5.9f, 3f, 7f)
                verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                horizontalLineTo(17f)
                curveTo(18.1f, 21f, 19f, 20.1f, 19f, 19f)
                verticalLineTo(11f)
                close()
                moveTo(5f, 19f)
                lineTo(8f, 15f)
                lineTo(10.5f, 18f)
                lineTo(14f, 13.5f)
                lineTo(17.5f, 19f)
                close()
            }
        }
    }

    val Collections: ImageVector by lazy {
        vec("Collections") {
            path(fill = fillBrush) {
                moveTo(22f, 16f)
                verticalLineTo(4f)
                curveTo(22f, 2.9f, 21.1f, 2f, 20f, 2f)
                horizontalLineTo(8f)
                curveTo(6.9f, 2f, 6f, 2.9f, 6f, 4f)
                verticalLineTo(16f)
                curveTo(6f, 17.1f, 6.9f, 18f, 8f, 18f)
                horizontalLineTo(20f)
                curveTo(21.1f, 18f, 22f, 17.1f, 22f, 16f)
                close()
                moveTo(11f, 12f)
                lineTo(13.03f, 14.71f)
                lineTo(16f, 11f)
                lineTo(20f, 16f)
                horizontalLineTo(8f)
                close()
                moveTo(2f, 6f)
                verticalLineTo(20f)
                curveTo(2f, 21.1f, 2.9f, 22f, 4f, 22f)
                horizontalLineTo(18f)
                verticalLineTo(20f)
                horizontalLineTo(4f)
                verticalLineTo(6f)
                close()
            }
        }
    }

    val DeleteOutline: ImageVector by lazy {
        vec("DeleteOutline") {
            path(fill = fillBrush) {
                moveTo(6f, 19f)
                curveTo(6f, 20.1f, 6.9f, 21f, 8f, 21f)
                horizontalLineTo(16f)
                curveTo(17.1f, 21f, 18f, 20.1f, 18f, 19f)
                verticalLineTo(7f)
                horizontalLineTo(6f)
                close()
                moveTo(8f, 9f)
                horizontalLineTo(16f)
                verticalLineTo(19f)
                horizontalLineTo(8f)
                close()
                moveTo(15.5f, 4f)
                lineTo(14.5f, 3f)
                horizontalLineTo(9.5f)
                lineTo(8.5f, 4f)
                horizontalLineTo(5f)
                verticalLineTo(6f)
                horizontalLineTo(19f)
                verticalLineTo(4f)
                close()
            }
        }
    }

    val DeleteSweep: ImageVector by lazy {
        vec("DeleteSweep") {
            path(fill = fillBrush) {
                moveTo(15f, 16f)
                horizontalLineTo(19f)
                verticalLineTo(18f)
                horizontalLineTo(15f)
                close()
                moveTo(15f, 8f)
                horizontalLineTo(22f)
                verticalLineTo(10f)
                horizontalLineTo(15f)
                close()
                moveTo(15f, 12f)
                horizontalLineTo(21f)
                verticalLineTo(14f)
                horizontalLineTo(15f)
                close()
                moveTo(3f, 18f)
                curveTo(3f, 19.1f, 3.9f, 20f, 5f, 20f)
                horizontalLineTo(11f)
                curveTo(12.1f, 20f, 13f, 19.1f, 13f, 18f)
                verticalLineTo(8f)
                horizontalLineTo(3f)
                close()
                moveTo(14f, 5f)
                horizontalLineTo(11f)
                lineTo(10f, 4f)
                horizontalLineTo(6f)
                lineTo(5f, 5f)
                horizontalLineTo(2f)
                verticalLineTo(7f)
                horizontalLineTo(14f)
                close()
            }
        }
    }

    val BubbleChart: ImageVector by lazy {
        vec("BubbleChart") {
            path(fill = fillBrush) {
                moveTo(7.2f, 14.4f)
                moveToRelative(-3.2f, 0f)
                arcToRelative(3.2f, 3.2f, 0f, true, true, 6.4f, 0f)
                arcToRelative(3.2f, 3.2f, 0f, true, true, -6.4f, 0f)
                moveTo(14.8f, 18f)
                moveToRelative(-2f, 0f)
                arcToRelative(2f, 2f, 0f, true, true, 4f, 0f)
                arcToRelative(2f, 2f, 0f, true, true, -4f, 0f)
                moveTo(15.2f, 8.8f)
                moveToRelative(-4.8f, 0f)
                arcToRelative(4.8f, 4.8f, 0f, true, true, 9.6f, 0f)
                arcToRelative(4.8f, 4.8f, 0f, true, true, -9.6f, 0f)
            }
        }
    }

    val StopCircle: ImageVector by lazy {
        vec("StopCircle") {
            path(fill = fillBrush) {
                moveTo(12f, 2f)
                curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
                reflectiveCurveTo(6.48f, 22f, 12f, 22f)
                reflectiveCurveTo(22f, 17.52f, 22f, 12f)
                reflectiveCurveTo(17.52f, 2f, 12f, 2f)
                close()
                moveTo(16f, 16f)
                horizontalLineTo(8f)
                verticalLineTo(8f)
                horizontalLineTo(16f)
                close()
            }
        }
    }

    val Stop: ImageVector by lazy {
        vec("Stop") {
            path(fill = fillBrush) {
                moveTo(6f, 6f)
                horizontalLineTo(18f)
                verticalLineTo(18f)
                horizontalLineTo(6f)
                close()
            }
        }
    }

    val GraphicEq: ImageVector by lazy {
        vec("GraphicEq") {
            path(fill = fillBrush) {
                moveTo(7f, 18f)
                horizontalLineTo(9f)
                verticalLineTo(6f)
                horizontalLineTo(7f)
                close()
                moveTo(11f, 22f)
                horizontalLineTo(13f)
                verticalLineTo(2f)
                horizontalLineTo(11f)
                close()
                moveTo(3f, 14f)
                horizontalLineTo(5f)
                verticalLineTo(10f)
                horizontalLineTo(3f)
                close()
                moveTo(15f, 18f)
                horizontalLineTo(17f)
                verticalLineTo(6f)
                horizontalLineTo(15f)
                close()
                moveTo(19f, 10f)
                verticalLineTo(14f)
                horizontalLineTo(21f)
                verticalLineTo(10f)
                close()
            }
        }
    }

    val Key: ImageVector by lazy {
        vec("Key") {
            path(fill = fillBrush) {
                moveTo(12.65f, 10f)
                curveTo(11.83f, 7.67f, 9.61f, 6f, 7f, 6f)
                curveTo(3.69f, 6f, 1f, 8.69f, 1f, 12f)
                reflectiveCurveTo(3.69f, 18f, 7f, 18f)
                curveTo(9.61f, 18f, 11.83f, 16.33f, 12.65f, 14f)
                horizontalLineTo(17f)
                verticalLineTo(18f)
                horizontalLineTo(21f)
                verticalLineTo(14f)
                horizontalLineTo(23f)
                verticalLineTo(10f)
                close()
                moveTo(7f, 14f)
                curveTo(5.9f, 14f, 5f, 13.1f, 5f, 12f)
                reflectiveCurveTo(5.9f, 10f, 7f, 10f)
                reflectiveCurveTo(9f, 10.9f, 9f, 12f)
                reflectiveCurveTo(8.1f, 14f, 7f, 14f)
                close()
            }
        }
    }

    val ContentPaste: ImageVector by lazy {
        vec("ContentPaste") {
            path(fill = fillBrush) {
                moveTo(19f, 2f)
                horizontalLineTo(14.82f)
                curveTo(14.4f, 0.84f, 13.3f, 0f, 12f, 0f)
                reflectiveCurveTo(9.6f, 0.84f, 9.18f, 2f)
                horizontalLineTo(5f)
                curveTo(3.9f, 2f, 3f, 2.9f, 3f, 4f)
                verticalLineTo(20f)
                curveTo(3f, 21.1f, 3.9f, 22f, 5f, 22f)
                horizontalLineTo(19f)
                curveTo(20.1f, 22f, 21f, 21.1f, 21f, 20f)
                verticalLineTo(4f)
                curveTo(21f, 2.9f, 20.1f, 2f, 19f, 2f)
                close()
                moveTo(12f, 2f)
                curveTo(12.55f, 2f, 13f, 2.45f, 13f, 3f)
                reflectiveCurveTo(12.55f, 4f, 12f, 4f)
                reflectiveCurveTo(11f, 3.55f, 11f, 3f)
                reflectiveCurveTo(11.45f, 2f, 12f, 2f)
                close()
                moveTo(19f, 20f)
                horizontalLineTo(5f)
                verticalLineTo(4f)
                horizontalLineTo(7f)
                verticalLineTo(7f)
                horizontalLineTo(17f)
                verticalLineTo(4f)
                horizontalLineTo(19f)
                close()
            }
        }
    }

    val Visibility: ImageVector by lazy {
        vec("Visibility") {
            path(fill = fillBrush) {
                moveTo(12f, 4.5f)
                curveTo(7f, 4.5f, 2.73f, 7.61f, 1f, 12f)
                curveTo(2.73f, 16.39f, 7f, 19.5f, 12f, 19.5f)
                reflectiveCurveTo(21.27f, 16.39f, 23f, 12f)
                curveTo(21.27f, 7.61f, 17f, 4.5f, 12f, 4.5f)
                close()
                moveTo(12f, 17f)
                curveTo(9.24f, 17f, 7f, 14.76f, 7f, 12f)
                reflectiveCurveTo(9.24f, 7f, 12f, 7f)
                reflectiveCurveTo(17f, 9.24f, 17f, 12f)
                reflectiveCurveTo(14.76f, 17f, 12f, 17f)
                close()
                moveTo(12f, 9f)
                curveTo(10.34f, 9f, 9f, 10.34f, 9f, 12f)
                reflectiveCurveTo(10.34f, 15f, 12f, 15f)
                reflectiveCurveTo(15f, 13.66f, 15f, 12f)
                reflectiveCurveTo(13.66f, 9f, 12f, 9f)
                close()
            }
        }
    }

    val VisibilityOff: ImageVector by lazy {
        vec("VisibilityOff") {
            path(fill = fillBrush) {
                moveTo(12f, 7f)
                curveTo(14.76f, 7f, 17f, 9.24f, 17f, 12f)
                curveTo(17f, 12.65f, 16.87f, 13.26f, 16.64f, 13.83f)
                lineTo(19.56f, 16.75f)
                curveTo(21.07f, 15.49f, 22.26f, 13.86f, 23f, 12f)
                curveTo(21.27f, 7.61f, 17f, 4.5f, 12f, 4.5f)
                curveTo(10.6f, 4.5f, 9.26f, 4.75f, 8.01f, 5.2f)
                lineTo(10.17f, 7.36f)
                curveTo(10.74f, 7.13f, 11.35f, 7f, 12f, 7f)
                close()
                moveTo(2f, 4.27f)
                lineTo(4.28f, 6.55f)
                lineTo(4.74f, 7.01f)
                curveTo(3.08f, 8.3f, 1.78f, 10.02f, 1f, 12f)
                curveTo(2.73f, 16.39f, 7f, 19.5f, 12f, 19.5f)
                curveTo(13.55f, 19.5f, 15.03f, 19.2f, 16.38f, 18.66f)
                lineTo(16.8f, 19.08f)
                lineTo(19.73f, 22f)
                lineTo(21f, 20.73f)
                lineTo(3.27f, 3f)
                close()
            }
        }
    }

    val OpenInBrowser: ImageVector by lazy {
        vec("OpenInBrowser") {
            path(fill = fillBrush) {
                moveTo(19f, 4f)
                horizontalLineTo(5f)
                curveTo(3.89f, 4f, 3f, 4.9f, 3f, 6f)
                verticalLineTo(18f)
                curveTo(3f, 19.1f, 3.89f, 20f, 5f, 20f)
                horizontalLineTo(9f)
                verticalLineTo(18f)
                horizontalLineTo(5f)
                verticalLineTo(8f)
                horizontalLineTo(19f)
                verticalLineTo(18f)
                horizontalLineTo(15f)
                verticalLineTo(20f)
                horizontalLineTo(19f)
                curveTo(20.1f, 20f, 21f, 19.1f, 21f, 18f)
                verticalLineTo(6f)
                curveTo(21f, 4.9f, 20.1f, 4f, 19f, 4f)
                close()
                moveTo(12f, 10f)
                lineTo(8f, 14f)
                horizontalLineTo(11f)
                verticalLineTo(20f)
                horizontalLineTo(13f)
                verticalLineTo(14f)
                horizontalLineTo(16f)
                close()
            }
        }
    }

    val Public: ImageVector by lazy {
        vec("Public") {
            path(fill = fillBrush) {
                moveTo(12f, 2f)
                curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
                reflectiveCurveTo(6.48f, 22f, 12f, 22f)
                reflectiveCurveTo(22f, 17.52f, 22f, 12f)
                reflectiveCurveTo(17.52f, 2f, 12f, 2f)
                close()
                moveTo(11f, 19.93f)
                curveTo(7.05f, 19.44f, 4f, 16.08f, 4f, 12f)
                curveTo(4f, 11.38f, 4.08f, 10.79f, 4.21f, 10.21f)
                lineTo(9f, 15f)
                verticalLineTo(16f)
                curveTo(9f, 17.1f, 9.9f, 18f, 11f, 18f)
                close()
                moveTo(17.9f, 17.39f)
                curveTo(17.64f, 16.58f, 16.9f, 16f, 16f, 16f)
                horizontalLineTo(15f)
                verticalLineTo(13f)
                curveTo(15f, 12.45f, 14.55f, 12f, 14f, 12f)
                horizontalLineTo(8f)
                verticalLineTo(10f)
                horizontalLineTo(10f)
                curveTo(10.55f, 10f, 11f, 9.55f, 11f, 9f)
                verticalLineTo(7f)
                horizontalLineTo(13f)
                curveTo(14.1f, 7f, 15f, 6.1f, 15f, 5f)
                verticalLineTo(4.59f)
                curveTo(17.93f, 5.78f, 20f, 8.65f, 20f, 12f)
                curveTo(20f, 14.08f, 19.2f, 15.97f, 17.9f, 17.39f)
                close()
            }
        }
    }

    val Psychology: ImageVector by lazy {
        vec("Psychology") {
            path(fill = fillBrush) {
                moveTo(13f, 8.57f)
                curveTo(12.21f, 8.57f, 11.57f, 9.21f, 11.57f, 10f)
                reflectiveCurveTo(12.21f, 11.43f, 13f, 11.43f)
                reflectiveCurveTo(14.43f, 10.79f, 14.43f, 10f)
                reflectiveCurveTo(13.79f, 8.57f, 13f, 8.57f)
                close()
                moveTo(19.94f, 9.06f)
                curveTo(19.5f, 5.73f, 16.8f, 3.16f, 13.43f, 3.01f)
                curveTo(9.46f, 2.83f, 6.18f, 6f, 6.18f, 9.93f)
                curveTo(6.18f, 10.79f, 6.34f, 11.61f, 6.62f, 12.37f)
                lineTo(4.24f, 15.46f)
                curveTo(3.92f, 15.88f, 4.19f, 16.5f, 4.72f, 16.5f)
                horizontalLineTo(6.18f)
                verticalLineTo(19f)
                curveTo(6.18f, 20.1f, 7.08f, 21f, 8.18f, 21f)
                horizontalLineTo(15f)
                verticalLineTo(17.5f)
                curveTo(17.95f, 16.66f, 20.38f, 12.42f, 19.94f, 9.06f)
                close()
            }
        }
    }

    val EditNote: ImageVector by lazy {
        vec("EditNote") {
            path(fill = fillBrush) {
                moveTo(3f, 10f)
                horizontalLineTo(14f)
                verticalLineTo(12f)
                horizontalLineTo(3f)
                close()
                moveTo(3f, 6f)
                horizontalLineTo(14f)
                verticalLineTo(8f)
                horizontalLineTo(3f)
                close()
                moveTo(3f, 14f)
                horizontalLineTo(10f)
                verticalLineTo(16f)
                horizontalLineTo(3f)
                close()
                moveTo(20.56f, 12.69f)
                lineTo(21.27f, 13.4f)
                curveTo(21.66f, 13.79f, 21.66f, 14.42f, 21.27f, 14.81f)
                lineTo(15.08f, 21f)
                horizontalLineTo(12f)
                verticalLineTo(17.92f)
                lineTo(18.19f, 11.73f)
                curveTo(18.58f, 11.34f, 19.21f, 11.34f, 19.6f, 11.73f)
                close()
            }
        }
    }

    val Save: ImageVector by lazy {
        vec("Save") {
            path(fill = fillBrush) {
                moveTo(17f, 3f)
                horizontalLineTo(5f)
                curveTo(3.89f, 3f, 3f, 3.9f, 3f, 5f)
                verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.89f, 21f, 5f, 21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                verticalLineTo(7f)
                close()
                moveTo(12f, 19f)
                curveTo(10.34f, 19f, 9f, 17.66f, 9f, 16f)
                reflectiveCurveTo(10.34f, 13f, 12f, 13f)
                reflectiveCurveTo(15f, 14.34f, 15f, 16f)
                reflectiveCurveTo(13.66f, 19f, 12f, 19f)
                close()
                moveTo(15f, 9f)
                horizontalLineTo(5f)
                verticalLineTo(5f)
                horizontalLineTo(15f)
                close()
            }
        }
    }

    val AccessibilityNew: ImageVector by lazy {
        vec("AccessibilityNew") {
            path(fill = fillBrush) {
                moveTo(20.5f, 6f)
                curveTo(17.89f, 6.7f, 14.83f, 7f, 12f, 7f)
                reflectiveCurveTo(6.11f, 6.7f, 3.5f, 6f)
                lineTo(3f, 8f)
                curveTo(4.86f, 8.5f, 7f, 8.83f, 9f, 9f)
                verticalLineTo(22f)
                horizontalLineTo(11f)
                verticalLineTo(16f)
                horizontalLineTo(13f)
                verticalLineTo(22f)
                horizontalLineTo(15f)
                verticalLineTo(9f)
                curveTo(17f, 8.83f, 19.14f, 8.5f, 21f, 8f)
                close()
                moveTo(12f, 6f)
                curveTo(13.1f, 6f, 14f, 5.1f, 14f, 4f)
                reflectiveCurveTo(13.1f, 2f, 12f, 2f)
                reflectiveCurveTo(10f, 2.9f, 10f, 4f)
                reflectiveCurveTo(10.9f, 6f, 12f, 6f)
                close()
            }
        }
    }

    val CameraAlt: ImageVector by lazy {
        vec("CameraAlt") {
            path(fill = fillBrush) {
                moveTo(12f, 12f)
                moveToRelative(-3.2f, 0f)
                arcToRelative(3.2f, 3.2f, 0f, true, true, 6.4f, 0f)
                arcToRelative(3.2f, 3.2f, 0f, true, true, -6.4f, 0f)
                moveTo(9f, 2f)
                lineTo(7.17f, 4f)
                horizontalLineTo(4f)
                curveTo(2.9f, 4f, 2f, 4.9f, 2f, 6f)
                verticalLineTo(18f)
                curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f)
                horizontalLineTo(20f)
                curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f)
                verticalLineTo(6f)
                curveTo(22f, 4.9f, 21.1f, 4f, 20f, 4f)
                horizontalLineTo(16.83f)
                lineTo(15f, 2f)
                close()
                moveTo(12f, 17f)
                curveTo(9.24f, 17f, 7f, 14.76f, 7f, 12f)
                reflectiveCurveTo(9.24f, 7f, 12f, 7f)
                reflectiveCurveTo(17f, 9.24f, 17f, 12f)
                reflectiveCurveTo(14.76f, 17f, 12f, 17f)
                close()
            }
        }
    }

    val Cameraswitch: ImageVector by lazy {
        vec("Cameraswitch") {
            path(fill = fillBrush) {
                moveTo(16f, 7f)
                horizontalLineTo(15f)
                lineTo(14f, 6f)
                horizontalLineTo(10f)
                lineTo(9f, 7f)
                horizontalLineTo(8f)
                curveTo(6.9f, 7f, 6f, 7.9f, 6f, 9f)
                verticalLineTo(15f)
                curveTo(6f, 16.1f, 6.9f, 17f, 8f, 17f)
                horizontalLineTo(16f)
                curveTo(17.1f, 17f, 18f, 16.1f, 18f, 15f)
                verticalLineTo(9f)
                curveTo(18f, 7.9f, 17.1f, 7f, 16f, 7f)
                close()
                moveTo(12f, 14f)
                curveTo(10.9f, 14f, 10f, 13.1f, 10f, 12f)
                reflectiveCurveTo(10.9f, 10f, 12f, 10f)
                reflectiveCurveTo(14f, 10.9f, 14f, 12f)
                reflectiveCurveTo(13.1f, 14f, 12f, 14f)
                close()
                moveTo(8.57f, 0.51f)
                lineTo(13.14f, 5f)
                lineTo(11f, 5f)
                verticalLineTo(2.94f)
                curveTo(6.6f, 3.4f, 3.2f, 7.1f, 3.2f, 11.6f)
                horizontalLineTo(1.2f)
                curveTo(1.2f, 6.1f, 5.4f, 1.5f, 10.8f, 0.9f)
                close()
                moveTo(15.43f, 23.49f)
                lineTo(10.86f, 19f)
                horizontalLineTo(13f)
                verticalLineTo(21.06f)
                curveTo(17.4f, 20.6f, 20.8f, 16.9f, 20.8f, 12.4f)
                horizontalLineTo(22.8f)
                curveTo(22.8f, 17.9f, 18.6f, 22.5f, 13.2f, 23.1f)
                close()
            }
        }
    }

    val Layers: ImageVector by lazy {
        vec("Layers") {
            path(fill = fillBrush) {
                moveTo(11.99f, 18.54f)
                lineTo(4.62f, 12.81f)
                lineTo(3f, 14.07f)
                lineTo(12f, 21.07f)
                lineTo(21f, 14.07f)
                lineTo(19.37f, 12.8f)
                close()
                moveTo(12f, 16f)
                lineTo(19.36f, 10.27f)
                lineTo(21f, 9f)
                lineTo(12f, 2f)
                lineTo(3f, 9f)
                lineTo(4.63f, 10.27f)
                close()
            }
        }
    }

    val NotificationsActive: ImageVector by lazy {
        vec("NotificationsActive") {
            path(fill = fillBrush) {
                moveTo(7.58f, 4.08f)
                lineTo(6.15f, 2.65f)
                curveTo(3.75f, 4.48f, 2.17f, 7.3f, 2.03f, 10.5f)
                horizontalLineTo(4.03f)
                curveTo(4.18f, 7.85f, 5.54f, 5.53f, 7.58f, 4.08f)
                close()
                moveTo(19.97f, 10.5f)
                horizontalLineTo(21.97f)
                curveTo(21.82f, 7.3f, 20.24f, 4.48f, 17.85f, 2.65f)
                lineTo(16.43f, 4.08f)
                curveTo(18.45f, 5.53f, 19.82f, 7.85f, 19.97f, 10.5f)
                close()
                moveTo(18f, 11f)
                curveTo(18f, 7.93f, 16.36f, 5.36f, 13.5f, 4.68f)
                verticalLineTo(4f)
                curveTo(13.5f, 3.17f, 12.83f, 2.5f, 12f, 2.5f)
                reflectiveCurveTo(10.5f, 3.17f, 10.5f, 4f)
                verticalLineTo(4.68f)
                curveTo(7.63f, 5.36f, 6f, 7.92f, 6f, 11f)
                verticalLineTo(16f)
                lineTo(4f, 18f)
                verticalLineTo(19f)
                horizontalLineTo(20f)
                verticalLineTo(18f)
                lineTo(18f, 16f)
                close()
                moveTo(12f, 22f)
                curveTo(13.1f, 22f, 14f, 21.1f, 14f, 20f)
                horizontalLineTo(10f)
                curveTo(10f, 21.1f, 10.89f, 22f, 12f, 22f)
                close()
            }
        }
    }

    val Forum: ImageVector by lazy {
        vec("Forum") {
            path(fill = fillBrush) {
                moveTo(21f, 6f)
                horizontalLineTo(19f)
                verticalLineTo(15f)
                horizontalLineTo(6f)
                verticalLineTo(17f)
                curveTo(6f, 17.55f, 6.45f, 18f, 7f, 18f)
                horizontalLineTo(18f)
                lineTo(22f, 22f)
                verticalLineTo(7f)
                curveTo(22f, 6.45f, 21.55f, 6f, 21f, 6f)
                close()
                moveTo(17f, 12f)
                verticalLineTo(3f)
                curveTo(17f, 2.45f, 16.55f, 2f, 16f, 2f)
                horizontalLineTo(3f)
                curveTo(2.45f, 2f, 2f, 2.45f, 2f, 3f)
                verticalLineTo(17f)
                lineTo(6f, 13f)
                horizontalLineTo(16f)
                curveTo(16.55f, 13f, 17f, 12.55f, 17f, 12f)
                close()
            }
        }
    }

    val Palette: ImageVector by lazy {
        vec("Palette") {
            path(fill = fillBrush) {
                moveTo(12f, 3f)
                curveTo(7.03f, 3f, 3f, 7.03f, 3f, 12f)
                reflectiveCurveTo(7.03f, 21f, 12f, 21f)
                curveTo(12.83f, 21f, 13.5f, 20.33f, 13.5f, 19.5f)
                curveTo(13.5f, 19.11f, 13.35f, 18.76f, 13.11f, 18.49f)
                curveTo(12.88f, 18.23f, 12.73f, 17.88f, 12.73f, 17.5f)
                curveTo(12.73f, 16.67f, 13.4f, 16f, 14.23f, 16f)
                horizontalLineTo(16f)
                curveTo(18.76f, 16f, 21f, 13.76f, 21f, 11f)
                curveTo(21f, 6.58f, 16.97f, 3f, 12f, 3f)
                close()
                moveTo(6.5f, 12f)
                curveTo(5.67f, 12f, 5f, 11.33f, 5f, 10.5f)
                reflectiveCurveTo(5.67f, 9f, 6.5f, 9f)
                reflectiveCurveTo(8f, 9.67f, 8f, 10.5f)
                reflectiveCurveTo(7.33f, 12f, 6.5f, 12f)
                close()
                moveTo(9.5f, 8f)
                curveTo(8.67f, 8f, 8f, 7.33f, 8f, 6.5f)
                reflectiveCurveTo(8.67f, 5f, 9.5f, 5f)
                reflectiveCurveTo(11f, 5.67f, 11f, 6.5f)
                reflectiveCurveTo(10.33f, 8f, 9.5f, 8f)
                close()
                moveTo(14.5f, 8f)
                curveTo(13.67f, 8f, 13f, 7.33f, 13f, 6.5f)
                reflectiveCurveTo(13.67f, 5f, 14.5f, 5f)
                reflectiveCurveTo(16f, 5.67f, 16f, 6.5f)
                reflectiveCurveTo(15.33f, 8f, 14.5f, 8f)
                close()
                moveTo(17.5f, 12f)
                curveTo(16.67f, 12f, 16f, 11.33f, 16f, 10.5f)
                reflectiveCurveTo(16.67f, 9f, 17.5f, 9f)
                reflectiveCurveTo(19f, 9.67f, 19f, 10.5f)
                reflectiveCurveTo(18.33f, 12f, 17.5f, 12f)
                close()
            }
        }
    }

    val PhoneAndroid: ImageVector by lazy {
        vec("PhoneAndroid") {
            path(fill = fillBrush) {
                moveTo(16f, 1f)
                horizontalLineTo(8f)
                curveTo(6.34f, 1f, 5f, 2.34f, 5f, 4f)
                verticalLineTo(20f)
                curveTo(5f, 21.66f, 6.34f, 23f, 8f, 23f)
                horizontalLineTo(16f)
                curveTo(17.66f, 23f, 19f, 21.66f, 19f, 20f)
                verticalLineTo(4f)
                curveTo(19f, 2.34f, 17.66f, 1f, 16f, 1f)
                close()
                moveTo(14f, 21f)
                horizontalLineTo(10f)
                verticalLineTo(20f)
                horizontalLineTo(14f)
                close()
                moveTo(17.25f, 18f)
                horizontalLineTo(6.75f)
                verticalLineTo(4f)
                horizontalLineTo(17.25f)
                close()
            }
        }
    }

    val RecordVoiceOver: ImageVector by lazy {
        vec("RecordVoiceOver") {
            path(fill = fillBrush) {
                moveTo(9f, 9f)
                moveToRelative(-4f, 0f)
                arcToRelative(4f, 4f, 0f, true, true, 8f, 0f)
                arcToRelative(4f, 4f, 0f, true, true, -8f, 0f)
                moveTo(9f, 15f)
                curveTo(6.33f, 15f, 1f, 16.34f, 1f, 19f)
                verticalLineTo(21f)
                horizontalLineTo(17f)
                verticalLineTo(19f)
                curveTo(17f, 16.34f, 11.67f, 15f, 9f, 15f)
                close()
                moveTo(16.76f, 5.36f)
                lineTo(15.08f, 7.05f)
                curveTo(16.02f, 8.21f, 16.02f, 9.79f, 15.08f, 10.95f)
                lineTo(16.76f, 12.64f)
                curveTo(18.78f, 10.57f, 18.78f, 7.43f, 16.76f, 5.36f)
                close()
                moveTo(20.07f, 2f)
                lineTo(18.44f, 3.63f)
                curveTo(21.19f, 6.58f, 21.19f, 11.42f, 18.44f, 14.37f)
                lineTo(20.07f, 16f)
                curveTo(23.98f, 12.16f, 23.98f, 5.84f, 20.07f, 2f)
                close()
            }
        }
    }

    val Language: ImageVector by lazy {
        vec("Language") {
            path(fill = fillBrush) {
                moveTo(11.99f, 2f)
                curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12f)
                reflectiveCurveTo(6.47f, 22f, 11.99f, 22f)
                curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
                reflectiveCurveTo(17.52f, 2f, 11.99f, 2f)
                close()
                moveTo(18.92f, 8f)
                horizontalLineTo(15.97f)
                curveTo(15.65f, 6.75f, 15.19f, 5.55f, 14.59f, 4.44f)
                curveTo(16.43f, 5.07f, 17.96f, 6.35f, 18.92f, 8f)
                close()
                moveTo(12f, 4.04f)
                curveTo(12.83f, 5.24f, 13.48f, 6.57f, 13.91f, 8f)
                horizontalLineTo(10.09f)
                curveTo(10.52f, 6.57f, 11.17f, 5.24f, 12f, 4.04f)
                close()
                moveTo(4.26f, 14f)
                curveTo(4.1f, 13.36f, 4f, 12.69f, 4f, 12f)
                reflectiveCurveTo(4.1f, 10.64f, 4.26f, 10f)
                horizontalLineTo(7.64f)
                curveTo(7.56f, 10.66f, 7.5f, 11.32f, 7.5f, 12f)
                reflectiveCurveTo(7.56f, 13.34f, 7.64f, 14f)
                close()
                moveTo(5.08f, 16f)
                horizontalLineTo(8.03f)
                curveTo(8.35f, 17.25f, 8.81f, 18.45f, 9.41f, 19.56f)
                curveTo(7.57f, 18.93f, 6.04f, 17.66f, 5.08f, 16f)
                close()
                moveTo(8.03f, 8f)
                horizontalLineTo(5.08f)
                curveTo(6.04f, 6.34f, 7.57f, 5.07f, 9.41f, 4.44f)
                curveTo(8.81f, 5.55f, 8.35f, 6.75f, 8.03f, 8f)
                close()
                moveTo(12f, 19.96f)
                curveTo(11.17f, 18.76f, 10.52f, 17.43f, 10.09f, 16f)
                horizontalLineTo(13.91f)
                curveTo(13.48f, 17.43f, 12.83f, 18.76f, 12f, 19.96f)
                close()
                moveTo(14.34f, 14f)
                horizontalLineTo(9.66f)
                curveTo(9.57f, 13.34f, 9.5f, 12.68f, 9.5f, 12f)
                reflectiveCurveTo(9.57f, 10.65f, 9.66f, 10f)
                horizontalLineTo(14.34f)
                curveTo(14.43f, 10.65f, 14.5f, 11.32f, 14.5f, 12f)
                reflectiveCurveTo(14.43f, 13.34f, 14.34f, 14f)
                close()
                moveTo(14.59f, 19.56f)
                curveTo(15.19f, 18.45f, 15.65f, 17.25f, 15.97f, 16f)
                horizontalLineTo(18.92f)
                curveTo(17.96f, 17.65f, 16.43f, 18.93f, 14.59f, 19.56f)
                close()
                moveTo(16.36f, 14f)
                curveTo(16.44f, 13.34f, 16.5f, 12.68f, 16.5f, 12f)
                reflectiveCurveTo(16.44f, 10.66f, 16.36f, 10f)
                horizontalLineTo(19.74f)
                curveTo(19.9f, 10.64f, 20f, 11.31f, 20f, 12f)
                reflectiveCurveTo(19.9f, 13.36f, 19.74f, 14f)
                close()
            }
        }
    }

    val Security: ImageVector by lazy {
        vec("Security") {
            path(fill = fillBrush) {
                moveTo(12f, 1f)
                lineTo(3f, 5f)
                verticalLineTo(11f)
                curveTo(3f, 16.55f, 6.84f, 21.74f, 12f, 23f)
                curveTo(17.16f, 21.74f, 21f, 16.55f, 21f, 11f)
                verticalLineTo(5f)
                close()
                moveTo(12f, 11.99f)
                horizontalLineTo(19f)
                curveTo(18.47f, 16.11f, 15.72f, 19.78f, 12f, 20.93f)
                verticalLineTo(12f)
                horizontalLineTo(5f)
                verticalLineTo(6.3f)
                lineTo(12f, 3.19f)
                close()
            }
        }
    }
}
