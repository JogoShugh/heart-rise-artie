# Idea: one resource, many faces — and the way out (or up) that it opens

**Status:** idea, 2026-12-09. Raised by the author from his phone: "a 30,000 foot view of where we can go with HEART
and RISE and all the little projects", how to use it as a personal catapult out of AIG or inside it, and "what's
better, client-side code on demand or server-rendered right-sized hypermedia decoupled from the API-shaped HEART
resource?" Nothing to build yet. Builds on [html-dialect-for-people.md](html-dialect-for-people.md).

## In one sentence

Keep the HEART resource as the single truth, give it a face for each kind of reader (data and forms for agents and
scripts, server-rendered HTML for people, a small generic script where a person needs something richer), and sell
that as "make the APIs you already have safe for agents, without rewriting them."

## Where it stands

One idea, tried many ways: the answer tells the client what it can do next, so the client never needs the API by
heart. Fielding said so in 2008; most of the industry built the other thing. So far it runs in:

- the HEART library and its TCK, on Kotlin and Spring;
- ARTIE, a client that walks any HEART service, scripted or reasoning, and keeps a script so later runs need no model;
- the gateway in front of GitHub and GitLab: our own controls in front of a service we don't control;
- Merge Watch: a release flow with real Jenkins, promoted by following links;
- heart-cs, which shows it isn't one language's trick;
- the square-foot garden, a domain far from software;
- spring-hateoas-links-forms, public since 2026-12-07: one jar adds forms to any Spring HAL service, with HAL-FORMS
  and an MCP door, look and act, for agents.

## The UI question: not either-or

One resource, several representations, chosen by content negotiation:

- **An agent or a script** asks for HAL with forms and gets the state and the acts it may take now.
- **A browser** asks for HTML and gets the same resource rendered on the server: the same links and forms as buttons
  and inputs, the illegal ones absent or greyed with a reason. It can't drift from the API, since both come from one
  resource and one legality decision. That is the right-sized hypermedia, and htmx is enough to drive it.
- **A richer screen** gets code on demand, but generic code: one small script that reads any form and draws it, a
  generic client, never a single-page app written against one API's shape.
- **Both at once**, when wanted: the HTML page carries the resource itself inside it (a `script` element of type
  `application/hal+json`), or links to it with `rel="alternate"`, so a person and an agent read the same response.

Server-rendered first, generic code on demand where richness pays, bespoke clients never.

## The catapult

**Inside AIG.** links-forms is the wedge. The workflow engine there already speaks HAL on Spring and already has a
restart link. One jar, no change to a handler, and its answers carry forms; add the MCP door and an agent can drive it
and can't step outside what the run allows now. Small, low-risk, AI headline. Do it on one internal service, measure
it (calls, mistakes, tokens, time to a new act), and show it. The HTML face is the second demo: the same service,
usable by a person in a browser, for free.

**Outside.** The same story as a public profile: the open-source library, the talk series (Overheard at Riverside,
Rest then RISE, Destroy Bespoke), the posts. The niche: existing APIs made safe for agents by hypermedia, with working
code and numbers behind it. That reads as staff-architect or consulting work, and few people can show it running.

## Open questions

- Which internal AIG service is the first demo, and who would see it?
- The HTML face: in links-forms (any Spring HAL service), in HEART only, or both?
- One generic form-drawing script: a web component, shipped beside the library?
- Which talk carries the agent pitch first?
