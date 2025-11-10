package fr.wolfdev.aquaengine.render.image

import fr.wolfdev.aquaengine.*
import fr.wolfdev.aquaengine.VulkanDebug.name
import org.lwjgl.vulkan.*
import org.lwjgl.vulkan.VK10.*

/**
 * Base class for all GPU images (color, depth, swapchain, textures...).
 * Handles image creation, memory allocation, and image view creation.
 */
abstract class GpuImage(
    protected val device: VkDevice,
) {
    protected abstract val imageName: String
    var image: VkImage = VK_NULL_HANDLE
        protected set
    var memory: VkDeviceMemory = VK_NULL_HANDLE
        protected set
    var view: VkImageView = VK_NULL_HANDLE
        protected set
    var format: VkFormat = VK_FORMAT_UNDEFINED
        protected set

    protected val allocator: VkAllocationCallbacks? = null

    /**
     * Create the Vulkan image and allocate GPU memory.
     */
    protected fun createImage(
        width: Int,
        height: Int,
        mipLevels: Int,
        numSamples: VkSampleCountFlagBits,
        format: VkFormat,
        tiling: VkImageTiling,
        usage: VkImageUsageFlags,
        properties: VkMemoryPropertyFlags
    ) {
        useStack {
            val imageInfo = VkImageCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO)
                imageType(VK_IMAGE_TYPE_2D)
                format(format)
                extent().apply {
                    width(width)
                    height(height)
                    depth(1)
                }
                mipLevels(mipLevels)
                arrayLayers(1)
                samples(numSamples)
                tiling(tiling)
                usage(usage)
                sharingMode(VK_SHARING_MODE_EXCLUSIVE)
                initialLayout(VK_IMAGE_LAYOUT_UNDEFINED)
            }
            val pImage = mallocLong(1)
            vkCreateImage(device, imageInfo, allocator, pImage).checkVKErrors()
            image = !pImage
            name(image, "$imageName Image", VK_OBJECT_TYPE_IMAGE)
            memory = device.allocateAndBindImageMemory(image, properties, allocator)
            name(memory, "$imageName Image Memory", VK_OBJECT_TYPE_DEVICE_MEMORY)
            this@GpuImage.format = format
        }
    }

    /**
     * Create an image view for this image.
     */
    protected fun createImageView(aspectFlags: VkImageAspectFlags, mipLevels: Int) {
        useStack {
            val createInfo = VkImageViewCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO)
                image(image)
                viewType(VK_IMAGE_VIEW_TYPE_2D)
                format(format)
                components(VkComponentMapping.calloc(this@useStack).apply {
                    r(VK_COMPONENT_SWIZZLE_IDENTITY)
                    g(VK_COMPONENT_SWIZZLE_IDENTITY)
                    b(VK_COMPONENT_SWIZZLE_IDENTITY)
                    a(VK_COMPONENT_SWIZZLE_IDENTITY)
                })
                subresourceRange(VkImageSubresourceRange.calloc(this@useStack).apply {
                    aspectMask(aspectFlags)
                    baseMipLevel(0)
                    levelCount(mipLevels)
                    baseArrayLayer(0)
                    layerCount(1)
                })
            }
            val pImageView = mallocLong(1)
            vkCreateImageView(device, createInfo, allocator, pImageView).checkVKErrors()
            view = !pImageView
            name(view, "$imageName Image View", VK_OBJECT_TYPE_IMAGE_VIEW)
        }
    }

    open fun destroy() {
        vkDestroyImageView(device, view, allocator)
        vkDestroyImage(device, image, allocator)
        vkFreeMemory(device, memory, allocator)
    }
}
