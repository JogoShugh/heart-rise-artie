# Idea: the Bitter Lesson comes to agent harnesses — what it says to HEART, ARTIE and MCP

**Status:** idea, 2026-12-09. Raised by the author with the paper "Freehand: The Bitter Lesson Comes to Agent
Harnesses" (Microsoft Research Asia and others; code at https://github.com/microsoft/FreeHand). Asked: draw the
parallels to HEART, the lessons for HEART and ARTIE, and "torch MCP along the way for its slow path to simply
reinventing HTTP". Nothing built.

## The paper in five sentences

A harness is the loop around a model: it sends context, runs the model's actions, and returns what it sees. Today's
harnesses decide a lot for the model before it has seen the task: a prescribed workflow, twenty-odd wrapped tools
(MCP among them) in a 5K–15K-token prefix sent every turn, fixed timeouts, and compaction at a fixed threshold.
Freehand keeps the loop and hands those decisions back: one `bash(command, timeout_s)` tool, the transcript as a file
the model may edit, a one-line meter of context, tokens, cost and time after each turn, and a 200-word prompt that
describes the runtime and prescribes nothing. On frontier models it beat every first-party harness in all 11 settings,
by 5.1 points on average at 49% lower cost, and ran faster. On weaker models the heavy harnesses won again: presets are
a crutch for weak models and a cage for strong ones.

Its last line on safety is the one that matters most here: how to solve a task is the model's to decide, but
boundaries (permissions, sandboxing, budgets) belong to the environment, not to prompt rules.

## Where HEART already stands with the paper

**One general primitive, not a tool per operation.** Freehand's whole action space is a shell. HEART's whole action
space is the uniform interface: read a resource, follow a link, submit a form. The MCP door in links-forms is two
tools, `look` and `act`, for any service, and doesn't grow with the API. A per-endpoint MCP tool suite is exactly the
"specialized tools" the paper measures as score loss and cost inflation: a static prefix paid every turn, and a model
anchored to a vocabulary someone fixed in advance.

**Decisions from in-task evidence, not presets.** The paper's core claim is that a decision made before the task loses
to one made with the evidence the task produces. HEART puts that evidence in the answer: which acts are legal now, for
this run, in this state. A static tool list is a preset; a form in the answer is evidence.

**Boundaries in the environment, not in the prompt.** This is the paper's own conclusion, and it is HEART's founding
move. The server says what may be done now and refuses the rest; the client, model or script, decides how to get to
the goal. "Controls in the answer" and "our own controls in front of what we don't control" are this sentence,
written for APIs. A frontier model behind a HEART gateway needs no prompt rule telling it not to merge an unreviewed
pull request: the merge form isn't there.

**The model writes scripts instead of chaining calls.** Freehand's models ran task-specific scripts in 85% of calls on
one benchmark, against half that with Codex's tools. ARTIE's goal-to-script work is the same instinct, one step
further: write the script once, from the links, and run it later with no model at all.

**Waiting, not polling.** A fixed 30-second timeout turned one wait into 334 polls and twelve times the cost. HTTP
already lets the caller choose: `Prefer: wait=N` (RFC 7240), a `Retry-After`, a `Location` to watch, and RISE's
callback when the work ends. The caller sets its own patience; the server never forces a poll loop.

**Right-sized observations.** One wrapped read tool loaded a whole 78-page PDF into context and paid for it on every
later call; Freehand piped only the lines it needed. HEART's answer is the client choosing its view: profiles, detail
levels, a link instead of an embedded copy, a hash instead of a body.

## Lessons for HEART and ARTIE

1. **Run "Freehand on HEART".** A frontier model with nothing but a shell, `curl`, and a HEART entry point. No door,
   no skill, no prompt beyond the goal and the entry point. If the paper is right, it should beat ARTIE's reasoning
   mode with its heavier prompt. Measure score, calls, tokens, cost and time against ARTIE reasoning, ARTIE hybrid, the
   MCP door, and the OpenAPI twin. This is the cleanest test there is of "the answer is the interface".
2. **Find our crossover.** The paper's crutch-to-cage flip should show up in ARTIE too: scripted and hybrid modes, and
   the agent skill's guidance, may help small models and hurt frontier ones. Run the same goals on a small and a
   frontier model, with and without the skill, and say where the line falls.
3. **Slim the prompts and skills to descriptions.** Describe the runtime (what a link is, what a form is, how to
   act, what the meter shows) and prescribe no workflow. The paper found that a heavy prompt alone caused false
   refusals on a benign task, ten runs out of ten.
4. **Give ARTIE a meter.** After each step: calls, tokens, cost, time, and how much budget is left, and let the model
   decide what to do about it. Kit progress already wants this.
5. **Memory as the resource, not the transcript.** HATEOAS already says the client needs little memory: the current
   representation and a few bookmarks. ARTIE should lean on that: forget the path, keep the bookmark, re-read the
   resource. The paper's editable transcript is the generic version; bookmarks are the domain version.
6. **Keep the boundary on the server, always.** If models need fewer rules, the rules that remain must be ones a
   model can't talk its way around. That is the argument for HEART over prompt guardrails, and the paper hands it to
   us with numbers.

## Where the paper pushes back on us

- A strong enough model with a shell can read an OpenAPI document and figure out an API by itself. The Bitter Lesson
  says that general method eventually wins over hand-built knowledge. HEART's reply: legality is not knowledge the
  model can work out from documentation; it is the server's current state, and only the server has it. The model
  should decide how; the service decides what is allowed now.
- Forms with big schemas in every answer are a static prefix of their own. Keep answers right-sized, and schemas by
  reference where a client can cache them.

## MCP: reinventing HTTP, one release at a time

MCP began as JSON-RPC over stdio and, release by release, has rebuilt the web it ignored:

- **Transport:** first stdio and HTTP with SSE, then "Streamable HTTP" (2025-03-26): one HTTP endpoint, POST in,
  streamed answers out. It now runs on HTTP, behind a single URL that hides every resource from HTTP's own
  machinery.
- **Auth:** none at first, then OAuth 2.1 bolted on in 2025, the same authorization the web already had for APIs.
- **Discovery:** `tools/list`, a static menu of verbs, plus a `listChanged` notification to say the menu moved. HTTP
  has had an entry point and links since 1991, and a form tells you what is allowed now, not what might ever be.
- **Resources and links:** resources got URIs; then tool results got "resource links" (2025-06-18). That's the
  hyperlink, rediscovered.
- **Asking the user for input:** "elicitation" (2025-06-18): a server sends a schema, and the client renders a form
  and sends the answer back. That's an HTML form, with JSON Schema where `<input>` used to be.
- **Still missing:** caching, conditional requests, media types and content negotiation, intermediaries, and any notion
  that what you may do depends on the state you are in. HTTP has had all of these for decades.

And the Freehand paper measures the cost of the shape MCP encourages: tool suites carried in every request, a vocabulary
fixed before the task, and models pulled into hundreds of small calls. Freehand's answer is one general primitive.
HEART's answer is the one the web already gave: one uniform interface, and the answer says what you can do next.

MCP isn't useless: it's how today's agents plug things in, which is why links-forms has an MCP door. But the door is
two tools, and everything behind it is plain HTTP and hypermedia. Use MCP as the doorway. Don't build the house out of
it.
