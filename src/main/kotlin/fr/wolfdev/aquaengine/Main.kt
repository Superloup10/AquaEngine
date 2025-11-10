package fr.wolfdev.aquaengine

import fr.wolfdev.aquaengine.render.RenderingEngine
import javax.swing.JButton
import javax.swing.JFrame

fun main(args: Array<String>) {
    if ("--waitRenderDoc" in args) {
        val frame = JFrame("Waiting for RenderDoc")
        frame.add(JButton("Confirm that RenderDoc has been attached").apply {
            addActionListener {
                frame.dispose()
                start(true)
            }
        })
        frame.pack()
        frame.setLocationRelativeTo(null)
        frame.isVisible = true
    } else {
        start(false)
    }
}

val wolfInfo = GameInformation("WolfAqua", Version(0, 0, 1, 0))

fun start(renderDocUsed: Boolean) {
    RenderingEngine.run(wolfInfo, renderDocUsed)
}
