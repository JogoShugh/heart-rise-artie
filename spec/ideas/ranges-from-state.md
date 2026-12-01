# Idea: ranges from state, inside `hr:options`

**Status:** idea, 2026-11-30. Raised while auditing Starborn's frost-night forms. No code, no spec text.
Decided 2026-12-01: ranges go inside `hr:options` (question 1 below), not a keyword of their own. Now in
`spec/HAL-SCHEMA-FORMS-HR.md` Rule 8, "Ranges", with `{name}` for another field (question 2); numbers only for now
(question 3 stays open).
The proposal page with use cases and a replay walkthrough: https://claude.ai/artifact/7mCi8cjHp8krkAocTHNkxP

## The gap

A schema's `minimum` and `maximum` are fixed numbers. A form is shared by every resource in the same state and
cached for a year (SPEC §6.9), so it cannot carry one bed's column count or one stretch's last column. Today a
bound that depends on state lives in one of three places, none of which a client or a model sees before acting:

- a bespoke parser (starbornag's `Location.read`: "D9 is outside the bed: it has rows A to D and columns 1 to 8");
- a `rule-refused` 422 on arrival (server-spring: "The bed would be waterlogged: at most 510 ml now");
- literal bounds written into each answer, which gives up sharing (starbornes' go-to-column forms).

`hr:options` (HAL-SCHEMA-FORMS-HR Rule 8) already solves this for values that can be listed. It does not for a
continuous range, and it cannot say that one field is no less than another.

## The sketch

A `range` member of `hr:options`, in place of `pointer` or `link`, whose bounds are pointers or another field:

```json
"first": { "type": "integer",
  "hr:options": { "range": { "minimum": "/bare/{stretch}/first", "maximum": "/bare/{stretch}/last" } } },
"last":  { "type": "integer",
  "hr:options": { "range": { "minimum": "{first}", "maximum": "/bare/{stretch}/last" } } },
"milliliters": { "type": "integer", "minimum": 1,
  "hr:options": { "range": { "maximum": "/waterRoom" } } }
```

- **Bounds:** each of `minimum`, `exclusiveMinimum`, `maximum`, `exclusiveMaximum` is a JSON Pointer into the owning
  resource's state (a Level 1 template over the form's other fields allowed, as for `pointer`), or `{name}` alone,
  the value of the form's field `name`. A bound left out is the schema's own, if any.
- **Sharing:** the schema holds only where the bounds are, so it stays the same bytes for every resource in the same
  state, as with `hr:options` today.
- **Enforcement:** the server computes the bounds from the state the act's `If-Match` matched and refuses a value
  outside them with 422 `invalid-input` at the field, "not one of the choices now", as for listed choices.
- **Clients:** a client resolves the bounds before sending and refuses a value outside them, sending nothing. ARTIE
  shows the model the resolved bounds as `minimum` and `maximum` in the shown schema.
- **HAL-FORMS:** rendered per resource as the property's `min` and `max`, as listed choices are rendered as `options`.
- **Resolving to nothing:** a bound that resolves to nothing, or to something other than a number, gives no value:
  the client SHALL NOT send a form whose required property then has no legal value.

## Why inside `hr:options`

It is the same idea as listed choices, the legal values now, from state, enforced by the server against the matched
state. It reuses the same resolver (`client/artie/src/main/kotlin/heart/Choices.kt`, heart-core `Options.kt`), the
same refusal and the same HAL-FORMS path. A keyword of its own (`hr:range`) is the alternative.

## To decide

1. Inside `hr:options`, or a keyword of its own.
2. Whether `{first}` alone is clear enough for "another field's value", or needs its own member (`field: first`).
3. Dates and times as well as numbers (`format: date-time`), for "not before the bed was prepared".
4. The OpenAPI twin: prose plus an `x-heart-options` extension, as for listed choices.
