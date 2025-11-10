package fr.wolfdev.aquaengine.render.buffer

import fr.wolfdev.aquaengine.*
import fr.wolfdev.aquaengine.render.command.CommandBufferManager
import org.lwjgl.system.MemoryUtil.*
import org.lwjgl.vulkan.VK10.*
import org.lwjgl.vulkan.VkBufferCopy
import org.lwjgl.vulkan.VkBufferImageCopy
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkImageMemoryBarrier
import java.nio.ByteBuffer

/**
 * Temporary host-visible buffer used to stage data before copying to a device-local buffer.
 *
 * This class is **type-agnostic**: it uploads raw binary data (bytes) and copies them
 * to a destination VkBuffer using an internal [CommandBufferManager].
 *
 * Lifecycle per upload:
 * - create a VK_BUFFER_USAGE_TRANSFER_SRC_BIT buffer (host visible),
 * - map and write the provided data,
 * - submit a vkCmdCopyBuffer to the destination,
 * - destroy itself.
 *
 * @param device            Logical Vulkan device.
 * @param commandBufferManager Command buffer manager for staging copy operations.
 */
class StagingBuffer(
    device: VkDevice,
    private val commandBufferManager: CommandBufferManager
) : GpuBuffer(device) {
    override val usageFlags = VK_BUFFER_USAGE_TRANSFER_SRC_BIT
    override val bufferName = "Staging Buffer"
    override val memoryProperties = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK_MEMORY_PROPERTY_HOST_COHERENT_BIT

    /**
     * Uploads raw data from a [ByteBuffer] to [dstBuffer].
     *
     * Note: [data] is not retained after the copy; you can free it right after the call.
     *
     * @param data      ByteBuffer positioned at the start, limit at the end of data to copy.
     * @param dstBuffer Destination VkBuffer (typically device-local).
     */
    fun upload(data: ByteBuffer, dstBuffer: VkBuffer) {
        val size = data.remaining().toLong()
        useStack {
            create(size)

            val ppData = mallocPointer(1)
            vkMapMemory(device, bufferMemory, 0L, size, 0, ppData).checkVKErrors()
            val mapped = !ppData
            memCopy(memAddress(data), mapped, size)
            vkUnmapMemory(device, bufferMemory)

            commandBufferManager.submitOnce { cmd, inner ->
                val copyRegions = VkBufferCopy.calloc(1, inner)
                copyRegions[0].apply {
                    srcOffset(0)
                    dstOffset(0)
                    size(size)
                }
                vkCmdCopyBuffer(cmd, buffer, dstBuffer, copyRegions)
            }

            destroy()
        }
    }

    /**
     * Convenience overload: uploads a `ByteArray` without the caller creating a ByteBuffer.
     */
    fun upload(data: ByteArray, dstBuffer: VkBuffer) {
        val tmp = memAlloc(data.size)
        tmp.put(data).flip()
        try {
            upload(tmp, dstBuffer)
        } finally {
            memFree(tmp)
        }
    }

    fun uploadToImage(data: ByteBuffer, dstImage: VkImage, width: Int, height: Int, finalLayout: VkImageLayout) {
        val size = data.remaining().toLong()
        useStack {
            create(size)

            val ppData = mallocPointer(1)
            vkMapMemory(device, bufferMemory, 0L, size, 0, ppData).checkVKErrors()
            val mapped = !ppData
            memCopy(memAddress(data), mapped, size)
            vkUnmapMemory(device, bufferMemory)

            commandBufferManager.submitOnce { cmd, inner ->
                val imageMemoryBarriers = VkImageMemoryBarrier.calloc(1, inner)
                imageMemoryBarriers[0].apply {
                    sType(VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
                    oldLayout(VK_IMAGE_LAYOUT_UNDEFINED)
                    newLayout(VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL)
                    srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                    dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                    image(dstImage)
                    subresourceRange().apply {
                        aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                        baseMipLevel(0)
                        levelCount(1)
                        baseArrayLayer(0)
                        layerCount(1)
                    }
                    srcAccessMask(0)
                    dstAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT)
                }
                vkCmdPipelineBarrier(
                    cmd,
                    VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                    VK_PIPELINE_STAGE_TRANSFER_BIT,
                    0,
                    null,
                    null,
                    imageMemoryBarriers
                )

                val regions = VkBufferImageCopy.calloc(1, inner)
                regions[0].apply {
                    bufferOffset(0)
                    bufferRowLength(0)
                    bufferImageHeight(0)
                    imageSubresource().apply {
                        aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                        mipLevel(0)
                        baseArrayLayer(0)
                        layerCount(1)
                    }
                    imageOffset().set(0, 0, 0)
                    imageExtent().set(width, height, 1)
                }

                vkCmdCopyBufferToImage(cmd, buffer, dstImage, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, regions)

                val postBarrier = VkImageMemoryBarrier.calloc(1, inner)
                postBarrier[0].apply {
                    sType(VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
                    oldLayout(VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL)
                    newLayout(finalLayout)
                    srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                    dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                    image(dstImage)
                    subresourceRange().apply {
                        aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                        baseMipLevel(0)
                        levelCount(1)
                        baseArrayLayer(0)
                        layerCount(1)
                    }
                    srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT)
                    dstAccessMask(
                        if (finalLayout == VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL) VK_ACCESS_SHADER_READ_BIT else 0
                    )
                }

                vkCmdPipelineBarrier(
                    cmd,
                    VK_PIPELINE_STAGE_TRANSFER_BIT,
                    if (finalLayout == VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
                        VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT
                    else VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,
                    0,
                    null,
                    null,
                    postBarrier
                )
            }

            destroy()
        }
    }

    fun uploadToImage(data: ByteArray, dstImage: VkImage, width: Int, height: Int, finalLayout: VkImageLayout) {
        val tmp = memAlloc(data.size)
        try {
            tmp.put(data).flip()
            uploadToImage(tmp, dstImage, width, height, finalLayout)
        } finally {
            memFree(tmp)
        }
    }
}
