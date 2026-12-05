// The quality plugins (artie.kotlin-quality, artie.coverage-merge), defined once for every Kotlin build here.
pluginManagement { includeBuild("../build-logic") }

rootProject.name = "heart"

// The HEART server library (spec/PLAN-HEART-LIBRARY-DOMAINS-EVAL.md, Part A).
// A server includes this build and depends on com.artie.heart:<module>.
include("heart-core")
include("heart-spring")
include("heart-coap")
include("heart-eventsourcing")
include("heart-tck")
include("heart-http4k")
include("heart-gateway")
include("heart-sims")
include("heart-spring-boot-starter")
// Not HEART: forms beside the links of any HAL service on Spring, after upstream HAL Schema Forms.
include("link-forms")
include("link-forms-boot4")
include("link-forms-mcp")
