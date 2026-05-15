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
            <h3>Bug fixes</h3>
            <ul>
              <li><b>Hover popup now respects your custom colors</b> — previously the popup always
                  used hardcoded green/orange/red regardless of the colors chosen in Widget Appearance settings</li>
              <li><b>Ukrainian locale fixed in Status section</b> — the OAuth status line was showing
                  English text even when Ukrainian was selected</li>
              <li><b>«Clear API key» now resets the interval to the correct default</b> (30 s, not 60 s)</li>
            </ul>

            <h3>Improvements</h3>
            <ul>
              <li><b>Alert threshold is now a free-input spinner (0–100 %)</b> — no longer limited
                  to the fixed 80 / 90 / 95 % presets; enter any value, 0 = disabled</li>
              <li><b>Popup title is context-aware</b> — shows «Claude.ai Pro — Usage Limits» for
                  OAuth accounts and «Claude API — Rate Limits» for standard API keys</li>
              <li><b>OAuth expiry message is now actionable</b> — when the token expires the error
                  now reads «OAuth token expired — use ⚡ Auto-fill to refresh» instead of a bare 401</li>
              <li><b>Status section updates live</b> — the current-status line in the settings panel
                  now refreshes automatically while the panel is open</li>
              <li><b>Fewer HTTP requests per poll for API-key mode</b> — the available-models list
                  is cached for 1 hour, so each poll makes one request instead of two</li>
              <li><b>Error messages are now localized</b> — «Not initialized», «No API key»,
                  «Network error» and OAuth expiry are translated into Ukrainian and German</li>
            </ul>
        """.trimIndent()

        ideaVersion {
            sinceBuild = "241"
            untilBuild = provider { null }
        }
    }
}
