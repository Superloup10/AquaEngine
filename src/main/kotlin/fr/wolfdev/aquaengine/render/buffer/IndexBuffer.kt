package fr.wolfdev.aquaengine.render.buffer

import fr.wolfdev.aquaengine.math.sizeOf
import fr.wolfdev.aquaengine.render.command.CommandBufferManager
import org.lwjgl.system.MemoryUtil.memAlloc
import org.lwjgl.system.MemoryUtil.memFree
import org.lwjgl.vulkan.VK10.*
import org.lwjgl.vulkan.VkDevice

/**
 * GPU-resident buffer that stores indices used for indexed drawing.
 *
 * The `IndexBuffer` works similarly to [VertexBuffer], except it holds integer indices
 * referencing vertices in a vertex buffer. Data is uploaded through a [StagingBuffer],
 * ensuring this buffer remains device-local (fast GPU memory).
 *
 * Supported index types:
 * - 16-bit unsigned integers ([Short] / [UShort]) → use [VK_INDEX_TYPE_UINT16]
 * - 32-bit unsigned integers ([Int] / [UInt]) → use [VK_INDEX_TYPE_UINT32]
 *
 * Example:
 * ```
 * val indices = ushortArrayOf(0u, 1u, 2u)
 * val ib = IndexBuffer(device, commandBufferManager)
 * ib.create(indices)
 * ...
 * vkCmdBindIndexBuffer(cmd, ib.handle(), 0, VK_INDEX_TYPE_UINT16)
 * ```
 *
 * @param device Logical Vulkan device.
 * @param commandBufferManager Command buffer manager for staging copy operations.
 */
class IndexBuffer(
    device: VkDevice,
    private val commandBufferManager: CommandBufferManager
) : GpuBuffer(device) {
    override val usageFlags = VK_BUFFER_USAGE_TRANSFER_DST_BIT or VK_BUFFER_USAGE_INDEX_BUFFER_BIT
    override val bufferName = "Index Buffer"

    /** Number of indices contained in this buffer. */
    var indexCount = 0
        private set

    /** Vulkan index type used when binding (e.g. [VK_INDEX_TYPE_UINT16] or [VK_INDEX_TYPE_UINT32]) */
    var indexType: Int = VK_INDEX_TYPE_UINT32
        private set

    /**
     * Creates and uploads the index buffer for 16-bit indices.
     *
     * @param indices Unsigned short array of indices (values < 65_536).
     */
    @OptIn(ExperimentalUnsignedTypes::class)
    fun create(indices: UShortArray) {
        indexCount = indices.size
        indexType = VK_INDEX_TYPE_UINT16
        val byteSize = (indices.size * sizeOf<Short>()).toLong()
        create(byteSize)
        val data = memAlloc(byteSize.toInt())
        try {
            indices.forEach { data.putShort(it.toShort()) }
            data.flip()

            val stagingBuffer = StagingBuffer(device, commandBufferManager)
            stagingBuffer.upload(data, buffer)
        } finally {
            memFree(data)
        }
    }

    /**
     * Creates and uploads the index buffer for 32-bit indices.
     *
     * @param indices Unsigned int array of indices.
     */
    @OptIn(ExperimentalUnsignedTypes::class)
    fun create(indices: UIntArray) {
        indexCount = indices.size
        indexType = VK_INDEX_TYPE_UINT32
        val byteSize = (indices.size * sizeOf<Int>()).toLong()
        create(byteSize)
        val data = memAlloc(byteSize.toInt())
        try {
            indices.forEach { data.putInt(it.toInt()) }
            data.flip()

            val stagingBuffer = StagingBuffer(device, commandBufferManager)
            stagingBuffer.upload(data, buffer)
        } finally {
            memFree(data)
        }
    }
}
