// Copied to ~/.gradle/init.d by setup.sh. Maven Central (repo.maven.apache.org) rate-limits this container; use Google's mirror.
val mirror = "https://maven-central.storage-download.googleapis.com/maven2/"
fun RepositoryHandler.fix() = all {
    if (this is MavenArtifactRepository && url.toString().contains("repo.maven.apache.org")) setUrl(mirror)
}
beforeSettings {
    pluginManagement.repositories.fix()
    dependencyResolutionManagement.repositories.fix()
}
allprojects { repositories.fix(); buildscript.repositories.fix() }
// Robolectric fetches its android-all jars itself (default host is blocked here).
allprojects {
    tasks.withType<Test>().configureEach {
        systemProperty("robolectric.dependency.repo.url", mirror)
        systemProperty("robolectric.dependency.repo.id", "gcs-mirror")
    }
}
