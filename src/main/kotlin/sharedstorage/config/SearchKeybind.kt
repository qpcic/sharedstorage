package sharedstorage.config

import sharedstorage.SharedStorage
import com.mojang.blaze3d.platform.InputConstants
import me.owdding.lib.utils.MeowddingKeybind

class SearchKeybind(
    translationKey: String,
    keyCode: Int = InputConstants.UNKNOWN.value,
    allowMultipleExecutions: Boolean = false,
    runnable: (() -> Unit)? = null,
) : MeowddingKeybind(SharedStorage.id("main"), "sharedstorage.keybind.$translationKey", keyCode, allowMultipleExecutions, runnable)
