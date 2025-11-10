plugins {
    alias(libs.plugins.kotlin)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.dokka)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kover)
    alias(libs.plugins.sonarqube)
    application
}

group = "fr.wolfdev"
version = "0.0.1"

kotlin {
    jvmToolchain(21)
    compilerOptions {
        freeCompilerArgs.add("-Xcontext-sensitive-resolution")
    }
}

application {
    mainClass.set("$group.${project.name.lowercase()}.MainKt")
}

tasks.test {
    useJUnitPlatform()
}

detekt {
    config.setFrom(files("config/detekt/detekt.yml"))
    buildUponDefaultConfig = true
}

ktlint {
    version.set("1.6.0")
    reporters {
        reporter(org.jlleitschuh.gradle.ktlint.reporter.ReporterType.PLAIN)
        reporter(org.jlleitschuh.gradle.ktlint.reporter.ReporterType.CHECKSTYLE)
    }
}

dependencies {
    implementation(kotlin("reflect"))
    implementation(platform(libs.lwjgl.bom))

    implementation(libs.bundles.lwjgl)
    implementation(libs.lwjgl.vulkan)

    implementation(libs.joml)

    val lwjglNatives = when (org.gradle.internal.os.OperatingSystem.current()) {
        org.gradle.internal.os.OperatingSystem.WINDOWS -> "natives-windows"
        org.gradle.internal.os.OperatingSystem.LINUX -> "natives-linux"
        org.gradle.internal.os.OperatingSystem.MAC_OS -> "natives-macos"
        else -> error("OS non supporté")
    }

    runtimeOnly(libs.bundles.lwjgl) { artifact { classifier = lwjglNatives } }

    testImplementation(libs.bundles.test)

    detektPlugins(libs.detekt.formatting)
}

kover {
    reports {
        total {
            xml {
                onCheck = true
            }
        }
    }
}
