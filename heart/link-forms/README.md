# link-forms

Forms beside the links a HAL service already returns, for a client that asks for them.

A Spring service that speaks HAL already decides which links a resource carries in its current
state: a failed step has `restart`, a running one has `cancel`. link-forms adds how to follow each
one: its method, its target, and the JSON Schema of what to send. The forms follow upstream
[HAL Schema Forms](https://github.com/jbadeau/hal-schema-forms). Nothing here names HEART.

## Use

Add the jar. Nothing else changes: no annotation, no controller change, no setting needed.

- Spring Boot 3 or 4, Spring MVC or Spring WebFlux. Built against 3.3.4; the features run on 3.3.4 here,
  and on 4.0.0 in `link-forms-boot4`, which puts this same jar in a Spring Boot 4 service.
- Spring HATEOAS is not required. Any HAL a handler writes works.

A client asks by naming the profile, either way:

```
curl -H 'Accept-Profile: <https://github.com/jbadeau/hal-schema-forms>' http://localhost:8080/runs/1
curl -H 'Accept: application/hal+json;profile="https://github.com/jbadeau/hal-schema-forms"' http://localhost:8080/runs/1
```

A client that doesn't ask gets the answer the service always gave, plus `Vary: Accept, Accept-Profile`.

## What an answer gets

For a client that asks, each resource object in a HAL answer (`application/hal+json`; plain JSON
only when opted in, below) (the top one and every one in
`_embedded`) gets `_forms`, one form per link that leads to an act, keyed by the link's rel:

```json
"_forms": {
  "restart": {
    "_links": { "target": { "href": "http://localhost:8080/runs/1/steps/unit-tests/restart" } },
    "method": "POST",
    "contentType": "application/json",
    "schema": { "type": "object", "additionalProperties": false }
  }
}
```

- **Which links get a form.** A link on this service whose target answers one unsafe method
  (POST, PUT, PATCH, DELETE) and no GET. A link to read (`self`, `log`), a templated link, and a
  link to another host get none.
- **The service decides what is offered.** Forms are only ever written beside links the service
  already put there, so a step that has no `restart` link has no `restart` form.
- **The schema** is generated from the handler's `@RequestBody` type (out of any `Mono`, `Flux` or
  `HttpEntity`), JSON Schema 2019-09: Jackson's property names, Jakarta Validation's limits
  (`@NotBlank` makes a property required, `@Size(max = 200)` a `maxLength`). Lombok and records
  work, as they are plain fields to the generator. An act with no body gets an empty object schema.
- **The answer names its profile** three ways: the `profile` parameter of `Content-Type`, a
  `Link: <...>; rel="profile"` header, and `_links.profile`.

## HAL sent as plain JSON

Only an answer sent as `application/hal+json` gets forms by default. Plain `application/json` doesn't say
it is HAL, and a `_links` key there may mean something else. A service that sends HAL as plain JSON opts
in, by path or by handler:

- `linkforms.plain-json.paths`: path patterns, such as `/runs/**`. For every answer, write `/**`; nothing
  is assumed.
- `@PlainJsonForms` on a handler method, or on a controller for all its handlers.
- `linkforms.plain-json.exclude-paths`: path patterns kept out, whatever opts them in.

Stock WebFlux answers a client that names no media type with plain JSON. Such a client should send
`Accept: application/hal+json`.

## Keeping an act out

Mark a handler method, or a whole controller, with `@NoForm`. Its links stay, since they're the
service's to give, but no form goes beside them. Settings can keep acts out too (below). Exclusions
add up, and no setting brings back an act an annotation keeps out.

This is not access control. A client can still send the request. Protect an act with Spring Security.

## Settings

None is needed.

| Property | What it does |
|---|---|
| `linkforms.methods.<rel>` | For a link whose target answers more than one act, the method its rel means, such as `linkforms.methods.discard=DELETE`. |
| `linkforms.exclude.rels` | Rels whose links get no form, such as `linkforms.exclude.rels=discard`. |
| `linkforms.exclude.operations` | Operations that get no form, each a method and a path pattern as the controller maps it, separated by commas, such as `POST /admin/**, DELETE /runs/{id}`. |
| `linkforms.plain-json.paths` | Path patterns whose plain `application/json` answers get forms, such as `/runs/**`. None by default. |
| `linkforms.plain-json.exclude-paths` | Path patterns whose plain JSON answers never get forms, marked `@PlainJsonForms` or not. |
| `linkforms.profile` | The profile forms follow, by which a client asks and an answer names. Defaults to upstream HAL Schema Forms. |

## Not yet

- MVC async handlers (`DeferredResult`, `Callable`) and WebFlux functional endpoints (`RouterFunction`) get no forms.
- A rel with an array of links gets no forms.
- A link built from a public base URL that differs from the host the request arrived at is treated as another service's.
- Schemas are inline in every form; there is no shared schema by URL, no integrity hash, and no form title.
- The ETag a service sets is left as it is, so `If-Match` still matches the service's own value.

## Build and test

```
cd heart
JAVA_HOME=$HOME/.sdkman/candidates/java/21.0.12-graal ./gradlew :link-forms:check
```

The features (`src/test/resources/features/link-forms.feature`) run against a workflow service
written as stock Spring, once on MVC and once on WebFlux, through a plain HTTP client.
