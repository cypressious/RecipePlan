package de.rakhman.cooking.ui

import java.awt.*
import java.awt.image.BufferedImage
import kotlin.math.max
import kotlin.math.min

private const val GUTTER = 16
private const val HEADER_HEIGHT = 56
private const val LABEL_HEIGHT = 24

/** Differences are grouped into cells of this size to find the regions that are outlined. */
private const val REGION_CELL_SIZE = 8
private const val REGION_PADDING = 3

private val BACKGROUND = Color(0x24, 0x27, 0x2E)
private val TEXT = Color(0xE6, 0xE8, 0xEE)
private val TEXT_SECONDARY = Color(0x9A, 0xA0, 0xAE)
private val REGION_OUTLINE = Color(0xFF, 0x3D, 0xD0)

/**
 * An image for a failed screenshot comparison: the expected and the actual image side by side, and, if both have the
 * same size, a third panel with a heatmap of the [difference] over the faded expected image. The regions that differ
 * are outlined in all panels, so they are easy to find in the expected and actual images too.
 */
internal fun comparisonImage(
    name: String,
    expected: BufferedImage,
    actual: BufferedImage,
    difference: PixelDifference?,
): BufferedImage {
    val panels = buildList {
        add("Expected (golden)" to expected)
        add("Actual" to actual)
        if (difference != null) add("Difference" to heatmap(expected, difference))
    }
    val panelWidth = panels.maxOf { [_, image] -> image.width }
    val panelHeight = panels.maxOf { [_, image] -> image.height }
    val regions = difference?.let(::regions).orEmpty()

    val width = GUTTER + panels.size * (panelWidth + GUTTER)
    val height = HEADER_HEIGHT + LABEL_HEIGHT + panelHeight + GUTTER
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    val g = image.createGraphics()
    try {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = BACKGROUND
        g.fillRect(0, 0, width, height)

        g.color = TEXT
        g.font = Font(Font.SANS_SERIF, Font.BOLD, 18)
        g.drawString(name, GUTTER, 26)
        g.color = TEXT_SECONDARY
        g.font = Font(Font.SANS_SERIF, Font.PLAIN, 13)
        g.drawString(summary(expected, actual, difference, regions.size), GUTTER, 46)

        panels.forEachIndexed { index, [label, panel] ->
            val x = GUTTER + index * (panelWidth + GUTTER)
            val y = HEADER_HEIGHT + LABEL_HEIGHT
            g.color = TEXT
            g.font = Font(Font.SANS_SERIF, Font.BOLD, 13)
            g.drawString(label, x, HEADER_HEIGHT + 16)
            g.drawImage(panel, x, y, null)
            g.color = TEXT_SECONDARY
            g.drawRect(x - 1, y - 1, panel.width + 1, panel.height + 1)

            g.color = REGION_OUTLINE
            g.stroke = BasicStroke(2f)
            for (region in regions) {
                g.drawRect(x + region.x, y + region.y, region.width, region.height)
            }
        }
    } finally {
        g.dispose()
    }
    return image
}

private fun summary(expected: BufferedImage, actual: BufferedImage, difference: PixelDifference?, regions: Int) =
    if (difference == null) {
        "Different sizes: expected ${expected.width}x${expected.height}, actual ${actual.width}x${actual.height}"
    } else {
        val percent = "%.2f".format(100.0 * difference.count / (difference.width * difference.height))
        "${difference.count} pixels differ ($percent %) in $regions regions, the largest difference of a color " +
                "channel is ${difference.maxMagnitude} of 255. Yellow: small difference, red: large difference."
    }

/** The expected image, faded to light gray, with the differing pixels colored from yellow (small) to red (large). */
private fun heatmap(expected: BufferedImage, difference: PixelDifference): BufferedImage {
    val heatmap = BufferedImage(expected.width, expected.height, BufferedImage.TYPE_INT_RGB)
    for (y in 0 until expected.height) {
        for (x in 0 until expected.width) {
            val color = if (difference.differs(x, y)) {
                val strength = (difference.magnitude(x, y) - CHANNEL_TOLERANCE) / (255f - CHANNEL_TOLERANCE)
                Color(255, (220 * (1 - strength)).toInt(), 0).rgb
            } else {
                faded(expected.getRGB(x, y))
            }
            heatmap.setRGB(x, y, color)
        }
    }
    return heatmap
}

private fun faded(rgb: Int): Int {
    val luminance = (0.299 * (rgb shr 16 and 0xFF) + 0.587 * (rgb shr 8 and 0xFF) + 0.114 * (rgb and 0xFF)).toInt()
    val gray = 255 - (255 - luminance) / 4
    return Color(gray, gray, gray).rgb
}

/** The bounding boxes of the connected groups of cells that contain differing pixels. */
private fun regions(difference: PixelDifference): List<Rectangle> {
    val columns = (difference.width + REGION_CELL_SIZE - 1) / REGION_CELL_SIZE
    val rows = (difference.height + REGION_CELL_SIZE - 1) / REGION_CELL_SIZE
    val differs = BooleanArray(columns * rows)
    for (y in 0 until difference.height) {
        for (x in 0 until difference.width) {
            if (difference.differs(x, y)) differs[y / REGION_CELL_SIZE * columns + x / REGION_CELL_SIZE] = true
        }
    }

    val visited = BooleanArray(columns * rows)
    val regions = mutableListOf<Rectangle>()
    for (start in differs.indices) {
        if (!differs[start] || visited[start]) continue
        // Flood fill over neighboring cells, including diagonal ones.
        var minColumn = start % columns
        var maxColumn = minColumn
        var minRow = start / columns
        var maxRow = minRow
        val stack = ArrayDeque(listOf(start))
        visited[start] = true
        while (stack.isNotEmpty()) {
            val cell = stack.removeLast()
            val column = cell % columns
            val row = cell / columns
            minColumn = min(minColumn, column)
            maxColumn = max(maxColumn, column)
            minRow = min(minRow, row)
            maxRow = max(maxRow, row)
            for (neighborRow in max(row - 1, 0)..min(row + 1, rows - 1)) {
                for (neighborColumn in max(column - 1, 0)..min(column + 1, columns - 1)) {
                    val neighbor = neighborRow * columns + neighborColumn
                    if (differs[neighbor] && !visited[neighbor]) {
                        visited[neighbor] = true
                        stack.addLast(neighbor)
                    }
                }
            }
        }
        val x = max(minColumn * REGION_CELL_SIZE - REGION_PADDING, 0)
        val y = max(minRow * REGION_CELL_SIZE - REGION_PADDING, 0)
        val right = min((maxColumn + 1) * REGION_CELL_SIZE + REGION_PADDING, difference.width)
        val bottom = min((maxRow + 1) * REGION_CELL_SIZE + REGION_PADDING, difference.height)
        regions += Rectangle(x, y, right - x, bottom - y)
    }
    return regions
}
