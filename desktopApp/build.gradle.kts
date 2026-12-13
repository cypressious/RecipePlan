import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("recipeplan.desktop-app")
    id("org.jetbrains.compose.hot-reload")
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.compose.desktop)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.evas)
    implementation(libs.evas.compose)
    implementation(libs.google.api.services.sheets)
}

compose.desktop {
    application {
        mainClass = "de.rakhman.cooking.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "de.rakhman.cooking"
            packageVersion = "1.0.0"
        }
    }
}
