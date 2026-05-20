import java.util.Properties

plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "2.1.0"
    id("org.jetbrains.intellij.platform") version "2.5.0"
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
        changeNotes = """
            <h3>1.0.136</h3>
            <ul>
              <li><b>Example preview when offline</b> — if the API returns an error (expired subscription,
                  invalid token, no key), Popup Preview and Widget Preview in settings still show how the
                  plugin looks with active usage—sample rings, bars, and chart data. A blue <i>Example</i>
                  badge marks the preview; the status bar continues to show the real error state.</li>
              <li><b>Appearance settings layout</b> — Chart controls use tighter spacing; Colors and Size
                  now sit directly under Chart. Overlays: <i>Show %</i> and <i>Transparent badge</i> on
                  their own row; Options rows consolidated (language, alerts, popup delay).</li>
              <li><b>Popup preview in settings</b> — fixed popup width; scale 100 %, 150 %, or 200 %.</li>
              <li><b>Show chart toggle</b> — live hover popup updates immediately; Apply closes stale popups.</li>
              <li><b>Circular error badge</b> — short status text (<code>!</code>) keeps a round pill background.</li>
            </ul>
        """.trimIndent()

        ideaVersion {
            sinceBuild = "241"
            untilBuild = provider { null }
        }
    }
}
