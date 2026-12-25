package io.github.juniorsir.vido.ui.theme

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Lean subset of official Material icons (replaces the ~39 MB material-icons-extended artifact).
 */
object VidoIcons {
    object Outlined {
        val Download: ImageVector by lazy {
            materialIcon(name = "Outlined.Download") {
                materialPath {
                    moveTo(19.0f, 9.0f)
                    horizontalLineToRelative(-4.0f)
                    lineTo(15.0f, 3.0f)
                    lineTo(9.0f, 3.0f)
                    verticalLineToRelative(6.0f)
                    lineTo(5.0f, 9.0f)
                    lineToRelative(7.0f, 7.0f)
                    lineToRelative(7.0f, -7.0f)
                    close()
                    moveTo(11.0f, 11.0f)
                    lineTo(11.0f, 5.0f)
                    horizontalLineToRelative(2f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(1.17f)
                    lineTo(12.0f, 13.17f)
                    lineTo(9.83f, 11.0f)
                    lineTo(11.0f, 11.0f)
                    close()
                    moveTo(5.0f, 18.0f)
                    horizontalLineToRelative(14.0f)
                    verticalLineToRelative(2f)
                    lineTo(5.0f, 20.0f)
                    close()
                }
            }
        }
        val History: ImageVector by lazy {
            materialIcon(name = "Outlined.History") {
                materialPath {
                    moveTo(13.0f, 3.0f)
                    curveToRelative(-4.97f, 0f, -9.0f, 4.03f, -9.0f, 9.0f)
                    lineTo(1f, 12.0f)
                    lineToRelative(3.89f, 3.89f)
                    lineToRelative(0.07f, 0.14f)
                    lineTo(9.0f, 12.0f)
                    lineTo(6.0f, 12.0f)
                    curveToRelative(0f, -3.87f, 3.13f, -7.0f, 7.0f, -7.0f)
                    reflectiveCurveToRelative(7.0f, 3.13f, 7.0f, 7.0f)
                    reflectiveCurveToRelative(-3.13f, 7.0f, -7.0f, 7.0f)
                    curveToRelative(-1.93f, 0f, -3.68f, -0.79f, -4.94f, -2.06f)
                    lineToRelative(-1.42f, 1.42f)
                    curveTo(8.27f, 19.99f, 10.51f, 21.0f, 13.0f, 21.0f)
                    curveToRelative(4.97f, 0f, 9.0f, -4.03f, 9.0f, -9.0f)
                    reflectiveCurveToRelative(-4.03f, -9.0f, -9.0f, -9.0f)
                    close()
                    moveTo(12.0f, 8.0f)
                    verticalLineToRelative(5.0f)
                    lineToRelative(4.25f, 2.52f)
                    lineToRelative(0.77f, -1.28f)
                    lineToRelative(-3.52f, -2.09f)
                    lineTo(13.5f, 8.0f)
                    close()
                }
            }
        }
    }

    object Rounded {
        val ArrowUpward: ImageVector by lazy {
            materialIcon(name = "Rounded.ArrowUpward") {
                materialPath {
                    moveTo(13.0f, 19.0f)
                    verticalLineTo(7.83f)
                    lineToRelative(4.88f, 4.88f)
                    curveToRelative(0.39f, 0.39f, 1.03f, 0.39f, 1.42f, 0f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
                    lineToRelative(-6.59f, -6.59f)
                    curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
                    lineToRelative(-6.6f, 6.58f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
                    curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
                    lineTo(11.0f, 7.83f)
                    verticalLineTo(19.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    close()
                }
            }
        }
        val Audiotrack: ImageVector by lazy {
            materialIcon(name = "Rounded.Audiotrack") {
                materialPath {
                    moveTo(12.0f, 5.0f)
                    verticalLineToRelative(8.55f)
                    curveToRelative(-0.94f, -0.54f, -2.1f, -0.75f, -3.33f, -0.32f)
                    curveToRelative(-1.34f, 0.48f, -2.37f, 1.67f, -2.61f, 3.07f)
                    curveToRelative(-0.46f, 2.74f, 1.86f, 5.08f, 4.59f, 4.65f)
                    curveToRelative(1.96f, -0.31f, 3.35f, -2.11f, 3.35f, -4.1f)
                    verticalLineTo(7.0f)
                    horizontalLineToRelative(2f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineToRelative(-2.0f)
                    curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
                    close()
                }
            }
        }
        val CleaningServices: ImageVector by lazy {
            materialIcon(name = "Rounded.CleaningServices") {
                materialPath {
                    moveTo(16.0f, 11.0f)
                    horizontalLineToRelative(-1.0f)
                    verticalLineTo(4.0f)
                    curveToRelative(0f, -1.66f, -1.34f, -3.0f, -3.0f, -3.0f)
                    horizontalLineToRelative(0f)
                    curveToRelative(-1.66f, 0f, -3.0f, 1.34f, -3.0f, 3.0f)
                    verticalLineToRelative(7.0f)
                    horizontalLineTo(8.0f)
                    curveToRelative(-2.76f, 0f, -5.0f, 2.24f, -5.0f, 5.0f)
                    verticalLineToRelative(5.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(14.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    verticalLineToRelative(-5.0f)
                    curveTo(21.0f, 13.24f, 18.76f, 11.0f, 16.0f, 11.0f)
                    close()
                    moveTo(19.0f, 21.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-3.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(3.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-3.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(3.0f)
                    horizontalLineTo(9.0f)
                    verticalLineToRelative(-3.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(3.0f)
                    horizontalLineTo(5.0f)
                    verticalLineToRelative(-5.0f)
                    curveToRelative(0f, -1.65f, 1.35f, -3.0f, 3.0f, -3.0f)
                    horizontalLineToRelative(8.0f)
                    curveToRelative(1.65f, 0f, 3.0f, 1.35f, 3.0f, 3.0f)
                    verticalLineTo(21.0f)
                    close()
                }
            }
        }
        val ContentPaste: ImageVector by lazy {
            materialIcon(name = "Rounded.ContentPaste") {
                materialPath {
                    moveTo(19.0f, 2f)
                    horizontalLineToRelative(-4.18f)
                    curveTo(14.4f, 0.84f, 13.3f, 0f, 12.0f, 0f)
                    reflectiveCurveTo(9.6f, 0.84f, 9.18f, 2f)
                    lineTo(5.0f, 2f)
                    curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
                    verticalLineToRelative(16.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(14.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    lineTo(21.0f, 4.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(12.0f, 2f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    reflectiveCurveToRelative(-0.45f, 1f, -1.0f, 1f)
                    reflectiveCurveToRelative(-1.0f, -0.45f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(0.45f, -1.0f, 1f, -1.0f)
                    close()
                    moveTo(18.0f, 20.0f)
                    lineTo(6.0f, 20.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    lineTo(5.0f, 5.0f)
                    curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
                    horizontalLineToRelative(1f)
                    verticalLineToRelative(1f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(6.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    lineTo(17.0f, 4.0f)
                    horizontalLineToRelative(1f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    verticalLineToRelative(14.0f)
                    curveToRelative(0f, 0.55f, -0.45f, 1f, -1.0f, 1f)
                    close()
                }
            }
        }
        val DeleteOutline: ImageVector by lazy {
            materialIcon(name = "Rounded.DeleteOutline") {
                materialPath {
                    moveTo(6.0f, 19.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(8.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    lineTo(18.0f, 9.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    lineTo(8.0f, 7.0f)
                    curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
                    verticalLineToRelative(10.0f)
                    close()
                    moveTo(9.0f, 9.0f)
                    horizontalLineToRelative(6.0f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    verticalLineToRelative(8.0f)
                    curveToRelative(0f, 0.55f, -0.45f, 1f, -1.0f, 1f)
                    lineTo(9.0f, 19.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    verticalLineToRelative(-8.0f)
                    curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
                    close()
                    moveTo(15.5f, 4.0f)
                    lineToRelative(-0.71f, -0.71f)
                    curveToRelative(-0.18f, -0.18f, -0.44f, -0.29f, -0.7f, -0.29f)
                    lineTo(9.91f, 3.0f)
                    curveToRelative(-0.26f, 0f, -0.52f, 0.11f, -0.7f, 0.29f)
                    lineTo(8.5f, 4.0f)
                    lineTo(6.0f, 4.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    reflectiveCurveToRelative(0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(12.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-2.5f)
                    close()
                }
            }
        }
        val DesktopWindows: ImageVector by lazy {
            materialIcon(name = "Rounded.DesktopWindows") {
                materialPath {
                    moveTo(21.0f, 2f)
                    lineTo(3.0f, 2f)
                    curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
                    verticalLineToRelative(12.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(7.0f)
                    verticalLineToRelative(2f)
                    lineTo(9.0f, 20.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    reflectiveCurveToRelative(0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(6.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-1.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(7.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    lineTo(23.0f, 4.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(20.0f, 16.0f)
                    lineTo(4.0f, 16.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    lineTo(3.0f, 5.0f)
                    curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
                    horizontalLineToRelative(16.0f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    verticalLineToRelative(10.0f)
                    curveToRelative(0f, 0.55f, -0.45f, 1f, -1.0f, 1f)
                    close()
                }
            }
        }
        val Download: ImageVector by lazy {
            materialIcon(name = "Rounded.Download") {
                materialPath {
                    moveTo(16.59f, 9.0f)
                    horizontalLineTo(15.0f)
                    verticalLineTo(4.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-4.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(5.0f)
                    horizontalLineTo(7.41f)
                    curveToRelative(-0.89f, 0f, -1.34f, 1.08f, -0.71f, 1.71f)
                    lineToRelative(4.59f, 4.59f)
                    curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
                    lineToRelative(4.59f, -4.59f)
                    curveToRelative(0.63f, -0.63f, 0.19f, -1.71f, -0.7f, -1.71f)
                    close()
                    moveTo(5.0f, 19.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(12.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineTo(6.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    close()
                }
            }
        }
        val ErrorOutline: ImageVector by lazy {
            materialIcon(name = "Rounded.ErrorOutline") {
                materialPath {
                    moveTo(12.0f, 7.0f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    verticalLineToRelative(4.0f)
                    curveToRelative(0f, 0.55f, -0.45f, 1f, -1.0f, 1f)
                    reflectiveCurveToRelative(-1.0f, -0.45f, -1.0f, -1.0f)
                    lineTo(11.0f, 8.0f)
                    curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
                    close()
                    moveTo(11.99f, 2f)
                    curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12.0f)
                    reflectiveCurveToRelative(4.47f, 10.0f, 9.99f, 10.0f)
                    curveTo(17.52f, 22.0f, 22.0f, 17.52f, 22.0f, 12.0f)
                    reflectiveCurveTo(17.52f, 2f, 11.99f, 2f)
                    close()
                    moveTo(12.0f, 20.0f)
                    curveToRelative(-4.42f, 0f, -8.0f, -3.58f, -8.0f, -8.0f)
                    reflectiveCurveToRelative(3.58f, -8.0f, 8.0f, -8.0f)
                    reflectiveCurveToRelative(8.0f, 3.58f, 8.0f, 8.0f)
                    reflectiveCurveToRelative(-3.58f, 8.0f, -8.0f, 8.0f)
                    close()
                    moveTo(13.0f, 17.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2f)
                    verticalLineToRelative(2f)
                    close()
                }
            }
        }
        val ExpandLess: ImageVector by lazy {
            materialIcon(name = "Rounded.ExpandLess") {
                materialPath {
                    moveTo(11.29f, 8.71f)
                    lineTo(6.7f, 13.3f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
                    curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
                    lineTo(12.0f, 10.83f)
                    lineToRelative(3.88f, 3.88f)
                    curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
                    lineTo(12.7f, 8.71f)
                    curveToRelative(-0.38f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
                    close()
                }
            }
        }
        val ExpandMore: ImageVector by lazy {
            materialIcon(name = "Rounded.ExpandMore") {
                materialPath {
                    moveTo(15.88f, 9.29f)
                    lineTo(12.0f, 13.17f)
                    lineTo(8.12f, 9.29f)
                    curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
                    lineToRelative(4.59f, 4.59f)
                    curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
                    lineToRelative(4.59f, -4.59f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
                    curveToRelative(-0.39f, -0.38f, -1.03f, -0.39f, -1.42f, 0f)
                    close()
                }
            }
        }
        val Folder: ImageVector by lazy {
            materialIcon(name = "Rounded.Folder") {
                materialPath {
                    moveTo(10.59f, 4.59f)
                    curveTo(10.21f, 4.21f, 9.7f, 4.0f, 9.17f, 4.0f)
                    horizontalLineTo(4.0f)
                    curveToRelative(-1.1f, 0f, -1.99f, 0.9f, -1.99f, 2f)
                    lineTo(2f, 18.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(16.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    verticalLineTo(8.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineToRelative(-8.0f)
                    lineToRelative(-1.41f, -1.41f)
                    close()
                }
            }
        }
        val FolderOpen: ImageVector by lazy {
            materialIcon(name = "Rounded.FolderOpen") {
                materialPath {
                    moveTo(20.0f, 6.0f)
                    horizontalLineToRelative(-8.0f)
                    lineToRelative(-1.41f, -1.41f)
                    curveTo(10.21f, 4.21f, 9.7f, 4.0f, 9.17f, 4.0f)
                    lineTo(4.0f, 4.0f)
                    curveToRelative(-1.1f, 0f, -1.99f, 0.9f, -1.99f, 2f)
                    lineTo(2f, 18.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(16.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    lineTo(22.0f, 8.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(19.0f, 18.0f)
                    lineTo(5.0f, 18.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    lineTo(4.0f, 9.0f)
                    curveToRelative(0f, -0.55f, 0.45f, -1.0f, 1f, -1.0f)
                    horizontalLineToRelative(14.0f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    verticalLineToRelative(8.0f)
                    curveToRelative(0f, 0.55f, -0.45f, 1f, -1.0f, 1f)
                    close()
                }
            }
        }
        val Gavel: ImageVector by lazy {
            materialIcon(name = "Rounded.Gavel") {
                materialPath {
                    moveTo(2f, 21.0f)
                    horizontalLineToRelative(10.0f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    reflectiveCurveToRelative(-0.45f, 1f, -1.0f, 1f)
                    lineTo(2f, 23.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(0.45f, -1.0f, 1f, -1.0f)
                    close()
                    moveTo(5.24f, 8.07f)
                    lineToRelative(2.83f, -2.83f)
                    lineTo(20.8f, 17.97f)
                    curveToRelative(0.78f, 0.78f, 0.78f, 2.05f, 0f, 2.83f)
                    curveToRelative(-0.78f, 0.78f, -2.05f, 0.78f, -2.83f, 0f)
                    lineTo(5.24f, 8.07f)
                    close()
                    moveTo(13.73f, 2.41f)
                    lineToRelative(2.83f, 2.83f)
                    curveToRelative(0.78f, 0.78f, 0.78f, 2.05f, 0f, 2.83f)
                    lineToRelative(-1.42f, 1.42f)
                    lineToRelative(-5.65f, -5.66f)
                    lineToRelative(1.41f, -1.41f)
                    curveToRelative(0.78f, -0.79f, 2.05f, -0.79f, 2.83f, -0.01f)
                    close()
                    moveTo(3.83f, 9.48f)
                    lineToRelative(5.66f, 5.66f)
                    lineToRelative(-1.41f, 1.41f)
                    curveToRelative(-0.78f, 0.78f, -2.05f, 0.78f, -2.83f, 0f)
                    lineToRelative(-2.83f, -2.83f)
                    curveToRelative(-0.78f, -0.78f, -0.78f, -2.05f, 0f, -2.83f)
                    lineToRelative(1.41f, -1.41f)
                    close()
                }
            }
        }
        val History: ImageVector by lazy {
            materialIcon(name = "Rounded.History") {
                materialPath {
                    moveTo(13.26f, 3.0f)
                    curveTo(8.17f, 2.86f, 4.0f, 6.95f, 4.0f, 12.0f)
                    lineTo(2.21f, 12.0f)
                    curveToRelative(-0.45f, 0f, -0.67f, 0.54f, -0.35f, 0.85f)
                    lineToRelative(2.79f, 2.8f)
                    curveToRelative(0.2f, 0.2f, 0.51f, 0.2f, 0.71f, 0f)
                    lineToRelative(2.79f, -2.8f)
                    curveToRelative(0.31f, -0.31f, 0.09f, -0.85f, -0.36f, -0.85f)
                    lineTo(6.0f, 12.0f)
                    curveToRelative(0f, -3.9f, 3.18f, -7.05f, 7.1f, -7.0f)
                    curveToRelative(3.72f, 0.05f, 6.85f, 3.18f, 6.9f, 6.9f)
                    curveToRelative(0.05f, 3.91f, -3.1f, 7.1f, -7.0f, 7.1f)
                    curveToRelative(-1.61f, 0f, -3.1f, -0.55f, -4.28f, -1.48f)
                    curveToRelative(-0.4f, -0.31f, -0.96f, -0.28f, -1.32f, 0.08f)
                    curveToRelative(-0.42f, 0.42f, -0.39f, 1.13f, 0.08f, 1.49f)
                    curveTo(9.0f, 20.29f, 10.91f, 21.0f, 13.0f, 21.0f)
                    curveToRelative(5.05f, 0f, 9.14f, -4.17f, 9.0f, -9.26f)
                    curveToRelative(-0.13f, -4.69f, -4.05f, -8.61f, -8.74f, -8.74f)
                    close()
                    moveTo(12.75f, 8.0f)
                    curveToRelative(-0.41f, 0f, -0.75f, 0.34f, -0.75f, 0.75f)
                    verticalLineToRelative(3.68f)
                    curveToRelative(0f, 0.35f, 0.19f, 0.68f, 0.49f, 0.86f)
                    lineToRelative(3.12f, 1.85f)
                    curveToRelative(0.36f, 0.21f, 0.82f, 0.09f, 1.03f, -0.26f)
                    curveToRelative(0.21f, -0.36f, 0.09f, -0.82f, -0.26f, -1.03f)
                    lineToRelative(-2.88f, -1.71f)
                    verticalLineToRelative(-3.4f)
                    curveToRelative(0f, -0.4f, -0.34f, -0.74f, -0.75f, -0.74f)
                    close()
                }
            }
        }
        val Link: ImageVector by lazy {
            materialIcon(name = "Rounded.Link") {
                materialPath {
                    moveTo(17.0f, 7.0f)
                    horizontalLineToRelative(-3.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    reflectiveCurveToRelative(0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(3.0f)
                    curveToRelative(1.65f, 0f, 3.0f, 1.35f, 3.0f, 3.0f)
                    reflectiveCurveToRelative(-1.35f, 3.0f, -3.0f, 3.0f)
                    horizontalLineToRelative(-3.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(3.0f)
                    curveToRelative(2.76f, 0f, 5.0f, -2.24f, 5.0f, -5.0f)
                    reflectiveCurveTo(19.76f, 7.0f, 17.0f, 7.0f)
                    close()
                    moveTo(8.0f, 12.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(6.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineTo(9.0f)
                    curveTo(8.45f, 11.0f, 8.0f, 11.45f, 8.0f, 12.0f)
                    close()
                    moveTo(10.0f, 15.0f)
                    horizontalLineTo(7.0f)
                    curveToRelative(-1.65f, 0f, -3.0f, -1.35f, -3.0f, -3.0f)
                    reflectiveCurveToRelative(1.35f, -3.0f, 3.0f, -3.0f)
                    horizontalLineToRelative(3.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineTo(7.0f)
                    curveToRelative(-2.76f, 0f, -5.0f, 2.24f, -5.0f, 5.0f)
                    reflectiveCurveToRelative(2.24f, 5.0f, 5.0f, 5.0f)
                    horizontalLineToRelative(3.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    curveTo(11.0f, 15.45f, 10.55f, 15.0f, 10.0f, 15.0f)
                    close()
                }
            }
        }
        val Pause: ImageVector by lazy {
            materialIcon(name = "Rounded.Pause") {
                materialPath {
                    moveTo(8.0f, 19.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    lineTo(10.0f, 7.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2f)
                    verticalLineToRelative(10.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    close()
                    moveTo(14.0f, 7.0f)
                    verticalLineToRelative(10.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    reflectiveCurveToRelative(2f, -0.9f, 2f, -2.0f)
                    lineTo(18.0f, 7.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2f)
                    close()
                }
            }
        }
        val PlaylistPlay: ImageVector by lazy {
            materialIcon(name = "Rounded.PlaylistPlay") {
                materialPath {
                    moveTo(5.0f, 10.0f)
                    horizontalLineToRelative(10.0f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    reflectiveCurveToRelative(-0.45f, 1f, -1.0f, 1f)
                    lineTo(5.0f, 12.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(0.45f, -1.0f, 1f, -1.0f)
                    close()
                    moveTo(5.0f, 6.0f)
                    horizontalLineToRelative(10.0f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    reflectiveCurveToRelative(-0.45f, 1f, -1.0f, 1f)
                    lineTo(5.0f, 8.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(0.45f, -1.0f, 1f, -1.0f)
                    close()
                    moveTo(5.0f, 14.0f)
                    horizontalLineToRelative(6.0f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    reflectiveCurveToRelative(-0.45f, 1f, -1.0f, 1f)
                    lineTo(5.0f, 16.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(0.45f, -1.0f, 1f, -1.0f)
                    close()
                    moveTo(14.0f, 14.88f)
                    verticalLineToRelative(4.23f)
                    curveToRelative(0f, 0.39f, 0.42f, 0.63f, 0.76f, 0.43f)
                    lineToRelative(3.53f, -2.12f)
                    curveToRelative(0.32f, -0.19f, 0.32f, -0.66f, 0f, -0.86f)
                    lineToRelative(-3.53f, -2.12f)
                    curveToRelative(-0.34f, -0.19f, -0.76f, 0.05f, -0.76f, 0.44f)
                    close()
                }
            }
        }
        val Subtitles: ImageVector by lazy {
            materialIcon(name = "Rounded.Subtitles") {
                materialPath {
                    moveTo(20.0f, 4.0f)
                    lineTo(4.0f, 4.0f)
                    curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
                    verticalLineToRelative(12.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(16.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    lineTo(22.0f, 6.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(5.0f, 12.0f)
                    horizontalLineToRelative(2f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    reflectiveCurveToRelative(-0.45f, 1f, -1.0f, 1f)
                    lineTo(5.0f, 14.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(0.45f, -1.0f, 1f, -1.0f)
                    close()
                    moveTo(13.0f, 18.0f)
                    lineTo(5.0f, 18.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(0.45f, -1.0f, 1f, -1.0f)
                    horizontalLineToRelative(8.0f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    reflectiveCurveToRelative(-0.45f, 1f, -1.0f, 1f)
                    close()
                    moveTo(19.0f, 18.0f)
                    horizontalLineToRelative(-2.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(0.45f, -1.0f, 1f, -1.0f)
                    horizontalLineToRelative(2f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    reflectiveCurveToRelative(-0.45f, 1f, -1.0f, 1f)
                    close()
                    moveTo(19.0f, 14.0f)
                    horizontalLineToRelative(-8.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(0.45f, -1.0f, 1f, -1.0f)
                    horizontalLineToRelative(8.0f)
                    curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
                    reflectiveCurveToRelative(-0.45f, 1f, -1.0f, 1f)
                    close()
                }
            }
        }
        val SwapHoriz: ImageVector by lazy {
            materialIcon(name = "Rounded.SwapHoriz") {
                materialPath {
                    moveTo(6.14f, 11.86f)
                    lineToRelative(-2.78f, 2.79f)
                    curveToRelative(-0.19f, 0.2f, -0.19f, 0.51f, 0f, 0.71f)
                    lineToRelative(2.78f, 2.79f)
                    curveToRelative(0.31f, 0.32f, 0.85f, 0.09f, 0.85f, -0.35f)
                    lineTo(6.99f, 16.0f)
                    lineTo(13.0f, 16.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    lineTo(6.99f, 14.0f)
                    verticalLineToRelative(-1.79f)
                    curveToRelative(0f, -0.45f, -0.54f, -0.67f, -0.85f, -0.35f)
                    close()
                    moveTo(20.65f, 8.65f)
                    lineToRelative(-2.78f, -2.79f)
                    curveToRelative(-0.31f, -0.32f, -0.85f, -0.09f, -0.85f, 0.35f)
                    lineTo(17.02f, 8.0f)
                    lineTo(11.0f, 8.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    reflectiveCurveToRelative(0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(6.01f)
                    verticalLineToRelative(1.79f)
                    curveToRelative(0f, 0.45f, 0.54f, 0.67f, 0.85f, 0.35f)
                    lineToRelative(2.78f, -2.79f)
                    curveToRelative(0.2f, -0.19f, 0.2f, -0.51f, 0.01f, -0.7f)
                    close()
                }
            }
        }
        val SystemUpdate: ImageVector by lazy {
            materialIcon(name = "Rounded.SystemUpdate") {
                materialPath {
                    moveTo(17.0f, 1.01f)
                    lineTo(7.0f, 1f)
                    curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
                    verticalLineToRelative(18.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(10.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    lineTo(19.0f, 3.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -1.99f, -2.0f, -1.99f)
                    close()
                    moveTo(17.0f, 19.0f)
                    lineTo(7.0f, 19.0f)
                    lineTo(7.0f, 5.0f)
                    horizontalLineToRelative(10.0f)
                    verticalLineToRelative(14.0f)
                    close()
                    moveTo(14.79f, 13.0f)
                    lineTo(13.0f, 13.0f)
                    lineTo(13.0f, 9.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(4.0f)
                    lineTo(9.21f, 13.0f)
                    curveToRelative(-0.45f, 0f, -0.67f, 0.54f, -0.35f, 0.85f)
                    lineToRelative(2.79f, 2.79f)
                    curveToRelative(0.2f, 0.2f, 0.51f, 0.2f, 0.71f, 0f)
                    lineToRelative(2.79f, -2.79f)
                    curveToRelative(0.31f, -0.31f, 0.09f, -0.85f, -0.36f, -0.85f)
                    close()
                }
            }
        }
        val Tune: ImageVector by lazy {
            materialIcon(name = "Rounded.Tune") {
                materialPath {
                    moveTo(3.0f, 18.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(5.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(4.0f, 17.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    close()
                    moveTo(3.0f, 6.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(9.0f)
                    lineTo(13.0f, 5.0f)
                    lineTo(4.0f, 5.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    close()
                    moveTo(13.0f, 20.0f)
                    verticalLineToRelative(-1.0f)
                    horizontalLineToRelative(7.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-7.0f)
                    verticalLineToRelative(-1.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(4.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    close()
                    moveTo(7.0f, 10.0f)
                    verticalLineToRelative(1f)
                    lineTo(4.0f, 11.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    reflectiveCurveToRelative(0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(3.0f)
                    verticalLineToRelative(1f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    reflectiveCurveToRelative(1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-4.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    close()
                    moveTo(21.0f, 12.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-9.0f)
                    verticalLineToRelative(2f)
                    horizontalLineToRelative(9.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    close()
                    moveTo(16.0f, 9.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    lineTo(17.0f, 7.0f)
                    horizontalLineToRelative(3.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-3.0f)
                    lineTo(17.0f, 4.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(4.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    close()
                }
            }
        }
        val Videocam: ImageVector by lazy {
            materialIcon(name = "Rounded.Videocam") {
                materialPath {
                    moveTo(17.0f, 10.5f)
                    verticalLineTo(7.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineTo(4.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(10.0f)
                    curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
                    horizontalLineToRelative(12.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    verticalLineToRelative(-3.5f)
                    lineToRelative(2.29f, 2.29f)
                    curveToRelative(0.63f, 0.63f, 1.71f, 0.18f, 1.71f, -0.71f)
                    verticalLineTo(8.91f)
                    curveToRelative(0f, -0.89f, -1.08f, -1.34f, -1.71f, -0.71f)
                    lineTo(17.0f, 10.5f)
                    close()
                }
            }
        }
        val VideoLibrary: ImageVector by lazy {
            materialIcon(name = "Rounded.VideoLibrary") {
                materialPath {
                    moveTo(3.0f, 6.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, 0.45f, -1.0f, 1f)
                    verticalLineToRelative(13.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(13.0f)
                    curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    lineTo(5.0f, 20.0f)
                    curveToRelative(-0.55f, 0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    lineTo(4.0f, 7.0f)
                    curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    close()
                    moveTo(20.0f, 2f)
                    lineTo(8.0f, 2f)
                    curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
                    verticalLineToRelative(12.0f)
                    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                    horizontalLineToRelative(12.0f)
                    curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
                    lineTo(22.0f, 4.0f)
                    curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(12.0f, 14.5f)
                    verticalLineToRelative(-9.0f)
                    lineToRelative(5.47f, 4.1f)
                    curveToRelative(0.27f, 0.2f, 0.27f, 0.6f, 0f, 0.8f)
                    lineTo(12.0f, 14.5f)
                    close()
                }
            }
        }
    }
}
