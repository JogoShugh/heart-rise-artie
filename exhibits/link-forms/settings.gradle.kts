// Two stock Spring Boot services, one on MVC and one on WebFlux, written as a Java team writes them:
// Spring HATEOAS, Lombok, Jakarta Validation. Each adds link-forms as one dependency and nothing else.
rootProject.name = "link-forms-exhibit"

pluginManagement {
    repositories { gradlePluginPortal() }
}

dependencyResolutionManagement {
    // link-forms from ./gradlew :link-forms:publishToMavenLocal in heart/.
    repositories {
        mavenLocal()
        mavenCentral()
    }
}

include("workflow", "mvc", "webflux")
