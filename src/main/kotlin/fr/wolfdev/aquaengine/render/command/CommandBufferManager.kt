package fr.wolfdev.aquaengine.render.command

import fr.wolfdev.aquaengine.VulkanDebug.name
import fr.wolfdev.aquaengine.checkVKErrors
import fr.wolfdev.aquaengine.not
import fr.wolfdev.aquaengine.useStack
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.*
import org.lwjgl.vulkan.VK10.*

/**
 * Manages short-lived command buffers for one-time operations
 * (buffer copies, image transitions, etc.).
 *
 * This class encapsulates:
 * - command pool creation (TRANSIENT),
 * - command buffer allocation,
 * - recording, submission, and waiting,
 * - cleanup.
 *
 * @param device            Logical Vulkan device.
 * @param queue             Queue used for submissions.
 * @param queueFamilyIndex  Queue family index matching [queue].
 */
class CommandBufferManager(
    private val device: VkDevice,
    private val queue: VkQueue,
    private val queueFamilyIndex: Int
) {
    private val allocator: VkAllocationCallbacks? = null

    /**
     * Allocates, records, submits, and frees a one-time command buffer.
     *
     * @param record Lambda where you can record your Vulkan commands.
     *               Receives the allocated [VkCommandBuffer] and the active [MemoryStack].
     */
    fun submitOnce(record: (VkCommandBuffer, MemoryStack) -> Unit) {
        useStack {
            val poolInfo = VkCommandPoolCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO)
                queueFamilyIndex(queueFamilyIndex)
                flags(VK_COMMAND_POOL_CREATE_TRANSIENT_BIT)
            }
            val pPool = mallocLong(1)
            vkCreateCommandPool(device, poolInfo, allocator, pPool).checkVKErrors()
            val commandPool = !pPool
            name(commandPool, "Command Pool", VK_OBJECT_TYPE_COMMAND_POOL)

            val allocInfo = VkCommandBufferAllocateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO)
                commandPool(commandPool)
                level(VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                commandBufferCount(1)
            }
            val pCmd = mallocPointer(1)
            vkAllocateCommandBuffers(device, allocInfo, pCmd).checkVKErrors()
            val cmdBuffer = VkCommandBuffer(!pCmd, device)
            name(!cmdBuffer, "Command Buffer", VK_OBJECT_TYPE_COMMAND_BUFFER)

            val beginInfo = VkCommandBufferBeginInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
                flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)
            }
            vkBeginCommandBuffer(cmdBuffer, beginInfo).checkVKErrors()
            record(cmdBuffer, this)
            vkEndCommandBuffer(cmdBuffer).checkVKErrors()

            val submitInfo = VkSubmitInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_SUBMIT_INFO)
                pCommandBuffers(pointers(cmdBuffer))
            }
            vkQueueSubmit(queue, submitInfo, VK_NULL_HANDLE).checkVKErrors()
            vkQueueWaitIdle(queue).checkVKErrors()

            vkFreeCommandBuffers(device, commandPool, cmdBuffer)
            vkDestroyCommandPool(device, commandPool, allocator)
        }
    }
}
