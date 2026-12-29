pluginManagement {
 repositories {
  if (providers.gradleProperty("useGoogleMirror").orNull == "true") {
   exclusiveContent {
    forRepository { maven("https://repo.huaweicloud.com/repository/maven") }
    filter { includeGroupByRegex("androidx.*"); includeGroupByRegex("com[.]android.*"); includeGroupByRegex("com[.]google[.]android.*"); includeGroupByRegex("com[.]google[.]testing.*"); includeGroupByRegex("com[.]google[.]firebase.*"); includeGroupByRegex("org[.]jetbrains[.]androidx.*") }
   }
  } else google()
  mavenCentral(); gradlePluginPortal()
 }
}
dependencyResolutionManagement {
 repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
 repositories {
  // Diisi oleh scripts/patch_youtubedl_aar.py sebelum Gradle dijalankan di CI.
  // Repositori ini menghapus payload yt-dlp duplikat dari AAR library.
  maven { url = uri("build/local-maven") }
  if (providers.gradleProperty("useGoogleMirror").orNull == "true") {
   exclusiveContent {
    forRepository { maven("https://repo.huaweicloud.com/repository/maven") }
    filter { includeGroupByRegex("androidx.*"); includeGroupByRegex("com[.]android.*"); includeGroupByRegex("com[.]google[.]android.*"); includeGroupByRegex("com[.]google[.]testing.*"); includeGroupByRegex("com[.]google[.]firebase.*"); includeGroupByRegex("org[.]jetbrains[.]androidx.*") }
   }
  } else google()
  mavenCentral()
  // NewPipeExtractor untuk jalur putar cepat beserta fork nanojson-nya.
  maven {
   url = uri("https://jitpack.io")
   content {
    includeGroup("com.github.teamnewpipe")
    includeGroup("com.github.TeamNewPipe")
   }
  }
 }
}
rootProject.name = "TubeFlow"
include(":app")
