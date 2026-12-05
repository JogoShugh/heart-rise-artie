plugins {
    java
    id("org.springframework.boot") version "3.5.16"
    id("io.spring.dependency-management") version "1.1.7"
}

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

dependencies {
    implementation(project(":workflow"))
    implementation("org.springframework.boot:spring-boot-starter-hateoas")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    // The one line link-forms asks of a service.
    implementation("linkforms:link-forms:0.1.0")
    // What the service already had for people: OpenAPI by springdoc. Forms take their schemas from it.
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.17")
    // The MCP door, beside Spring AI's MCP server. Off until linkforms.mcp.enabled=true.
    implementation("linkforms:link-forms-mcp:0.1.0")
    implementation(platform("org.springframework.ai:spring-ai-bom:1.1.8"))
    implementation("org.springframework.ai:spring-ai-starter-mcp-server-webmvc")
    compileOnly("org.projectlombok:lombok:1.18.38")
    annotationProcessor("org.projectlombok:lombok:1.18.38")
}
