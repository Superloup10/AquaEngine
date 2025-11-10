package fr.wolfdev.aquaengine.render.image

import fr.wolfdev.aquaengine.VkFormat
import fr.wolfdev.aquaengine.VkImage
import org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_COLOR_BIT
import org.lwjgl.vulkan.VK10.vkDestroyImageView
import org.lwjgl.vulkan.VkDevice

/**
 * Lightweight wrapper for swapchain images to make them compatible with the common interface.
 * These images are created by Vulkan, not by us, so no memory allocation or destruction.
 */
class SwapchainImage(
    device: VkDevice,
    existingImage: VkImage,
    format: VkFormat
) : GpuImage(device) {
    override val imageName = "Swapchain"

    init {
        this.image = existingImage
        this.format = format
    }

    fun createView() {
        createImageView(VK_IMAGE_ASPECT_COLOR_BIT, 1)
    }

    override fun destroy() {
        vkDestroyImageView(device, view, allocator)
    }
}
