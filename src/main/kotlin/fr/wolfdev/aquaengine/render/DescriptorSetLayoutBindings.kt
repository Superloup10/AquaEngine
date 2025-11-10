package fr.wolfdev.aquaengine.render

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.*
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding

/**
 * Represents a high-level view of a VkDescriptorSetLayoutBinding
 */
class DescriptorSetLayoutBindings {
    data class Binding(val descriptorType: Int, val descriptorCount: Int, val stageFlags: Int)

    private var bindings = listOf<Binding>()

    fun calloc(stack: MemoryStack): VkDescriptorSetLayoutBinding.Buffer {
        val bindingBuffer = VkDescriptorSetLayoutBinding.calloc(bindings.size, stack)
        bindings.forEachIndexed { i, binding ->
            bindingBuffer[i].apply {
                binding(i)
                descriptorType(binding.descriptorType)
                descriptorCount(binding.descriptorCount)
                stageFlags(binding.stageFlags)
            }
        }
        return bindingBuffer
    }

    infix fun bind(binding: Binding): DescriptorSetLayoutBindings {
        bindings += binding
        return this
    }

    fun uniformBuffer(): DescriptorSetLayoutBindings {
        return bind(Binding(VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1, VK_SHADER_STAGE_VERTEX_BIT))
    }

    fun combinedImageSampler(): DescriptorSetLayoutBindings {
        return bind(Binding(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_FRAGMENT_BIT))
    }
}
