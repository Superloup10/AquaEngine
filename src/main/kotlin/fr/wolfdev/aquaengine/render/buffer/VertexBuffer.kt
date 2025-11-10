package fr.wolfdev.aquaengine.render.buffer

import fr.wolfdev.aquaengine.math.put
import fr.wolfdev.aquaengine.render.command.CommandBufferManager
import fr.wolfdev.aquaengine.render.shader.Vertex
import org.lwjgl.system.MemoryUtil.memAlloc
import org.lwjgl.system.MemoryUtil.memFree
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_VERTEX_BUFFER_BIT
import org.lwjgl.vulkan.VkDevice

/**
 * GPU-resident buffer holding vertex data.
 *
 * The upload is done through a [StagingBuffer] to keep this buffer device-local
 * (fast to use by the GPU, not necessarily mappable).
 *
 * Usage:
 * ```
 * val vb = VertexBuffer(device, commandBufferManager)
 * vb.create(vertices)
 * ...
 * vb.destroy()
 * ```
 *
 * @param device            Logical Vulkan device.
 * @param commandBufferManager Command buffer manager for staging copy operations.
 */
class VertexBuffer(
    device: VkDevice,
    private val commandBufferManager: CommandBufferManager,
) : GpuBuffer(device) {
    override val usageFlags = VK_BUFFER_USAGE_TRANSFER_DST_BIT or VK_BUFFER_USAGE_VERTEX_BUFFER_BIT
    override val bufferName = "Vertex Buffer"

    /**
     * Creates the device-local vertex buffer and uploads [vertices] into it.
     *
     * @param vertices Vertex list to serialize and upload.
     */
    fun create(vertices: List<Vertex>) {
        val byteSize = (vertices.size * Vertex.SIZE).toLong()
        create(byteSize)
        val cpuData = memAlloc(byteSize.toInt())
        try {
            val floatBuffer = cpuData.asFloatBuffer()
            vertices.forEach { floatBuffer.put(it) }
            floatBuffer.flip()

            val staging = StagingBuffer(device, commandBufferManager)
            staging.upload(cpuData, buffer)
        } finally {
            memFree(cpuData)
        }
    }
}
