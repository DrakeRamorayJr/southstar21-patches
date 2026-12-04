extension {
    name = "extensions/instagram.mpe"
}

android {
    namespace = "app.southstar21.extension.instagram"

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        // Shown at the top of the settings menu.
        buildConfigField("String", "PATCHES_VERSION", "\"${rootProject.version}\"")
    }
}
