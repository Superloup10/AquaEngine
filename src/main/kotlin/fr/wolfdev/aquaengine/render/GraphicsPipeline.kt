package fr.wolfdev.aquaengine.render

import fr.wolfdev.aquaengine.*
import fr.wolfdev.aquaengine.VulkanDebug.name
import fr.wolfdev.aquaengine.math.sizeOf
import fr.wolfdev.aquaengine.render.shader.Vertex
import org.joml.Matrix4f
import org.lwjgl.vulkan.*
import org.lwjgl.vulkan.VK10.*

/**
 * Class used to build a [GraphicsPipeline]
 * @param attachmentCount The number of attachments in the [VkRenderPass]
 * @param renderPass The [VkRenderPass] to use
 * @author Damien ANDRÉ
 * @constructor Creates a [GraphicsPipelineBuilder]
 * @see GraphicsPipeline
 */
class GraphicsPipelineBuilder(val attachmentCount: Int, val renderPass: VkRenderPass) {
    private var depthTest = true
    private var depthWrite = true
    private var depthStencil = false
    private var vertexShaderModule = "/shaders/triangle.spv"
    private var vertexShaderEntryPoint = "main"
    private var fragmentShaderModule = "/shaders/triangle.spv"
    private var fragmentShaderEntryPoint = "main"
    private var descriptorSetLayoutBindings = listOf<DescriptorSetLayoutBindings>()
    private val allocator: VkAllocationCallbacks? = null

    fun vertexShaderModule(path: String): GraphicsPipelineBuilder {
        vertexShaderModule = path
        return this
    }

    fun vertexShaderEntryPoint(path: String): GraphicsPipelineBuilder {
        vertexShaderEntryPoint = path
        return this
    }

    fun fragmentShaderModule(path: String): GraphicsPipelineBuilder {
        fragmentShaderModule = path
        return this
    }

    fun fragmentShaderEntryPoint(path: String): GraphicsPipelineBuilder {
        fragmentShaderEntryPoint = path
        return this
    }

    fun descriptorSetLayoutBindings(bindings: DescriptorSetLayoutBindings): GraphicsPipelineBuilder {
        descriptorSetLayoutBindings += bindings
        return this
    }

    fun depthTest(value: Boolean): GraphicsPipelineBuilder {
        depthTest = value
        return this
    }

    fun depthWrite(value: Boolean): GraphicsPipelineBuilder {
        depthWrite = value
        return this
    }

    fun depthStencil(value: Boolean): GraphicsPipelineBuilder {
        depthStencil = value
        return this
    }

    fun build(logicalDevice: VkDevice, swapchainExtent: VkExtent2D): GraphicsPipeline {
        val vertShaderCode = (javaClass.getResourceAsStream(vertexShaderModule) ?: error("Cannot find shader")).readBytes()
        val fragShaderCode = (javaClass.getResourceAsStream(fragmentShaderModule) ?: error("Cannot find shader")).readBytes()

        val vertModule = createShaderModule(logicalDevice, vertShaderCode)
        name(vertModule, "Vertex Shader Module", VK_OBJECT_TYPE_SHADER_MODULE)
        val fragModule = createShaderModule(logicalDevice, fragShaderCode)
        name(fragModule, "Fragment Shader Module", VK_OBJECT_TYPE_SHADER_MODULE)
        val result = useStack {

            val shaderStages = VkPipelineShaderStageCreateInfo.calloc(2, this)
            shaderStages[0].apply {
                sType(VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                stage(VK_SHADER_STAGE_VERTEX_BIT)
                module(vertModule)
                pName(UTF8(vertexShaderEntryPoint))
            }
            shaderStages[1].apply {
                sType(VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                stage(VK_SHADER_STAGE_FRAGMENT_BIT)
                module(fragModule)
                pName(UTF8(fragmentShaderEntryPoint))
            }

            val vertexInputState = VkPipelineVertexInputStateCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO)
                pVertexBindingDescriptions(Vertex.getBindingDescription(this@useStack))
                pVertexAttributeDescriptions(Vertex.getAttributeDescription(this@useStack))
            }

            val inputAssemblyState = VkPipelineInputAssemblyStateCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO)
                topology(VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST)
                primitiveRestartEnable(false)
            }

            val viewports = VkViewport.calloc(1, this)
            viewports[0].apply {
                x(0.0F)
                y(0.0F)
                width(swapchainExtent.width().toFloat())
                height(swapchainExtent.height().toFloat())
                minDepth(0.0F)
                maxDepth(1.0F)
            }

            val scissors = VkRect2D.calloc(1, this)
            scissors[0].apply {
                offset(VkOffset2D.calloc(this@useStack).set(0, 0))
                extent(VkExtent2D.calloc(this@useStack).set(swapchainExtent))
            }

            val viewportState = VkPipelineViewportStateCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO)
                viewportCount(1)
                pViewports(viewports)
                scissorCount(1)
                pScissors(scissors)
            }

            val rasterizerState = VkPipelineRasterizationStateCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO)
                depthClampEnable(false)
                rasterizerDiscardEnable(false)
                polygonMode(VK_POLYGON_MODE_FILL)
                lineWidth(1.0F)
                cullMode(VK_CULL_MODE_NONE)
                frontFace(VK_FRONT_FACE_COUNTER_CLOCKWISE)
                depthBiasEnable(false)
            }

            val multisamplingState = VkPipelineMultisampleStateCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO)
                sampleShadingEnable(false)
                rasterizationSamples(VK_SAMPLE_COUNT_1_BIT)
            }

            val depthStencilState = VkPipelineDepthStencilStateCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_PIPELINE_DEPTH_STENCIL_STATE_CREATE_INFO)
                depthTestEnable(depthTest)
                depthWriteEnable(depthWrite)
                depthCompareOp(VK_COMPARE_OP_LESS)
                depthBoundsTestEnable(false)
                stencilTestEnable(depthStencil)
            }

            val colorBlendAttachments = VkPipelineColorBlendAttachmentState.calloc(1, this)
            colorBlendAttachments[0].apply {
                colorWriteMask(
                    VK_COLOR_COMPONENT_R_BIT or VK_COLOR_COMPONENT_G_BIT or
                            VK_COLOR_COMPONENT_B_BIT or VK_COLOR_COMPONENT_A_BIT
                )
                blendEnable(false)
            }

            val colorBlendState = VkPipelineColorBlendStateCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO)
                logicOpEnable(false)
                attachmentCount(1)
                pAttachments(colorBlendAttachments)
            }

            val descriptorSetLayoutsList = mutableListOf<VkDescriptorSetLayout>()
            val createInfo = VkDescriptorSetLayoutCreateInfo.calloc(descriptorSetLayoutBindings.size, this@useStack)
            val descriptorSetLayouts = mallocLong(descriptorSetLayoutBindings.size)
            for (i in descriptorSetLayoutBindings.indices) {
                createInfo[i].apply {
                    sType(VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO)
                    pBindings(descriptorSetLayoutBindings[i].calloc(this@useStack))
                }
                val pDescriptorSetLayout = mallocLong(1)
                vkCreateDescriptorSetLayout(logicalDevice, createInfo[i], allocator, pDescriptorSetLayout).checkVKErrors()
                descriptorSetLayouts.put(i, !pDescriptorSetLayout)
                name(!pDescriptorSetLayout, "Descriptor set layout($i)", VK_OBJECT_TYPE_DESCRIPTOR_SET_LAYOUT)
                descriptorSetLayoutsList += !pDescriptorSetLayout
            }

            val pushConstantRanges = VkPushConstantRange.calloc(1, this)
            pushConstantRanges[0].apply {
                stageFlags(VK_SHADER_STAGE_VERTEX_BIT)
                offset(0)
                size(sizeOf<Matrix4f>())
            }

            val pipelineLayoutInfo = VkPipelineLayoutCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO)
                pSetLayouts(descriptorSetLayouts)
                pPushConstantRanges(pushConstantRanges)
            }
            val pPipelineLayout = mallocLong(1)
            vkCreatePipelineLayout(logicalDevice, pipelineLayoutInfo, allocator, pPipelineLayout).checkVKErrors()

            val pipelineInfo = VkGraphicsPipelineCreateInfo.calloc(1, this)
            pipelineInfo[0].apply {
                sType(VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO)
                stageCount(2)
                pStages(shaderStages)
                pVertexInputState(vertexInputState)
                pInputAssemblyState(inputAssemblyState)
                pViewportState(viewportState)
                pRasterizationState(rasterizerState)
                pMultisampleState(multisamplingState)
                pDepthStencilState(depthStencilState)
                pColorBlendState(colorBlendState)
                layout(!pPipelineLayout)
                renderPass(renderPass)
                subpass(0)
            }
            val pGraphicsPipeline = mallocLong(1)
            vkCreateGraphicsPipelines(logicalDevice, VK_NULL_HANDLE, pipelineInfo, allocator, pGraphicsPipeline).checkVKErrors()
            return@useStack GraphicsPipeline(!pGraphicsPipeline, !pPipelineLayout, descriptorSetLayoutsList)
        }

        name(result.handle, "Graphics Pipeline", VK_OBJECT_TYPE_PIPELINE)
        name(result.layout, "Pipeline Layout", VK_OBJECT_TYPE_PIPELINE_LAYOUT)
        vkDestroyShaderModule(logicalDevice, vertModule, allocator)
        vkDestroyShaderModule(logicalDevice, fragModule, allocator)
        return result
    }

    fun createShaderModule(logicalDevice: VkDevice, spirvCode: ByteArray): VkShaderModule {
        return useStack {
            val codeBuffer = malloc(spirvCode.size).apply {
                put(spirvCode)
                flip()
            }
            val shaderInfo = VkShaderModuleCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO)
                pCode(codeBuffer)
            }
            val pModule = mallocLong(1)
            vkCreateShaderModule(logicalDevice, shaderInfo, allocator, pModule).checkVKErrors()
            !pModule
        }
    }
}

class GraphicsPipeline(val handle: VkPipeline, val layout: VkPipelineLayout, val descriptorSetLayouts: List<VkDescriptorSetLayout>)
