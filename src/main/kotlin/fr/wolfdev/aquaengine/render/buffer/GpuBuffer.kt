package fr.wolfdev.aquaengine.render.buffer

import fr.wolfdev.aquaengine.*
import fr.wolfdev.aquaengine.VulkanDebug.name
import org.lwjgl.vulkan.VK10.*
import org.lwjgl.vulkan.VkAllocationCallbacks
import org.lwjgl.vulkan.VkBufferCreateInfo
import org.lwjgl.vulkan.VkDevice

/**
 * Base class for GPU-resident Vulkan buffers (vertex, index, uniform, etc.).
 *
 * This class factorizes buffer creation, memory allocation, binding, and cleanup.
 * Subclasses only define:
 * - [usageFlags] : the VkBuffer usage bits (e.g. [VK_BUFFER_USAGE_VERTEX_BUFFER_BIT])
 * - [bufferName] : a nice debug label (for RenderDoc / validation)
 * - [memoryProperties] : desired memory properties (defaults to device-local)
 *
 * Typical flow for a subclass:
 * ```
 * class VertexBuffer(...) : GpuBuffer(device) {
 *     override val usageFlags = VK_BUFFER_USAGE_TRANSFER_DST_BIT or VK_BUFFER_USAGE_VERTEX_BUFFER_BIT
 *     override val bufferName = "Vertex Buffer"
 * }
 * ```
 *
 * @param device Logical Vulkan device.
 */
abstract class GpuBuffer(
    protected val device: VkDevice
) {
    protected val allocator: VkAllocationCallbacks? = null
    var buffer: VkBuffer = VK_NULL_HANDLE
        private set
    var bufferMemory: VkDeviceMemory = VK_NULL_HANDLE
        private set

    /** Vulkan usage flags for this buffer (e.g. [VK_BUFFER_USAGE_VERTEX_BUFFER_BIT]). */
    protected abstract val usageFlags: VkBufferUsageFlags

    /** Human-readable name used for debug labels. */
    protected abstract val bufferName: String

    /** Desired memory properties (default: device-local). */
    protected open val memoryProperties: Int = VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT

    /**
     * Creates the VkBuffer and allocates VkDeviceMemory for it.
     *
     * @param size Buffer size in bytes.
     */
    open fun create(size: VkDeviceSize) {
        useStack {
            val bufferInfo = VkBufferCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO)
                size(size)
                usage(usageFlags)
                sharingMode(VK_SHARING_MODE_EXCLUSIVE)
            }

            val pBuffer = mallocLong(1)
            vkCreateBuffer(device, bufferInfo, allocator, pBuffer).checkVKErrors()
            buffer = !pBuffer

            bufferMemory = device.allocateAndBindBufferMemory(buffer, memoryProperties, allocator)

            name(buffer, bufferName, VK_OBJECT_TYPE_BUFFER)
            name(bufferMemory, "$bufferName Memory", VK_OBJECT_TYPE_DEVICE_MEMORY)
        }
    }

    /** Releases the VkBuffer and frees the associated VkDeviceMemory. */
    open fun destroy() {
        vkDestroyBuffer(device, buffer, allocator)
        vkFreeMemory(device, bufferMemory, allocator)
    }
}
