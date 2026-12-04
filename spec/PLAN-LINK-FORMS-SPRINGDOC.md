# Plan: link-forms with opt-outs, springdoc schemas and an MCP door

Status: proposed, 2026-12-04. The MCP door, the opt-outs and the ladder were added the same day, at Josh's request.
Plan only; nothing built. Every "Decision" below is proposed until Josh agrees. It builds on heart/link-forms
(commits f11e5efe to 4a90a040) and its exhibit, exhibits/link-forms.

Java 21 and later only. Nothing here targets or tests Java 17.

## The goal

A Spring team adds link-forms and switches on only what fits what it already has:

1. **Opt-outs.** Any act can be kept out of forms, out of MCP, or both, by annotation or by setting.
2. **springdoc schemas.** A team that publishes OpenAPI with springdoc gets forms whose bodies match its Swagger UI.
3. **An MCP door.** A team on Spring AI's MCP server gets two fixed tools, look and act, named as heart-mcp names
   them, that carry the same links and forms. Agents learn what they can do now from each answer, not from a list of every operation.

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
- **ARTIE.** It validates bodies with optimumcode json-schema-validator 0.5.4. It follows a `$ref` in a form's
  schema as a link to fetch only in HEART's shared layers (L2, `SharedLayers.kt`), so a pointer inside an L0
  form stays part of the schema. Not yet tested: a form with `$defs` through ARTIE's validator and everywhere
  ARTIE reads a form's fields.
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

These come first. The other two parts add ways to reach an act, so the way to keep one out comes before them.

### Two scopes

- **No form.** The act gets no form anywhere. MCP cannot perform it, and springdoc's matching MCP tool is excluded.
- **No MCP.** The act keeps its form for HTTP clients. MCP cannot perform it, and springdoc's matching MCP tool is
  excluded.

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
   springdoc tools. One opt-out then covers forms, the MCP door and springdoc's tools.

The names above are proposals. Rename them freely.

## springdoc schemas

### What a form gets

springdoc's document, for a reassign act whose body holds two contacts of one type:

```json
"/runs/{id}/reassign": { "post": { "requestBody": { "content": { "application/json": {
  "schema": { "$ref": "#/components/schemas/Reassign" } } } } } },
"components": { "schemas": {
  "Reassign": { "type": "object", "required": ["owner"], "properties": {
    "owner": { "type": "string", "minLength": 1, "description": "Who takes the run over", "example": "Lee Park" },
    "note": { "type": "string", "maxLength": 200, "nullable": true },
    "contact": { "$ref": "#/components/schemas/Contact" },
    "backup": { "$ref": "#/components/schemas/Contact" } } },
  "Contact": { "type": "object", "properties": { "name": { "type": "string" }, "team": { "type": "string" } } }
} }
```

The form's schema:

```json
"schema": {
  "$schema": "https://json-schema.org/draft/2019-09/schema",
  "title": "Reassign a run",
  "description": "Hand the run to someone else. Only an unfinished run can be reassigned.",
  "type": "object", "required": ["owner"],
  "properties": {
    "owner": { "type": "string", "minLength": 1, "description": "Who takes the run over", "examples": ["Lee Park"] },
    "note": { "type": ["string", "null"], "maxLength": 200 },
    "contact": { "$ref": "#/$defs/Contact" },
    "backup": { "$ref": "#/$defs/Contact" }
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
8. **Read once.** The document is read the first time a client asks for forms, then kept until the service
   restarts.

### Setting

`linkforms.schemas`: `springdoc` or `generated`. The default is Decision 1.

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

- `state` is the resource's own members: no `_links`, `_forms` or `_embedded`.
- `acts` lists only what is offered now and open to MCP. An act opted out of MCP is not listed.
- Each embedded resource has its rel, title, address and state.
- `outcome` comes after act, never after look.
- heart-mcp shows each schema once per session. The door holds no session, so it repeats schemas. Rung 9 of the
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

heart-mcp's other kinds, `stale` and `rule-refused`, need ETags (rung 6) and reasons (rung 5) first.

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

- `linkforms.mcp.enabled`: the default is Decision 4.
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

### springdoc schemas

3. **Facts, in test code only.** The springdoc version for each Spring Boot line, and how link-forms reads the
   document springdoc serves, in process, on MVC and WebFlux, on both springdoc lines.
4. **The test service.** The test workflow gets springdoc's `@Schema` descriptions and examples, operation
   summaries, a shared type (two contacts), a type that contains itself (a comment with replies) and a nullable
   field.
5. Scenarios, red, in link-forms (Spring Boot 3, springdoc 2):

   | Scenario | Shows |
   |---|---|
   | reassign's form carries springdoc's description and example for `owner` | annotations carry over |
   | reassign's schema has the operation's summary as title and its description | descriptions for models |
   | two contacts point to one `Contact` in the form's own `$defs` | shared definitions |
   | no `$ref` in any form starts outside `#/$defs/` | each form stands alone |
   | a comment's replies point to the comment; a validator accepts a good nested body and refuses a bad one | self-containing types |
   | the nullable note accepts null, with springdoc in 3.0 mode and in 3.1 mode | one schema version |
   | `linkforms.schemas=generated` gives today's schema | the switch |
   | an act springdoc doesn't list gets what Decision 2 says | the gap |

   The validator in the tests is the one ARTIE uses. The existing features keep covering a service without
   springdoc.
6. **Build it.** The schema source sees the operation; a springdoc reader; the translation; auto-configuration
   switched on by springdoc's presence and the setting. Then `:link-forms:check`.
7. **Spring Boot 4.** The same scenarios in link-forms-boot4 on springdoc 3.
8. **ARTIE.** A form with `$defs` through ARTIE's validator and everywhere ARTIE reads a form's fields. If ARTIE
   misses a field behind a pointer, that is a red scenario in the artie module, then the fix.

### The MCP door

9. **Facts, in test code only.** The Spring AI version for each Spring Boot line; how a tool's request carries
   the caller's identity into the service; an MCP client for the tests.
10. Scenarios, red, through an MCP client:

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
    | with springdoc's MCP module on, forms name their tools and excluded acts have none | beside flat tools |

11. **Build it,** in its own module, `link-forms-mcp` (Decision 5). Then the same scenarios on Spring Boot 4.

### The exhibit and READMEs

12. **The exhibit.** The two stock Java services, on 3.5.16 and on the 4.0.0 copy, get springdoc, an opt-out
    and Spring AI's MCP server:
    - curl: the body schema from springdoc's `/v3/api-docs` beside the form's schema for the same act;
    - ARTIE: the four scripts again, plus one sending nested contacts and one refused by a nested limit;
    - MCP: an MCP client's walk through look and act, then an agent's, given only the service's MCP address.
13. **READMEs.** The library's and the exhibit's.

## The ladder

Each rung is one opt-in. A client asks for it, the answer says it applied, and nothing changes for any other
client. Each uses an existing standard, as the H.E.A.R.T. profile does, so the library adds them under neutral
names.

1. Nothing changes unless a client asks. Done.
2. Forms beside the links a service already returns. Done.
3. Schemas from springdoc. This plan.
4. The MCP door. This plan.
5. Why an act is not offered: problem details (RFC 9457).
6. Stale-write protection: ETag and `If-Match` (RFC 9110).
7. Integrity, so clients can pin forms and catch drift: Subresource Integrity, `Repr-Digest` (RFC 9530).
8. What each relation means: ALPS profile documents.
9. Shared form sets, cached (RFC 9111).

How each rung is asked for is decided at that rung.

## Decisions for Josh

1. **springdoc schemas on by themselves, or asked for?** Proposed: on by themselves when springdoc is present,
   off with `linkforms.schemas=generated`. That keeps "add the jar, nothing else".
2. **An act springdoc doesn't list** (hidden with `@Hidden`, or left out of every group). Proposed: the generated
   schema, as today. The link is offered either way, and a form beside it helps more than none. Against: a team
   that hid an act from its docs may not want its body described. Either way, `@NoForm` keeps it out.
3. **One jar or two for springdoc?** Proposed: the same jar, if one way to read springdoc works on springdoc 2
   and 3. Otherwise a small add-on jar, `link-forms-springdoc`.
4. **The MCP door on by itself, or asked for?** Josh said on by default is fine. Proposed instead: off until
   `linkforms.mcp.enabled=true`. act lets an agent change data, and springdoc made its own MCP module off by
   default for the same reason.
5. **Where the MCP door lives.** Proposed: its own jar, `link-forms-mcp`, so link-forms doesn't pull in Spring AI.
6. **HAL-FORMS too?** Spring HATEOAS teams, and Adib's demos, use HAL-FORMS `_templates`. ARTIE already reads
   them. Proposed: not in this plan; decide after the MCP door.

## Not in this plan

- A schema by URL into springdoc's live document.
- Bodies other than JSON (form data, multipart).
- Rungs 5 to 9 of the ladder.
