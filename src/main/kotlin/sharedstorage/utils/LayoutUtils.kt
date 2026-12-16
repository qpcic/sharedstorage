package sharedstorage.utils

import earth.terrarium.olympus.client.components.Widgets
import earth.terrarium.olympus.client.components.compound.LayoutWidget
import me.owdding.lib.builder.LayoutFactory
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.layouts.Layout
import net.minecraft.client.gui.layouts.LayoutElement
import net.minecraft.client.gui.layouts.LayoutSettings
import net.minecraft.util.TriState

fun List<List<LayoutElement>>.asWidgetTable(spacing: Int = 0): Layout {
    return LayoutFactory.vertical(spacing) {
        this@asWidgetTable.map {
            LayoutFactory.horizontal(spacing) {
                it.forEach(::widget)
            }
        }.forEach(::widget)
    }
}

private fun AbstractWidget.scrollable(width: Int, height: Int, alwaysShowScrollBar: Boolean) = Widgets.frame { frame ->
    frame.withScrollableY(if (alwaysShowScrollBar) TriState.TRUE else TriState.DEFAULT)
        .withSize(width, this.height.coerceAtMost(height))
        .withAutoFocus(false)
        .withContents { contents ->
            contents.setMinWidth(width - 10)
            contents.addChild(this, LayoutSettings.defaults().alignHorizontallyCenter())
        }
}

fun Layout.asScrollable(width: Int, height: Int, alwaysShowScrollBar: Boolean = false): Layout {
    this.arrangeElements()
    val widget = LayoutWidget(this).apply {
        visible = true
        withAutoFocus(false)
    }.withStretchToContentSize()

    return LayoutFactory.frame(width, height) {
        widget(widget.scrollable(width, height, alwaysShowScrollBar))
    }
}
