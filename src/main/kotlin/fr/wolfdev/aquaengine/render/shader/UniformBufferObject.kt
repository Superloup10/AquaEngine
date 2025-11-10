package fr.wolfdev.aquaengine.render.shader

import fr.wolfdev.aquaengine.math.sizeOf
import org.joml.Matrix4f

/**
 * Represents the data layout of the uniform buffer sent to shaders.
 *
 * This structure matches the layout of the UBO defined in GLSL:
 * ```
 * layout(set = 0, binding = 0) uniform UBO {
 *     mat4 view;
 *     mat4 projection;
 * };
 * ```
 */
data class UniformBufferObject(
    val view: Matrix4f = Matrix4f(),
    val projection: Matrix4f = Matrix4f()
) : ShaderElement {
    companion object {
        internal val SIZE = 2L * sizeOf<Matrix4f>()
    }
}
