package sharedstorage.utils

import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

private data object Uninitialized

private val values: MutableSet<WeakReference<LevelBoundValue<*>>> = ConcurrentHashMap.newKeySet()

/** Item stacks can hold references into the current level's registries, so they are rebuilt when the level changes. */
fun invalidateLevelBoundValues() {
    val iterator = values.iterator()
    while (iterator.hasNext()) {
        iterator.next().get()?.invalidate() ?: iterator.remove()
    }
}

fun <Type> levelBound(supplier: () -> Type) = LevelBoundValue(supplier)

fun <Type> LevelBoundValue<Type>.withSetter(setter: (Type) -> Unit) = MutableLevelBoundValue(this, setter)

class MutableLevelBoundValue<Type>(private val delegate: LevelBoundValue<Type>, private val setter: (Type) -> Unit) {
    operator fun getValue(thisRef: Any?, property: Any?): Type = delegate.getValue(thisRef, property)
    operator fun setValue(thisRef: Any?, property: Any?, value: Type) {
        setter(value)
        delegate.set(value)
    }
}

class LevelBoundValue<Type>(private val supplier: () -> Type) {

    private var value: Any? = Uninitialized

    init {
        values.add(WeakReference(this))
    }

    operator fun getValue(thisRef: Any?, property: Any?): Type = synchronized(this) {
        if (value === Uninitialized) value = supplier()
        value.unsafeCast()
    }

    fun set(type: Type) = synchronized(this) { value = type }

    fun invalidate() = synchronized(this) { value = Uninitialized }
}
