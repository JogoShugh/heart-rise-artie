# link-forms on stock Spring, read by curl and by ARTIE

Two workflow services, written as a Java team writes them, each with link-forms added as one
dependency and nothing else:

- `mvc/`: Spring Boot 3.5.16, Spring MVC on Tomcat, `spring-boot-starter-hateoas`, port 8481.
- `webflux/`: Spring Boot 3.5.16, Spring WebFlux on Netty, Spring HATEOAS, port 8482. Its body is a `Mono<Reassign>`.
- `workflow/`: the shared domain. Lombok DTOs, Jakarta Validation, HAL links that depend on state.

The service decides the links: a failed step has `restart`, a running one `cancel`, an unfinished
run `reassign` and `discard`. Nothing in the code names a form. The only setting is
`linkforms.methods.discard=DELETE`, because `discard` and `self` share a target that answers both
GET and DELETE.

## Run it

```sh
(cd ../../heart && ./gradlew :link-forms:publishToMavenLocal :link-forms-mcp:publishToMavenLocal)
../../heart/gradlew -p . build -x test
java -jar mvc/build/libs/mvc.jar &        # 8481
java -jar webflux/build/libs/webflux.jar & # 8482
./curl-walk.sh 8481
./schemas-walk.sh 8481
./mcp-walk.sh 8481
```


Java 21 for the services. `artie` needs Java 22 or later.

## What happened (2026-12-04)

**curl** (`runs/curl-walk-mvc.txt`, `runs/curl-walk-webflux.txt`), the same on both stacks:

- Not asking: the same body as without link-forms. The only change is `Vary: Accept, Accept-Profile`.
- Asking, by `Accept-Profile` or by the `profile` parameter of `Accept`: `_forms` on every resource object.
  - The failed step offers `restart`, the running one `cancel`, the finished one nothing.
  - The run offers `reassign`, with the schema of the Lombok DTO: `owner` required with `minLength: 1` (from `@NotBlank`), `note` with `maxLength: 200` (from `@Size`).
  - The run offers `discard` as a DELETE, with no content type.
  - The answer names the profile in `Content-Type`, in a `Link` header and in `_links.profile`.
- A POST sent from what the restart form said worked. Its answer offered `cancel` next.
- A blank owner sent anyway got the service's own 400: forms don't replace the service's checks.

**ARTIE** (`artie/`, `artie/runs/`), four scripts on each stack, eight runs:

| Script | MVC | WebFlux |
|---|---|---|
| `restart-step.kts`: restart the failed step, then cancel it | finished, acted restart 1, cancel 1 | the same |
| `reassign-run.kts`: hand run 1 to Lee Park | finished, acted reassign 1 | the same |
| `reassign-blank.kts`: an owner left blank | refused by ARTIE before sending: "owner is shorter than 1" | the same |
| `reassign-finished.kts`: reassign run 2, which has finished | refused by ARTIE: not offered | the same |

The full output is in `artie/runs/artie-runs.txt`. Each trace keeps every request and answer
(`--exchanges`).

**Spring Boot 4.0.0.** The same services with the version changed to 4.0.0 (build with Gradle 8.14 or
later, such as `client/gradlew`). MVC worked as it was. WebFlux failed every request until the filter
stopped reading headers as a Map, which Spring 7 removed (commit aebdc84d; `heart/link-forms-boot4`
now runs the features on 4.0.0). After that, curl and both ARTIE walks (`restart-step.kts`,
`reassign-run.kts`) gave the same results on 4.0.0 as on 3.5.16, MVC and WebFlux.

## springdoc, HAL-FORMS and the MCP door (2026-12-05, MVC)

The MVC service then got what a Java team often has already, plus the door:

- `springdoc-openapi-starter-webmvc-ui`, with an `@Operation` summary and description on each act.
- Spring AI's MCP server (`spring-ai-starter-mcp-server-webmvc` 1.1.8, streamable HTTP at `/mcp`) and
  `link-forms-mcp`, turned on with `linkforms.mcp.enabled=true` and `linkforms.mcp.entry=/runs/1`.
- `@NoMcp` on `discard`, since discarding a run can't be undone.

**Schemas** (`schemas-walk.sh`, `runs/schemas-walk-mvc.txt`):

- springdoc's `/v3/api-docs` and the `reassign` form now give the same body schema. The form adds the
  operation's summary as `title` and its description as `description`.
- A client asking for `application/prs.hal-forms+json` gets the same run with `_templates`:
  `reassign` with `owner` required, `minLength: 1`, and `note` with `maxLength: 200`; `discard` as a
  DELETE with no properties. The handler wasn't touched.

**MCP** (`mcp-walk.sh`, `runs/mcp-walk-mvc.txt`), JSON-RPC by curl:

| Call | Result |
|---|---|
| `tools/list` | two tools, `look` (read-only) and `act` (destructive) |
| `look` with no resource | run 1, offering `reassign`; `discard` is not listed |
| `look` at the failed step | offers `restart` |
| `act` restart | `acted`; the step now offers `cancel` |
| `act` reassign with a blank owner | `rejected-before-sending`: "/owner string length (0) must be greater or equal to 1" |
| `act` discard | `rejected-before-sending`: "discard is not offered now. Nothing was sent." |
| `look` at docs.example.com | refused: not on this service |

Still to do here: WebFlux, Spring Boot 4 with Spring AI 2, ARTIE in HAL-FORMS, nested bodies, and an
agent given only the MCP address.

## Seen, not yet settled

- **An act with no body has no title.** springdoc's summary reaches a form only through its body's
  schema, so `restart`, `cancel` and `discard` have none, over HTTP or MCP.

- **A refused act says "no reason given".** link-forms doesn't explain why a form is absent. That is a later rung.
- **Each generated schema carries `$schema`** (2019-09). Harmless, a few bytes per form.
- **Lock files pin nothing yet.** Upstream forms carry no integrity hash, so ARTIE's guard can't see a form drift.
