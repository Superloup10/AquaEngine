package fr.wolfdev.aquaengine.math

import fr.wolfdev.aquaengine.render.shader.ShaderElement
import org.joml.*
import java.nio.Buffer
import java.nio.FloatBuffer
import kotlin.reflect.KProperty1
import kotlin.reflect.full.declaredMemberProperties
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.jvm.javaField

/**
 * Provides the GPU-side size (in bytes) of common scalar and mathematical types.
 *
 * This configuration object maps Kotlin and JOML types (e.g. [Float], [Vector3f], [Matrix4f])
 * to their corresponding GPU memory sizes, as typically used when defining vertex attributes,
 * uniform buffers, or push constants.
 *
 * The values represent the number of bytes **as expected by the GPU**, not the JVM memory footprint.
 * For instance, a [Matrix4f] occupies 64 bytes (16 floats × 4 bytes), and a [Vector3f] occupies 12 bytes.
 *
 * Example usage:
 * ```
 * val floatSize = SizeOfConfig.sizes[Float::class]       // 4
 * val mat4Size  = SizeOfConfig.sizes[Matrix4f::class]    // 64
 * ```
 *
 * This object is primarily used by utility functions such as [sizeOf] and [KProperty1.offset]
 * to automatically compute memory layouts for GPU-bound data structures (e.g., vertex buffers).
 *
 * @see sizeOf For retrieving the size of a specific type.
 * @see KProperty1.offset For computing property offsets using these sizes.
 */
object SizeOfConfig {
    val sizes = mapOf(
        Boolean::class to 1,
        Byte::class to Byte.SIZE_BYTES,
        Short::class to Short.SIZE_BYTES,
        UShort::class to UShort.SIZE_BYTES,
        Float::class to Float.SIZE_BYTES,
        Int::class to Int.SIZE_BYTES,
        UInt::class to UInt.SIZE_BYTES,
        Char::class to Char.SIZE_BYTES,
        Long::class to Long.SIZE_BYTES,
        Double::class to Double.SIZE_BYTES,

        Matrix4f::class to 16 * Float.SIZE_BYTES,
        Matrix3f::class to 9 * Float.SIZE_BYTES,
        Vector4f::class to 4 * Float.SIZE_BYTES,
        Vector3f::class to 3 * Float.SIZE_BYTES,
        Vector2f::class to 2 * Float.SIZE_BYTES
    )
}

/**
 * Returns the size in bytes of a given type as it would be represented in GPU memory.
 *
 * This function provides the size of primitive and mathematical types used in shader communication
 * (e.g. `Float`, `Vector3f`, `Matrix4f`, etc.).
 * It does **not** reflect the actual JVM memory footprint, but rather the layout expected by
 * the graphics API (Vulkan, OpenGL, etc.).
 *
 * Example:
 * ```
 * val sizeFloat = sizeOf<Float>()      // → 4 bytes
 * val sizeVec3  = sizeOf<Vector3f>()   // → 12 bytes
 * val sizeMat4  = sizeOf<Matrix4f>()   // → 64 bytes
 * ```
 *
 * @param T The type whose GPU size is to be determined.
 * @return The size of the type in bytes, as used in GPU buffers.
 *
 * @throws UnsupportedOperationException If the type is not recognized in [SizeOfConfig.sizes].
 *
 * @see SizeOfConfig For the list of supported types and their corresponding sizes.
 * @see KProperty1.offset For calculating byte offsets based on these sizes.
 */
inline fun <reified T> sizeOf() = SizeOfConfig.sizes[T::class] ?: throw UnsupportedOperationException("Size of type ${T::class} is unknown.")

/**
 * Returns the number of floats required to represent a GPU type [T].
 *
 * Example:
 * ```
 * floatCountOf<Float>()      // 1
 * floatCountOf<Vector3f>()   // 3
 * floatCountOf<Matrix4f>()   // 16
 * ```
 */
inline fun <reified T> floatCountOf() = sizeOf<T>() / Float.SIZE_BYTES

/**
 * Computes the byte offset of a specific property within a class used for GPU vertex structures.
 *
 * This function determines the offset of a given property inside a vertex-like data class (e.g. `Vertex`),
 * based on the cumulative sizes of the preceding fields.
 * It is especially useful when defining Vulkan or OpenGL vertex input descriptions, where precise
 * memory layout alignment is required.
 *
 * Example:
 * ```
 * data class Vertex(val pos: Vector3f, val color: Vector4f)
 * val offsetPos = Vertex::pos.offset()   // → 0
 * val offsetColor = Vertex::color.offset() // → 12
 * ```
 *
 * @param T The type of the class that contains the property (e.g. `Vertex`).
 * @receiver The property whose byte offset should be calculated (e.g. `Vertex::color`).
 * @return The byte offset of the property relative to the beginning of the class.
 *
 * @throws IllegalArgumentException If the property does not exist in the specified class.
 * @throws UnsupportedOperationException If the size mapping does not support the property type.
 *
 * @see sizeOf For details on how individual type sizes are determined.
 */
inline fun <reified T : Any> KProperty1<T, *>.offset(): Int {
    val kClass = T::class
    val ctorParameters = kClass.primaryConstructor?.parameters ?: throw IllegalArgumentException("Class '${kClass.simpleName}' must have a primary constructor")
    var offset = 0
    for (param in ctorParameters) {
        val prop = kClass.declaredMemberProperties.firstOrNull { it.name == param.name } ?: continue
        if (prop.name == this.name) {
            return offset
        }
        val type = prop.returnType.classifier
        offset += when (type) {
            Float::class -> sizeOf<Float>()
            Vector2f::class -> sizeOf<Vector2f>()
            Vector3f::class -> sizeOf<Vector3f>()
            Vector4f::class -> sizeOf<Vector4f>()
            Matrix3f::class -> sizeOf<Matrix3f>()
            Matrix4f::class -> sizeOf<Matrix4f>()
            // Add more types as needed
            else -> throw UnsupportedOperationException("Unsupported property type: $type")
        }
    }
    throw IllegalArgumentException("Property '${this.name}' not found in '${kClass.simpleName}'")
}

fun <T : ShaderElement> FloatBuffer.put(shaderElement: T) {
    val kClass = shaderElement::class
    val ctorParameters = kClass.primaryConstructor?.parameters
        ?: throw IllegalArgumentException("Class '${kClass.simpleName}' must have a primary constructor")

    for (param in ctorParameters) {
        val prop = kClass.declaredMemberProperties
            .mapNotNull { it.javaField }
            .firstOrNull { it.name == param.name }
            ?: continue
        prop.isAccessible = true
//        println("Putting ${prop.name}")
//        println("Value: ${prop[shaderElement]}")
        when (val value = prop[shaderElement]) {
            is Float -> this.put(value)
            is Vector2f -> {
//                println("X: ${value.x()} Y: ${value.y()}")
                this.put(value.x())
                this.put(value.y())
            }

            is Vector3f -> {
//                println("X: ${value.x()} Y: ${value.y()} Z: ${value.z()}")
                this.put(value.x())
                this.put(value.y())
                this.put(value.z())
            }

            is Vector4f -> {
//                println("X: ${value.x()} Y: ${value.y()} Z: ${value.z()} W: ${value.w()}")
                this.put(value.x())
                this.put(value.y())
                this.put(value.z())
                this.put(value.w())
            }

            is Matrix3f -> {
                val floatArray = FloatArray(floatCountOf<Matrix3f>())
                value.get(floatArray)
                this.put(floatArray)
            }

            is Matrix4f -> {
                val floatArray = FloatArray(floatCountOf<Matrix4f>())
                value.get(floatArray)
                this.put(floatArray)
            }
        }
    }
}

fun Buffer.skip(amount: Int): Buffer {
    this.position(this.position() + amount)
    return this
}
