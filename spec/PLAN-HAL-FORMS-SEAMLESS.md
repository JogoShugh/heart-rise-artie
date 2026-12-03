# Plan: ARTIE and heart-mcp against any HAL-FORMS server

Status: proposed, 2026-12-03. Plan only; nothing built. One decision is Josh's, made 2026-12-03: the schema link
(§7). Every other "Decision" below is proposed until Josh agrees. It builds on spec/ideas/hal-forms-parity.md
(2026-10-19), which it replaces for HAL-FORMS, and sits beside spec/PLAN-SPRING-HATEOAS-UPGRADE.md (the other
direction: a Spring app upgraded to `_forms`) and spec/PLAN-HEART-MCP-ARTIE-BACKED.md (`heart_do`).

## The goal

A HEART client meets a HAL-FORMS server it has never seen, stock Spring HATEOAS above all, and works it by what
it offers:
- ARTIE scripted;
- ARTIE reasoning;
- heart-mcp under Claude Code;
- `artie generate` keeping the run;
- the kept script replaying with no model, guarded.

This needs no HEART profile, no ETag, no relations and no change to the server. Where the server gives less, the
client says what it can't do (stale protection, reasons for absence) rather than pretending.

## What exists

ARTIE reads HAL-FORMS today:
- **One model.** Templates become the same `AffordanceForm` that HAL Schema Forms produces, with a JSON Schema built
  from `properties` (client/artie/src/main/kotlin/heart/HalFormsTemplates.kt:13-20, 112-150). The template key is
  kept as the form's name (:17-19).
- **Lookups.** A link template becomes a GET form (:71-106, ab68e6bd). Methods are upper-cased (:119-120).
- **Sending.** A GET's or DELETE's fields go in the query (:35-46; ArtieClient.kt:86-95, 163-170).
- **After a write.** A 201's Location is the new resource (HttpBinding.kt:41-52; ArtieClient.kt:190-200). A body-less
  answer reads the resource again (ArtieClient.kt:198). A body-less DELETE holds it as gone (:175-177).
- **Negotiation.** A HAL-FORMS client asks `application/prs.hal-forms+json, application/hal+json;q=0.5` with the
  HAL-FORMS profile, and reads whichever dialect comes back (HttpBinding.kt:106-115; ArtieClient.kt:257-261).
  HAL-FORMS is always L0 (HttpBinding.kt:126-127; Dialect.kt:10).
- **No profile needed.** The HAL-FORMS media type alone lets controls be read (HeartResponseParser.kt:35-38). heart-ts
  does the same, and its README leaves that open (implementations/heart-ts/README.md:135-138).

The November 19 work, on HEART servers:
- 74a4e3d1: heart-core keys templates by relation, so one script runs in either dialect (SPEC §6, decided 2026-11-19).
- d18dc97f: choices under a pointer are inlined.
- 0c90b3e3: a hosted ARTIE asks in HAL-FORMS (`RELEASE_DIALECT`).
- d3c564bd: the release, walked once in HAL-FORMS, was replayed with no model.

That replay ran unguarded: its lock file pins no form (exhibits/merge-watch-release/hal-forms/release.pins.yaml:5-6,
`rung: L0`, `forms: {}`). LockWriter pins a form only when the capture holds its server integrity
(client/artie-cli/src/main/kotlin/heart/cli/generate/LockWriter.kt:34-39). HAL-FORMS has none.

Stock Spring:
- **The real example.** On 2026-11-02 ARTIE walked Spring HATEOAS's own affordances example, untouched (Spring Boot
  2.3.4, HATEOAS 1.1, commit c100c56), with workarounds (wild/fresh-run/LOG.md:16-35):
  - lower-case methods;
  - no target, profile or ETag;
  - 204 with no body;
  - and `If-Match: ''`, an empty validator Spring ignores (:19-22, :32).
- **The clone.** heart-sims serves it byte for byte, checked against the real example by SpringCloneTrace
  (heart/heart-sims/src/testFixtures/kotlin/com/artie/heart/sims/employees/StockSpring.kt:17-25).
- **Asked in HAL Schema Forms,** stock Spring answers its own JSON, with no forms (:24-25). A HEART client asking in
  HAL Schema Forms then holds data only (implementations/conformance/features/employees.feature:126-130).
- **Asked in HAL-FORMS,** it is walked by every affordance (:101-124).

Conformance:
- implementations/conformance/features/hal-forms.feature has 21 scenarios. Both ARTIE (client/artie/build.gradle.kts:154-160)
  and heart-ts (implementations/conformance/run.sh) run them.
- A template's `type` is a hint, so text for a number is sent (:99-115).
- A method's case is fixed (:165-177).
- No target means the resource (:156-163).

heart-mcp:
- It builds one ArtieClient, asking HAL Schema Forms at L2, for every bookmark (mcp/heart-mcp/src/main/kotlin/heart/mcp/HeartMcp.kt:184-201;
  heart-mcp-server/.../Main.kt:20-26, 43).
- It speaks stdio only (Main.kt:44).
- The model is never shown a target, method, validator or address (Views.kt:26-31). Schema `$id`s are stripped (:108-113).
- describe reads the service's profile, and explain reads `hr:unavailable` (HeartMcp.kt:156-167; ArtieClient.kt:138-155).

So against stock Spring today, heart-mcp sees data only and no acts.

## Gaps found reading the code

| # | Gap | Where |
|---|---|---|
| G1 | heart-mcp asks only HAL Schema Forms: stock Spring gives it data, no acts | HeartMcp.kt:190-194 |
| G2 | No pins in HAL-FORMS: a kept script runs unguarded, and nothing says so | LockWriter.kt:34; release.pins.yaml:6 |
| G3 | With no ETag, ARTIE sends `If-Match` empty and calls it "still conditional"; to Spring it is nothing | ArtieClient.kt:211-215; LOG.md:32 |
| G4 | `regex` becomes JSON Schema `pattern`, checked unanchored; HAL-FORMS means the HTML pattern, the whole value | HalFormsTemplates.kt:30; SchemaCheck.kt:72 |
| G5 | A template's `title` is dropped (the conformance scenario checks only content type and target) | HalFormsTemplates.kt:112-124; hal-forms.feature:179-185 |
| G6 | `prompt` becomes `description`, but heart-core writes a schema `title` as `prompt`: the round trip is lossy | HalFormsTemplates.kt:31; HalFormsProperties.kt:46 |
| G7 | `type` is dropped, so `artie generate`'s rule 6 can't write 91 for a number field | HalFormsTemplates.kt:141-145; UsedAffordances.kt:45-48 |
| G8 | A HAL-FORMS manifest has no curies and no `hr:unavailable`: describe and explain lose relations on HEART HAL-FORMS servers (read, not run) | HeartResponseParser.kt:46-47; Model.kt:29-36 |
| G9 | No target falls back to the request URL; HAL-FORMS says the self link | HalFormsTemplates.kt:113 |
| G10 | With both `inline` and `link`, ARTIE reads the link; HAL-FORMS says inline wins | Choices.kt:62-65 |
| G11 | `options.link` is read as JSON only; HAL-FORMS asks clients to read `text/csv` too | ArtieClient.kt:146-149 |
| G12 | Embedded items with no title (every Spring list) can't be told apart: follow takes the first | ArtieClient.kt:113-122; heart-script Heart.kt:145-166; Tools.kt:51-56 |
| G13 | Spring's create answers 204 with Location; only a 201's Location is a new resource, so the list is held | HttpBinding.kt:47-57; StockSpring.kt:34 |
| G14 | One client and one dialect for all of heart-mcp's bookmarks; stdio only | HeartMcp.kt:184-201; Main.kt:44 |
| G15 | The clone is Spring HATEOAS 1.1 (2021). Current Spring (3.1.2) also writes title, required, type, prompt, placeholder, options, min and max, and a target that differs from self. We have no clone of that | StockSpring.kt:17-20 |

## HAL-FORMS, as written (https://rwcbook.github.io/hal-forms/, last updated 2025-05-30, read 2026-12-03)

- **Status.** A working draft. Its media type is `application/prs.hal-forms+json`, and a client SHOULD send it in Accept (§2).
- **`_templates`** is REQUIRED. The only predefined key is `default`. A lone template SHOULD be keyed `default`, and with
  no `default` a client SHOULD take the first as the default (§3.2).
- **Template members.** `contentType` is optional; when missing or unrecognized, act as `application/json`. `method` is
  REQUIRED; empty or not understood "MUST be treated as an HTTP GET". `properties` is optional; when missing, no
  parameters. `target` is optional; blank or invalid, use the self link's href; with neither, the template SHOULD be
  ignored (§3.1 adds that a missing `_links` means self is the URL requested). `title` is optional, and the key MAY
  stand in for it.
- **Core property attributes.** `name` is REQUIRED; a property without one is ignored. Also `prompt` (MAY default to the
  name), `readOnly`, `regex` (the HTML5 pattern attribute), `required`, `templated` (`value` is a URI Template), and
  `value` (a string).
- **Additional property attributes.** `cols`, `max`, `maxLength`, `min`, `minLength`, `options`, `placeholder`, `rows`,
  `step`, and `type`. `type` is an HTML input type (hidden, text, textarea, search, tel, url, email, password, date,
  month, week, time, datetime-local, number, range, color); it "controls the data type", and an unknown one means text.
- **`options`:**
  - `inline`, or `link` (with `href`, `type` of JSON or `text/csv`, and `templated`);
  - inline wins when both are given;
  - `promptField` and `valueField` (default `prompt` and `value`);
  - `minItems`, `maxItems` and `selectedValues`.
- **Unknown members.**
  - In a link element, "clients SHOULD ignore any properties they do not understand" (§3.1).
  - For templates and properties the draft has no such sentence. It says attributes are optional and "MAY be
    ignored".
  - §7, "Extending the HAL-FORMS Document", allows extensions that remove nothing, break nothing, and add only
    OPTIONAL members. It warns that a later version may add members, so extensions should avoid clashes.
  - Implementers' own query parameters should carry "their own unique prefix" (§4).
  - So an extension member is allowed, not forbidden.

Spring HATEOAS (reference 3.1.2, read 2026-12-03, §4.2):
- **Methods** are still written in lower case (`put`, `patch`).
- **Keys.** The first affordance on a link is keyed `default`; the others take the affordance's name, by default the
  controller method's (`partiallyUpdateEmployee`).
- **`target`** is written only when it differs from the link the affordance hangs on.
- **`title`** comes from `rest-messages` (`_templates.<name>.title`).
- **Properties** carry `required`, `regex`, `min`, `max`, `minLength`, `maxLength`, `prompt`, `placeholder` and
  `options` (inline or remote), plus `type` derived from `@InputType`, validation annotations or the Java type.
- **ETags** are not written by Spring HATEOAS itself.

## 1. One model at the edge

**Decision:** every HAL-FORMS answer is normalized once, as it is parsed, into the `AffordanceForm` and JSON Schema
that HAL Schema Forms uses. Everything downstream runs on that one model and has no HAL-FORMS branch:
- `SchemaCheck`, choices, guards, the capture, `artie generate`, heart-mcp's views, and the reasoner.

Two exceptions stay: the query encoding of a GET or DELETE (mutate-action-URL), and the template digest (§5). When
the template links its schema (§7), the linked schema is the model and the derived one isn't made.

Templates map like this. A change from today is marked with its gap.

| HAL-FORMS | The form ARTIE holds | Today |
|---|---|---|
| key | `rel`; relation by §2 | same |
| `title` | `title` | dropped (G5) |
| `method` | upper case when it is a registered method name in any case; empty or unknown is GET (§3.2.2), noted once | any text upper-cased |
| `contentType` | `contentType`, `application/json` when missing or unrecognized | same |
| `target` | resolved against the base; when missing or invalid, the self link's href, else the URL read | the URL read (G9) |
| `properties` | `schema`: an object with `properties` and `required` | same |

Properties map like this:

| HAL-FORMS property | JSON Schema in the derived form | Today |
|---|---|---|
| `name` | the property's key; a nameless entry is ignored | same |
| `required` | listed in `required` | same |
| `prompt` | `title` (heart-core writes `title` as `prompt`) | `description` (G6) |
| `placeholder` | `examples: [placeholder]` | dropped |
| `readOnly` | `readOnly` | same |
| `regex` | `pattern: "^(?:regex)$"`: the whole value, as HTML matches it | `pattern: regex`, unanchored (G4) |
| `min`, `max`, `minLength`, `maxLength` | `minimum`, `maximum`, `minLength`, `maxLength` | same |
| `step` | `multipleOf`, for number and range only | dropped |
| `type` | `hr:inputType`, an annotation: never checked, read by generate's rule 6 (number or range, a number; checkbox, a boolean) | dropped (G7) |
| `value`, `templated` | `default`; a templated value is expanded from the state first | dropped |
| `options` | `hr:options` with the same members; inline wins over link; a `text/csv` link is read too | link wins (G10); JSON only (G11) |
| `cols`, `rows`, unknown members | not in the schema; still in the template digest (§5) | dropped |

**Decision:** `type` stays a hint for checking. The shared scenario that sends text for a number (hal-forms.feature:99-115)
keeps passing. `hr:inputType` only tells `artie generate` and heart-mcp's views what a value is.

## 2. Relation keying for plain servers

A HEART server keys templates by relation, with curies declared (74a4e3d1). A plain server's keys are names that
mean something only in one resource:
- Spring's `default` is a POST on the list and a PUT on an employee;
- its `deleteEmployee` is a method name.

**Decision:** deterministic rules, in this order:
1. A key that is an absolute URI, or a CURIE the answer's `_links.curies` declares, is that relation, expanded.
   HAL-FORMS manifests read curies, as HAL Schema Forms ones do (fixes G8).
2. Any other key is a plain name, local to the resource that offers it. A script and heart-mcp name it as written:
   `act("default", ...)`, `heart_act {"act": "default"}`. This is what HalFormsTemplates.kt:17-19 already does.
3. In a lock file, a plain key is pinned by key and method together: `default POST`, `default PUT`. That is the
   one pair Spring keeps apart. A HEART relation is pinned by relation alone, as now.
4. A tie: one run meets the same key and method with two different template digests, for example on two kinds of
   item. Both digests are pinned under that key. The generated line is marked `// review:` with both, as rule 5 of
   PLAN-SCRIPT-GENERATOR.md marks a tie. Nothing is guessed.
5. A key never becomes a relation by spelling. `default` stays `default`; it is not mapped to `item` or `edit`.

## 3. Stock quirks

| Stock behaviour | What the client does | Decision |
|---|---|---|
| Methods in lower case | §1's method rule | as above |
| No target | The self link, else the URL read (§1) | as above |
| No ETag | Sends **no** If-Match on an answer that names no HEART profile and gave no validator. The capture's guard records `ifMatch: none` and `stale: off`. heart-mcp's outcome says so. A HEART server always sends an ETag, so its behaviour is unchanged | fixes G3 |
| 204, no body | Reads the acted-on resource again (ArtieClient.kt:198) | unchanged |
| 204 with Location | Holds the acted-on resource, read again, and records the Location in the capture (`named`). RFC 9110 defines a new resource only for 201. Reaching the new item is a follow by state (§6, G12) | G13: recorded, not guessed |
| 201 with Location | The new resource (HttpBinding.kt:47-52) | unchanged |
| A DELETE answered 204 | Held as gone, not read (ArtieClient.kt:175-177) | unchanged |
| No profile | Controls are read by the media type alone. That settles heart-ts's open decision the same way: the media type defines the controls, unlike plain JSON | yes |
| describe, no profile | Says what the template itself says (its title and its properties' prompts), labelled "from the template". With none, as today (HeartMcp.kt:159) | yes |
| explain, nothing in `hr:unavailable` | "This service doesn't say why an act is absent" (HeartMcp.kt:165). Never a made-up reason | unchanged, worded |
| Absolute links | Followed as given | unchanged |

Stale protection off is said plainly in five places:
- the trace;
- the capture;
- the report;
- the lock file, as `stale: off` beside the rung;
- heart-mcp's act outcome: "acted; this service gives no version, so a change made by someone else since you
  looked would not be caught".

Two narrower protections are open items for Josh: `If-Unmodified-Since` from `Last-Modified`, and a best-effort
read-and-compare before acting.

## 4. Negotiation

**Decision:** a third way to ask, `auto`. It is the default for heart-mcp and for `artie run` with no `--dialect`.
The two explicit ways stay as they are, with their shared scenarios (hal-forms.feature:71-76).

1. A home document, when the service has one, says the dialect and rung (ArtieClient.kt:52-58). That is unchanged.
2. Otherwise `auto` asks `Accept: application/hal+json, application/prs.hal-forms+json;q=0.9` with the HAL Schema
   Forms profile. The dialect read is the one that comes back, by Content-Type and profile (ArtieClient.kt:257-261).
3. Stock Spring answers its own `application/hal+json` with no profile and no forms (StockSpring.kt:24-25), so q-values
   alone can't find its templates. That's why there is one more read, once per origin, at entry only. If the answer
   is `application/hal+json` and names no HEART profile, the client reads again asking HAL-FORMS first. If HAL-FORMS
   comes back, that origin is HAL-FORMS for the session. Otherwise it is data. The decisions log and the capture
   record it.
4. heart-mcp takes an override per bookmark: `HEART_DIALECTS=employees=hal-forms,garden=auto`, beside
   `HEART_BOOKMARKS`. `artie run --dialect` stays the override for scripts.

## 5. Guards for HAL-FORMS

**Decision:** a HAL-FORMS form's `integrity` is a client-made digest, so LockWriter, ScriptGuard and Repin work
unchanged:
- `sha256-` plus the Base64 SHA-256 of the RFC 8785 (JCS) canonical form of the template as received;
- with `target` and `title` set aside, and each property's `prompt` and `placeholder` set aside;
- unknown members are kept: a change the client doesn't understand is still a change.

It is set aside for the same reasons Rule 10 leaves out title and description (heart-core FormIntegrity.kt:3-8).
A HAL-FORMS target is a concrete address per resource (it can't be a template). Pinning it would make one
employee's PUT differ from the next one's.

heart-core already has a JCS implementation (ContentAddress.kt:12-23). The client uses the same canonicalizer, so
equal templates digest equally everywhere.

The lock file gains:
- `dialect: hal-forms` beside `rung: L0`. A run asked in another dialect stops before the first request, as a run at
  another rung does (LockFile.kt:34-36).
- `by: client` on each form pin whose integrity the client made.

`act` (FormAct.kt) stays as it is: a digest of the parsed form, so a server that reorders members or changes only a
target still matches.

The guard means what it means in HAL Schema Forms (ScriptGuard.kt:19-47):
- **lenient** refuses a template no longer offered or whose digest changed, unless only its act held, or, with
  `on-change: values`, unless what is sent fits;
- **strict** also refuses an unpinned relation.

When the template links its schema (§7), the schema's own integrity is pinned too, as `schemaRef` is for HAL Schema
Forms (UsedAffordances.kt:53).

## 6. heart-mcp

**Decision:** heart-mcp reads HAL-FORMS through ARTIE, with no HAL-FORMS code of its own.

1. **One client per bookmark.** Each has its own dialect (§4), so the garden and a Spring service can sit side by
   side (fixes G14's first half). heart_look switches clients. heart_back stays within one service.
2. **All six tools over HAL-FORMS:**
   - **look**, **act** and **back**, unchanged, on §1's model.
   - **follow** gains `where`: members of the embedded resource's state that must equal what is given, exactly one
     match (G12). Spring's list embeds employees with no titles. The model sees their state already (Views.kt:71-84)
     but can't pick Bilbo today. The DSL gets the same: `follow("employees", where = mapOf("firstName" to "Bilbo"))`.
     No match, or more than one, is refused with nothing sent.
   - **describe** and **explain**, honestly, per §3.
3. **No address reaches the model.** The views scan from heart-mcp's proof (no `href`, no path, no host, no `If-Match`)
   runs over HAL-FORMS answers too: `options.link.href`, `target`, Location.
4. **An act with no title** shows its key, as HAL-FORMS allows (§3.2.5). Whether views add an `effect` word from the
   method (reads, creates, replaces, changes, removes) is open for Josh. It tells a model that `deleteEmployee`
   removes, without showing a method.
5. **Later, separately: the HTTP transport.** MCP Streamable HTTP beside stdio, with the same six tools. It comes with
   a bearer credential at the door and one ArtieClient set per MCP session. This is what AgentCore Gateway needs
   (exhibits/controls-in-the-answer/slides/07-heart-mcp.yaml:42). It is its own step, after the proof over stdio.

## 7. A template links its JSON Schema (decided by Josh, 2026-12-03)

**Decision (Josh, 2026-12-03):**
- A HAL-FORMS template MAY carry an optional link to its JSON Schema, with that schema's integrity.
- Plain HAL-FORMS clients ignore it.
- heart-core writes it on every template it renders in HAL-FORMS.
- ARTIE and heart-mcp prefer it when it is there, check the bytes against its integrity (Rule 2), and pin that
  integrity.
- Without it, they derive the schema from `properties` (§1).

Either way, JSON Schema is the one model inside.

**What the HAL-FORMS draft allows.** It doesn't forbid this:
- §7 allows extensions that add only OPTIONAL members and break nothing.
- §3.1 tells clients to ignore link members they don't understand.

There is a gap for Josh to know about. The draft has no "ignore what you don't understand" sentence for template
members, only "MAY be ignored" for attributes. A client strict enough to reject an unknown template member would be
outside the draft's spirit, but not outside its letter. None was checked for this plan. Step 9 runs a stock HAL-FORMS
client (Spring HATEOAS's own, reading through `RestTemplate` or `WebClient`) against heart-core with the link, to see
that it's ignored.

**What changes elsewhere:**
- SPEC.md:22-23 says "Rather than extend HAL-FORMS, 0.5 serves it at L0 only". That wording gets amended to: HAL-FORMS
  stays L0, complete inline, and a template MAY link its schema.
- This is not the parked "H.E.A.R.T. profile of HAL-FORMS" (hacklog.md:941-952). There is no templated target, no
  layering and no shared forms document. The template stays whole for every plain client.
- Spring will never write the link on its own, so §§1-6 must be seamless without it.
- PLAN-SPRING-HATEOAS-UPGRADE.md could add it for free to the templates it keeps (`keep-templates`, :35), since that
  module builds each schema anyway.

**Precedence.** heart-core makes both the link and `properties` from one schema (HalFormsProperties.kt:6-12, "the
schema stays the authority"), so they agree. With another server, if they disagree, the linked schema governs what
ARTIE checks and sends. `properties` still feeds the template digest (§5).

**The member's name and shape are open; recommended:**

```json
"_templates": {
  "staff:hire": {
    "method": "POST",
    "properties": [ … as today … ],
    "hr:schema": { "href": "/schemas/5Qh…", "integrity": "sha256-…" }
  }
}
```

Why this shape:
- **`hr:` prefixed.** §7 warns that unprefixed names may clash with a later draft. `hr:` is the prefix HEART already
  uses for its own members (`hr:options`, `hr:templatePointers`).
- **An object with `href` and `integrity`,** the same shape as a HAL link with HEART's integrity member. heart-core
  already serves each schema, content-addressed, at `/schemas/{address}` (Layers.kt:23, 236).

Considered and not recommended:
- **`describedby` in the resource's `_links`.** One link per resource, not per template.
- **A `$schema`-style member.** That names a dialect, not a document.

We submit nothing to the HAL-FORMS repository ourselves.

## 8. Conformance

The shared suite is the contract. ARTIE and heart-ts run every new HAL-FORMS scenario. heart-cs takes them later,
from its own session, since it has its own gate.

New shared scenarios are in hal-forms.feature for §1, and in employees.feature for stock Spring, §§3, 4 and the
follow by state. Client-only scenarios stay in each client's own features (§10).

## 9. The proof

1. **The real example.** Spring HATEOAS's affordances example, untouched, at c100c56, on localhost:8097, as on
   2026-11-02. A clone of a current Spring HATEOAS (3.1.x) app goes beside it, checked by the same trace method as
   SpringCloneTrace, for title, required, type, prompt, options and target (G15).
2. **heart-mcp under Claude Code, headless.** Its only MCP server is heart-mcp, with
   `HEART_BOOKMARKS=employees=…/employees` in `auto`. The goal, in words: hire Samwise Gamgee as a gardener; give
   Frodo the role "ring bearer, retired"; then dismiss Frodo. No code about employees exists anywhere. Every answer
   is scanned for addresses, and there are none.
3. **`artie generate` keeps it:**
   - a script;
   - a lock file with `dialect: hal-forms`, `rung: L0`, `stale: off`, and `default POST`, `default PUT` and
     `deleteEmployee DELETE` pinned by template digest.
4. **A replay with no model** against a reset service makes the same requests in the same order (a capture
   comparison).
5. **A changed template is caught before anything is sent.** This uses the clone, switched to a changed mode, as the
   real example can't be edited without touching it:
   - a new required field on `default PUT`: lenient stops before sending;
   - a reworded prompt: goes on;
   - `deleteEmployee` gone: stops, not offered.
6. **The same against the garden in HAL-FORMS from heart-core,** with `hr:schema`. The schema integrity is pinned, and
   a changed schema stops the replay.
7. **A report** at docs/reports/hal-forms-seamless/, by the heart-run-report skill. Each run is shown line by line,
   with the lock file and what stale protection off means.

## 10. Work, in TDD order

Each step starts with its scenario, red and logged (BDD_RUN FAIL, failing on behaviour, not on compiling), before any
src/main edit. Gherkin is written in tables (bdd-gates; ~/repos/bdd-gates-skill/SKILL.md).

1. **The template, read whole** (§1; G4, G5, G6, G7, G9, G10, G11). Red: new rows in hal-forms.feature.
2. **Honest about staleness** (§3; G3). Red: employees.feature, stock Spring, "the act carried no If-Match", and
   client/artie script-capture.feature, "the step's guard says stale protection is off".
3. **Auto negotiation** (§4). Red: employees.feature, "a client asking in either dialect".
4. **Follow by state** (§6.2; G12). Red: employees.feature and client/artie embedded.feature.
5. **Keys and pins** (§2; G13 in the capture). Red: client/artie-cli generate.feature, the lock file table.
6. **The template digest and the guard** (§5). Red: client/artie script-guard.feature, and artie-cli run.feature for
   the dialect in the lock file.
7. **Curies and reasons in HAL-FORMS manifests** (G8; §3 describe and explain). Red: client/artie
   explaining-absence.feature and form-relations.feature.
8. **heart-mcp** (§6; G1, G14). Red: mcp/heart-mcp/src/test/resources/features/mcp-hal-forms.feature, against the
   clone. The gate doesn't watch `mcp/` yet (mcp/PROOF.md:368). Whether to add it is Josh's call. The order is kept
   either way.
9. **The schema link** (§7). Red: heart-core HAL-FORMS rendering features, then a shared hal-forms.feature scenario,
   "a template's linked schema governs", then the client. SPEC.md:22-23 is amended in the same commit as the
   heart-core feature.
10. **The proof runs and the report** (§9).
11. **The HTTP transport** (§6.5), as its own small plan, after step 10.

Sketches (names and steps to settle when each is written):

```gherkin
Scenario Outline: A template's members become the form a client checks: <case>
  Given the build service's job "nightly" has the HAL-FORMS parameters <properties>
  And a HAL-FORMS client with the build service's credential
  When it enters the job "nightly"
  And it tries to submit "build" with <body>
  Then it was refused as "outside-schema" before sending, with the one violation "<violation>"

  Examples:
    | case                            | properties                                  | body          | violation       |
    | a regex matches the whole value | [{"name": "s", "regex": "[0-9]{2}"}]        | {"s": "123"}  | /s pattern      |
    | a step for a number             | [{"name": "n", "type": "number", "step": 5}] | {"n": 7}      | /n multipleOf   |

Scenario Outline: What a template says is kept: <case>
  Given the build service's template "build" is <template>
  And a HAL-FORMS client with the build service's credential
  When it enters the job "nightly"
  Then the form "build" has <member> "<value>"

  Examples:
    | case                         | template                                                       | member          | value          |
    | its title                    | {"method": "PUT", "title": "Configure"}                        | title           | Configure      |
    | a prompt is the field's title | {"method": "PUT", "properties": [{"name": "s", "prompt": "Size"}]} | field title of s | Size          |
    | an unknown method is a GET   | {"method": "frobnicate"}                                       | method          | GET            |
    | no target is the self link   | {"method": "POST"}                                             | target          | /jobs/nightly  |
    | inline wins over a link      | {"method": "PUT", "properties": [{"name": "s", "options": {"inline": ["a"], "link": {"href": "/labels"}}}]} | choices of s | a |

Scenario Outline: A client asking in <asking> meets <service>
  Given the employees service answers as <service>
  And a client asking in <asking> at rung L0 for the employees service
  When it enters the employees of the employees service
  Then the representation is in <dialect>
  And it read the entry <reads> times

  Examples:
    | asking             | service                    | dialect          | reads |
    | either dialect     | a HEART service            | HAL Schema Forms | 1     |
    | either dialect     | stock Spring HATEOAS       | HAL-FORMS        | 2     |
    | HAL Schema Forms   | stock Spring HATEOAS       | data only        | 1     |

Scenario Outline: An embedded resource is followed by its state: <case>
  Given the employees service answers as stock Spring HATEOAS
  And a client asking in HAL-FORMS at rung L0 for the employees service
  When it enters the employees of the employees service
  And it tries to follow "employees" where "firstName" is "<name>"
  Then <outcome>

  Examples:
    | case       | name    | outcome                                                     |
    | one match  | Bilbo   | the state's "role" is "burglar"                             |
    | no match   | Gandalf | it was refused before sending: no employees where firstName is Gandalf |

Scenario: A run kept from stock Spring pins each template by key and method
  Given a capture of the employees goal against stock Spring HATEOAS
  When artie generate writes the script
  Then the lock file is at rung L0, in HAL-FORMS, with stale protection off
  And the lock file pins these forms
    | key            | method | by     |
    | default        | POST   | client |
    | default        | PUT    | client |
    | deleteEmployee | DELETE | client |

Scenario Outline: A script kept from stock Spring meets a changed template: <change>
  Given the employees script kept from stock Spring, with its lock file
  And the employees service answers as stock Spring HATEOAS, changed: <change>
  When the script runs with the guard "<guard>"
  Then <result>

  Examples:
    | change                                 | guard   | result                                              |
    | nothing                                | lenient | every act is sent                                   |
    | a reworded prompt on "default" PUT     | lenient | every act is sent                                   |
    | a new required field on "default" PUT  | lenient | it stops before sending "default": changed          |
    | "deleteEmployee" gone                  | lenient | it stops before sending "deleteEmployee": not offered |

Scenario Outline: heart-mcp works stock Spring with its six tools: <tool>
  Given heart-mcp with the bookmark "employees" in auto
  And the employees service answers as stock Spring HATEOAS
  When the host calls <tool> with <arguments>
  Then the outcome is "<kind>"
  And no answer holds an address

  Examples:
    | tool         | arguments                                                           | kind    |
    | heart_look   | {"service": "employees"}                                            | read    |
    | heart_act    | {"act": "default", "fields": {"firstName": "Samwise", "lastName": "Gamgee", "role": "gardener"}} | acted |
    | heart_follow | {"rel": "employees", "where": {"firstName": "Bilbo"}}               | read    |
    | heart_explain | {"act": "deleteEmployee"}                                          | read    |
```

## Open for Josh

1. **Stale protection on servers with no ETag:** `If-Unmodified-Since` from `Last-Modified`, a best-effort
   read-and-compare, or neither, saying it's off.
2. **An `effect` word in heart-mcp's views,** from the method, for acts with no title (§6.4).
3. **The schema link's member name and shape** (§7). Recommended: `"hr:schema": {"href", "integrity"}`.
4. **Watching `mcp/` with the TDD gate** (§10.8). It's your change to make, not mine.
5. **A clone of current Spring HATEOAS (3.1.x)** beside the 2021 one (G15), or the 2021 one alone.
6. **`auto` as the default for `artie run`,** or only for heart-mcp.

## Out of scope

- HAL-FORMS beyond L0: no layering, no shared forms documents, no templated targets (SPEC.md:22-23, 321).
- HAL-FORMS's standalone form documents and their query parameters (`_hkey`, `_htarget`, `_hsource`), which no
  server here serves.
- Writing anything to the HAL-FORMS repository or to Spring HATEOAS.
- heart-cs, until its own session takes the shared scenarios.
