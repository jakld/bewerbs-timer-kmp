plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

dependencies {
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.websockets)
    implementation(libs.kotlinx.serialization.json)
}

application {
    mainClass = "FakeEspKt"
}

tasks.named<JavaExec>("run") {
    standardInput = System.`in`
}
