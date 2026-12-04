plugins {
    `java-library`
}

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

dependencies {
    api(platform("org.springframework.boot:spring-boot-dependencies:3.5.16"))
    api("org.springframework.hateoas:spring-hateoas")
    api("jakarta.validation:jakarta.validation-api")
    compileOnly("org.projectlombok:lombok:1.18.38")
    annotationProcessor("org.projectlombok:lombok:1.18.38")
}
