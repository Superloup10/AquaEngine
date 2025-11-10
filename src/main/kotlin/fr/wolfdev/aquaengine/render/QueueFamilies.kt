package fr.wolfdev.aquaengine.render

class QueueFamilies : Iterable<Int> {
    var graphics: Int = -1
    var presents: Int = -1
    val isComplete get() = graphics >= 0 && presents >= 0
    override fun iterator(): Iterator<Int> {
        return listOf(graphics, presents).filter { it >= 0 }.distinct().iterator()
    }
}
