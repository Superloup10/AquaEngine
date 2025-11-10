package fr.wolfdev.aquaengine.render

import fr.wolfdev.aquaengine.*
import fr.wolfdev.aquaengine.VulkanDebug.name
import fr.wolfdev.aquaengine.math.floatCountOf
import fr.wolfdev.aquaengine.render.buffer.IndexBuffer
import fr.wolfdev.aquaengine.render.buffer.UniformBuffer
import fr.wolfdev.aquaengine.render.buffer.VertexBuffer
import fr.wolfdev.aquaengine.render.command.CommandBufferManager
import fr.wolfdev.aquaengine.render.image.DepthImage
import fr.wolfdev.aquaengine.render.image.SwapchainImage
import fr.wolfdev.aquaengine.render.image.TextureImage
import fr.wolfdev.aquaengine.render.shader.UniformBufferObject
import fr.wolfdev.aquaengine.render.shader.Vertex
import org.joml.Math.clamp
import org.joml.Matrix4f
import org.joml.Vector2f
import org.joml.Vector3f
import org.lwjgl.PointerBuffer
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.glfw.GLFWVulkan.*
import org.lwjgl.system.Configuration.DEBUG
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil.NULL
import org.lwjgl.vulkan.*
import org.lwjgl.vulkan.EXTDebugUtils.VK_EXT_DEBUG_UTILS_EXTENSION_NAME
import org.lwjgl.vulkan.KHRSurface.*
import org.lwjgl.vulkan.KHRSwapchain.*
import org.lwjgl.vulkan.VK10.*
import java.nio.ByteBuffer
import java.nio.IntBuffer

object RenderingEngine {
    private const val ENGINE_NAME = "AquaEngine"
    private val ENGINE_VERSION = Version(0, 0, 0, 0, "indev")
    private const val RENDER_WIDTH = 800
    private const val RENDER_HEIGHT = 600

    private val ENABLE_VALIDATION_LAYER = DEBUG.get(true)
    private var windowPointer: Long = -1L
    private var framebufferResized = false
    private var cursorVisible = false
    private val validationLayers = if (ENABLE_VALIDATION_LAYER) {
        hashSetOf("VK_LAYER_KHRONOS_validation", "VK_LAYER_LUNARG_monitor")
    } else null
    private val deviceExtensions = hashSetOf(VK_KHR_SWAPCHAIN_EXTENSION_NAME)
    private val renderDocExtension = hashSetOf(EXTDebugMarker.VK_EXT_DEBUG_MARKER_EXTENSION_NAME)

    // Start of Vulkan objects
    private val allocator: VkAllocationCallbacks? = null
    private lateinit var vulkan: VkInstance
    private var surface: VkSurfaceKHR = VK_NULL_HANDLE
    private lateinit var physicalDevice: VkPhysicalDevice
    private lateinit var queueFamilies: QueueFamilies
    internal lateinit var logicalDevice: VkDevice
    private lateinit var graphicsQueue: VkQueue
    private lateinit var presentsQueue: VkQueue
    private var swapchain: VkSwapchainKHR = VK_NULL_HANDLE
    private var swapchainImageFormat: VkFormat = VK_FORMAT_UNDEFINED
    private lateinit var swapchainExtent: VkExtent2D
    private var swapchainImages: LongArray = LongArray(0)
    private val swapchainImagesGpu = mutableListOf<SwapchainImage>()
    private lateinit var depthImage: DepthImage
    private lateinit var textureImage: TextureImage
    private var renderPass: VkRenderPass = VK_NULL_HANDLE
    private lateinit var graphicsPipeline: GraphicsPipeline
    private lateinit var vertexBuffer: VertexBuffer
    private lateinit var indexBuffer: IndexBuffer
    private lateinit var uniformBuffer: UniformBuffer
    private var descriptorPool: VkDescriptorPool = VK_NULL_HANDLE
    private var descriptorSet: VkDescriptorSet = VK_NULL_HANDLE
    private val swapchainFramebuffers = mutableListOf<VkFramebuffer>()
    private var commandPool: VkCommandPool = VK_NULL_HANDLE
    private lateinit var commandBuffers: MutableList<VkCommandBuffer>

    // Begin synchronization
    private const val MAX_FRAMES_IN_FLIGHT = 2
    private lateinit var imageAvailableSemaphores: LongArray
    private lateinit var renderFinishedSemaphores: LongArray
    private lateinit var inFlightFences: LongArray
    private var currentFrame: Int = 0
    // End synchronization
    // End of Vulkan objects

    private fun graphicsPipelineBuilder() = GraphicsPipelineBuilder(1, renderPass)
        .vertexShaderModule("/shaders/triangle.vert.spv")
        .fragmentShaderModule("/shaders/triangle.frag.spv")
        .depthTest(true).depthWrite(true).depthStencil(false)
        .descriptorSetLayoutBindings(DescriptorSetLayoutBindings().uniformBuffer().combinedImageSampler())

    fun run(gameInfo: GameInformation, renderDocUsed: Boolean) {
        VulkanDebug.enabled = renderDocUsed
        initWindow(gameInfo)
        initVulkan(gameInfo, renderDocUsed)
        if (ENABLE_VALIDATION_LAYER) {
            VulkanDebug.init(vulkan, allocator)
        }
        mainLoop()
        cleanup()
    }

    private fun initWindow(gameInfo: GameInformation) {
        if (!glfwInit()) error("Failed to initialize GLFW")

        if (!glfwVulkanSupported()) throw VulkanException("Vulkan is not supported")

        glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API)
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE)

        windowPointer = glfwCreateWindow(RENDER_WIDTH, RENDER_HEIGHT, gameInfo.name, NULL, NULL)
        if (windowPointer == NULL) throw VulkanException("Failed to create the GLFW window")
        glfwSetFramebufferSizeCallback(windowPointer) { _, _, _ ->
            framebufferResized = true
        }
    }

    private fun initVulkan(gameInfo: GameInformation, renderDocUsed: Boolean) {
        createInstance(gameInfo)
        createSurface()
        pickPhysicalDevice()
        createLogicalDevice(renderDocUsed)
        createSwapchain()
        createImageViews()
        val commandBufferManager = CommandBufferManager(logicalDevice, graphicsQueue, queueFamilies.graphics)
        createDepthResources()
        createTextureImage(commandBufferManager)
        createRenderPass()
        createGraphicsPipeline(graphicsPipelineBuilder())
        createVertexAndIndexBuffers(commandBufferManager)
        createUniformBuffer()
        createDescriptorPool()
        createDescriptorSets()
        createFramebuffers()
        createCommandPoolAndBuffers()
        createSyncObjects()
    }

    private fun createInstance(gameInfo: GameInformation) {
        if (ENABLE_VALIDATION_LAYER && !checkValidationLayerSupport()) {
            throw VulkanException("Validation requested but not yet supported.")
        }
        useStack {
            val appInfo = VkApplicationInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_APPLICATION_INFO)
                apiVersion(VK_API_VERSION_1_0)
                pEngineName(UTF8(ENGINE_NAME))
                engineVersion(VK_MAKE_API_VERSION(ENGINE_VERSION.variant, ENGINE_VERSION.major, ENGINE_VERSION.minor, ENGINE_VERSION.patch))
                pApplicationName(UTF8(gameInfo.name))
                applicationVersion(VK_MAKE_API_VERSION(gameInfo.version.variant, gameInfo.version.major, gameInfo.version.minor, gameInfo.version.patch))
            }

            val createInfo = VkInstanceCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO)
                pApplicationInfo(appInfo)
                ppEnabledExtensionNames(getRequiredExtensions(this@useStack))
                if (ENABLE_VALIDATION_LAYER) {
                    ppEnabledLayerNames(validationLayers.asPointerBuffer(this@useStack))
                    val debugCreateInfo = VkDebugUtilsMessengerCreateInfoEXT.calloc(this@useStack)
                    VulkanDebug.populateDebugMessengerCreateInfo(debugCreateInfo)
                    pNext(!debugCreateInfo)
                }
            }

            val pInstance = mallocPointer(1)
            vkCreateInstance(createInfo, null, pInstance).checkVKErrors()

            vulkan = VkInstance(!pInstance, createInfo)
            println("✅ Vulkan instance created successfully")
        }
    }

    private fun createSurface() {
        useStack {
            val pSurface = mallocLong(1)
            glfwCreateWindowSurface(vulkan, windowPointer, allocator, pSurface).checkVKErrors()
            surface = !pSurface
            println("✅ Surface created")
        }
    }

    private fun pickPhysicalDevice() {
        useStack {
            val deviceCount = mallocInt(1)
            vkEnumeratePhysicalDevices(vulkan, deviceCount, null).checkVKErrors()
            if (!deviceCount == 0) {
                throw VulkanException("Failed to find GPUs with Vulkan support!")
            }
            val devices = mallocPointer(!deviceCount)
            vkEnumeratePhysicalDevices(vulkan, deviceCount, devices).checkVKErrors()

            physicalDevice = VkPhysicalDevice(!devices, vulkan)
            queueFamilies = findQueueFamilies(physicalDevice)
            println("✅ Physical device selected")
        }
    }

    private fun createLogicalDevice(renderDocUsed: Boolean) {
        useStack {
            val queuePriority = floats(1.0F)

            val createQueueInfoBuffer = VkDeviceQueueCreateInfo.calloc(queueFamilies.asIterable().count(), this)
            for ((index, family) in queueFamilies.withIndex()) {
                createQueueInfoBuffer[index].apply {
                    sType(VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO)
                    queueFamilyIndex(family)
                    pQueuePriorities(queuePriority)
                }
            }

            val createInfo = VkDeviceCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO)
                pQueueCreateInfos(createQueueInfoBuffer)
                val extensions = deviceExtensions + if (renderDocUsed) renderDocExtension else emptyList()
                ppEnabledExtensionNames(extensions.asPointerBuffer(this@useStack))
                if (ENABLE_VALIDATION_LAYER) {
                    ppEnabledLayerNames(validationLayers.asPointerBuffer(this@useStack))
                }
            }

            val pDevice = mallocPointer(1)
            vkCreateDevice(physicalDevice, createInfo, allocator, pDevice).checkVKErrors()
            logicalDevice = VkDevice(!pDevice, physicalDevice, createInfo)
            name(!logicalDevice, "Logical Device", VK_OBJECT_TYPE_DEVICE)

            val pQueue = mallocPointer(1)
            vkGetDeviceQueue(logicalDevice, queueFamilies.graphics, 0, pQueue)
            graphicsQueue = VkQueue(!pQueue, logicalDevice)
            name(!graphicsQueue, "Graphics Queue", VK_OBJECT_TYPE_QUEUE)
            vkGetDeviceQueue(logicalDevice, queueFamilies.presents, 0, pQueue)
            presentsQueue = VkQueue(!pQueue, logicalDevice)
            name(!presentsQueue, "Presents Queue", VK_OBJECT_TYPE_QUEUE)
            println("✅ Logical device + queues created (graphics=${queueFamilies.graphics}, presents=${queueFamilies.presents})")
        }
    }

    private fun createSwapchain() {
        useStack {
            val swapchainSupportDetails = querySwapchainSupport(physicalDevice, this)
            val surfaceFormat = chooseSwapSurfaceFormat(swapchainSupportDetails.formats)
            swapchainImageFormat = surfaceFormat.format()
            val presentMode = chooseSwapPresentMode(swapchainSupportDetails.presentModes)
            val extent = chooseSwapExtent(swapchainSupportDetails.capabilities, this)

            var imageCount = swapchainSupportDetails.capabilities.minImageCount()
            val maxImageCount = swapchainSupportDetails.capabilities.maxImageCount()
            if (maxImageCount in 1 ..< imageCount) {
                imageCount = maxImageCount
            }

            val swapchainInfo = VkSwapchainCreateInfoKHR.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR)
                surface(surface)

                // Image settings
                minImageCount(imageCount)
                imageFormat(swapchainImageFormat)
                imageColorSpace(surfaceFormat.colorSpace())
                imageExtent(extent)
                imageArrayLayers(1)
                imageUsage(VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT)
                if (queueFamilies.graphics != queueFamilies.presents) {
                    imageSharingMode(VK_SHARING_MODE_CONCURRENT)
                    pQueueFamilyIndices(ints(queueFamilies.graphics, queueFamilies.presents))
                    queueFamilyIndexCount(2)
                } else {
                    imageSharingMode(VK_SHARING_MODE_EXCLUSIVE)
                }
                preTransform(swapchainSupportDetails.capabilities.currentTransform())
                compositeAlpha(VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR)
                presentMode(presentMode)
                clipped(true)
                oldSwapchain(VK_NULL_HANDLE)
            }

            val pSwapchain = mallocLong(1)
            vkCreateSwapchainKHR(logicalDevice, swapchainInfo, allocator, pSwapchain).checkVKErrors()
            swapchain = !pSwapchain
            name(swapchain, "Swap Chain", VK_OBJECT_TYPE_SWAPCHAIN_KHR)
            println("✅ Swapchain created")

            val pImageCount = mallocInt(1)
            vkGetSwapchainImagesKHR(logicalDevice, swapchain, pImageCount, null).checkVKErrors()
            val pImages = mallocLong(!pImageCount)
            vkGetSwapchainImagesKHR(logicalDevice, swapchain, pImageCount, pImages).checkVKErrors()
            swapchainImages = LongArray(!pImageCount) { pImages[it] }
            swapchainImages.forEachIndexed { index, image -> name(image, "Swapchain Image n°$index", VK_OBJECT_TYPE_IMAGE) }
            swapchainExtent = VkExtent2D.create().set(extent)
        }
    }

    private fun createImageViews() {
        for (image in swapchainImages) {
            val wrapper = SwapchainImage(logicalDevice, image, swapchainImageFormat)
            wrapper.createView()
            swapchainImagesGpu += wrapper
        }
    }

    private fun createDepthResources() {
        depthImage = DepthImage(logicalDevice, physicalDevice)
        depthImage.create(swapchainExtent.width(), swapchainExtent.height())
    }

    private fun createTextureImage(commandBufferManager: CommandBufferManager) {
        textureImage = TextureImage(logicalDevice, commandBufferManager)
        textureImage.createFromFile("/textures/texture.jpg")
    }

    private fun createRenderPass() {
        useStack {
            val attachments = VkAttachmentDescription.calloc(2, this)
            attachments[0].apply { // Color
                format(swapchainImageFormat)
                samples(VK_SAMPLE_COUNT_1_BIT)
                loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                stencilLoadOp(VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                stencilStoreOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                initialLayout(VK_IMAGE_LAYOUT_UNDEFINED)
                finalLayout(VK_IMAGE_LAYOUT_PRESENT_SRC_KHR)
            }

            attachments[1].apply { // Depth
                format(depthImage.format)
                samples(VK_SAMPLE_COUNT_1_BIT)
                loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                storeOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                stencilLoadOp(VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                stencilStoreOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                initialLayout(VK_IMAGE_LAYOUT_UNDEFINED)
                finalLayout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
            }

            val colorAttachmentRefs = VkAttachmentReference.calloc(1, this)
            colorAttachmentRefs[0].apply {
                attachment(0)
                layout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
            }

            val depthAttachmentRef = VkAttachmentReference.calloc(this).apply {
                attachment(1)
                layout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
            }

            val subpasses = VkSubpassDescription.calloc(1, this)
            subpasses[0].apply {
                pipelineBindPoint(VK_PIPELINE_BIND_POINT_GRAPHICS)
                colorAttachmentCount(1)
                pColorAttachments(colorAttachmentRefs)
                pDepthStencilAttachment(depthAttachmentRef)
            }

            val dependencies = VkSubpassDependency.calloc(1, this)
            dependencies[0].apply {
                srcSubpass(VK_SUBPASS_EXTERNAL)
                dstSubpass(0)
                srcStageMask(
                    VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
                            or VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT
                            or VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT
                )
                srcAccessMask(0)
                dstStageMask(
                    VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
                            or VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT
                            or VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT
                )
                dstAccessMask(
                    VK_ACCESS_COLOR_ATTACHMENT_READ_BIT
                            or VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT
                            or VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_READ_BIT
                            or VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT
                )
            }

            val renderPassInfo = VkRenderPassCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO)
                pAttachments(attachments)
                pSubpasses(subpasses)
                pDependencies(dependencies)
            }

            val pRenderPass = mallocLong(1)
            vkCreateRenderPass(logicalDevice, renderPassInfo, allocator, pRenderPass).checkVKErrors()
            renderPass = !pRenderPass
            name(renderPass, "RenderPass", VK_OBJECT_TYPE_RENDER_PASS)
        }
    }

    private fun createGraphicsPipeline(builder: GraphicsPipelineBuilder) {
        graphicsPipeline = useStack { builder.build(logicalDevice, swapchainExtent) }
    }

    @OptIn(ExperimentalUnsignedTypes::class)
    private fun createVertexAndIndexBuffers(commandBufferManager: CommandBufferManager) {
        useStack {
            val vertices = listOf(
                Vertex(Vector2f(0.0f, -0.5f), Vector3f(1f, 0f, 0f), Vector2f(0.5f, 1f)),
                Vertex(Vector2f(0.5f, 0.5f), Vector3f(0f, 1f, 0f), Vector2f(1f, 0f)),
                Vertex(Vector2f(-0.5f, 0.5f), Vector3f(0f, 0f, 1f), Vector2f(0f, 0f))
            )
            val indices = ushortArrayOf(0u, 1u, 2u)
            vertexBuffer = VertexBuffer(logicalDevice, commandBufferManager)
            vertexBuffer.create(vertices)
            indexBuffer = IndexBuffer(logicalDevice, commandBufferManager)
            indexBuffer.create(indices)
        }
    }

    private fun createUniformBuffer() {
        useStack {
            uniformBuffer = UniformBuffer(logicalDevice)
            uniformBuffer.create(UniformBufferObject.SIZE)
        }
    }

    private fun createDescriptorPool() {
        useStack {
            val poolSizes = VkDescriptorPoolSize.calloc(2, this)
            poolSizes[0].apply { // UBO
                type(VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER)
                descriptorCount(1)
            }
            poolSizes[1].apply { // Sampler
                type(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                descriptorCount(1)
            }

            val poolInfo = VkDescriptorPoolCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO)
                pPoolSizes(poolSizes)
                maxSets(1)
            }

            val pPool = mallocLong(1)
            vkCreateDescriptorPool(logicalDevice, poolInfo, allocator, pPool).checkVKErrors()
            descriptorPool = !pPool
            name(descriptorPool, "Descriptor Pool", VK_OBJECT_TYPE_DESCRIPTOR_POOL)
        }
    }

    private fun createDescriptorSets() {
        useStack {
            val allocInfo = VkDescriptorSetAllocateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO)
                descriptorPool(descriptorPool)
                pSetLayouts(longs(graphicsPipeline.descriptorSetLayouts[0]))
            }

            val pDescriptorSets = mallocLong(1)
            vkAllocateDescriptorSets(logicalDevice, allocInfo, pDescriptorSets).checkVKErrors()
            descriptorSet = !pDescriptorSets
            name(descriptorSet, "Descriptor Set", VK_OBJECT_TYPE_DESCRIPTOR_SET)

            val bufferInfo = VkDescriptorBufferInfo.calloc(1, this)
            bufferInfo[0].apply {
                buffer(uniformBuffer.buffer)
                offset(0)
                range(UniformBufferObject.SIZE)
            }

            val imageInfo = VkDescriptorImageInfo.calloc(1, this)
            imageInfo[0].apply {
                imageLayout(VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
                imageView(textureImage.view)
                sampler(textureImage.sampler)
            }

            val descriptorWrites = VkWriteDescriptorSet.calloc(2, this)
            descriptorWrites[0].apply { //UBO
                sType(VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                dstSet(descriptorSet)
                dstBinding(0)
                dstArrayElement(0)
                descriptorType(VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER)
                descriptorCount(1)
                pBufferInfo(bufferInfo)
            }

            descriptorWrites[1].apply { //Sampler
                sType(VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                dstSet(descriptorSet)
                dstBinding(1)
                dstArrayElement(0)
                descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                descriptorCount(1)
                pImageInfo(imageInfo)
            }

            vkUpdateDescriptorSets(logicalDevice, descriptorWrites, null)
        }
    }

    private fun createFramebuffers() {
        useStack {
            for (i in swapchainImagesGpu.indices) {
                val attachments = mallocLong(2).apply {
                    put(0, swapchainImagesGpu[i].view)
                    put(1, depthImage.view)
                }
                val framebufferInfo = VkFramebufferCreateInfo.calloc(this).apply {
                    sType(VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO)
                    renderPass(renderPass)
                    pAttachments(attachments)
                    width(swapchainExtent.width())
                    height(swapchainExtent.height())
                    layers(1)
                }
                val pFramebuffer = mallocLong(1)
                vkCreateFramebuffer(logicalDevice, framebufferInfo, allocator, pFramebuffer).checkVKErrors()
                swapchainFramebuffers += !pFramebuffer
            }
        }
    }

    private fun createCommandPoolAndBuffers() {
        useStack {
            val poolInfo = VkCommandPoolCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO)
                queueFamilyIndex(queueFamilies.graphics)
                flags(VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT)
            }

            val pPool = mallocLong(1)
            vkCreateCommandPool(logicalDevice, poolInfo, allocator, pPool).checkVKErrors()
            commandPool = !pPool
            name(commandPool, "Command Pool", VK_OBJECT_TYPE_COMMAND_POOL)

            commandBuffers = ArrayList(swapchainFramebuffers.size)
            val allocInfo = VkCommandBufferAllocateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO)
                commandPool(commandPool)
                level(VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                commandBufferCount(swapchainFramebuffers.size)
            }
            val pCmds = mallocPointer(swapchainFramebuffers.size)
            vkAllocateCommandBuffers(logicalDevice, allocInfo, pCmds).checkVKErrors()
            swapchainFramebuffers.indices.forEach { commandBuffers += VkCommandBuffer(pCmds[it], logicalDevice) }

            for (i in swapchainFramebuffers.indices) {
                val cmd = commandBuffers[i]
                val beginInfo = VkCommandBufferBeginInfo.calloc(this).apply {
                    sType(VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
                }
                vkBeginCommandBuffer(cmd, beginInfo).checkVKErrors()

                val clearValues = VkClearValue.calloc(2, this)
                clearValues[0].color().float32(floats(0.0F, 0.0F, 0.0F, 1.0F))
                clearValues[1].depthStencil().set(1.0F, 0)

                val renderPassInfo = VkRenderPassBeginInfo.calloc(this).apply {
                    sType(VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO)
                    renderPass(renderPass)
                    framebuffer(swapchainFramebuffers[i])
                    renderArea().apply {
                        offset { it.set(0, 0) }
                        extent { it.set(swapchainExtent) }
                    }
                    pClearValues(clearValues)
                }
                vkCmdBeginRenderPass(cmd, renderPassInfo, VK_SUBPASS_CONTENTS_INLINE)
                vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, graphicsPipeline.handle)

                val modelMatrix = Matrix4f()

                val pcBuffer = mallocFloat(floatCountOf<Matrix4f>())
                modelMatrix.get(pcBuffer)

                vkCmdPushConstants(cmd, graphicsPipeline.layout, VK_SHADER_STAGE_VERTEX_BIT, 0, pcBuffer)
                vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, graphicsPipeline.layout, 0, longs(descriptorSet), null)
                vkCmdBindVertexBuffers(cmd, 0, longs(vertexBuffer.buffer), longs(0))
                vkCmdBindIndexBuffer(cmd, indexBuffer.buffer, 0, indexBuffer.indexType)

                vkCmdDrawIndexed(cmd, indexBuffer.indexCount, 1, 0, 0, 0)
                vkCmdEndRenderPass(cmd)

                vkEndCommandBuffer(cmd).checkVKErrors()
            }
        }
    }

    private fun createSyncObjects() {
        imageAvailableSemaphores = LongArray(MAX_FRAMES_IN_FLIGHT)
        renderFinishedSemaphores = LongArray(MAX_FRAMES_IN_FLIGHT)
        inFlightFences = LongArray(MAX_FRAMES_IN_FLIGHT)

        useStack {
            val semaphoreInfo = VkSemaphoreCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO)
            }

            val fenceInfo = VkFenceCreateInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_FENCE_CREATE_INFO)
                flags(VK_FENCE_CREATE_SIGNALED_BIT)
            }

            val pSemaphore = mallocLong(1)
            val pFence = mallocLong(1)
            for (i in 0 until MAX_FRAMES_IN_FLIGHT) {
                vkCreateSemaphore(logicalDevice, semaphoreInfo, allocator, pSemaphore).checkVKErrors()
                imageAvailableSemaphores[i] = !pSemaphore
                vkCreateSemaphore(logicalDevice, semaphoreInfo, allocator, pSemaphore).checkVKErrors()
                renderFinishedSemaphores[i] = !pSemaphore
                vkCreateFence(logicalDevice, fenceInfo, allocator, pFence).checkVKErrors()
                inFlightFences[i] = !pFence
            }
        }
    }

    private fun drawFrame() {
        useStack {
            val fence = inFlightFences[currentFrame]
            val timeout = Long.MAX_VALUE
            vkWaitForFences(logicalDevice, longs(fence), true, timeout)
            vkResetFences(logicalDevice, longs(fence))

            val pImageIndex = mallocInt(1)
            val waitSemaphore = imageAvailableSemaphores[currentFrame]
            val result = vkAcquireNextImageKHR(logicalDevice, swapchain, timeout, waitSemaphore, VK_NULL_HANDLE, pImageIndex)
            if (result == VK_ERROR_OUT_OF_DATE_KHR) {
                recreateSwapchain()
            } else {
                result.checkVKErrors()
            }
            val imageIndex = !pImageIndex

            updateUniformBuffer()

            val waitSemaphores = longs(waitSemaphore)
            val signalSemaphores = longs(renderFinishedSemaphores[currentFrame])
            val waitStages = ints(VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT)

            val submitInfo = VkSubmitInfo.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_SUBMIT_INFO)
                waitSemaphoreCount(1)
                pWaitSemaphores(waitSemaphores)
                pWaitDstStageMask(waitStages)
                pCommandBuffers(pointers(commandBuffers[imageIndex]))
                pSignalSemaphores(signalSemaphores)
            }

            vkQueueSubmit(graphicsQueue, submitInfo, fence).checkVKErrors()

            val presentInfo = VkPresentInfoKHR.calloc(this).apply {
                sType(VK_STRUCTURE_TYPE_PRESENT_INFO_KHR)
                pWaitSemaphores(waitSemaphores)
                swapchainCount(1)
                pSwapchains(longs(swapchain))
                pImageIndices(ints(imageIndex))
            }
            val presentResult = vkQueuePresentKHR(presentsQueue, presentInfo)
            if (presentResult == VK_ERROR_OUT_OF_DATE_KHR || framebufferResized) {
                framebufferResized = false
                recreateSwapchain()
            } else {
                presentResult.checkVKErrors()
            }

            currentFrame = (currentFrame + 1) % MAX_FRAMES_IN_FLIGHT
        }
    }

    private fun updateUniformBuffer() {
        val ubo = UniformBufferObject(
            view = Matrix4f().lookAt(
                Vector3f(0f, 0f, 2f),
                Vector3f(0f, 0f, 0f),
                Vector3f(0f, 1f, 0f)
            ),
            projection = Matrix4f().perspective(
                Math.toRadians(45.0).toFloat(),
                swapchainExtent.width().toFloat() / swapchainExtent.height().toFloat(),
                0.1F,
                10F
            ).also { it.m11(it.m11() * -1) } // Y-inversion for Vulkan
        )
        uniformBuffer.upload(ubo)
    }

    private fun recreateSwapchain() {
        vkDeviceWaitIdle(logicalDevice)

        cleanupSwapchain()

        createSwapchain()
        createImageViews()
        createDepthResources()
        createRenderPass()
        createGraphicsPipeline(graphicsPipelineBuilder())
        createDescriptorPool()
        createDescriptorSets()
        createFramebuffers()
        createCommandPoolAndBuffers()
    }

    private fun cleanupSwapchain() {
        swapchainFramebuffers.forEach { vkDestroyFramebuffer(logicalDevice, it, allocator) }
        swapchainFramebuffers.clear()

        vkDestroyPipeline(logicalDevice, graphicsPipeline.handle, allocator)
        vkDestroyPipelineLayout(logicalDevice, graphicsPipeline.layout, allocator)
        vkFreeDescriptorSets(logicalDevice, descriptorPool, descriptorSet)
        vkDestroyDescriptorPool(logicalDevice, descriptorPool, allocator)
        graphicsPipeline.descriptorSetLayouts.forEach { vkDestroyDescriptorSetLayout(logicalDevice, it, allocator) }
        vkDestroyRenderPass(logicalDevice, renderPass, allocator)

        textureImage.destroy()
        depthImage.destroy()

        swapchainImagesGpu.forEach { it.destroy() }
        swapchainImagesGpu.clear()

        vkDestroySwapchainKHR(logicalDevice, swapchain, allocator)
    }

    private fun Collection<Int>.asIntBuffer(stack: MemoryStack): IntBuffer {
        val buffer = stack.mallocInt(this.size)
        this.forEach(buffer::put)
        return buffer.rewind()
    }

    private fun Collection<String>?.asPointerBuffer(stack: MemoryStack): PointerBuffer {
        val buffer = stack.mallocPointer(this!!.size)
        this.map(stack::UTF8).forEach(buffer::put)
        return buffer.rewind()
    }

    private fun checkExtensions(device: VkPhysicalDevice): Boolean {
        return useStack {
            val pCount = ints(0)
            vkEnumerateDeviceExtensionProperties(device, null as ByteBuffer?, pCount, null)
            val properties = VkExtensionProperties.calloc(!pCount, this)
            vkEnumerateDeviceExtensionProperties(device, null as ByteBuffer?, pCount, properties)
            val availableExtensions = properties.map(VkExtensionProperties::extensionNameString)
            deviceExtensions.all { it in availableExtensions }
        }
    }

    private fun getRequiredExtensions(stack: MemoryStack): PointerBuffer {
        val glfwExtensions = glfwGetRequiredInstanceExtensions()!!
        if (ENABLE_VALIDATION_LAYER) {
            stack.mallocPointer(glfwExtensions.capacity() + 1).apply {
                put(glfwExtensions)
                put(stack.UTF8(VK_EXT_DEBUG_UTILS_EXTENSION_NAME))
                return rewind()
            }
        }
        return glfwExtensions
    }

    private fun checkValidationLayerSupport(): Boolean {
        return useStack {
            val layerCount = ints(0)
            vkEnumerateInstanceLayerProperties(layerCount, null)

            val availableLayers = VkLayerProperties.calloc(!layerCount, this)
            vkEnumerateInstanceLayerProperties(layerCount, availableLayers)
            val availableLayerNames = availableLayers.map(VkLayerProperties::layerNameString).toSet()

            availableLayerNames.containsAll(validationLayers!!)
        }
    }

    private fun findQueueFamilies(device: VkPhysicalDevice): QueueFamilies {
        return useStack {
            val families = QueueFamilies()
            val count = mallocInt(1)
            vkGetPhysicalDeviceQueueFamilyProperties(device, count, null)
            val properties = VkQueueFamilyProperties.calloc(!count, this)
            vkGetPhysicalDeviceQueueFamilyProperties(device, count, properties)

            for ((index, prop) in properties.withIndex()) {
                if (prop.queueCount() > 0 && prop.queueFlags() and VK_QUEUE_GRAPHICS_BIT != 0) {
                    families.graphics = index
                }
                val support = mallocInt(1)
                vkGetPhysicalDeviceSurfaceSupportKHR(device, index, surface, support).checkVKErrors()
                if (prop.queueCount() > 0 && !support == VK_TRUE) {
                    families.presents = index
                }
                if (families.isComplete) {
                    break
                }
            }
            families
        }
    }

    private fun chooseSwapSurfaceFormat(availableFormats: VkSurfaceFormatKHR.Buffer): VkSurfaceFormatKHR {
        return availableFormats.firstOrNull {
            it.format() == VK_FORMAT_B8G8R8A8_SRGB && it.colorSpace() == VK_COLOR_SPACE_SRGB_NONLINEAR_KHR
        } ?: availableFormats.first()
    }

    private fun chooseSwapPresentMode(availablePresentMode: VkSurfacePresentModeKHR): Int {
        return (0 until availablePresentMode.capacity()).firstOrNull {
            it == VK_PRESENT_MODE_MAILBOX_KHR
        } ?: VK_PRESENT_MODE_FIFO_KHR
    }

    private fun chooseSwapExtent(capabilities: VkSurfaceCapabilitiesKHR, stack: MemoryStack): VkExtent2D {
        if (capabilities.currentExtent().width().toLong() != UInt.MAX_VALUE.toLong()) {
            return capabilities.currentExtent()
        }

        val actualExtent = VkExtent2D.calloc(stack).apply {
            set(RENDER_WIDTH, RENDER_HEIGHT)
            val minExtent2D = capabilities.minImageExtent()
            val maxExtent2D = capabilities.maxImageExtent()
            width(clamp(minExtent2D.width(), maxExtent2D.width(), width()))
            height(clamp(minExtent2D.height(), maxExtent2D.height(), height()))
        }
        return actualExtent
    }

    private fun querySwapchainSupport(device: VkPhysicalDevice, stack: MemoryStack): SwapchainSupportDetails {
        val details = SwapchainSupportDetails()
        details.capabilities = VkSurfaceCapabilitiesKHR.calloc(stack)
        vkGetPhysicalDeviceSurfaceCapabilitiesKHR(device, surface, details.capabilities).checkVKErrors()

        val pFormatCount = stack.mallocInt(1)
        vkGetPhysicalDeviceSurfaceFormatsKHR(device, surface, pFormatCount, null)
        details.formats = VkSurfaceFormatKHR.calloc(!pFormatCount, stack)
        vkGetPhysicalDeviceSurfaceFormatsKHR(device, surface, pFormatCount, details.formats).checkVKErrors()

        val pPresentCount = stack.mallocInt(1)
        vkGetPhysicalDeviceSurfacePresentModesKHR(device, surface, pPresentCount, null).checkVKErrors()
        details.presentModes = stack.mallocInt(!pPresentCount)
        vkGetPhysicalDeviceSurfacePresentModesKHR(device, surface, pPresentCount, details.presentModes).checkVKErrors()

        return details
    }

    private fun mainLoop() {
        while (!glfwWindowShouldClose(windowPointer)) {
            glfwPollEvents()
            drawFrame()
        }
        vkDeviceWaitIdle(logicalDevice)
    }

    private fun cleanup() {
        imageAvailableSemaphores.forEach { vkDestroySemaphore(logicalDevice, it, allocator) }
        renderFinishedSemaphores.forEach { vkDestroySemaphore(logicalDevice, it, allocator) }
        inFlightFences.forEach { vkDestroyFence(logicalDevice, it, allocator) }

        commandBuffers.forEach { vkFreeCommandBuffers(logicalDevice, commandPool, it) }
        commandBuffers.clear()
        vkDestroyCommandPool(logicalDevice, commandPool, allocator)

        cleanupSwapchain()
        uniformBuffer.destroy()
        indexBuffer.destroy()
        vertexBuffer.destroy()
        vkDestroyDevice(logicalDevice, allocator)
        vkDestroySurfaceKHR(vulkan, surface, allocator)
        if (ENABLE_VALIDATION_LAYER) {
            VulkanDebug.cleanUp(vulkan, allocator)
        }
        vkDestroyInstance(vulkan, allocator)
        glfwDestroyWindow(windowPointer)
        glfwTerminate()
    }
}
