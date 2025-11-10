package fr.wolfdev.aquaengine.render.shader

import fr.wolfdev.aquaengine.math.offset
import fr.wolfdev.aquaengine.math.sizeOf
import org.joml.Vector2f
import org.joml.Vector3f
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.*
import org.lwjgl.vulkan.VkVertexInputAttributeDescription
import org.lwjgl.vulkan.VkVertexInputBindingDescription

data class Vertex(val pos: Vector2f, val color: Vector3f, val texCoord: Vector2f) : ShaderElement {
    companion object {
        internal val SIZE = sizeOf<Vector2f>() + sizeOf<Vector3f>() + sizeOf<Vector2f>()
        fun getBindingDescription(stack: MemoryStack): VkVertexInputBindingDescription.Buffer {
            val bindings = VkVertexInputBindingDescription.calloc(1, stack)
            bindings[0].apply {
                binding(0)
                stride(SIZE)
                inputRate(VK_VERTEX_INPUT_RATE_VERTEX)
            }
            println("Vertex size: $SIZE")
            return bindings
        }

        fun getAttributeDescription(stack: MemoryStack): VkVertexInputAttributeDescription.Buffer {
            val attributes = VkVertexInputAttributeDescription.calloc(3, stack)
            attributes[0].apply {
                binding(0)
                location(0) // pos
                format(VK_FORMAT_R32G32_SFLOAT) // vec2f
                offset(Vertex::pos.offset())
            }
            attributes[1].apply {
                binding(0)
                location(1) // color
                format(VK_FORMAT_R32G32B32_SFLOAT) // vec3f
                offset(Vertex::color.offset())
            }
            attributes[2].apply {
                binding(0)
                location(2) // texCoord
                format(VK_FORMAT_R32G32_SFLOAT) // vec2f
                offset(Vertex::texCoord.offset())
            }
            println("Vertex pos offset: ${attributes[0].offset()}")
            println("Vertex color offset: ${attributes[1].offset()}")
            println("Vertex texCoord offset: ${attributes[2].offset()}")
            return attributes
        }
    }
}
