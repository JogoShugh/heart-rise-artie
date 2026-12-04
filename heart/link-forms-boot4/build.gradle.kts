plugins {
    kotlin("jvm")
    kotlin("plugin.spring")
    id("artie.kotlin-quality")
}

// link-forms-boot4: link-forms' jar, built against Spring Boot 3, in a service on Spring Boot 4.
// The workflow service and the steps are link-forms' own test sources; only the Netty server class,
// which Spring Boot 4 moved, is this module's.
dependencies {
    testImplementation(project(":link-forms"))
    testImplementation(platform("org.springframework.boot:spring-boot-dependencies:4.0.0"))
    testImplementation("org.springframework.boot:spring-boot-starter-hateoas")
    testImplementation("org.springframework.boot:spring-boot-starter-webflux")
    testImplementation("org.springframework.boot:spring-boot-starter-validation")
    testImplementation("com.fasterxml.jackson.module:jackson-module-kotlin")
    testImplementation(platform("io.cucumber:cucumber-bom:7.18.0"))
    testImplementation("io.cucumber:cucumber-java")
    testImplementation("io.cucumber:cucumber-junit-platform-engine")
    testImplementation("org.junit.platform:junit-platform-suite")
    testImplementation("org.junit.jupiter:junit-jupiter-api")
}

kotlin {
    jvmToolchain(21)
    compilerOptions { javaParameters = true }
    sourceSets["test"].kotlin {
        srcDir("../link-forms/src/test/kotlin")
        exclude { it.file.path.endsWith("/link-forms/src/test/kotlin/linkforms/workflow/webflux/NettyServer.kt") }
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
}
