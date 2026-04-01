plugins {
    `java-library`
}

dependencies {
    api(project(":domain"))
    api(project(":ports"))
    implementation(libs.anthropic.java)
    implementation(libs.jline.terminal)
    implementation(libs.jline.reader)
    implementation(libs.jline.terminal.jni)
    implementation(libs.lanterna)
    implementation(libs.jackson.databind)

    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
}
