plugins {
    application
    alias(libs.plugins.graalvm.native)
}

application {
    mainClass = "com.jlaude.app.JlaudeApp"
    applicationName = "jlaude"
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}

graalvmNative {
    binaries {
        named("main") {
            imageName = "jlaude"
            mainClass = "com.jlaude.app.JlaudeApp"
            buildArgs.addAll(
                "--no-fallback",
                "-H:+ReportExceptionStackTraces",
                "-H:+ForeignAPISupport",
                "--enable-native-access=ALL-UNNAMED"
            )
        }
    }
    metadataRepository {
        enabled = true
    }
}

tasks.named<JavaExec>("run") {
    standardInput = System.`in`
    workingDir = File(System.getProperty("user.dir"))
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":ports"))
    implementation(project(":adapters"))
    implementation(libs.anthropic.java.client.okhttp)

    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
