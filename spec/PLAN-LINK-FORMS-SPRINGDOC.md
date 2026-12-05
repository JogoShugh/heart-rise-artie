# Plan: link-forms with opt-outs, springdoc schemas, HAL-FORMS and an MCP door

Status: proposed, 2026-12-04. The MCP door, the opt-outs and the ladder were added the same day, at Josh's request.
Josh made the six decisions the same day, and added HAL-FORMS to this plan (see "Decisions"). Plan only; nothing
built. It builds on heart/link-forms (commits f11e5efe to 4a90a040) and its exhibit, exhibits/link-forms.

Java 21 and later only. Nothing here targets or tests Java 17.

## The goal

A Spring team adds link-forms and switches on only what fits what it already has:

1. **Opt-outs.** Any act can be kept out of forms, out of MCP, or both, by annotation or by setting.
2. **springdoc schemas.** A team that publishes OpenAPI with springdoc gets forms whose bodies match its Swagger UI.
3. **HAL-FORMS too.** A client that asks for HAL-FORMS gets the same acts as `_templates`, so Spring HATEOAS
   clients, and agents that read HAL-FORMS, get them too.
4. **An MCP door.** A team on Spring AI's MCP server gets two fixed tools, look and act, named as heart-mcp names
   them, that carry the same links and forms. Agents learn what they can do now from each answer, not from a
   list of every operation.

Then a ladder of further opt-ins, one standard at a time. The library never names HEART.

## What exists

- **Schemas today.** link-forms generates each form's schema from the handler's `@RequestBody` type (victools,
  `JsonSchemas.kt`): JSON Schema 2019-09, Jackson's names, Jakarta Validation's limits. It reads no springdoc
  `@Schema` annotation and runs no springdoc customizer.
- **No opt-out today.** Every link that meets the rules gets a form. Only `linkforms.methods` changes which act a
  link means; nothing removes one.
- **The seam.** `LinkForms` takes schemas as a function of the body's Java type. springdoc keys its document by
  path and method, so the source of a schema must see the operation: its method and its path pattern, not only
  its type. `HandlerOperations` already finds both.
- **Upstream HAL Schema Forms.** A form's `schema` is JSON Schema 2019-09. Our notes record no limit on it, so a
  schema may hold its own `$defs` and point into them with `$ref`.
- **ARTIE and HAL Schema Forms.** It validates bodies with optimumcode json-schema-validator 0.5.4. It follows a
  `$ref` in a form's schema as a link to fetch only in HEART's shared layers (L2, `SharedLayers.kt`), so a pointer
  inside an L0 form stays part of the schema. Not yet tested: a form with `$defs` through ARTIE's validator and
  everywhere ARTIE reads a form's fields.
- **ARTIE and HAL-FORMS.** ARTIE reads HAL-FORMS today. Templates become the same forms HAL Schema Forms
  produces, with a JSON Schema built from their properties (`HalFormsTemplates.kt`). heart-core keys templates by
  relation (74a4e3d1), so one script runs in either dialect. A HAL-FORMS client asks
  `application/prs.hal-forms+json, application/hal+json;q=0.5`.
- **springdoc lines.** 2.x for Spring Boot 3, 3.x for Spring Boot 4. Maven Central today: 2.10.1 and 3.2.1.
  The exact pairing comes from springdoc's own compatibility table.
- **springdoc's own MCP module** (springdoc.org/mcp.html, updated 2026-11-20, version 3.2.1). Off unless
  `springdoc.ai.mcp.enabled=true` (the default since 3.1.1). It reads springdoc's document in process and turns
  every operation into one MCP tool:
  - the name from `operationId`, in snake_case;
  - the description from `summary` and `description`;
  - the input from parameters and the request body.

  It adds `@McpToolDescription` for model-facing descriptions. An `McpToolCustomizer` bean can rename a tool,
  change its schema, or exclude it. Acts that change data ask for human approval by default, which it says is
  not an authorization control. It says nothing of links or state: every tool is listed all the time. How it
  reads the document is a lead for the springdoc work.
- **Spring AI's MCP server.** Boot starters for WebMVC, WebFlux and STDIO. `@McpTool`, `@McpResource` and
  `@McpPrompt` are scanned by default. The stable line is 2.0. It supports the 2026-07-28 MCP revision through
  `spring.ai.mcp.server.protocol=MODERN`.
- **heart-mcp** is our client-side MCP server. It works a HEART service through six fixed verbs: look, follow,
  act, describe, explain and back (`mcp/heart-mcp`, `Tools.kt`). It holds the current resource, and no input is an
  address. Its results have one shape: the resource's state, its acts, its links, what it embeds, and an outcome.
  The MCP door is the same idea on the server side, neutral, inside the service.
- **Adib Saikali** (Broadcom, Spring I/O 2026, "REST is for Agents"; Tanzu webinar, 2026-03-25) says the
  strongest designs combine MCP to expose capabilities with hypermedia to guide and constrain. The MCP door is
  one working form of that.

## Opt-outs

These come first. The other parts add ways to reach an act, so the way to keep one out comes before them.

### Two scopes

- **No form.** The act gets no form and no template anywhere. MCP cannot perform it, and springdoc's matching MCP
  tool is excluded.
- **No MCP.** The act keeps its form and template for HTTP clients. MCP cannot perform it, and springdoc's
  matching MCP tool is excluded.

### Annotations

On a handler method, or on a controller class for all its methods:

- `@NoForm`: no form anywhere.
- `@NoMcp`: the form stays, MCP is kept out.

### Settings

```properties
linkforms.exclude.rels=discard
linkforms.exclude.operations=POST /admin/**, DELETE /runs/{id}
linkforms.mcp.exclude.rels=reassign
linkforms.mcp.exclude.operations=POST /runs/{id}/restart
```

An operation is a method and a path pattern, written the way the controller maps it.

### Rules

1. Annotations and settings add up. An act excluded in either place is excluded.
2. Exclusions only. No setting brings back an act that an annotation keeps out.
3. An exclusion removes the form, never the link. The link is the service's to give.
4. An exclusion is not access control. A client can still follow the link over HTTP. Protect an act with
   Spring Security.
5. When springdoc's MCP module is on, link-forms registers an `McpToolCustomizer` that excludes the matching
   springdoc tools. One opt-out then covers forms, templates, the MCP door and springdoc's tools.

The names above are proposals. Rename them freely.

## springdoc schemas

### What a form gets

springdoc's document, for an escalate act whose body holds two contacts of one type:

```json
"/runs/{id}/escalate": { "post": { "requestBody": { "content": { "application/json": {
  "schema": { "$ref": "#/components/schemas/Escalate" } } } } } },
"components": { "schemas": {
  "Escalate": { "type": "object", "required": ["reason"], "properties": {
    "reason": { "type": "string", "minLength": 1, "description": "Why the run needs help", "example": "unit-tests keeps failing" },
    "note": { "type": "string", "maxLength": 200, "nullable": true },
    "to": { "$ref": "#/components/schemas/Contact" },
    "cc": { "$ref": "#/components/schemas/Contact" } } },
  "Contact": { "type": "object", "properties": { "name": { "type": "string" }, "team": { "type": "string" } } }
} }
```

The form's schema:

```json
"schema": {
  "$schema": "https://json-schema.org/draft/2019-09/schema",
  "title": "Escalate a run",
  "description": "Ask another team for help. Only an unfinished run can be escalated.",
  "type": "object", "required": ["reason"],
  "properties": {
    "reason": { "type": "string", "minLength": 1, "description": "Why the run needs help", "examples": ["unit-tests keeps failing"] },
    "note": { "type": ["string", "null"], "maxLength": 200 },
    "to": { "$ref": "#/$defs/Contact" },
    "cc": { "$ref": "#/$defs/Contact" }
  },
  "$defs": {
    "Contact": { "type": "object", "properties": { "name": { "type": "string" }, "team": { "type": "string" } } }
  }
}
```

### Rules

1. **Which operation.** The same one link-forms finds today: the handler for the link's target, by method and path
   pattern. springdoc's entry is looked up by the same pattern text and method, in every springdoc group, and its
   request body by the form's content type.
2. **Top level written out.** When the body is a pointer to a definition, that definition's fields go at the top
   of the form's schema, where a reader sees them first.
3. **Own definitions.** Every definition the body reaches, following pointers, is copied into the form's own
   `$defs`. Nothing else from springdoc's components is copied.
4. **Pointers stay inside.** `#/components/schemas/X` becomes `#/$defs/X`. No pointer leaves the form's schema. A
   pointer counts from the top of the schema, not from the HAL answer around it.
5. **Types that contain themselves.** A comment whose replies are comments: the type also goes in `$defs`, and its
   replies point to it there.
6. **One schema version.** Upstream asks for 2019-09. springdoc writes OpenAPI 3.0 by default and 2020-12 in its
   3.1 mode. Both are translated, so a team need not change springdoc's settings:
   - `nullable: true` adds `"null"` to `type` (3.0);
   - a boolean `exclusiveMinimum` or `exclusiveMaximum` becomes the number it qualifies (3.0);
   - `example` becomes `examples` (3.0);
   - `prefixItems` becomes the array form of `items` (3.1; tuple arrays, rare in request bodies);
   - OpenAPI-only words (`xml`, `externalDocs`, `discriminator`) are dropped; `oneOf` still validates.
7. **Descriptions for models.** The operation's `summary` becomes the schema's `title`. Its `description`, or
   `@McpToolDescription` when present, becomes the schema's `description`. Both are plain JSON Schema words,
   so this needs nothing from upstream.
8. **Not listed by springdoc.** An act springdoc doesn't list (hidden with `@Hidden`, or outside every group)
   gets the generated schema, as today. `@NoForm` keeps it out entirely.
9. **Read once.** The document is read the first time a client asks for forms, then kept until the service
   restarts.

### Setting

`linkforms.schemas`: `springdoc` or `generated`. On by itself when springdoc is present; `generated` turns it off.

## HAL-FORMS too

A client that asks for HAL-FORMS gets the same acts as `_templates`.

### Rules

1. **Asked for by media type.** HAL-FORMS has its own media type, so a client asks with
   `Accept: application/prs.hal-forms+json`, not with a profile. The answer's `Content-Type` is
   `application/prs.hal-forms+json`.
2. **The handler still writes HAL.** A Spring HATEOAS service without HAL-FORMS switched on would refuse that
   `Accept` with a 406. link-forms adds `application/hal+json` to what the handler sees, then rewrites the answer.
3. **A service's own templates win.** An answer that already has `_templates` (Spring HATEOAS with HAL-FORMS on,
   and affordances in code) is left as the service wrote it.
4. **The same acts.** One template for each form link-forms would write: the same rules, the same opt-outs, the
   same schema source (springdoc or generated). Keyed by rel, as heart-core keys its templates, with `target` set
   to the link's address.
5. **Properties from the schema.** HAL-FORMS properties are flat. Each top-level field becomes one property:
   - `required` from the schema's `required`;
   - `minLength`, `maxLength`, `min`, `max`, and `regex` from `pattern`;
   - `type`: `text` for a string, `number` for a number, and `email`, `date`, `datetime-local` or `url` from
     `format`;
   - `options` with `inline` values from `enum`;
   - `prompt` from the field's `title`, else its `description`.

   The template's `title` is the schema's `title`.
6. **Nested bodies.** A body with a nested object, or an array of objects, cannot be said in flat properties. That
   act gets no template, rather than a partial one that would send an incomplete body. Its HAL Schema Forms form
   still carries it, for a client that asks for that.
7. **Spec points checked first.** Whether a template must be keyed `default`, and whether `_templates` may appear
   in embedded resources, are checked against the HAL-FORMS spec in the first step. If templates belong only at
   the top, a step's acts appear when a client reads that step itself.

### Setting

`linkforms.hal-forms.enabled`. On by default: nothing changes unless a client asks for HAL-FORMS.

## The MCP door

### Names, kept from heart-mcp

The door uses heart-mcp's verbs, so one agent skill works on both, and growing toward H.E.A.R.T. adds verbs
rather than renaming them.

- It starts with two: `look` and `act`.
- The library can't use heart-mcp's `heart_` prefix, so the names are plain. `linkforms.mcp.prefix` puts a
  service name in front (`workflow_look`), for agents connected to several services.
- Later verbs (follow, back, explain, describe) keep heart-mcp's names and inputs.
- The one difference that stays: heart-mcp holds the agent's current resource between calls, and the door holds
  nothing. So look and act take the resource's address.

### Tools

- **look.** Input: `resource`, an address on this service, optional. Returns that resource as the service
  answers it. With no address it starts at the service's entry point (`linkforms.mcp.entry`, default `/`), so an
  agent needs to know no address to begin, as heart-mcp's look starts at a configured bookmark. Marked read-only
  (`readOnlyHint`).
- **act.** Inputs: `resource`, the resource's address; `act`, an act's name exactly as look listed it; `fields`,
  the body. `act` and `fields` are heart-mcp's own input names. It looks at the resource first, as the caller,
  and sends only if that act is offered now and the fields pass its schema. The target and the method always
  come from the form, never from the model. Marked as changing data (`destructiveHint`), so an MCP client asks
  its user as it is set to.

The door's acts come from link-forms' forms, whichever dialect an HTTP client would ask for.

### What both return

heart-mcp's shape, with addresses added because the door's tools take them:

```json
{
  "resource": { "address": "http://localhost:8481/runs/1", "state": { "owner": "Dana Reyes" } },
  "acts": [
    { "name": "reassign", "title": "Reassign a run", "description": "Hand the run to someone else.", "schema": {} }
  ],
  "links": [
    { "rel": "step", "title": "unit-tests", "address": "http://localhost:8481/runs/1/steps/unit-tests" }
  ],
  "embedded": [],
  "outcome": { "kind": "acted", "message": "reassign was done." }
}
```

- `state` is the resource's own members: no `_links`, `_forms`, `_templates` or `_embedded`.
- `acts` lists only what is offered now and open to MCP. An act opted out of MCP is not listed.
- Each embedded resource has its rel, title, address and state.
- `outcome` comes after act, never after look.
- heart-mcp shows each schema once per session. The door holds no session, so it repeats schemas. Rung 10 of the
  ladder (shared, cached form sets) answers that later.

### Refusals

When act refuses, the answer is the resource as it is now, with an outcome that says why. The kinds are
heart-mcp's. The status mapping is proposed.

| Outcome kind | When | Message, for example |
|---|---|---|
| `rejected-before-sending` | the act is not offered now, or is opted out of MCP | "reassign is not offered now. Offered: discard. Nothing was sent." |
| `rejected-before-sending` | the fields fail the act's schema; each problem in `violations` | "owner is shorter than 1" |
| `not-offered` | the service refused it as not allowed in this state (409) | the service's own reason |
| `invalid-input` | the service refused the body (400 or 422) | the service's own reason, with violations when it gives them |
| `not-authenticated`, `forbidden` | the service refused the caller (401, 403) | the service's own reason |
| `failed` | anything else | the status and the service's reason |

heart-mcp's other kinds, `stale` and `rule-refused`, need ETags (rung 7) and reasons (rung 6) first.

A refusal tells the model what it can do instead, so it corrects itself in one more call, the same way against
the door and against heart-mcp.

### Rules

1. **This service only.** look and act refuse any address outside this service's host, port and context path.
2. **State checked when acting.** act looks before sending. An act the resource no longer offers is refused, and
   nothing is sent.
3. **As the caller.** Every request runs through the service's own security, as the MCP caller. link-forms grants
   nothing. How the caller's identity is carried is settled in the first step.
4. **Opt-outs hold.** An act under `@NoForm` or `@NoMcp`, or excluded by setting, is not listed by look and is
   refused by act as not offered.
5. **Beside springdoc's tools.** When springdoc's MCP module is also on, each form names its matching springdoc
   tool. An agent that uses those flat tools still learns which ones are valid now.
6. **No changing tool list.** MCP can tell a client its tools changed. That ties the list to one session and one
   resource at a time, so the door doesn't use it.

### Settings

- `linkforms.mcp.enabled`: off until set to `true`.
- `linkforms.mcp.entry`: where look starts with no address. Default `/`.
- `linkforms.mcp.prefix`: a name in front of the tool names. Default none.

## Steps

Each step is red before any src/main edit, logged for the right module, and committed locally. Each part runs on
Spring Boot 3 and on Spring Boot 4, on MVC and on WebFlux.

### Opt-outs

1. Scenarios, red, in link-forms:

   | Scenario | Shows |
   |---|---|
   | `@NoForm` on a method: the link stays, its form is gone | method |
   | `@NoForm` on a controller: none of its acts get forms | class |
   | `linkforms.exclude.rels=discard`: no discard form | by rel |
   | `linkforms.exclude.operations` names reassign: no reassign form | by operation |
   | a setting cannot bring back an act an annotation keeps out | exclusions only |

2. Build them. Then the same scenarios in link-forms-boot4.

   Done 2026-12-04 (de7be378): `@NoForm`, `linkforms.exclude.rels`, `linkforms.exclude.operations`.
   `@NoMcp` and `linkforms.mcp.exclude.*` come with the MCP door (steps 13 to 15), since nothing reads them
   before then.

### springdoc schemas

3. **Facts, in test code only.** The springdoc version for each Spring Boot line, and how link-forms reads the
   document springdoc serves, in process, on MVC and WebFlux, on both springdoc lines.

   Found 2026-12-04 (`SpringdocFactsTest`, passing on both modules):
   - **Versions.** springdoc 2.6.0 is built on Spring Boot 3.3 (2.7.0 on 3.4, 2.8.x and 2.10.x on 3.5);
     3.0.0 on 4.0.0. The tests use 2.6.0 in link-forms and 3.0.0 in link-forms-boot4.
   - **Default version.** springdoc 2 writes OpenAPI 3.0.1 unless set; springdoc 3 writes 3.1.0 unless set.
     `springdoc.api-docs.version` switches either way, so both translations are tested on both lines.
   - **Reading it.** One bean, `openApiResource` (`OpenApiWebMvcResource` or `OpenApiWebfluxResource`), on both
     stacks and both lines. Its `getOpenApi(Locale)` and `writeJsonValue(OpenAPI)` are protected; code in package
     `org.springdoc.api` may call them. That gives the document with no HTTP call and no security in the way.
     The risk: a later springdoc may rename them. The facts test stays, so a rename fails the build.
   - **Groups.** With group configs, `openApiResource` is still there beside `multipleOpenApiResource`. Whether
     the default document still lists every act is checked by a scenario.
4. **The test service.** The test workflow gets springdoc's `@Schema` descriptions and examples, operation
   summaries, an escalate act whose body holds two contacts of one type, a type that contains itself (a comment
   with replies) and a nullable field.
5. Scenarios, red, in link-forms (Spring Boot 3, springdoc 2):

   | Scenario | Shows |
   |---|---|
   | escalate's form carries springdoc's description and example for `reason` | annotations carry over |
   | escalate's schema has the operation's summary as title and its description | descriptions for models |
   | escalate's two contacts point to one `Contact` in the form's own `$defs` | shared definitions |
   | no `$ref` in any form starts outside `#/$defs/` | each form stands alone |
   | a comment's replies point to the comment; a validator accepts a good nested body and refuses a bad one | self-containing types |
   | the nullable note accepts null, with springdoc in 3.0 mode and in 3.1 mode | one schema version |
   | `linkforms.schemas=generated` gives today's schema | the switch |
   | an act springdoc doesn't list gets the generated schema | the gap |

   The validator in the tests is the one ARTIE uses. The existing features keep covering a service without
   springdoc.
6. **Build it.** The schema source sees the operation; a springdoc reader; the translation; auto-configuration
   switched on by springdoc's presence and the setting. Then `:link-forms:check`.
7. **Spring Boot 4.** The same scenarios in link-forms-boot4 on springdoc 3.
8. **ARTIE.** A form with `$defs` through ARTIE's validator and everywhere ARTIE reads a form's fields. If ARTIE
   misses a field behind a pointer, that is a red scenario in the artie module, then the fix.

### HAL-FORMS too

9. **Facts.** The HAL-FORMS spec on `default` and on templates in embedded resources.

   Found 2026-12-05, from the spec's source (github.com/mamund/hal-forms, `index.asciidoc`, a working draft):
   - **`default`.** "If there is only one element in the collection the entry's key SHOULD be set to
     "default"." With no `default`, "clients SHOULD assume the first element to be the default template", and
     "Clients MAY ignore additional entries". No MUST. link-forms keys templates by rel, as heart-core does and
     ARTIE reads them; a lone template keyed by its rel goes against that SHOULD. Open for Josh.
   - **Where.** "A well-formed HAL-FORMS document has two top-level objects: `_links` and `_templates`", and
     `_templates` "is a REQUIRED element". Nothing about `_embedded`. So templates go at the top only, and an
     answer with no act still carries an empty `_templates`. A step's acts appear when a client reads the step.
   - **Media type.** `application/prs.hal-forms+json`. No profile.
   - **`target`.** Optional; without it, the `self` link. link-forms always writes it.
   - **Types.** "hidden, text, textarea, search, tel, url, email, password, date, month, week, time,
     datetime-local, number, range, color, radio, checkbox", given as "some possible settings".
10. Scenarios, red, in link-forms:

    | Scenario | Shows |
    |---|---|
    | a client asking for HAL-FORMS gets `_templates`, as `application/prs.hal-forms+json` | asked by media type |
    | a service without HAL-FORMS switched on answers that client, not with a 406 | the handler still writes HAL |
    | a failed step offers restart, a running one cancel, a finished run nothing | the same acts by state |
    | reassign's template: `owner` required with `minLength` 1, `note` with `maxLength` 200 | properties from the schema |
    | escalate gets no template; its HAL Schema Forms form is still there for a client asking for that | nested bodies |
    | a service with its own templates is left as written | the service's own win |
    | `@NoForm` keeps an act out of templates too | opt-outs |

11. **Build it,** then the same scenarios in link-forms-boot4.
12. **ARTIE.** ARTIE, asking in HAL-FORMS, walks the test service. A gap there is a red scenario in the artie
    module, then the fix.

### The MCP door

13. **Facts, in test code only.** The Spring AI version for each Spring Boot line; how a tool's request carries
    the caller's identity into the service; an MCP client for the tests.
14. Scenarios, red, through an MCP client:

    | Scenario | Shows |
    |---|---|
    | the tool list holds look and act, however many operations the service has | no tool bloat |
    | look with no address starts at the entry point and lists its links | no address needed |
    | look returns a step with its acts: restart when failed, cancel when running | hypermedia through MCP |
    | results have heart-mcp's shape: resource, acts, links, embedded, outcome | same as heart-mcp |
    | look at an address on another host is refused | this service only |
    | act restarts a failed step and returns its new state, which offers cancel | acting |
    | act on a finished run's reassign is refused before sending, naming what is offered | state checked when acting |
    | act with a blank owner is refused before sending, with "owner is shorter than 1" | schema check |
    | a caller without rights gets `forbidden`, with the service's own reason | as the caller |
    | an act under `@NoMcp` keeps its form over HTTP, is not listed by look, and is refused by act | opt-out |
    | `linkforms.mcp.prefix=workflow` names the tools `workflow_look` and `workflow_act` | prefix |
    | without `linkforms.mcp.enabled=true`, the service adds no tools | off by default |
    | with springdoc's MCP module on, forms name their tools and excluded acts have none | beside flat tools |

15. **Build it,** in its own module, `link-forms-mcp`. Then the same scenarios on Spring Boot 4.

**Done 2026-12-05, on Spring MVC and Boot 3.5 (670ec970).** Facts found in step 13:

- Spring AI 1.1.8 runs on Boot 3.5 with MCP SDK 0.18.3. Spring AI 2.0.3 runs on Boot 4.1.3, with its own MCP
  transport artifact (`org.springframework.ai:mcp-spring-webmvc`). Not yet tried.
- Spring AI 1.1 fills its tool list from tool callbacks. A lone `SyncToolSpecification` bean is ignored, so the
  door adds its tools with `McpSyncServer.addTool`.
- On MVC with `spring.ai.mcp.server.protocol=STREAMABLE`, a tool runs on the servlet thread of the MCP request.
  `RequestContextHolder` gives that request, with the caller's `Authorization`. The MCP transport context is
  empty. The door forwards `Authorization` and `Cookie` on its loopback calls.
- Tool annotations (`readOnlyHint` on look, `destructiveHint` on act) reach the client.

Not yet covered: a caller without rights (`forbidden`), springdoc's MCP module beside the door, WebFlux, and
Spring Boot 4 with Spring AI 2.

### The exhibit and READMEs

16. **The exhibit.** The two stock Java services, on 3.5.16 and on the 4.0.0 copy, get springdoc, an opt-out
    and Spring AI's MCP server:
    - curl: the body schema from springdoc's `/v3/api-docs` beside the form's schema for the same act, and the
      same act as a HAL-FORMS template;
    - ARTIE: the four scripts again in HAL Schema Forms and in HAL-FORMS, plus one sending nested contacts and one
      refused by a nested limit;
    - MCP: an MCP client's walk through look and act, then an agent's, given only the service's MCP address.
17. **READMEs.** The library's and the exhibit's.

## The ladder

Each rung is one opt-in. A client asks for it, the answer says it applied, and nothing changes for any other
client. Each uses an existing standard, as the H.E.A.R.T. profile does, so the library adds them under neutral
names.

1. Nothing changes unless a client asks. Done.
2. Forms beside the links a service already returns. Done.
3. Schemas from springdoc. This plan.
4. HAL-FORMS templates too. This plan.
5. The MCP door. This plan.
6. Why an act is not offered: problem details (RFC 9457).
7. Stale-write protection: ETag and `If-Match` (RFC 9110).
8. Integrity, so clients can pin forms and catch drift: Subresource Integrity, `Repr-Digest` (RFC 9530).
9. What each relation means: ALPS profile documents.
10. Shared form sets, cached (RFC 9111).

How each rung is asked for is decided at that rung.

## Decisions

Made by Josh, 2026-12-04:

1. **springdoc schemas** are on by themselves when springdoc is present; `linkforms.schemas=generated` turns them
   off.
2. **An act springdoc doesn't list** gets the generated schema.
3. **springdoc support** goes in the core jar, if one way of reading springdoc works on springdoc 2 and 3.
   Otherwise it goes in a small add-on jar, `link-forms-springdoc`.
4. **The MCP door** is off until `linkforms.mcp.enabled=true`.
5. **The MCP door** lives in its own jar, `link-forms-mcp`, so link-forms doesn't pull in Spring AI.
6. **HAL-FORMS** is in this plan.
7. **A nested body** gets no HAL-FORMS template (HAL-FORMS rule 6).
8. **HAL-FORMS** is on by default, since a client must ask for it.
9. **ARTIE and `If-Match`.** With a service that names only upstream HAL Schema Forms, ARTIE sends no `If-Match`
   unless it holds an ETag. With a HEART service it keeps sending what the HEART spec asks. A small change of its
   own in the artie module, red first, before the exhibit.

Still proposed, kept as written unless Josh says otherwise:

- The status mapping for MCP refusals.
- The names of the annotations and settings.

## Not in this plan

- A schema by URL into springdoc's live document.
- Bodies other than JSON (form data, multipart).
- Rungs 6 to 10 of the ladder.
