plugins {
    application
}

application {
    mainClass = "com.jlaude.app.JlaudeApp"
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":ports"))
    implementation(project(":adapters"))

    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
}
