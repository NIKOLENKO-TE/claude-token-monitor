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
            <h3>1.0.142</h3>
            <ul>
              <li><b>Key stored securely</b> - the API key or OAuth token now lives in the IDE password store
                  (Keychain on macOS) instead of plain text in <i>claude-token-monitor.xml</i>; an existing key
                  moves over automatically on first start.</li>
              <li><b>Claude CLI sign-in on macOS</b> - <i>Paste from Claude CLI</i> and the automatic token refresh
                  now also read the token from the macOS Keychain, where the CLI keeps it on a Mac.</li>
              <li><b>Notifications</b> - no more duplicate warning at IDE start; a network error no longer makes
                  the same threshold warning appear again.</li>
              <li><b>Lower CPU use</b> - the status bar widget only animates while a request is running or after
                  an update, instead of repainting 25 times a second all the time.</li>
              <li><b>Disable keeps settings</b> - disabling the plugin no longer erases your settings and key;
                  they are removed only when the plugin is uninstalled.</li>
            </ul>
            <h3>1.0.141</h3>
            <ul>
              <li><b>New donation page</b> - the <i>Buy me a coffee</i> button and links now open
                  <a href="https://buymeacoffee.com/viewlan">buymeacoffee.com/viewlan</a>.
                  The old page address no longer works.</li>
            </ul>
            <h3>1.0.140</h3>
            <ul>
              <li><b>Supporter verification</b> — a new <i>Supporter Verification</i> section in settings
                  lets you enter your Buy Me a Coffee username and verify your donation with one click.
                  Verification checks your name against the real supporter list via a Cloudflare Worker.</li>
              <li><b>Supporter thank-you widget</b> — verified supporters see an animated thank-you badge
                  in the popup instead of the donate button: a custom-drawn 🥹 face with big blue eyes that
                  slowly fill with tears and continuously stream teardrops, orbiting particles and noise
                  pixels that match the logo animation style, plus a wave-animated "THANKS" label.</li>
            </ul>
            <h3>1.0.139</h3>
            <ul>
              <li><b>Popup ring labels</b> — labels stay consistent when switching <i>Bars as rings</i>:
                  left time ring is always <i>5h left</i>; weekly usage is <i>7d Weekly</i>; weekly time-left
                  is <i>7d</i> (no more swapped captions between bar and four-ring layouts).</li>
              <li><b>Time-left rings</b> — percent centered like session/usage rings; countdown directly
                  under the percent; 7d timer capped at 7:00:00.</li>
              <li><b>Settings preview</b> — default scale 150 %; rounded Live / Example badge with larger text;
                  <i>Show %</i> disabled for <i>Tokens</i> and <i>Reset time</i> status text formats.</li>
            </ul>
            <h3>1.0.136</h3>
            <ul>
              <li><b>Settings previews</b> — Popup and Widget previews in settings use the same width; widget
                  elements align to the right inside the slot. Scale 100 %, 150 %, or 200 %; soft halo around
                  preview cards; Live / Example toggle with instant random example data.</li>
              <li><b>Example mode</b> — click <i>Example</i> or <i>Random example</i> for demo usage and chart
                  history when the API is unavailable; blue <i>Example</i> badge on the preview title row.</li>
              <li><b>Options layout</b> — two left-aligned rows: account label, refresh, language; alert
                  thresholds and popup hide delay.</li>
              <li><b>Logo Animation (Tuning)</b> — moved under Size; nine presets in a 3×3 grid with
                  dropdowns; centered reset button. Chart, Colors, and Size grouped in one column.</li>
              <li><b>Stability</b> — reset to defaults no longer freezes the IDE; Live / Example switching
                  keeps popup animation and preview data in sync.</li>
              <li><b>Account label</b> — optional name in the status bar tooltip (up to 200 characters).</li>
            </ul>
        """.trimIndent()

        ideaVersion {
            sinceBuild = "241"
            untilBuild = provider { null }
        }
    }
}
