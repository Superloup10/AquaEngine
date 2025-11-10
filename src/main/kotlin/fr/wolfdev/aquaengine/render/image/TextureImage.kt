package fr.wolfdev.aquaengine.render.image

import fr.wolfdev.aquaengine.VkSampler
import fr.wolfdev.aquaengine.VulkanDebug.name
import fr.wolfdev.aquaengine.checkVKErrors
import fr.wolfdev.aquaengine.not
import fr.wolfdev.aquaengine.render.buffer.StagingBuffer
import fr.wolfdev.aquaengine.render.command.CommandBufferManager
import fr.wolfdev.aquaengine.useStack
import org.lwjgl.stb.STBImage.*
import org.lwjgl.vulkan.VK10.*
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkSamplerCreateInfo

/**
 * Specialized GPU image for 2D textures with sampler.
 */
class TextureImage(
    device: VkDevice,
    private val commandBufferManager: CommandBufferManager
) : GpuImage(device) {
    override val imageName = "Texture"

    var sampler: VkSampler = VK_NULL_HANDLE
        private set

    fun createFromFile(path: String) {
        useStack {
            val textureData = (javaClass.getResourceAsStream(path) ?: error("Cannot find texture : $path")).readBytes()
            val textureDataBuffer = malloc(textureData.size).put(textureData).flip()
            val pWidth = mallocInt(1)
            val pHeight = mallocInt(1)
            val pChannels = mallocInt(1)

            stbi_set_flip_vertically_on_load(true)
            val pixels = stbi_load_from_memory(textureDataBuffer, pWidth, pHeight, pChannels, STBI_rgb_alpha) ?: error("Failed to load $path")
            val width = !pWidth
            val height = !pHeight

            val mipLevels = 1
            createImage(
                width,
                height,
                mipLevels,
                VK_SAMPLE_COUNT_1_BIT,
                VK_FORMAT_R8G8B8A8_SRGB,
                VK_IMAGE_TILING_OPTIMAL,
                VK_IMAGE_USAGE_TRANSFER_DST_BIT or VK_IMAGE_USAGE_SAMPLED_BIT,
                VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT
            )

            val stagingBuffer = StagingBuffer(device, commandBufferManager)
            stagingBuffer.uploadToImage(pixels, image, width, height, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)

            createImageView(VK_IMAGE_ASPECT_COLOR_BIT, mipLevels)
            createSampler()

            stbi_image_free(pixels)
        }
    }

    private fun createSampler() {
        useStack {
            val samplerInfo = VkSamplerCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO)
                magFilter(VK_FILTER_LINEAR)
                minFilter(VK_FILTER_LINEAR)
                addressModeU(VK_SAMPLER_ADDRESS_MODE_REPEAT)
                addressModeV(VK_SAMPLER_ADDRESS_MODE_REPEAT)
                addressModeW(VK_SAMPLER_ADDRESS_MODE_REPEAT)
                anisotropyEnable(false)
                borderColor(VK_BORDER_COLOR_INT_OPAQUE_BLACK)
                unnormalizedCoordinates(false)
                compareEnable(false)
                mipmapMode(VK_SAMPLER_MIPMAP_MODE_LINEAR)
            }

            val pSampler = mallocLong(1)
            vkCreateSampler(device, samplerInfo, null, pSampler).checkVKErrors()
            sampler = !pSampler
            name(sampler, "Texture Sampler", VK_OBJECT_TYPE_SAMPLER)
        }
    }

    override fun destroy() {
        vkDestroySampler(device, sampler, allocator)
        super.destroy()
    }
}
