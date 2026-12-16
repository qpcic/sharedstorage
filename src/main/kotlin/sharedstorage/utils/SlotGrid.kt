package sharedstorage.utils

import me.owdding.lib.displays.Display
import net.minecraft.client.gui.GuiGraphicsExtractor

private const val SLOT_FILL = 0xFF8B8B8B.toInt()
private const val SLOT_DARK = 0xFF373737.toInt()
private const val SLOT_LIGHT = 0xFFFFFFFF.toInt()

/** Draws a grid of slots. Lines span whole rows and columns, so the cost stays low for large inventories. */
class SlotGrid(private val columns: Int, private val rows: Int, private val cellSize: Int = 20) : Display {
    override fun getWidth() = columns * cellSize
    override fun getHeight() = rows * cellSize

    override fun extract(graphics: GuiGraphicsExtractor) {
        val width = getWidth()
        val height = getHeight()
        graphics.fill(0, 0, width, height, SLOT_FILL)
        for (column in 0 until columns) {
            val x = column * cellSize
            graphics.fill(x, 0, x + 1, height, SLOT_DARK)
            graphics.fill(x + cellSize - 1, 0, x + cellSize, height, SLOT_LIGHT)
        }
        for (row in 0 until rows) {
            val y = row * cellSize
            graphics.fill(0, y, width, y + 1, SLOT_DARK)
            graphics.fill(0, y + cellSize - 1, width, y + cellSize, SLOT_LIGHT)
        }
    }
}
