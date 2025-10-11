plugins {
    id("ivy.feature")
}

android {
    namespace = "com.ivy.base"
}
dependencies {
    implementation(libs.mlkit.entity.extraction)
}
