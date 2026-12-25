rootProject.name = "zhihu-harmony"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        maven("https://maven.eazytec-cloud.com/nexus/repository/maven-public/")
        maven("https://maven.eazytec-cloud.com/nexus/repository/maven-releases/")
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://maven.eazytec-cloud.com/nexus/repository/maven-public/")
        maven("https://maven.eazytec-cloud.com/nexus/repository/maven-releases/")
        google()
        mavenCentral()
    }
}

include(":shared-local-db-ohos")
include(":deps:ksoup-bundle")
include(":deps:color-core")
include(":deps:coil3")
include(":deps:material-icons")
include(":deps:material-kolor")
include(":deps:miuix")
include(":deps:aboutlibraries")
include(":deps:markdown-stack")
include(":shared-ohos")
