pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // GeckoView engine (bundled; Wear OS has no system WebView).
        maven { url = uri("https://maven.mozilla.org/maven2/") }
    }
}

rootProject.name = "WearBrowser"
include(":app", ":phone")
