package sharedstorage.search.screen

import com.mojang.blaze3d.platform.InputConstants
import earth.terrarium.olympus.client.components.Widgets
import earth.terrarium.olympus.client.components.buttons.Button
import earth.terrarium.olympus.client.components.dropdown.DropdownState
import earth.terrarium.olympus.client.components.renderers.WidgetRenderers
import earth.terrarium.olympus.client.components.textbox.TextBox
import earth.terrarium.olympus.client.ui.UIConstants
import earth.terrarium.olympus.client.ui.UIIcons
import earth.terrarium.olympus.client.utils.ListenableState
import earth.terrarium.olympus.client.utils.StateUtils
import me.owdding.lib.builder.LEFT
import me.owdding.lib.builder.LayoutFactory
import me.owdding.lib.builder.MIDDLE
import me.owdding.lib.builder.RIGHT
import me.owdding.lib.displays.DisplayWidget
import me.owdding.lib.displays.Displays
import me.owdding.lib.displays.Displays.background
import me.owdding.lib.displays.asButton
import me.owdding.lib.displays.asButtonLeft
import me.owdding.lib.displays.asWidget
import me.owdding.lib.displays.withPadding
import me.owdding.lib.displays.withTooltip
import me.owdding.lib.extensions.rightPad
import me.owdding.lib.extensions.shorten
import me.owdding.lib.layouts.ScalableWidget
import sharedstorage.config.Config
import sharedstorage.coop.CoopMember
import sharedstorage.utils.SackMenu
import sharedstorage.search.highlight.ItemHighlighter
import sharedstorage.search.matcher.ItemMatcher
import sharedstorage.search.filter.ReferenceItemFilter
import sharedstorage.sources.ItemSources
import sharedstorage.sources.RemoteItems
import sharedstorage.sources.SackItemContext
import sharedstorage.sources.system.BundledItemContext
import sharedstorage.sources.system.TrackedItem
import sharedstorage.sources.system.TrackedItemBundle
import sharedstorage.utils.SearchScreenBase
import sharedstorage.utils.nextCycling
import sharedstorage.utils.asWidgetTable
import sharedstorage.utils.asScrollable
import sharedstorage.storage.UpdateStamp
import sharedstorage.utils.SlotGrid
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.layouts.Layout
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.MouseButtonInfo
import net.minecraft.core.component.DataComponents
import net.minecraft.util.ARGB
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ResolvableProfile
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland
import tech.thatgravyboat.skyblockapi.api.remote.api.SkyBlockId.Companion.getSkyBlockId
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.helpers.McScreen
import tech.thatgravyboat.skyblockapi.platform.drawSprite
import tech.thatgravyboat.skyblockapi.utils.extentions.cleanName
import tech.thatgravyboat.skyblockapi.utils.extentions.getLore
import tech.thatgravyboat.skyblockapi.utils.extentions.getRawLore
import tech.thatgravyboat.skyblockapi.utils.extentions.toFormattedName
import tech.thatgravyboat.skyblockapi.utils.extentions.toFormattedString
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color
import java.util.UUID

object ItemSearchScreen : SearchScreenBase() {
    val state: ListenableState<String> = ListenableState.of("")
    val dropdownState: DropdownState<SortModes> = DropdownState.of(SortModes.AMOUNT)
    val ascending: ListenableState<Boolean> = ListenableState.of(true)
    var search: String? = null
    var category: SearchCategory = SearchCategory.ALL

    /** The uuid of the co-op member whose items are shown, or null for the tabs in [SearchCategory]. */
    var member: String? = null
    val currentWidgets = mutableListOf<AbstractWidget>()

    // The toolbar needs about 230 pixels, so keep the window wider than that.
    val widgetWidth get() = (width / 3 + 50).coerceAtLeast(240)
    val widgetHeight get() = (height / 3).coerceAtLeast(100) + 50
    var requireRebuild = true
    val items = mutableListOf<TrackedItem>()

    private lateinit var textBox: TextBox

    override fun onClose() {
        super.onClose()
        if (!Config.preserveLastSearch) {
            this.search = null
            this.state.set("")
        }
        this.category = SearchCategory.ALL
        this.member = null
        this.requireRebuild = true
        items.clear()
    }

    /** Unlike [onClose], this is also called when the game replaces the screen, for example when switching servers. */
    override fun removed() {
        super.removed()
        this.requireRebuild = true
    }

    fun rebuildItems() {
        items.clear()
        items.addAll(
            ItemSources.getAllItems().fold(mutableListOf()) { list, item ->
                val (itemStack) = item

                list.find { ItemMatcher.compare(it.itemStack, itemStack) }?.let {
                    if (it !is TrackedItemBundle) {
                        list.remove(it)
                        list.add(it.add(item))
                    } else {
                        it.add(item)
                    }
                    return@fold list
                }

                list.add(item)
                list
            },
        )
        this.refreshSort()
        this.requireRebuild = false
    }

    override fun init() {
        if (SkyBlockIsland.THE_RIFT.inIsland() && member == null) this.category = SearchCategory.RIFT

        if (requireRebuild) {
            rebuildItems()
        }

        super.init()
        val width = widgetWidth
        val height = widgetHeight

        Displays.layered(
            background(olympus("buttons/normal"), width, height),
            background(olympus("buttons/dark/normal"), width, 26),
        ).asWidget().center().applyAsRenderable()

        val body = LayoutFactory.frame(width, height) {
            vertical {
                LayoutFactory.frame {
                    vertical(alignment = RIGHT) {
                        spacer(width)
                        LayoutFactory.horizontal {
                            spacer(height = 24)

                            if (Config.showTotalValue) {
                                val total = items.filter { (itemStack) -> matches(itemStack) }.sumOf { (_, _, price) -> price }

                                Button().apply {
                                    setSize(20, 20)
                                    withTexture(null)
                                    withTooltip(
                                        Text.multiline(
                                            Text.of("Total Value: (${Config.priceSource.name})", TextColor.GRAY),
                                            Text.of(total.toFormattedString(), TextColor.GOLD),
                                            Text.of(""),
                                            Text.of("Click to cycle the price source.", TextColor.GRAY),
                                        ),
                                    )
                                    val display = WidgetRenderers.text<Button>(Text.of("$", TextColor.GREEN)).apply { withShadow() }
                                    val buttonTexture = WidgetRenderers.sprite<Button>(UIConstants.GOLD_BUTTON)
                                    withRenderer(
                                        WidgetRenderers.layered(
                                            { graphics, widget, ticks -> buttonTexture.render(graphics, widget, ticks) },
                                            { graphics, widget, ticks -> display.render(graphics, widget, ticks) },
                                        ),
                                    )
                                    withCallback {
                                        Config.priceSource = Config.priceSource.nextCycling()
                                        rebuildItems()
                                        rebuildWidgets()
                                    }
                                }.add { alignVerticallyMiddle() }
                                spacer(width = 4)
                            }

                            textBox = object : TextBox(state) {
                                override fun isValidClickButton(buttonInfo: MouseButtonInfo): Boolean {
                                    return super.isValidClickButton(buttonInfo) || buttonInfo.button() == InputConstants.MOUSE_BUTTON_RIGHT
                                }

                                override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
                                    if (this.active && this.visible && this.isMouseOver(event.x(), event.y())) {
                                        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
                                            this.value = ""
                                            this.isFocused = true

                                            return true
                                        }
                                    }

                                    return super.mouseClicked(event, doubleClick)
                                }
                            }.apply {
                                withChangeCallback(::refreshSearch)
                                withPlaceholder("Search...")
                                withSize(100, 20)
                            }
                            textBox.add {
                                alignVerticallyMiddle()
                            }
                            spacer(width = 2)
                        }.add()
                    }
                    vertical(alignment = LEFT) {
                        spacer(width)
                        LayoutFactory.horizontal {
                            spacer(height = 24, width = 2)
                            Widgets.dropdown(
                                dropdownState,
                                SortModes.entries,
                                { modes -> Text.translatable(modes.translationKey) },
                                { button -> button.withSize(80, 20) },
                            ) { builder ->
                                builder.withCallback(::refreshSort)
                            }.add {
                                alignVerticallyMiddle()
                            }
                            Widgets.button { factory ->
                                factory.withCallback {
                                    StateUtils.booleanToggle(ascending).run()
                                    refreshSort()
                                    McClient.runNextTick {
                                        // this is done because minecraft keeps things focused when they are clicked once,
                                        // since that in our case changes the texture we manually remove the focus again.
                                        factory.isFocused = false
                                    }
                                }
                                factory.withRenderer { graphics, widget, _ ->
                                    val texture = if (ascending.get()) {
                                        UIIcons.CHEVRON_UP
                                    } else {
                                        UIIcons.CHEVRON_DOWN
                                    }
                                    graphics.drawSprite(
                                        texture,
                                        widget.x + 5,
                                        widget.y + 5,
                                        10,
                                        10,
                                        ARGB.opaque(TextColor.DARK_GRAY),
                                    )
                                }
                                factory.withSize(20)
                            }.add {
                                alignVerticallyMiddle()
                            }
                            spacer(width = 2)
                        }.add()
                    }
                }.add()
                spacer(height = 2)
                spacer(width = 4, height - 26)
            }
            vertical {
                vertical(alignment = LEFT) {
                    spacer(width)
                    LayoutFactory.horizontal {
                        spacer(height = 24)
                    }.add()
                }
                spacer(height = 2)
                spacer(width = 4, height - 26)
            }
        }.center()
        body.applyLayout()

        LayoutFactory.vertical {
            SearchCategory.entries.forEach { category ->
                widget(tab(category.icon, category.toFormattedName(), null, category))
            }
            if (RemoteItems.members.isNotEmpty()) spacer(height = 4)
            RemoteItems.members.forEach { widget(tab(it.head(), it.name, it.uuid, SearchCategory.ALL)) }
        }.apply {
            applyLayout()
            // Move the tabs up if they would not fit in a small window.
            val y = (body.y + 26).coerceAtMost(this@ItemSearchScreen.height - this.height).coerceAtLeast(0)
            setPosition(body.x - 20, y)
            applyLayout()
        }
        addItems()
    }

    private fun tab(icon: ItemStack, name: String, member: String?, category: SearchCategory) = Button().apply {
        val selected = WidgetRenderers.sprite<Button>(UIConstants.PRIMARY_BUTTON)
        val normal = WidgetRenderers.sprite<Button>(UIConstants.BUTTON)

        withRenderer(
            WidgetRenderers.layered(
                { graphics, widget, ticks ->
                    val isSelected = this@ItemSearchScreen.category == category && this@ItemSearchScreen.member == member
                    (if (isSelected) selected else normal).render(graphics, widget, ticks)
                },
                DisplayWidget.displayRenderer(Displays.item(icon, 16, 16).withPadding(2)),
            ),
        )
        withTooltip(Text.of(name))
        setSize(20, 20)
        withTexture(null)
        withCallback {
            this@ItemSearchScreen.category = category
            this@ItemSearchScreen.member = member
            rebuildItems()
            addItems()
        }
    }

    private fun CoopMember.head() = ItemStack(Items.PLAYER_HEAD).also {
        it.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved(UUID.fromString(uuid)))
    }

    override fun setInitialFocus() {
        val widget = this.children().find { ((it as? ScalableWidget)?.original ?: it) == textBox } ?: return
        focused = widget
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, f: Float) {
        if (McScreen.self !is ItemSearchScreen) {
            Displays.disableTooltips {
                super.extractRenderState(graphics, mouseX, mouseY, f)
            }
        } else {
            super.extractRenderState(graphics, mouseX, mouseY, f)
        }
    }

    fun addItems() {
        val width = widgetWidth
        val height = widgetHeight

        currentWidgets.forEach { this.removeWidget(it) }
        currentWidgets.clear()
        LayoutFactory.frame(width, height) {
            vertical {
                spacer(width, 26)
                horizontal {
                    spacer(width = 4, height - 26)
                    vertical(alignment = MIDDLE) {
                        buildItems(width - 10, height - 26)
                            .asScrollable(width - 5, height = height - 29, alwaysShowScrollBar = true)
                            .add()
                    }
                }
            }
        }.center().applyAndGetElements().let(currentWidgets::addAll)
    }

    fun matches(itemStack: ItemStack): Boolean {
        val search = search ?: return true
        if (itemStack.cleanName.contains(search, true)) return true
        return itemStack.getRawLore().any { it.contains(search, true) }
    }

    fun buildItems(width: Int, height: Int): Layout {
        val columns = (width - 5) / 20
        val rows = (height - 5) / 20

        val items = this.items.filter { (itemStack) -> matches(itemStack) }.map { trackedItem ->
            val (itemStack, context, price) = trackedItem
            val item = Displays.item(
                itemStack,
                customStackText = if (itemStack.count > 1) itemStack.count.shorten(0) else null,
            ).withTooltip {
                add(itemStack.hoverName)
                itemStack.getLore().forEach(::add)
                space()
                val count = itemStack.count
                when (dropdownState.get()) {
                    SortModes.PRICE -> {
                        if (count > 1) {
                            val avg = price / count.toFloat()
                            add("Avg. Price Per: ${avg.shorten()}") { this.color = TextColor.GRAY }
                        }
                        add("Total Price: ${price.shorten()}") { this.color = TextColor.GRAY }
                        space()
                    }

                    SortModes.AMOUNT -> {
                        add("Amount: ${count.toFormattedString()}") { this.color = TextColor.GRAY }
                        space()
                    }

                    else -> {}
                }
                context.collectLines().forEach(::add)
                UpdateStamp.describe(trackedItem.updates).forEach(::add)
            }.withPadding(2)


            val isOthers = context.remote != null || (context is BundledItemContext && context.map.isEmpty())
            if (isOthers) return@map item.asWidget()

            val leftAction = { _: Button ->
                ItemHighlighter.setHighlight(
                    ReferenceItemFilter.create(context, itemStack),
                    updateChests = false, // The item contexts already handle this
                )
                context.open()
                onClose()
            }

            if (context is SackItemContext || (context is BundledItemContext && context.map.containsKey(ItemSources.SACKS))) {
                item.asButton(leftAction) {
                    SackMenu.openGfsContextMenu(itemStack.getSkyBlockId() ?: return@asButton)
                }
            } else {
                item.asButtonLeft(leftAction)
            }
        }.rightPad(columns * rows, Displays.empty(20, 20).asWidget()).chunked(columns)

        return LayoutFactory.frame {
            display(SlotGrid(columns, items.size).withPadding(top = 5, bottom = 5))
            items.asWidgetTable().add { alignVerticallyMiddle() }
        }
    }

    fun refreshSearch(search: String) {
        this.search = search.takeUnless { it.isEmpty() }
        addItems()
    }

    fun refreshSort(mode: SortModes = dropdownState.get() ?: SortModes.AMOUNT) {
        this.items.sortWith(mode.let { if (ascending.get() == true) it else it.reversed() })
        addItems()
    }
}
