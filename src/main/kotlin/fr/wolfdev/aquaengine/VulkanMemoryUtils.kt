/**
 * Utility functions and helpers for Vulkan memory allocation and binding.
 *
 * This file centralizes:
 * - Memory type selection on a physical device
 * - Allocation and binding of GPU memory for buffers and images
 * - Stack management helpers for efficient allocation
 * - Error checking for Vulkan API calls
 *
 * By grouping these utilities here, the engine avoids repeating boilerplate Vulkan code
 * across multiple systems (vertex buffers, index buffers, uniform buffers, textures…).
 *
 * Example usage:
 * ```
 * val bufferMemory = device.allocateAndBindBufferMemory(
 *     physicalDevice,
 *     VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT,
 *     buffer
 * )
 *
 * val imageMemory = device.allocateAndBindImageMemory(
 *     physicalDevice,
 *     VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT,
 *     image
 * )
 * ```
 *
 * @author Damien ANDRÉ
 * @since 0.1.0
 */
@file:JvmName("VulkanMemoryUtils")

package fr.wolfdev.aquaengine

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.*
import org.lwjgl.vulkan.VK10.*

/**
 * Global memory stack (512 MB) used to minimize allocations and
 * provide a cleaner syntax for temporary Vulkan structs.
 */
private val memoryStack = MemoryStack.create(512 * 1024 * 1024) // 512 Mb

/**
 * Executes [action] within a pushed [MemoryStack] frame using the global stack.
 *
 * This avoids the need to call [MemoryStack.stackPush] / [MemoryStack.stackPop]
 * in multiple places and provides a consistent way of managing temporary allocations.
 *
 * Example:
 * ```
 * useStack {
 *     val bufferInfo = VkBufferCreateInfo.calloc(this)
 *     // ...
 * }
 * ```
 */
internal inline fun <T> useStack(action: MemoryStack.() -> T) = memoryStack.useStack(action)

/**
 * Pushes a [MemoryStack] frame, executes [action], and then pops it safely.
 */
inline fun <T> MemoryStack.useStack(action: MemoryStack.() -> T): T {
    push()
    val result = action()
    pop()
    return result
}

/**
 * Allocates and binds GPU memory to a Vulkan buffer or image.
 *
 * This utility factorizes the common allocation and binding logic for GPU memory used by
 * vertex buffers, index buffers, uniform buffers, staging buffers, textures, and depth images.
 *
 * Example — buffer:
 * ```
 * val bufferMemory = device.allocateAndBindMemory(
 *     VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT,
 *     buffer,
 *     isImage = false,
 *     allocator
 * )
 * ```
 *
 * Example — image:
 * ```
 * val imageMemory = device.allocateAndBindMemory(
 *     VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT,
 *     image,
 *     isImage = true,
 *     allocator
 * )
 * ```
 * @receiver The Vulkan logical device ([VkDevice]) used to allocate memory.
 * @param properties Desired memory property flags (e.g. [VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT]).
 * @param resourceHandle Handle of the [VkBuffer] or [VkImage] resource to bind the memory to.
 * @param isImage Whether the resource is an image (`true`) or a buffer (`false`).
 * @param allocator Optional Vulkan allocation callbacks, or `null` for the default allocator.
 *
 * @return The handle to the allocated [VkDeviceMemory].
 *
 * @throws VulkanException If no suitable memory type is found or if allocation/binding fails.
 *
 * @see allocateAndBindBufferMemory
 * @see allocateAndBindImageMemory
 */
fun VkDevice.allocateAndBindMemory(
    properties: VkMemoryPropertyFlags,
    resourceHandle: Long,
    isImage: Boolean,
    allocator: VkAllocationCallbacks? = null
): VkDeviceMemory {
    useStack {
        val memRequirements = VkMemoryRequirements.calloc(this)
        if (isImage) {
            vkGetImageMemoryRequirements(this@allocateAndBindMemory, resourceHandle, memRequirements)
        } else {
            vkGetBufferMemoryRequirements(this@allocateAndBindMemory, resourceHandle, memRequirements)
        }

        val allocInfo = VkMemoryAllocateInfo.calloc(this).apply {
            sType(VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
            allocationSize(memRequirements.size())
            memoryTypeIndex(findMemoryType(physicalDevice, memRequirements.memoryTypeBits(), properties))
        }

        val pMemory = mallocLong(1)
        vkAllocateMemory(this@allocateAndBindMemory, allocInfo, allocator, pMemory).checkVKErrors()

        if (isImage) {
            vkBindImageMemory(this@allocateAndBindMemory, resourceHandle, !pMemory, 0).checkVKErrors()
        } else {
            vkBindBufferMemory(this@allocateAndBindMemory, resourceHandle, !pMemory, 0).checkVKErrors()
        }

        return !pMemory
    }
}

/**
 * Finds a suitable memory type index for a given set of requirements and properties.
 *
 * This function queries the physical device for its supported memory types
 * and selects the first type that matches the required bitmask and property flags.
 *
 * Example:
 * ```
 * val typeIndex = findMemoryType(
 *     physicalDevice = physicalDevice,
 *     typeFilter = memRequirements.memoryTypeBits(),
 *     properties = VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT
 * )
 * ```
 *
 * @param physicalDevice The Vulkan physical device to query.
 * @param typeFilter A bitmask of acceptable memory types, typically from [VkMemoryRequirements.memoryTypeBits].
 * @param properties Required memory property flags (e.g. [VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT]).
 *
 * @return The index of a suitable memory type.
 *
 * @throws VulkanException If no suitable memory type is found.
 *
 */
private fun findMemoryType(physicalDevice: VkPhysicalDevice, typeFilter: Int, properties: VkMemoryPropertyFlags): Int {
    useStack {
        val memProperties = VkPhysicalDeviceMemoryProperties.calloc()
        vkGetPhysicalDeviceMemoryProperties(physicalDevice, memProperties)
        for (i in 0 until memProperties.memoryTypeCount()) {
            val supported = typeFilter and (1 shl i) != 0
            val hasProperties = (memProperties.memoryTypes(i).propertyFlags() and properties) == properties
            if (supported && hasProperties) {
                return i
            }
        }
        throw VulkanException("Failed to find a suitable memory type (properties=$properties, typeFilter=$typeFilter)")
    }
}

/**
 * Allocates and binds GPU memory for a Vulkan buffer.
 *
 * @receiver The Vulkan logical device ([VkDevice]) used to allocate memory.
 * @param buffer Handle of the [VkBuffer] resource to bind memory to.
 * @param properties Memory property flags specifying the desired memory type
 * (e.g. [VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT], [VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT]).
 * @param allocator Optional Vulkan allocation callbacks, or `null` for the default allocator.
 *
 * @return The handle to the allocated [VkDeviceMemory].
 *
 * @throws VulkanException If the allocation or binding fails.
 *
 * @see allocateAndBindMemory
 * @see allocateAndBindImageMemory
 */
fun VkDevice.allocateAndBindBufferMemory(
    buffer: VkBuffer,
    properties: VkMemoryPropertyFlags,
    allocator: VkAllocationCallbacks? = null
): VkDeviceMemory = allocateAndBindMemory(properties, buffer, false, allocator)

/**
 * Allocates and binds GPU memory for a Vulkan image.
 *
 * @receiver The Vulkan logical device ([VkDevice]) used to allocate memory.
 * @param image Handle of the [VkImage] resource to bind memory to.
 * @param properties Memory property flags specifying the desired memory type
 * (e.g. [VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT], [VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT]).
 * @param allocator Optional Vulkan allocation callbacks, or `null` for the default allocator.
 *
 * @return The handle to the allocated [VkDeviceMemory].
 *
 * @throws VulkanException If the allocation or binding fails.
 *
 * @see allocateAndBindMemory
 * @see allocateAndBindBufferMemory
 */
fun VkDevice.allocateAndBindImageMemory(
    image: VkImage,
    properties: VkMemoryPropertyFlags,
    allocator: VkAllocationCallbacks? = null
): VkDeviceMemory = allocateAndBindMemory(properties, image, true, allocator)
