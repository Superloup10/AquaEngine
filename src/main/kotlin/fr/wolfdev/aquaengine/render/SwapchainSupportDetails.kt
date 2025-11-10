package fr.wolfdev.aquaengine.render

import fr.wolfdev.aquaengine.VkSurfacePresentModeKHR
import org.lwjgl.vulkan.VkSurfaceCapabilitiesKHR
import org.lwjgl.vulkan.VkSurfaceFormatKHR

class SwapchainSupportDetails {
    lateinit var capabilities: VkSurfaceCapabilitiesKHR
    lateinit var formats: VkSurfaceFormatKHR.Buffer
    lateinit var presentModes: VkSurfacePresentModeKHR
}
