# Plan: link-forms-heart, a HEART ramp for stock Spring services

Status: idea, parked 2026-12-04 to revisit. Nothing built. Java 21 and later.

## The ask

One add-on jar, beside link-forms, that lets a stock Spring service (its own controllers, Spring HATEOAS)
climb toward HEART compliance one setting at a time.

## The shape

- **link-forms stays neutral.** It keeps the public-standards rungs of its own ladder: forms, springdoc
  schemas, HAL-FORMS, the MCP door, problem details, ETags, integrity, ALPS, shared cached sets. It never
  names HEART.
- **link-forms-heart adds only what HEART adds on top:** the HEART profiles, the `hr:` members, Rule 9, the
  409, 412 and 428 split, `Prefer` layering, the index, and the claim.
- **It depends on link-forms and heart-core.** heart-core already has the canonical JSON digests
  (`ContentAddress`, RFC 8785), the state ETags and the service index. Reuse them; don't copy them.
- **heart-spring stays as it is.** It serves services written the HEART way (`HeartResource` beans, no
  controllers). link-forms-heart is for services that already have controllers. The two share heart-core,
  not code paths.
- **Every switch is off by default.** The settings live under `linkforms.heart.*`, and each switch adds one
  thing.

## The claim

HEART's own rule (SPEC §6.2, §6.10.1): L0 alone is not conformance, and a server must not claim HEART
before it meets §6.2.

- The jar names a HEART profile (`heart-rise/hal-schema-forms`) only when the switches that §6.2 requires
  are all on. Until then, answers keep the upstream profile. That's an honest label: "serves the media type."
- At startup it logs which §6.2 items are met and which are missing.

## The switches, simplest first

Each name below is under `linkforms.`, so `heart.etag` means `linkforms.heart.etag`.

| # | Switch | What it adds | Spec | Needs the service? |
|---|---|---|---|---|
| 1 | `heart.enabled` | HEART mode: `Vary: Accept, Prefer, Accept-Profile`, the startup report | §6.1 | No |
| 2 | `heart.embedded-forms=false` | No forms on embedded resources; the client follows `self` to act | Rule 9 | No |
| 3 | `heart.etag` | A strong ETag per representation, a digest of its canonical bytes; 304 on `If-None-Match` | §6.1 | No |
| 4 | `heart.refusals` | RFC 9457 problems: 422 `invalid-input` for a body that fails validation (Spring gives 400), 403 kept for authorisation. Spring's 405 with `Allow` is already right | §6.2 | No |
| 5 | `heart.require-if-match` | 428 for an act sent without `If-Match` | §6.2 | No |
| 6 | `heart.credentials` | At startup, fail if no Spring Security; a 401 as a `not-authenticated` problem with `WWW-Authenticate` | §6.13 | Its security config |
| 7 | `heart.integrity` | `hr:integrity` on each form, `integrity` on the set (SRI over canonical JSON) | Rules 2, 10 | No |
| 8 | `heart.relations` | Form names as relations, and ALPS profiles at `/profiles/{name}`, from annotations or springdoc text | Rules 6, 7 | Titles, if it wants good ones |
| 9 | `heart.schemas-by-link` | L2's half: each schema at `/schemas/{digest}`, `immutable`, `Repr-Digest`; `Prefer: schema=link`, `Preference-Applied` | §6.4, Rule 3 | No |
| 10 | `heart.check-acts` | Before the handler runs: re-read the owner, 412 when its ETag moved, 409 when the act isn't offered now | §6.2, L4 | An owner per act (below) |
| 11 | `heart.sets-by-link` | L1: the affordance set at `/affordance-sets/{digest}`; `Prefer: forms=link` | §6.4, §6.5 | A shared cache when there's more than one instance |
| 12 | `heart.unavailable` | `hr:unavailable`: why an act is absent | §6.12 | A reasons bean |
| 13 | `heart.index` | A service index at the entry point, collections listed under `item` | §6.11 | Its collections |
| 14 | `heart.templated` | Targets as URI templates with `hr:templatePointers`, so one set serves many resources (L3) | Rule 1, §6.9 | A pointer per path variable |
| 15 | `heart.options` | `hr:options`: choices drawn from state | Rule 8 | Its choice sources |

With switches 1 to 5 and 9 to 11 on, §6.2 is met and the claim switches on. The rest add economy (14),
explanation (12), discovery (13) and choices (15).

## Why this order

- **1 to 5 are filters on bytes and headers.** No service code changes, and every instance computes the
  same answer.
- **6 to 9 are pure computation** over schemas and forms. Schemas don't depend on state, so they can be
  computed once at startup, on every instance alike. That's why schemas by link (9) come before sets
  by link (11).
- **10 and up need something only the service knows:** who owns an act, why something is absent, what its
  collections are, how its addresses map to its state.

## What makes sense

- One jar, off by default, one switch per behaviour, and a startup report. A team sees where it stands.
- Building on link-forms' neutral rungs. The work for teams that never want HEART is shared, not doubled.
- Reusing heart-core's digests, so the bytes match what heart-spring and ARTIE already check.
- The claim follows the switches, so nobody claims HEART by accident.

## What doesn't make sense, or not as a setting alone

- **Stale-write protection from a filter is a guard, not a lock.** The filter reads the owner, then the
  handler writes. Another write can land in between. The real check needs the service's own version
  (JPA `@Version`, or a version column). The jar can hand the expected ETag to the handler (an argument
  resolver), but the service has to use it. Say so in the README; don't sell switch 10 as a lock.
- **Who owns an act isn't in the request.** `/runs/1/assignment` belongs to `/runs/1`, but
  `/admin/runs/1/lock` doesn't follow that pattern. Default to the parent path, and let `@ActsOn` or a
  setting override it.
- **L1 sets need shared storage.** A set's address is a digest of bytes built from one resource's state.
  Another instance can't rebuild it from the address, so more than one instance means a shared cache
  (Spring Cache, Redis). That's operations work a setting can't hide.
- **Auth isn't the jar's job.** Spring Security owns it. The jar only checks that it's there and shapes
  the 401.
- **Out of this jar:** RISE (envelopes, callbacks), L6 reasoning (the client's), the CoAP binding.
- **Not a heart-spring replacement.** A new service written the HEART way should use heart-spring.

## A note on where it lives

link-forms, HAL-FORMS and the public-standards rungs can go to work on their own. link-forms-heart is the
piece that carries HEART. Keeping them as two jars keeps that line clean.

## Steps, when it starts

1. Facts: what heart-core can lend as is (`ContentAddress`, `StateETag`, `ServiceIndex`), and what's tied to
   `HeartResource`.
2. The module `heart/link-forms-heart`, red scenarios first, one switch per scenario table, MVC and WebFlux,
   Spring Boot 3 and 4.
3. Switches in the order above. Each one: scenarios, build, the startup report updated.
4. ARTIE walks the test service at each claim level, as it walks the lamp and the garden today.
5. The exhibit: the same two stock services, climbing.

## Open questions

- The name: `link-forms-heart`, or something that doesn't say link-forms.
- The settings prefix: `linkforms.heart.*`, or `heart.*`.
- Whether switch 10 ships before teams have a version column, or waits for one.
- Whether to build this before or after link-forms' own rungs 3 to 10.
