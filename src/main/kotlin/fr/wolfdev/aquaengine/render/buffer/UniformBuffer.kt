package fr.wolfdev.aquaengine.render.buffer

import fr.wolfdev.aquaengine.checkVKErrors
import fr.wolfdev.aquaengine.math.put
import fr.wolfdev.aquaengine.not
import fr.wolfdev.aquaengine.render.shader.UniformBufferObject
import fr.wolfdev.aquaengine.useStack
import org.lwjgl.system.MemoryUtil.*
import org.lwjgl.vulkan.VK10.*
import org.lwjgl.vulkan.VkDevice

/**
 * A Uniform Buffer Object (UBO) used to send small sets of data (e.g., matrices)
 * from the CPU to the GPU.
 *
 * Unlike vertex or index buffers, this buffer remains **host-visible** so it can
 * be updated each frame if needed.
 *
 * Typical usage:
 * ```
 * val uniformBuffer = UniformBuffer(device)
 * val ubo = UniformBufferObject(
 *     projectionMatrix = projectionMatrix,
 *     viewMatrix = viewMatrix
 * )
 * ...
 * uniformBuffer.upload(ubo)
 * ```
 *
 * @param device Logical Vulkan device.
 */
class UniformBuffer(device: VkDevice) : GpuBuffer(device) {
    override val usageFlags = VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT
    override val bufferName = "Uniform Buffer"
    override val memoryProperties = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK_MEMORY_PROPERTY_HOST_COHERENT_BIT

    fun upload(ubo: UniformBufferObject) {
        useStack {
            val ppData = mallocPointer(1)
            vkMapMemory(device, bufferMemory, 0L, UniformBufferObject.SIZE, 0, ppData).checkVKErrors()
            val mapped = !ppData
            val cpuData = memAlloc(UniformBufferObject.SIZE.toInt())
            val floatBuffer = cpuData.asFloatBuffer()
            floatBuffer.put(ubo)
            floatBuffer.flip()
            memCopy(memAddress(cpuData), mapped, UniformBufferObject.SIZE)
            vkUnmapMemory(device, bufferMemory)
        }
    }
}
