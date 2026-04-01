plugins {
    `java-library`
}

dependencies {
    api(project(":domain"))
    api(project(":ports"))
    implementation(libs.anthropic.java)
    api(libs.jline.terminal)
    implementation(libs.jline.reader)
    implementation(libs.jline.terminal.jni)
    implementation(libs.jline.terminal.ffm)
    implementation(libs.lanterna)
    implementation(libs.jackson.databind)

    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
