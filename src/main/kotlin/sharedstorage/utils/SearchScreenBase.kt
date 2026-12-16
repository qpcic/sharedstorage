package sharedstorage.utils

import sharedstorage.SharedStorage
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.layouts.FrameLayout
import net.minecraft.client.gui.layouts.Layout
import net.minecraft.client.gui.layouts.LayoutElement
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import tech.thatgravyboat.skyblockapi.utils.text.Text

abstract class SearchScreenBase(title: Component = CommonComponents.EMPTY) : Screen(title) {
    constructor(title: String) : this(Text.of(title))

    fun olympus(path: String) = SharedStorage.olympus(path)

    fun LayoutElement.applyLayout() {
        this.visitWidgets {
            it.isFocused = true
            this@SearchScreenBase.addRenderableWidget(it)
        }
    }

    fun LayoutElement.center() = this.apply {
        FrameLayout.centerInRectangle(this, 0, 0, this@SearchScreenBase.width, this@SearchScreenBase.height)
        if (this is Layout) {
            this.arrangeElements()
        }
    }

    fun LayoutElement.applyAndGetElements(): MutableList<AbstractWidget> {
        this.applyLayout()
        val elements = mutableListOf<AbstractWidget>()
        this.visitWidgets(elements::add)
        return elements
    }

    fun LayoutElement.applyAsRenderable() {
        this.visitWidgets {
            it.isFocused = true
            this@SearchScreenBase.addRenderableOnly(it)
        }
    }

}
