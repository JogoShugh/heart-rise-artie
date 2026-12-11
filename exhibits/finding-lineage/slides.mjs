// Writes the deck's slides (slides/*.yaml) from the list below: the report's screenshots
// (docs/reports/finding-lineage/story), each with what to look at marked in the shot's own pixels, and one picture,
// a C4 system context drawn as plain SVG. Edit here, then run build.sh.
import { readdirSync, rmSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]);
const yamlStr = (s) => JSON.stringify(s);
const indent = (s) => s.split("\n").map((l) => (l ? "  " + l : l)).join("\n");
const pct = (n) => `${+(n * 100).toFixed(2)}%`;

// A screenshot with its marks, [x, y, w, h] in the shot's own pixels (most are 1512 by 789).
function shot(src, alt, marks = [], w = 1512, h = 789) {
  const boxes = marks.map(([x, y, mw, mh]) =>
    `<i class="mk" style="left:${pct(x / w)};top:${pct(y / h)};width:${pct(mw / w)};height:${pct(mh / h)}"></i>`);
  const size = `aspect-ratio:${w}/${h};width:min(100%, calc(var(--shot-h) * ${w} / ${h}))`;
  return `<figure class="shot"><div class="shot-in" style="${size}"><img src="media/${src}" alt="${esc(alt)}" width="${w}" height="${h}">` +
    `${boxes.join("")}</div></figure>`;
}

// ---------------------------------------------------------------- the C4 picture's parts, as in goal-in-pictures
// Each part shows from the step its data-at names; code/pictures.js (the one in goal-in-pictures) steps through.
const at = (a) => (a == null ? "" : ` data-at="${a}"`);
function box({ x, y, w, h, title, lines = [], kind = "system", a }) {
  const cx = x + w / 2;
  const top = y + h / 2 - (lines.length * 13) / 2 + 3;
  const shape = kind === "doc"
    ? `<path class="shape" d="M${x} ${y}h${w - 14}l14 14v${h - 14}h${-w}z"/>`
    : `<rect class="shape" x="${x}" y="${y}" width="${w}" height="${h}" rx="8"/>`;
  const head = kind === "person" ? `<circle class="shape" cx="${cx}" cy="${y - 12}" r="12"/>` : "";
  const text = [`<text class="t" x="${cx}" y="${top}" text-anchor="middle">${esc(title)}</text>`]
    .concat(lines.map((l, i) => `<text class="s" x="${cx}" y="${top + 14 + i * 13}" text-anchor="middle">${esc(l)}</text>`));
  return `<g class="node ${kind}"${at(a)}>${head}${shape}${text.join("")}</g>`;
}
function arrow({ d, label, lx, ly, style = "heart", anchor = "middle", dash, a }) {
  return `<g class="edge ${style}${dash ? " dash" : ""}"${at(a)}><path d="${d}" marker-end="url(#pic-arrow)"/>` +
    (label ? `<text class="l" x="${lx}" y="${ly}" text-anchor="${anchor}">${esc(label)}</text>` : "") + `</g>`;
}
const defs = `<defs><marker id="pic-arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse"><path d="M0 0L10 5L0 10z" fill="context-stroke"/></marker></defs>`;

const context = [
  `<rect class="bound" x="320" y="26" width="320" height="236" rx="14" data-at="1"/>`,
  `<text class="bl" x="332" y="46" data-at="1">Our own: a gateway per tool</text>`,
  box({ x: 24, y: 70, w: 190, h: 66, kind: "person", title: "Security engineer", lines: ["reads findings in a browser,", "or with ARTIE"], a: "1" }),
  box({ x: 340, y: 60, w: 280, h: 74, title: "SonarQube gateway", lines: ["HEART: the finding profile,", "connector sonarqube"], a: "1 2 3" }),
  box({ x: 340, y: 168, w: 280, h: 74, title: "Veracode gateway", lines: ["HEART: the finding profile,", "connector veracode"], a: "1 2 3" }),
  box({ x: 750, y: 60, w: 200, h: 74, kind: "ext", title: "SonarQube", lines: ["issues, in its own words"], a: "2" }),
  box({ x: 750, y: 168, w: 200, h: 74, kind: "ext", title: "Veracode", lines: ["findings, in its own words"], a: "2" }),
  box({ x: 340, y: 330, w: 280, h: 74, title: "Marquez", lines: ["OpenLineage: jobs, datasets,", "columns, versions"], a: "3 4 5" }),
  box({ x: 750, y: 330, w: 200, h: 74, kind: "doc", title: "Connector files", lines: ["finding.resource.yaml,", "on GitHub"], a: "5" }),
  arrow({ d: "M214 98 H338", label: "find-by-id, find", lx: 274, ly: 90, a: "1" }),
  arrow({ d: "M214 112 C280 122 300 205 338 205", label: "act", lx: 292, ly: 170, a: "1" }),
  arrow({ d: "M620 97 H748", label: "its own API", lx: 684, ly: 89, style: "own", a: "2" }),
  arrow({ d: "M620 205 H748", label: "its own API", lx: 684, ly: 197, style: "own", a: "2" }),
  arrow({ d: "M480 242 V328", label: "its mapping, as it starts", lx: 488, ly: 292, anchor: "start", style: "rise", a: "3" }),
  arrow({ d: "M342 134 C300 170 300 300 372 328", style: "rise", a: "3" }),
  arrow({ d: "M620 367 H748", label: "LOCATION opens", lx: 684, ly: 359, style: "alt", dash: true, a: "5" }),
  arrow({ d: "M119 138 C119 300 230 367 338 367", label: "reads the lineage", lx: 129, ly: 300, anchor: "start", style: "alt", dash: true, a: "4" }),
].join("");
const STEPS = [
  "A person asks a gateway, in a browser or with ARTIE: find-by-id, find, and the acts a finding offers.",
  "Each gateway calls its own tool, in that tool's own words.",
  "As each starts, a gateway sends its mapping to Marquez, as OpenLineage.",
  "A person reads in Marquez how each field was made.",
  "LOCATION opens the connector file each rule is written in, on GitHub.",
];
const contextSvg = `<svg class="pic-svg" viewBox="0 0 980 430" role="img" aria-label="C4 system context: two tools, two gateways, Marquez">${defs}${context}</svg>`;

// ---------------------------------------------------------------- the slides
const REPORT = ["The report beside this deck", "../"];
const CONNECTORS = "https://github.com/JogoShugh/heart-rise-artie/blob/main/heart/heart-gateway/connectors/";
const slides = [
  {
    name: "title", part: "The finding", tone: "dark", title: "Where a Finding Comes From",
    kicker: "Two scanners, one profile, and the lineage that says how",
    say: "SonarQube and Veracode both find security problems in code, and each says what it found in its own words. We put a gateway in front of each one. Both gateways answer in one profile, finding, so a client never has to know which tool is behind it. Today I want to show where a finding comes from: the tool's own words, the rules that change them, and the lineage Marquez draws from those rules. Every picture is from runs on December 11.",
    sources: [REPORT],
    html: `<h1>Where a Finding Comes From</h1>
<div class="goal-hero">
  <p class="goal-line">Two tools say what they found in their own words. One profile says it in one set of words, and Marquez shows how.</p>
</div>
<div class="four" style="grid-template-columns: repeat(3, minmax(0, 1fr))">
  <div><span class="n">2</span><b>tools, one profile</b><span>SonarQube and Veracode, the same fields and relations</span></div>
  <div><span class="n">12</span><b>fields, each traced</b><span>to the tool fields it is made from, and how</span></div>
  <div><span class="n">1</span><b>rule changed</b><span>a new version in Marquez, and no code</span></div>
</div>`,
  },
  {
    name: "where", part: "The finding", title: "Where It Runs",
    kicker: "C4, system context: who and what a finding touches",
    say: "Here's where it runs. A person reads findings with a browser, or with ARTIE. Each gateway is ours, and holds a connector: a folder of YAML that says how its tool's words become the profile's. Behind each gateway sits a tool we don't control. As each gateway starts, it sends its mapping to Marquez as OpenLineage. And Marquez links each job back to the file its rules are written in.",
    sources: [["C4 model: system context", "https://c4model.com/diagrams/system-context"], ["OpenLineage", "https://openlineage.io/"], ["Marquez", "https://github.com/MarquezProject/marquez"]],
    code: { file: "pictures.js", title: "Steps through the picture, one part at a time" },
    html: `<h2>Where It Runs</h2>
<div class="pic pic-c4" data-steps="5" data-intro="Play, or step: who asks, who answers, and where the lineage goes." data-captions="${esc(JSON.stringify(STEPS))}">
  ${contextSvg}
</div>
<p class="sq-key pic-key"><span><b class="k-heart">━</b> HEART</span><span><b class="k-own">━</b> the tool's own API</span><span><b class="k-rise">━</b> OpenLineage</span><span><b>┅</b> a link a person follows</span></p>`,
  },
  {
    name: "own-words", part: "The tools' own words", title: "Each Tool, in Its Own Words",
    kicker: "SonarQube's issue and Veracode's finding, as their APIs answer",
    say: "First, the tools as they are. SonarQube calls a problem an issue: severity MAJOR, a rule key, a component written project colon file. Veracode calls it a finding, and it takes three fields to say where one stands: status, resolution, and resolution status. Its severity is a number, five. Neither is wrong. They just don't agree.",
    sources: [REPORT],
    html: `<h2>Each Tool, in Its Own Words</h2>
<div class="shots2">
  ${shot("01-sq-own.jpg", "SonarQube's API answering for one issue", [[60, 297, 520, 126]])}
  ${shot("02-vc-own.jpg", "Veracode's API answering for finding 1048602", [[100, 352, 470, 114], [100, 521, 180, 22]])}
</div>
<p class="shot-lead">SonarQube: severity <code>MAJOR</code>, a <code>component</code> written <code>project:file</code>. Veracode: where a finding stands takes <code>status</code>, <code>resolution</code> and <code>resolution_status</code>; its severity is <code>5</code>.</p>`,
  },
  {
    name: "ask", part: "The gateway", title: "Ask the Gateway",
    kicker: "Any browser is a client: two forms, find-by-id and find",
    say: "Now the gateway. Any browser can be its client, because it answers in HTML as well as HAL. It offers two forms: find by id, and find by field and value. Notice the form says what the id is: Veracode's issue_id. The client didn't have to read Veracode's docs to know that.",
    sources: [REPORT],
    html: `<h2>Ask the Gateway</h2>
${shot("03-ask.jpg", "The Veracode gateway's index in a browser, offering find-by-id and find", [[497, 258, 519, 274]])}
<p class="shot-lead">The form asks for a finding by its id, and says what the id is: Veracode's <code>issue_id</code>.</p>`,
  },
  {
    name: "profile-words", part: "The gateway", title: "One Finding, in the Profile's Words",
    kicker: "Three status fields became one state",
    say: "Here's that Veracode finding, in the profile's words. Three status fields became one state: dismissed, with the reason false-positive. Severity five became critical. On the right are the acts Veracode allows next, as forms. An act Veracode doesn't have is never offered.",
    sources: [REPORT],
    html: `<h2>One Finding, in the Profile's Words</h2>
${shot("05-vc-finding.jpg", "Veracode finding 1048602 through the gateway: state, reason and severity marked", [[856, 121, 236, 68], [363, 199, 236, 68], [116, 199, 237, 68]])}
<p class="shot-lead"><code>state</code> dismissed, with <code>reason</code> false-positive. Severity <code>5</code> became critical. The acts on the right are what Veracode allows next.</p>`,
  },
  {
    name: "nothing-lost", part: "The gateway", title: "Nothing Is Thrown Away",
    kicker: "unmapped keeps the rest; describedby says how",
    say: "What the profile has no field for isn't thrown away. It waits under unmapped, in Veracode's own terms. And the Describedby link at the top leads to how this finding was made. That's the next part.",
    sources: [REPORT],
    html: `<h2>Nothing Is Thrown Away</h2>
${shot("05-vc-finding.jpg", "The same finding: its unmapped fields and its Describedby link marked", [[116, 434, 976, 355], [255, 24, 98, 24]])}
<p class="shot-lead">What the profile has no field for waits under <code>unmapped</code>, in the tool's own terms. <code>Describedby</code> leads to how this finding was made.</p>`,
  },
  {
    name: "sonarqube", part: "The gateway", title: "The Same Profile, over SonarQube",
    kicker: "Same fields, same relations, another tool's acts",
    say: "The same profile over SonarQube. MAJOR became medium. The impact RELIABILITY became the kind bug. And the acts are SonarQube's own: reopen and assign, which Veracode doesn't have. Same fields, same relations, a different tool behind them.",
    sources: [REPORT],
    html: `<h2>The Same Profile, over SonarQube</h2>
${shot("04-sq-finding.jpg", "A SonarQube issue through the gateway: its fields and its acts marked", [[116, 277, 730, 69], [1117, 122, 279, 215]])}
<p class="shot-lead"><code>MAJOR</code> became medium; the impact <code>RELIABILITY</code> became the kind bug. The acts are SonarQube's: reopen and assign, which Veracode has not.</p>`,
  },
  {
    name: "describedby", part: "The mapping", title: "Follow describedby",
    kicker: "The mapping, served as an OpenLineage job event",
    say: "Follow describedby, and you get the mapping, served by the gateway as an OpenLineage job event. The job is the connector. Its input is the tool's records, and its output is the finding profile. Nobody writes this event by hand: the gateway makes it from the connector's YAML.",
    sources: [REPORT, ["OpenLineage: the spec", "https://github.com/OpenLineage/OpenLineage/tree/main/spec"]],
    html: `<h2>Follow describedby</h2>
${shot("06-mapping-top.jpg", "The mapping resource: an OpenLineage job event with its job, input and output marked", [[15, 108, 905, 96], [60, 256, 875, 44]])}
<p class="shot-lead"><code>/mappings/finding</code>: the job is the connector, its input Veracode's findings, its output the finding profile.</p>`,
  },
  {
    name: "state", part: "The mapping", title: "How state Is Made",
    kicker: "Every field: what it is made from, and how, in words",
    say: "For every field: the tool fields it's made from, and how, in words. state comes from finding_status.status and resolution_status. Open the fragment to see the rule itself: eight cases in a table. A proposed mitigation stays pending, never dismissed, until an approver accepts it.",
    sources: [REPORT, ["veracode/finding.resource.yaml", `${CONNECTORS}veracode/finding.resource.yaml`]],
    fragments: [{ name: "state-rule", label: "The state rule (veracode/finding.resource.yaml)", source: "heart/heart-gateway/connectors/veracode/finding.resource.yaml", from: "  state:", count: 11, lang: "yaml" }],
    html: `<h2>How state Is Made</h2>
${shot("07-mapping-state.jpg", "The mapping's state field: its inputs and its description marked", [[190, 143, 370, 24], [190, 457, 490, 24], [0, 247, 1510, 66]])}
<p class="shot-lead"><code>state</code> is made from <code>finding_status.status</code> and <code>resolution_status</code>. <deck-fragment name="state-rule">the rule itself</deck-fragment></p>`,
  },
  {
    name: "lineage", part: "Marquez", title: "Two Tools, One Finding",
    kicker: "Each gateway sends its mapping to Marquez as it starts",
    say: "Marquez is an open source OpenLineage server. Each gateway sends its mapping there as it starts, so two jobs appear, sonarqube and veracode. At table level, each tool's records feed its connector's job, and both jobs write the one finding dataset.",
    sources: [REPORT, ["Marquez", "https://github.com/MarquezProject/marquez"]],
    html: `<h2>Two Tools, One Finding</h2>
${shot("09-marquez-lineage.jpg", "Marquez's lineage graph: two tools' records, two jobs, one finding dataset", [[918, 245, 185, 253], [703, 310, 183, 40], [703, 570, 183, 40]])}
<p class="shot-lead">Table level: each tool's records feed its connector's job, and both jobs write the <code>finding</code> dataset.</p>`,
  },
  {
    name: "columns", part: "Marquez", title: "Every Field, Wired",
    kicker: "Column level, with the profile's own descriptions",
    say: "Column level: every finding field, with a line from each tool field it's made from. Click a field, and the profile's own description shows beside its type. The gateway sends those descriptions from the profile too.",
    sources: [REPORT, ["OpenLineage: column lineage facet", "https://openlineage.io/spec/facets/1-2-0/ColumnLineageDatasetFacet.json"]],
    html: `<h2>Every Field, Wired</h2>
${shot("10-marquez-columns.jpg", "Marquez's column lineage: every finding field with its lines", [[852, 415, 178, 365]])}
<p class="shot-lead">Each <code>finding</code> field, with a line from every tool field it is made from.</p>`,
  },
  {
    name: "how", part: "Marquez", title: "And How Each Was Made",
    kicker: "IDENTITY, or TRANSFORMATION in the mapping's own words",
    say: "And how each one was made. IDENTITY when a field is taken as it is. TRANSFORMATION, with the mapping's own words, when it's changed. state has three inputs, from both tools. It's the same text you read in the mapping resource, now in a lineage tool.",
    sources: [REPORT],
    html: `<h2>And How Each Was Made</h2>
${shot("12-marquez-how.jpg", "Marquez showing each field's transformation, in the mapping's words", [[100, 245, 1010, 180]], 1221, 637)}
<p class="shot-lead"><code>IDENTITY</code> when taken as it is, <code>TRANSFORMATION</code> with the mapping's own words. <code>state</code> has three inputs, from both tools.</p>`,
  },
  {
    name: "versions", part: "Marquez", title: "Every Change, a Version",
    kicker: "Each run that sends a mapping makes one",
    say: "Each run that sends a mapping makes a version of finding, tied to its run. So the history of the mapping is kept for us, by a tool built for exactly that. Change a connector, and the change shows up here.",
    sources: [REPORT],
    html: `<h2>Every Change, a Version</h2>
${shot("14-marquez-versions.jpg", "Marquez's versions of the finding dataset", [[757, 433, 740, 124]])}
<p class="shot-lead">Each run that sends a mapping makes a version of <code>finding</code>, tied to its run.</p>`,
  },
  {
    name: "change-rule", part: "A change", title: "Change One Rule",
    kicker: "Severity, read from SonarQube's impacts instead",
    say: "So let's change one. SonarQube now rates each issue by its impact: HIGH, MEDIUM, LOW. I changed one rule, on a copy of the connector, to read severity from there instead. Two lines of YAML, and no code. The fragment shows the rule as shipped.",
    sources: [REPORT, ["sonarqube/finding.resource.yaml", `${CONNECTORS}sonarqube/finding.resource.yaml`]],
    fragments: [{ name: "severity-rule", label: "The severity rule as shipped (sonarqube/finding.resource.yaml)", source: "heart/heart-gateway/connectors/sonarqube/finding.resource.yaml", from: "  severity:", count: 3, lang: "yaml" }],
    html: `<h2>Change One Rule</h2>
${shot("17-change-diff.jpg", "The change: severity read from impacts.0.severity, with HIGH, MEDIUM and LOW", [[31, 247, 1102, 118]], 1164, 607)}
<p class="shot-lead">Tried on a copy of the connector, beside the shipped one. <deck-fragment name="severity-rule">the rule as shipped</deck-fragment></p>`,
  },
  {
    name: "restart", part: "A change", title: "Restart, and the Gateway Says It",
    kicker: "Before it serves, it sends the new mapping",
    say: "Restart the gateway on the copy. Before it serves anything, it sends the new mapping: severity now made from impacts.0.severity, and how, in the rule's own words.",
    sources: [REPORT],
    html: `<h2>Restart, and the Gateway Says It</h2>
${shot("18-change-gateway.jpg", "The gateway's new mapping: severity made from impacts.0.severity", [[180, 136, 305, 24], [0, 236, 1164, 48]], 1164, 607)}
<p class="shot-lead"><code>severity</code> now made from <code>impacts.0.severity</code>, and how, in the rule's own words.</p>`,
  },
  {
    name: "new-version", part: "A change", title: "A New Version in Marquez",
    kicker: "The run that just started made it",
    say: "Marquez made a new version of finding, on top of the others, tied to the run that just started. The versions before it stay below, so the change has a history before anyone writes one.",
    sources: [REPORT],
    html: `<h2>A New Version in Marquez</h2>
${shot("19-change-version.jpg", "A new version of finding, on top of the versions before it", [[380, 419, 768, 42]], 1164, 607)}
<p class="shot-lead">The run that just started made a new version of <code>finding</code>, on top. The versions before it stay below.</p>`,
  },
  {
    name: "new-line", part: "A change", title: "The New Line",
    kicker: "Marquez draws every version's lines at once",
    say: "At column level, severity now has a line from impacts.0.severity. The old line from severity stays too, because Marquez draws every version's lines at once. That's honest, if a bit busy. Then I restarted on the shipped connector, and Marquez got one more version.",
    sources: [REPORT],
    html: `<h2>The New Line</h2>
${shot("20-change-columns.jpg", "severity with a new line from impacts.0.severity, and its old line from severity", [[188, 374, 228, 30], [691, 324, 228, 30]], 1164, 607)}
<p class="shot-lead"><code>severity</code> now has a line from <code>impacts.0.severity</code>. The old line stays: Marquez draws every version at once.</p>`,
  },
  {
    name: "location", part: "A change", title: "Where the Rule Is Written",
    kicker: "LOCATION opens the connector's file on GitHub",
    say: "Last, where the rule lives. Each job now names its mapping's file. LOCATION opens the connector's finding.resource.yaml on GitHub, at the commit the gateway runs. So from a line in Marquez you can get to the YAML that drew it.",
    sources: [REPORT, ["OpenLineage: source code location facet", "https://openlineage.io/spec/facets/1-0-1/SourceCodeLocationJobFacet.json"]],
    html: `<h2>Where the Rule Is Written</h2>
${shot("21-marquez-location.jpg", "Marquez's job page with its LOCATION button marked", [[1032, 48, 80, 34]], 1164, 607)}
<p class="shot-lead">Each job names its mapping's file: <code>LOCATION</code> opens <code>finding.resource.yaml</code> on GitHub, at the commit the gateway runs.</p>`,
  },
  {
    name: "github-rule", part: "A change", title: "The Rule, on GitHub",
    kicker: "What LOCATION opens: the file at the commit the gateway ran",
    say: "And here's what LOCATION opens. GitHub, at commit bbf8880, the one the SonarQube gateway was running, with the severity rule's three lines picked out. Not the latest file: the file as it was when that version of the mapping was sent. So the lineage and the rule that drew it always agree.",
    sources: [REPORT, ["sonarqube/finding.resource.yaml at bbf8880", `https://github.com/JogoShugh/heart-rise-artie/blob/bbf8880048f3ae66b88a9b47052fb524fac4286c/heart/heart-gateway/connectors/sonarqube/finding.resource.yaml#L27-L29`]],
    html: `<h2>The Rule, on GitHub</h2>
${shot("22-github-rule.jpg", "GitHub showing sonarqube/finding.resource.yaml at commit bbf8880, lines 27 to 29, the severity rule, picked out", [[34, 7, 118, 30], [0, 249, 1502, 55]], 1502, 784)}
<p class="shot-lead">The file at commit <code>bbf8880</code>, the one the gateway ran: <code>severity</code> made <code>from: /severity</code>, value by value.</p>`,
  },
  {
    name: "close", part: "A change", tone: "dark", title: "From the Tool's Words to Marquez",
    kicker: "The rules are the lineage",
    say: "So: the tool's words, the connector's rules, the profile's words, and Marquez showing how each field was made, from the rules themselves. Two limits worth saying out loud. Marquez draws every version's lines at once. And LOCATION opens GitHub only once the commit it names is pushed. The report beside this deck has every screenshot and every setting.",
    sources: [REPORT, ["artie (repository)", "https://github.com/JogoShugh/heart-rise-artie"]],
    html: `<h1>From the Tool's Words to Marquez</h1>
<div class="trip">
  <span>The tool's words</span><i aria-hidden="true">➜</i><span>The connector's rules</span><i aria-hidden="true">➜</i><span>The profile's words</span><i aria-hidden="true">➜</i><span class="free">Marquez: how each field was made</span>
</div>
<p class="lead">Marquez draws every version's lines at once. LOCATION opens GitHub once the commit it names is pushed. Every screenshot and setting: <a href="../">the report</a>.</p>`,
  },
];

const dir = join(here, "slides");
for (const f of readdirSync(dir)) rmSync(join(dir, f));
slides.forEach((s, i) => {
  const src = s.sources?.length ? `sources:\n${s.sources.map(([a, b]) => `  - [${yamlStr(a)}, ${yamlStr(b)}]`).join("\n")}\n` : "";
  const frags = s.fragments?.length
    ? `fragments:\n${s.fragments.map((f) => Object.entries(f).map(([k, v], j) => `${j ? "    " : "  - "}${k}: ${yamlStr(v)}`).join("\n")).join("\n")}\n`
    : "";
  const tone = s.tone ? `tone: ${s.tone}\n` : "";
  const code = s.code ? `code:\n  file: ${s.code.file}\n  title: ${yamlStr(s.code.title)}\n` : "";
  writeFileSync(join(dir, `${String(i + 1).padStart(2, "0")}-${s.name}.yaml`),
    `# Written by slides.mjs: edit there, not here.\nname: ${s.name}\npart: ${yamlStr(s.part)}\n${tone}title: ${yamlStr(s.title)}\n` +
    `kicker: ${yamlStr(s.kicker)}\n${code}say: ${yamlStr(s.say)}\n${src}${frags}html: |\n${indent(s.html)}\n`);
});
console.log(`${slides.length} slides written`);
