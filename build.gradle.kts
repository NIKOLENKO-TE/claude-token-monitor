import java.util.Properties

plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "1.9.25"
    id("org.jetbrains.intellij.platform") version "2.3.0"
}

// Auto-increment build number when running buildPlugin
val buildNumberFile = rootProject.file("buildnumber.properties")

fun readBuildNumber(): Int {
    val props = Properties()
    if (buildNumberFile.exists()) buildNumberFile.reader().use { props.load(it) }
    return props.getProperty("build.number", "0").toIntOrNull() ?: 0
}

fun writeBuildNumber(n: Int) {
    val props = Properties()
    props.setProperty("build.number", n.toString())
    buildNumberFile.writer().use { props.store(it, null) }
}

val isRunningBuildPlugin = gradle.startParameter.taskNames.any { "buildPlugin" in it }
val buildNumber = if (isRunningBuildPlugin) {
    val next = readBuildNumber() + 1
    writeBuildNumber(next)
    next
} else {
    readBuildNumber()
}

group = "com.claudemonitor"
version = "1.0.$buildNumber"

kotlin {
    jvmToolchain(17)
}

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        intellijIdeaCommunity("2024.1.7")
    }
}

tasks.named("instrumentCode") { enabled = false }
tasks.named("instrumentTestCode") { enabled = false }

intellijPlatform {
    pluginConfiguration {
        name = "Claude Token Monitor"
        version = project.version.toString()
        description = "Shows Anthropic Claude API token rate limits in the IDE status bar"

        ideaVersion {
            sinceBuild = "241"
            untilBuild = provider { null }
        }
    }
}
