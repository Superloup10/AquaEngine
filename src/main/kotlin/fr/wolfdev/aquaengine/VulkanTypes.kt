/**
 * Type aliases for Vulkan handle and flag types.
 *
 * These aliases provide clearer semantics and make the engine's Vulkan code more expressive.
 * For example, using [VkImage] instead of [Long] clarifies the intent of a variable.
 *
 * Vulkan handles are opaque 64-bit integers, so they map naturally to Kotlin's [Long] type.
 * Vulkan flags are integers, so they map to [Int].
 *
 * Example:
 * ```
 * val image: VkImage = createVulkanImage()
 * val pipeline: VkPipeline = createGraphicsPipeline()
 * ```
 *
 * @see <a href="https://registry.khronos.org/vulkan/">Vulkan Specification</a>
 */
@file:JvmName("VulkanTypes")

package fr.wolfdev.aquaengine

import java.nio.IntBuffer

// ─────────────────────────────
// Vulkan handle type aliases
// ─────────────────────────────

typealias VkDebugUtilsMessengerExt = Long
typealias VkSurfaceKHR = Long
typealias VkSwapchainKHR = Long
typealias VkImage = Long
typealias VkImageView = Long
typealias VkSampler = Long
typealias VkRenderPass = Long
typealias VkDescriptorSetLayout = Long
typealias VkDescriptorPool = Long
typealias VkDescriptorSet = Long
typealias VkShaderModule = Long
typealias VkPipelineLayout = Long
typealias VkPipeline = Long
typealias VkFramebuffer = Long
typealias VkCommandPool = Long
typealias VkBuffer = Long
typealias VkDeviceMemory = Long
typealias VkDeviceSize = Long
typealias VkSemaphore = Long
typealias VkFence = Long

// ─────────────────────────────
// Vulkan flag and enum aliases
// ─────────────────────────────

typealias VkFormat = Int
typealias VkFormatFeatureFlags = Int
typealias VkMemoryPropertyFlags = Int
typealias VkBufferUsageFlags = Int
typealias VkImageUsageFlags = Int
typealias VkImageAspectFlags = Int
typealias VkImageLayout = Int
typealias VkImageTiling = Int
typealias VkPipelineStageFlags = Int
typealias VkSampleCountFlagBits = Int

/**
 * Alias representing the present modes returned by `vkGetPhysicalDeviceSurfacePresentModesKHR`.
 */
typealias VkSurfacePresentModeKHR = IntBuffer
