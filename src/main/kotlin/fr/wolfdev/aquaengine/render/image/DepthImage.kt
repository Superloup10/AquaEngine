package fr.wolfdev.aquaengine.render.image

import fr.wolfdev.aquaengine.*
import org.lwjgl.vulkan.VK10.*
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkFormatProperties
import org.lwjgl.vulkan.VkPhysicalDevice

/**
 * Specialized GPU image for depth-stencil attachments.
 */
class DepthImage(
    device: VkDevice,
    private val physicalDevice: VkPhysicalDevice
) : GpuImage(device) {
    override val imageName = "Depth"

    fun create(width: Int, height: Int) {
        val mipLevels = 1
        createImage(
            width,
            height,
            mipLevels,
            VK_SAMPLE_COUNT_1_BIT,
            findDepthFormat(),
            VK_IMAGE_TILING_OPTIMAL,
            VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT,
            VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT
        )
        createImageView(VK_IMAGE_ASPECT_DEPTH_BIT, mipLevels)
    }

    /**
     * Selects the best supported depth format for this GPU.
     */
    private fun findDepthFormat(): Int {
        val candidates = listOf(VK_FORMAT_D32_SFLOAT, VK_FORMAT_D32_SFLOAT_S8_UINT, VK_FORMAT_D24_UNORM_S8_UINT)

        return findSupportedFormat(candidates, VK_IMAGE_TILING_OPTIMAL, VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT)
    }

    /**
     * Finds the first supported format among the given candidates.
     */
    private fun findSupportedFormat(
        candidates: List<VkFormat>,
        tiling: VkImageTiling,
        features: VkFormatFeatureFlags
    ): VkFormat {
        useStack {
            val props = VkFormatProperties.calloc(this)
            for (format in candidates) {
                vkGetPhysicalDeviceFormatProperties(physicalDevice, format, props)
                val supported = when (tiling) {
                    VK_IMAGE_TILING_LINEAR -> props.linearTilingFeatures() and features == features
                    VK_IMAGE_TILING_OPTIMAL -> props.optimalTilingFeatures() and features == features
                    else -> false
                }
                if (supported) return format
            }
            throw VulkanException("Failed to find a supported depth format.")
        }
    }
}
