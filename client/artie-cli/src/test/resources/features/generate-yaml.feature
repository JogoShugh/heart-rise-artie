Feature: artie generate --format yaml: a run's capture, made a script held as data
  spec/PLAN-KEPT-SCRIPTS-AS-DATA.md, step 3. The same script artie generate
  writes as Kotlin, written as YAML in the vocabulary of
  spec/schemas/heart-script.draft.schema.json: block maps and lists only,
  every nested block a then, and every value read again written as a
  reference, never as code. An input is ${name}; a value an earlier answer
  brought into the run is read from the resource that step kept, by its
  member, ${issue.number}; a value the reasoner chose is the constant it
  was, with its review note as a YAML comment. The lock file is the same.
  artie run runs it (step 4): each step made through the same functions a
  Kotlin script calls, each reference read where it names, nothing
  evaluated; so it makes the same selections the run it came from made.

  Background:
    Given a service holds these resources
      | address    | title                 | state |
      | /          | Repositories          |       |
      | /issues/10 | Login fails on Safari |       |
      | /c/502     | Seen in #10.          |       |
    And these forms
      | at         | relation   | leads to   | outcome      |
      | /          | open-issue | /issues/10 | new resource |
      | /          | issues-get | /issues/10 | done         |
      | /issues/10 | comment    | /c/502     | new resource |
      | /issues/10 | close      | /issues/10 | done         |
    And the resource at "/issues/10" holds
      """
      {"number": 10, "title": "Login fails on Safari"}
      """
    And the form "issues-get" at "/" asks for these fields, typed
      | field  | type    |
      | number | integer |

  Scenario: A refusal the run expected, or one in a script a step ran, is no reason not to generate
    A release's capture holds the smoke script its step ran, and that script's planned refusal (S4, a
    renewal as of the version read before, refused as stale, expected so). The script made from the
    release is the release's own steps: the smoke script's are its own, and it expected its refusal.
    Given the file "release.trace.yaml" is
      """
      ---
      run:
        inputs: {}
        source: |-
          runScript("ci:smoke-test")
        marks:
          "1": {run-script: "ci:smoke-test", as: smoke, inputs: {}}
      ---
      mode: script
      say: enter {entry}
      params:
        entry: scripted://service/
      opens: true
      outcome: done
      ---
      mode: script
      say: act {relation}
      params:
        relation: renew
      outcome: refused
      expect: stale
      refused: {kind: stale, by: the server, detail: the loan moved on}
      ---
      mode: script
      say: return to {address}
      line: 1
      params:
        address: /
      outcome: done
      """
    When artie is run with
      | argument           |
      | generate           |
      | release.trace.yaml |
      | --out              |
      | release.heart.yaml |
      | --format           |
      | yaml               |
    Then artie exits 0
    And the file "release.heart.yaml" has these lines
      | line                         |
      | - run-script: ci:smoke-test  |

  Scenario: A reasoned run becomes a script as data, a value an earlier answer gave read from the resource kept
    Given the script "close.kts" is
      """kotlin
      val title by input()

      heart("scripted://service/") {
          var issue = 0L
          act(intent = "open an issue titled $title") {
              issue = state.long("number")
          }
          act(intent = "open issue $issue") {
              act(intent = "comment on it: Seen in #$issue.") {}
              act(intent = "close it, since it's done")
          }
      }
      """
    And the reasoner chooses
      | intent                                     | selection | relation   | fields                             |
      | open an issue titled Login fails on Safari | act       | open-issue | {"title": "Login fails on Safari"} |
      | open issue 10                              | act       | issues-get | {"number": "10"}                   |
      | comment on it: Seen in #10.                | act       | comment    | {"body": "Seen in #10."}           |
      | close it, since it's done                  | act       | close      | {"reason": "completed"}            |
    And artie is run with
      | argument                    |
      | run                         |
      | close.kts                   |
      | title=Login fails on Safari |
      | --reasoner                  |
      | claude                      |
      | --trace                     |
      | run.trace.yaml              |
    And artie exits 0
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --script       |
      | close.kts      |
      | --format       |
      | yaml           |
    Then artie exits 0
    And artie prints
      | line                                            |
      | wrote gen.heart.yaml: 1 value to review         |
      | wrote gen.pins.yaml: 4 forms and 0 links pinned |
    And the file "gen.heart.yaml" reads
      """yaml
      # Generated by artie generate from run.trace.yaml, the run of close.kts.
      # Every selection as that run made it, nested as it nested, with no model.
      # What it was offered is pinned in gen.pins.yaml, held to before every act.
      # A value marked "review:" holds a value the reasoner chose: check it before keeping the script.
      #   artie run gen.heart.yaml title='Login fails on Safari'
      heart: 1
      kind: kept
      start: scripted://service/

      inputs:
        title:

      steps:
        - act: open-issue
          fields:
            title: ${title}
          intent: open an issue titled ${title}
          then:
            - keep-as: issue
        - act: issues-get
          fields:
            number: ${issue.number}
          intent: open issue ${issue.number}
          then:
            - act: comment
              fields:
                body: "Seen in #${issue.number}."
              intent: "comment on it: Seen in #${issue.number}."
              then: []
            - act: close
              fields:
                reason: completed # review: the reasoner chose it, asked "close it, since it's done"
              intent: close it, since it's done
      """
    And the file "gen.heart.yaml" is a script as data, by spec/schemas/heart-script.draft.schema.json

  Scenario: The script as data a reasoned run became runs again with no model, and makes the same selections
    Given the script "close.kts" is
      """kotlin
      val title by input()

      heart("scripted://service/") {
          var issue = 0L
          act(intent = "open an issue titled $title") {
              issue = state.long("number")
          }
          act(intent = "open issue $issue") {
              act(intent = "comment on it: Seen in #$issue.") {}
              act(intent = "close it, since it's done")
          }
      }
      """
    And the reasoner chooses
      | intent                                     | selection | relation   | fields                             |
      | open an issue titled Login fails on Safari | act       | open-issue | {"title": "Login fails on Safari"} |
      | open issue 10                              | act       | issues-get | {"number": "10"}                   |
      | comment on it: Seen in #10.                | act       | comment    | {"body": "Seen in #10."}           |
      | close it, since it's done                  | act       | close      | {"reason": "completed"}            |
    And artie is run with
      | argument                    |
      | run                         |
      | close.kts                   |
      | title=Login fails on Safari |
      | --reasoner                  |
      | claude                      |
      | --trace                     |
      | run.trace.yaml              |
    And artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --script       |
      | close.kts      |
      | --format       |
      | yaml           |
    When artie is run with
      | argument                    |
      | run                         |
      | gen.heart.yaml              |
      | title=Login fails on Safari |
      | --trace                     |
      | gen.trace.yaml              |
    Then artie exits 0
    And the run traced in "gen.trace.yaml" made the same selections as the run traced in "run.trace.yaml"

  Scenario: Quoted words stay words, and a number an earlier answer gave stays a reference, in words and in checks
    A Kotlin script writes a quote inside its words as \", which is Kotlin,
    not the words: as data they are the words alone. Written in words only
    (--intents), each step still keeps the resource an earlier answer brought
    into the run, so "open issue $issue" reads ${issue.number}, not the 10
    that run held. A check the script wrote, of text that holds such a value,
    reads it the same way, so another run checks its own issue's comment.
    Given the script "close.kts" is
      """kotlin
      heart("scripted://service/") {
          var issue = 0L
          act(intent = "open an issue titled \"Login fails on Safari\"") {
              issue = state.long("number")
          }
          act(intent = "open issue $issue") {
              act(intent = "comment on it: Seen in #$issue.") {
                  check("body" eq "Seen in #$issue.")
              }
              act(intent = "close it, since it's done")
          }
      }
      """
    And the resource at "/c/502" holds
      """
      {"body": "Seen in #10."}
      """
    And the reasoner chooses
      | intent                                       | selection | relation   | fields                             |
      | open an issue titled "Login fails on Safari" | act       | open-issue | {"title": "Login fails on Safari"} |
      | open issue 10                                | act       | issues-get | {"number": "10"}                   |
      | comment on it: Seen in #10.                  | act       | comment    | {"body": "Seen in #10."}           |
      | close it, since it's done                    | act       | close      | {"reason": "completed"}            |
    And artie is run with
      | argument       |
      | run            |
      | close.kts      |
      | --reasoner     |
      | claude         |
      | --trace        |
      | run.trace.yaml |
    And artie exits 0
    And artie is run with
      | argument        |
      | generate        |
      | run.trace.yaml  |
      | --out           |
      | kept.heart.yaml |
      | --script        |
      | close.kts       |
      | --format        |
      | yaml            |
    And artie exits 0
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --script       |
      | close.kts      |
      | --intents      |
      | --format       |
      | yaml           |
    Then artie exits 0
    And the file "gen.heart.yaml" reads
      """yaml
      # Generated by artie generate from run.trace.yaml, the run of close.kts.
      # The run in words: its shape as it nested, each act said in words for the reasoner to choose on every run.
      # What it was offered is pinned in gen.pins.yaml, held to before every act.
      # 4 steps call the model on every run: artie run needs --reasoner.
      #   artie run gen.heart.yaml --reasoner claude
      heart: 1
      kind: intent
      start: scripted://service/

      steps:
        - intent: open an issue titled "Login fails on Safari"
          then:
            - keep-as: issue
        - intent: open issue ${issue.number}
          then:
            - intent: "comment on it: Seen in #${issue.number}."
              then:
                - check:
                    - field: body
                      is: "Seen in #${issue.number}."
            - intent: close it, since it's done
      """
    And the file "gen.heart.yaml" is a script as data, by spec/schemas/heart-script.draft.schema.json
    And the file "kept.heart.yaml" has these lines
      | line                                                 |
      | intent: open an issue titled "Login fails on Safari" |
      | is: "Seen in #${issue.number}."                      |
    And the file "kept.heart.yaml" mentions "Seen in #10." nowhere

  Scenario Outline: A list's members the run visited one by one are written as a for-each, each acted on by what it offers: found by <search>
    spec/PLAN-COST-FOLLOWS-STATES.md, step 3. The search may be a GET form or a QUERY, a search with a body. A goal run visited the
    employees a search found, one after another: Anna, given notice; Maria,
    dismissed; Laura, offering neither, left. Written one by one, by name,
    the script would serve those three alone. Members of one list, each
    opened by its item link and acted on once, are written as a for-each
    over the list, named after where its members live (/employees/…, an
    employee): when-offered makes, for each member, the first of the
    run's acts that the member offers now, in the order the run first made
    them, and otherwise notes the member it leaves. The step's words stay
    with it, so a member offering an act the run never met falls back to
    them.
    Given the file "run.trace.yaml" is the capture "<capture>"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    Then artie exits 0
    And the file "gen.heart.yaml" reads
      """yaml
      # Generated by artie generate from run.trace.yaml.
      # Every selection as that run made it, nested as it nested, with no model.
      # The members of a list the run visited one by one are each acted on by what they offer (when-offered).
      # What it was offered is pinned in gen.pins.yaml, held to before every act.
      # After an act, what it changed is checked: the run stops where that no longer holds.
      #   artie run gen.heart.yaml
      heart: 1
      kind: kept
      start: http://localhost:8099/

      steps:
        - act: staff:search-employees
          fields:
            name: Miller
          intent: Find the employees named Miller
          then:
            - for-each: employee
              then:
                - when-offered:
                    - act: staff:give-notice
                      inferred: give notice to this employee
                      from-intent: "Move each of them one step: give notice to anyone working, dismiss anyone on notice, and leave the dismissed as they are"
                      then:
                        - check:
                            - field: status
                              is: on notice
                    - act: staff:dismiss
                      inferred: dismiss this employee
                      from-intent: "Move each of them one step: give notice to anyone working, dismiss anyone on notice, and leave the dismissed as they are"
                      then:
                        - check:
                            - field: status
                              is: dismissed
                  intent: "Move each of them one step: give notice to anyone working, dismiss anyone on notice, and leave the dismissed as they are"
                  otherwise:
                    - note: none of these acts is offered here
      """
    And the file "gen.heart.yaml" is a script as data, by spec/schemas/heart-script.draft.schema.json

    Examples:
      | search   | capture                         |
      | GET form | miller-members.trace.yaml       |
      | QUERY    | miller-members-query.trace.yaml |

  Scenario: A list's members each acted on once for each entry of a list they hold are a for-each over that list, with no model
    A frost night: the run covered Earth twice, once for each run of hoops
    it holds, Venus once, and Pluto, holding none, not at all, each cover's
    place read from the bed's own list. So the script goes through every bed
    the search finds, and through every run of hoops each bed lists then,
    covering each: no model, and no bed's title or run written into it.
    Given the file "run.trace.yaml" is the capture "frost-beds.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    And artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.heart.yaml" has these lines
      | line                                                                      |
      | # Every selection as that run made it, nested as it nested, with no model. |
      | - for-each: bed                                                           |
      | - for-each: hoop                                                          |
      | in: hoops                                                                 |
      | - act: sb:cover                                                           |
      | location: ${hoop.run}                                                     |
    And the file "gen.heart.yaml" mentions "title: Earth" nowhere
    And the file "gen.heart.yaml" mentions "1 to 4" nowhere
    And the file "gen.heart.yaml" mentions "reasoned" nowhere
    And the file "gen.heart.yaml" is a script as data, by spec/schemas/heart-script.draft.schema.json
    And the file "gen.kts" has these lines
      | line                                     |
      | eachIn("hoop", "hoops") { hoop ->        |
      | "location" to hoop["run"]                |
    And the file "gen.kts" mentions "1 to 4" nowhere

  Scenario: Where two lists a bed holds fit its acts and the goal names neither, the list is the one the walk's reasons name
    A frost night again, each bed holding hoops and openToFrost, that night
    the same runs in both. The goal says only to cover each run left open
    to frost, and each act's own words only where; but the model said why
    it covered each run: Earth's openToFrost lists 1 to 4. So the loop goes
    through openToFrost, settled once from the walk, and no later run asks
    the model which list it is.
    Given the file "run.trace.yaml" is the capture "frost-beds-open.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    And artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.heart.yaml" has these lines, in order
      | line                              |
      | - for-each: bed                   |
      | in: openToFrost                   |
      | location: ${openToFrostEntry.run} |
    And the file "gen.heart.yaml" mentions "in: hoops" nowhere
    And the file "gen.kts" has 1 line that reads 'eachIn("openToFrostEntry", "openToFrost") { openToFrostEntry ->'

  Scenario: Members a resource links by a relation of its own, every one followed, are a for-each that follows that relation
    A plan links each of its gardens as sb:garden, not as item. The run
    opened every garden the plan linked, Home and Community plot, by its
    title, and watered each. The script goes through every garden the plan
    links when it runs, by that relation: a garden added or renamed is
    watered too, and no garden's title is written into it.
    Given the file "run.trace.yaml" is the capture "gardens.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    And artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.heart.yaml" has these lines
      | line                    |
      | - for-each: garden      |
      | follow: sb:garden       |
      | - act: sb:water         |
    And the file "gen.heart.yaml" mentions "Community plot" nowhere
    And the file "gen.heart.yaml" is a script as data, by spec/schemas/heart-script.draft.schema.json
    And the file "gen.kts" has these lines
      | line                             |
      | each("garden", "sb:garden") {    |
    And the file "gen.kts" mentions "Community plot" nowhere

  Scenario: A bed's runs, each followed by sb:run and covered where cover is offered, are a for-each in each bed, one run or many
    Frost night with runs as resources (StarbornAG): each frost-tender bed
    links each run of its hoops as sb:run, and a run offers sb:cover only
    while tonight's low reaches it, so the cover asks for no location. The
    run opened every run each bed linked: Earth's two, of which it covered
    the one offering cover, Venus's one, which it covered, and Pluto, which
    links none. So the script goes through every run of every bed it finds,
    by sb:run, and covers each one that offers it, whichever runs a bed has
    that night: no run's title and no location is written into it.
    Given the file "run.trace.yaml" is the capture "frost-runs.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    And artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
    Then artie exits 0
    And the file "gen.kts" has these lines, in order
      | line                       |
      | each("bed") {              |
      | each("run", "sb:run") {    |
      | case("sb:cover") {         |
    And the file "gen.heart.yaml" has these lines, in order
      | line                  |
      | - for-each: run       |
      | follow: sb:run        |
      | - act: sb:cover       |
    And the file "gen.kts" mentions "columns 2 to 5" nowhere
    And the file "gen.heart.yaml" mentions "location" nowhere

  Scenario: A loop over stretches calls each one a stretch
    A bed links each bare stretch as sb:stretch, at …/stretches/6-10. The
    loop over them is named for one of them: a stretch, as one of the
    branches is a branch and one of the boxes a box.
    Given the file "run.trace.yaml" is the capture "frost-stretches.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.kts" has 1 lines that read 'each("stretch", "sb:stretch") {'

  Scenario: Runs followed by a title each bed's hoops also list, at its own place, are still one loop over every bed
    Frost night walk 12: each run's link is titled in the run's words, and
    the bed's hoops list the same words: Earth's first and second, Venus's
    first. A loop follows every run a bed links by its relation, and names
    none, so where the title is also found in the bed is no choice the run
    made: Earth and Venus are one loop over the beds, each over its runs.
    Given the file "run.trace.yaml" is the capture "frost-runs-titled.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.kts" has these lines, in order
      | line                       |
      | each("bed") {              |
      | each("run", "sb:run") {    |
    And the file "gen.kts" has 1 lines that read 'each("run", "sb:run") {'

  Scenario: A cover an input gave, though each bed's state also lists it at its own place, is the same cover at every bed
    Frost night walk 12: the run covered each run with the cover input,
    frost cloth. Frost cloth also lay over another run of each bed, at its
    own place in each bed's hoops, Earth's second and Venus's first. An input
    wins over what a bed happened to hold, so every bed sent the same cover
    and its runs are one loop.
    Given the file "run.trace.yaml" is the capture "frost-runs-input.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.kts" has these lines, in order
      | line                       |
      | each("bed") {              |
      | each("run", "sb:run") {    |
      | "cover" to cover           |

  Scenario: Runs the goal's words say to go through each of are a for-each over every run a bed links, though the run skipped some
    Frost night walk 12b (StarbornAG): the goal said "for each run the bed
    links (sb:run), cover it … if covering is offered". The model opened
    only the runs the frost would reach: Earth links three runs and it
    opened two, covering the one that offered cover. The goal's words
    settle what the walk left open, once: the script goes through every
    run each bed links, and a run that offers no cover is covered by no
    one, as the model left it.
    Given the file "run.trace.yaml" is the capture "frost-runs-told.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.kts" has these lines
      | line                       |
      | each("run", "sb:run") {    |
      | case("sb:cover") {         |
    And the file "gen.kts" mentions "columns 1 to 4" nowhere

  Scenario: Beds a garden links, one whose search found cells to water and one whose found none, are one for-each over its beds
    Frost night's water line (StarbornAG): the run opened every bed the
    garden links by sb:bed and searched each for cells whose water is due.
    Venus's answer linked A1 and A2, and the run watered each; Titan's
    linked none. A loop over an answer's members runs nothing where the
    answer is empty, so the two beds did the same: the script goes through
    every bed the garden links, by sb:bed, waters every cell each search
    finds, and names no bed and no cell.
    Given the file "run.trace.yaml" is the capture "beds-water.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    And artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
    Then artie exits 0
    And the file "gen.kts" has these lines, in order
      | line                       |
      | each("bed", "sb:bed") {    |
      | each("cell") {             |
      | case("sb:water") {         |
    And the file "gen.heart.yaml" has these lines
      | line                  |
      | - for-each: bed       |
      | follow: sb:bed        |
      | - for-each: cell      |
    And the file "gen.kts" mentions "Titan" nowhere

  Scenario: A run that went through every member twice, a pass for each, is a for-each for each pass
    The run watered every garden the plan links, then mulched every one:
    Home, Community plot, Home, Community plot, each followed in its own
    words. Each pass opened every garden once. So the script goes through
    every garden to water it, then through every garden again to mulch it,
    with no garden's title written into it.
    Given the file "run.trace.yaml" is the capture "gardens-twice.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    And artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.heart.yaml" has 2 lines that read "- for-each: garden"
    And the file "gen.heart.yaml" has these lines, in order
      | line            |
      | - act: sb:water |
      | - act: sb:mulch |
    And the file "gen.heart.yaml" mentions "Community plot" nowhere
    And the file "gen.kts" has 2 lines that read 'each("garden", "sb:garden") {'
    And the file "gen.kts" mentions "Community plot" nowhere

  Scenario: A frost night walked by the model, its plan's gardens gone through three times, is three loops over them
    Walk 8 of frost night (StarbornAG): the model set hoops over each bare
    stretch of every frost-tender bed of each garden the plan links, then
    covered them, then watered every bed. Each pass opened every garden,
    each in its own words. However each pass's steps come out, the script
    names no garden: each pass is a for-each over the plan's gardens.
    Given the file "run.trace.yaml" is the capture "frost-night-walk-8.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    Then artie exits 0
    And the file "gen.heart.yaml" has these lines, in order
      | line                            |
      | - for-each: bareEntry           |
      | location: ${bareEntry.run}      |
      | - for-each: uncoveredEntry      |
      | location: ${uncoveredEntry.run} |
    And the file "gen.heart.yaml" has 3 lines that read "- for-each: garden"
    And the file "gen.heart.yaml" mentions "title: Community plot" nowhere

  Scenario: A frost night walked again, its covers in some beds asked in the goal's words, is the same loops in YAML and in Kotlin
    Walk 9 of frost night (StarbornAG). The model covered Ceres's second
    run of hoops with only the goal's words to go on, and the value it sent
    was also the first pass's bare stretch; Venus's run was both its first
    hoop and its first uncovered entry. The goal says the cover goes over
    each run the bed lists in its uncovered list. So each garden's covers
    are one loop over uncovered, in YAML and in Kotlin alike, and no cover
    is left to the model.
    Given the file "run.trace.yaml" is the capture "frost-night-walk-9.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    And artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.heart.yaml" has these lines, in order
      | line                            |
      | - for-each: garden              |
      | - for-each: bareEntry           |
      | - for-each: uncoveredEntry      |
      | location: ${uncoveredEntry.run} |
    And the file "gen.heart.yaml" has 1 line that reads "- for-each: uncoveredEntry"
    And the file "gen.kts" has these lines, in order
      | line                                                      |
      | each("garden", "sb:garden") {                             |
      | eachIn("bareEntry", "bare") { bareEntry ->                |
      | eachIn("uncoveredEntry", "uncovered") { uncoveredEntry -> |
      | "location" to uncoveredEntry["run"]                       |
    And the file "gen.kts" has 1 line that reads 'eachIn("uncoveredEntry", "uncovered") { uncoveredEntry ->'

  Scenario: A search made again after the acts it led to, to see they were done, is no step of the loop
    Walk 11 of frost night. After watering each place a bed's search
    listed, the model searched the bed again, found nothing more due, and
    moved on. The second search only looked: it changed nothing and
    nothing read its answer. So each bed is searched once and its places
    watered, every garden and bed in one loop, with no model; and every
    open run is covered, Callisto's six as well as Venus's one.
    Given the file "run.trace.yaml" is the capture "frost-night-walk-11.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    And artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.heart.yaml" has 3 lines that read "- for-each: garden"
    And the file "gen.heart.yaml" has 1 line that reads "- act: sb:find-cells"
    And the file "gen.heart.yaml" has these lines, in order
      | line                              |
      | in: openToFrost                   |
      | location: ${openToFrostEntry.run} |
      | of: sb:find-cells                 |
      | location: ${toTendEntry.location} |
    And the file "gen.heart.yaml" mentions "reasoned: true" nowhere
    And the file "gen.kts" has 3 lines that read 'each("garden", "sb:garden") {'
    And the file "gen.kts" mentions "Callisto" nowhere

  Scenario: A truth the goal's words name, by its field, is the goal's, with nothing to review
    Walk 11 of frost night again. Each bed search sent frostTender true,
    and the goal says each bed its sb:find-beds finds frostTender: the
    person named the field, so the truth sent is theirs, not one the model
    chose. The script sends it as the goal's, and no value is left to
    review before it is kept.
    Given the file "run.trace.yaml" is the capture "frost-night-walk-11.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    And artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.heart.yaml" has 2 lines that read "frostTender: true"
    And the file "gen.heart.yaml" mentions "review:" nowhere
    And the file "gen.kts" has 2 lines that read '"frostTender" to true'
    And the file "gen.kts" mentions "review:" nowhere

  Scenario: Walk 11 as Kotlin starts at the plan it is given, and keeps nothing it never reads
    Walk 11 of frost night was given its plan as an input. The script held
    as data starts at ${plan}, so the next run goes through whichever plan
    it is given; the Kotlin script starts there too. Each garden, bed and
    place the walk read is read in its loop from the entry the loop is at,
    so the Kotlin script keeps no value outside the loops that nothing
    reads.
    Given the file "run.trace.yaml" is the capture "frost-night-walk-11.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.kts" has 1 line that reads "heart(plan) {"
    And the file "gen.kts" mentions "by kept(" nowhere

  Scenario: A script written to a .heart.yaml is a script as data, with no --format
    The name a script is written to says what it is: NAME.heart.yaml is a
    script held as data, as artie run reads one. So --out alone is enough,
    and no Kotlin is written into a file named as data.
    Given the file "run.trace.yaml" is the capture "frost-night-walk-11.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
    Then artie exits 0
    And the file "gen.heart.yaml" has these lines, in order
      | line           |
      | heart: 1       |
      | start: ${plan} |
    And the file "gen.heart.yaml" mentions "heart(plan) {" nowhere

  Scenario: Acts after a search, one for each place its answer listed, are a loop over that answer's list at the resource searched
    Walk 9 of frost night again. Each bed's search for cells to water
    answered with the places it found, in toTend, and offered no act of its
    own; the model went back to the bed and watered each place there. Venus
    and Titan had one place each, the other beds none. So each bed is
    searched, and back at the bed each place the search's answer listed is
    watered: every garden, every bed, and no model, nor any bed's or
    garden's name.
    Given the file "run.trace.yaml" is the capture "frost-night-walk-9.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    And artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.heart.yaml" has these lines, in order
      | line                              |
      | - act: sb:find-cells              |
      | - for-each: toTendEntry           |
      | in: toTend                        |
      | of: sb:find-cells                 |
      | - act: sb:water                   |
      | location: ${toTendEntry.location} |
    And the file "gen.heart.yaml" has 3 lines that read "- for-each: garden"
    And the file "gen.heart.yaml" mentions "reasoned: true" nowhere
    And the file "gen.heart.yaml" is a script as data, by spec/schemas/heart-script.draft.schema.json
    And the file "gen.kts" has these lines, in order
      | line                                                                    |
      | eachIn("toTendEntry", "toTend", of = "sb:find-cells") { toTendEntry -> |
      | "location" to toTendEntry["location"],                                  |
    And the file "gen.kts" has 3 lines that read 'each("garden", "sb:garden") {'
    And the file "gen.kts" mentions "Community plot" nowhere

  Scenario: Members whose steps, each its own, come out alike are a for-each with those steps once
    Each garden the plan links holds beds of its own: Home's search found
    Earth and Venus, Community plot's Ceres and Pluto. The run searched each
    garden for its frost-tender beds and watered every one it found. Written
    for one garden, at whichever garden the loop is at, its steps are the
    other's: a search, and a for-each over what it finds. Home's search
    carries the goal's words and Community plot's doesn't; words say what a
    step serves, not what it does, so the steps are still alike. So the
    script goes through every garden, and in each through every bed its
    search finds, with no garden's title or bed's written into it.
    Given the file "run.trace.yaml" is the capture "gardens-beds.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    And artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.heart.yaml" has these lines, in order
      | line                    |
      | - for-each: garden      |
      | follow: sb:garden       |
      | - act: sb:find-beds     |
      | - for-each: bed         |
    And the file "gen.heart.yaml" has these lines
      | line                                                                          |
      | intent: "Each garden the plan links: find its frost-tender beds and water each" |
    And the file "gen.heart.yaml" mentions "Community plot" nowhere
    And the file "gen.heart.yaml" mentions "Ceres" nowhere
    And the file "gen.heart.yaml" is a script as data, by spec/schemas/heart-script.draft.schema.json
    And the file "gen.kts" has these lines, in order
      | line                             |
      | each("garden", "sb:garden") {    |
      | each("bed") {                    |
    And the file "gen.kts" mentions "Ceres" nowhere

  Scenario: What a search found, listed in its answer, is a for-each in it, and a member whose search found nothing is alike
    Each bed's search for the cells that need water lists them in its
    answer, in the words the water form takes: Earth's found A1 to A3,
    Pluto's nothing. The run watered what Earth's found. So the script
    goes through every bed, searches it, and waters each spot its answer
    lists then: no model, and no bed watered where nothing was found.
    Given the file "run.trace.yaml" is the capture "water-found.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    And artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.kts        |
    Then artie exits 0
    And the file "gen.heart.yaml" has these lines, in order
      | line                              |
      | - for-each: bed                   |
      | - act: sb:find-cells              |
      | - for-each: toWaterEntry          |
      | in: toWater                       |
      | - act: sb:water                   |
      | location: ${toWaterEntry.location} |
    And the file "gen.heart.yaml" mentions "A1 to A3" nowhere
    And the file "gen.heart.yaml" is a script as data, by spec/schemas/heart-script.draft.schema.json
    And the file "gen.kts" has these lines, in order
      | line                                                |
      | each("bed") {                                       |
      | eachIn("toWaterEntry", "toWater") { toWaterEntry -> |
      | "location" to toWaterEntry["location"]              |
    And the file "gen.kts" mentions "A1 to A3" nowhere

  Scenario: Members acted on by one entry of a list each holds are no loop that reads that entry by its place
    The run covered the second run of hoops of each bed it found, Earth's
    and Venus's. Read by its place, the second, a loop would cover whatever
    run is second on a bed with one run, or three. Which run it was is the
    run's choice, so the script never reads it by place.
    Given the file "run.trace.yaml" is the capture "second-runs.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    Then artie exits 0
    And the file "gen.heart.yaml" mentions "hoops.1" nowhere

  Scenario: A list's members are written as a for-each when the run acted on one of them alone
    A goal run went through each book on a library account: The Hobbit,
    offering no renew, left; Matilda, renewed; Charlotte's Web, offering no
    renew, left. The books it left are members it met, not detours: the
    script goes through every book the account links each time it runs,
    renewing whichever offers it then.
    Given the file "run.trace.yaml" is the capture "library-account.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    Then artie exits 0
    And the file "gen.heart.yaml" reads
      """yaml
      # Generated by artie generate from run.trace.yaml.
      # Every selection as that run made it, nested as it nested, with no model.
      # The members of a list the run visited one by one are each acted on by what they offer (when-offered).
      # What it was offered is pinned in gen.pins.yaml, held to before every act.
      #   artie run gen.heart.yaml card=21000451
      heart: 1
      kind: kept
      start: http://localhost:8140/

      inputs:
        card:
          type: integer

      steps:
        - act: library:get-account
          fields:
            id: ${card}
          intent: Look up Ana's account by her library card number ${card}
          then:
            - for-each: loan
              then:
                - when-offered:
                    - act: library:renew
                      inferred: renew this book (${loan.title})
                      from-intent: "For each book she has out: renew it if renewing is offered; otherwise say why it can't be renewed"
                      then: []
                  intent: "For each book she has out: renew it if renewing is offered; otherwise say why it can't be renewed"
                  otherwise:
                    - note: none of these acts is offered here
      """
    And the file "gen.heart.yaml" is a script as data, by spec/schemas/heart-script.draft.schema.json

  Scenario Outline: A result the run followed by an input's value is followed by that input, as <form>
    A goal run searched the accounts for the member named in its input,
    Ana Torres, and followed the result of that title. The script follows the
    result titled by the input, so it serves whichever member it is given,
    not Ana alone.
    Given the file "run.trace.yaml" is the capture "library-member.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | <out>          |
      | --format       |
      | <form>         |
    Then artie exits 0
    And the file "<out>" has these lines
      | line      |
      | <follows> |

    Examples:
      | form | out            | follows                                                                                 |
      | yaml | gen.heart.yaml | title: ${member}                                                                         |
      | kts  | gen.heart.kts  | follow("item", member, intent = "Find the account of the member named ${member}") {    |

  Scenario Outline: The words a model chose an act by, inside a loop, name the member the loop is at: <form>
    The model said why it renewed a book with the book's title, Matilda. In
    a loop over every book, the words read the title of whichever book the
    loop is at, so no title the run met is written in the script.
    Given the file "run.trace.yaml" is the capture "library-member.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | <out>          |
      | --format       |
      | <form>         |
    Then artie exits 0
    And the file "<out>" mentions '<words>'
    And the file "<out>" mentions "Matilda" nowhere

    Examples:
      | form | out            | words                                         |
      | yaml | gen.heart.yaml | inferred: renew this book (${loan.title})     |
      | kts  | gen.heart.kts  | inferred = "renew this book (${loanTitle})"   |

  Scenario Outline: A list the run went through, page after page, is one loop, and each member's own list is another, as <form>
    A goal run found the members of a company group, five to a page, and
    went through every member on every page, following each page's next
    link, and through each member's books, renewing those that offered it.
    The script names no member, no book and no page: it goes through every
    member the search lists, on however many pages, and every book each has
    out, each time it runs. A member with one book is a list of one.
    Given the file "run.trace.yaml" is the capture "library-company.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | <out>          |
      | --format       |
      | <form>         |
    Then artie exits 0
    And the file "<out>" has these lines, in order
      | line      |
      | <members> |
      | <books>   |
      | <offered> |
    And the file "<out>" mentions "<follow>" nowhere
    And the file "<out>" mentions "whenever" nowhere
    And the file "<out>" mentions "Maria Garcia" nowhere
    And the file "<out>" mentions "The Westing Game" nowhere

    Examples:
      | form | out            | members            | books             | offered         | follow  |
      | yaml | gen.heart.yaml | - for-each: member | - for-each: loan  | - when-offered: | follow: |
      | kts  | gen.heart.kts  | each("member") {   | each("loan") {    | whenOffered(    | follow( |

  Scenario Outline: A value the run read from a loop's member is read from whichever member the loop is at: <form>
    The library renews a company group member's book for the member, with
    their card number, which the run read from the member it opened, two
    loops up. The script reads it from the member each loop is at, by the
    loop's name, and keeps no member of its own.
    Given the file "run.trace.yaml" is the capture "library-company.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | <out>          |
      | --format       |
      | <form>         |
    Then artie exits 0
    And the file "<out>" has these lines, in order
      | line      |
      | <members> |
      | <books>   |
      | <act>     |
    And the file "<out>" mentions '<read>'
    And the file "<out>" mentions '<card>'
    And the file "<out>" mentions "<kept>" nowhere
    And the file "<out>" mentions "21000456" nowhere

    Examples:
      | form | out            | members            | books            | act                                | read                                          | card               | kept     |
      | yaml | gen.heart.yaml | - for-each: member | - for-each: loan | - act: library:renew-for-member    | ${member.id}                                  | card: ${member.id} | keep-as: |
      | kts  | gen.heart.kts  | each("member") {   | each("loan") {   | case("library:renew-for-member") { | val memberId by kept("member") { long("id") } | "card" to memberId | keepAs(  |

  Scenario Outline: Acts each stretch sends its own first and last are one loop over every bed's stretches: <form>
    Frost night walk 14: at each stretch, set hoops over the whole stretch,
    from its first column to its last. Each value is also found earlier in
    the capture's order: 6 as Earth's sixth cell, 10 as Earth's columns, 2
    as Venus's second cell, and as the last column of Earth's first run of
    hoops, at its place in Earth's list. The act is sent from the stretch,
    so, as rule 2.3 reads them, its values come from the stretch, and every
    bed sent the same: one loop over the beds, each over its stretches, each
    value read from whichever stretch the loop is at, and no bed named. A
    place in a list the script never reads is no reason not to loop.
    Given the file "run.trace.yaml" is the capture "frost-stretches-read.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | <out>          |
      | --format       |
      | <form>         |
    Then artie exits 0
    And the file "<out>" has these lines, in order
      | line        |
      | <beds>      |
      | <stretches> |
      | <act>       |
      | <from>      |
      | <to>        |
    And the file "<out>" mentions '<read>'
    And the file "<out>" mentions "Venus" nowhere

    Examples:
      | form | out            | beds            | stretches                       | act                    | from                   | to                  | read                                                   |
      | yaml | gen.heart.yaml | - for-each: bed | - for-each: stretch             | - act: sb:set-hoops    | from: ${stretch.first} | to: ${stretch.last} | follow: sb:stretch                                     |
      | kts  | gen.heart.kts  | each("bed") {   | each("stretch", "sb:stretch") { | case("sb:set-hoops") { | "from" to stretchFirst | "to" to stretchLast | val stretchFirst by kept("stretch") { long("first") }  |

  Scenario: The company script, held as data, is a script as data
    Given the file "run.trace.yaml" is the capture "library-company.trace.yaml"
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    Then artie exits 0
    And the file "gen.heart.yaml" is a script as data, by spec/schemas/heart-script.draft.schema.json

  Scenario: An input the run sent as a number is declared with its type
    A script's inputs arrive as text. Where the run sent an input as an
    integer, the Kotlin script says number.toLong(); held as data, the input
    says its type, and artie run reads it as one.
    Given the file "run.trace.yaml" is
      """
      ---
      run:
        inputs:
          number:
            value: '10'
            given: given
      ---
      mode: script
      say: enter {entry}
      line: 1
      params:
        entry: http://localhost:8392/
      opens: true
      outcome: done
      now:
        state:
          title: Repositories
          hr:manifest:
            forms:
              issues-get:
                - sha256-issues
            digest: sha256-every-form
      ---
      mode: script
      say: act {relation}, number {number}
      line: 2
      within: 1
      params:
        relation: issues-get
        number: 10
      values:
        number:
          value: 10
          type: integer
          from:
            - input: number
      chose:
        kind: form
        relation: issues-get
      guard:
        rung: L2
        form: sha256-issues
      outcome: done
      now:
        state:
          number: 10
      """
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    Then artie exits 0
    And the file "gen.heart.yaml" reads
      """yaml
      # Generated by artie generate from run.trace.yaml.
      # Every selection as that run made it, nested as it nested, with no model.
      # What it was offered is pinned in gen.pins.yaml, held to before every act.
      #   artie run gen.heart.yaml number=10
      heart: 1
      kind: kept
      start: http://localhost:8392/

      inputs:
        number:
          type: integer

      steps:
        - act: issues-get
          fields:
            number: ${number}
      """
    And the file "gen.heart.yaml" is a script as data, by spec/schemas/heart-script.draft.schema.json

  Scenario: A truth an earlier answer also held is the truth sent, not that answer's member
    A truth matches every other truth: that an earlier answer held true at some member says nothing of where the
    true sent came from. Read from that member, a replay where the member is false would send false.
    Given the file "run.trace.yaml" is
      """
      ---
      run:
        inputs: {}
      ---
      mode: script
      say: enter {entry}
      line: 1
      params:
        entry: http://localhost:8395/gardens/2
      opens: true
      outcome: done
      now:
        state:
          name: Venus
          undoable: true
          hr:manifest:
            forms:
              find-beds:
                - sha256-find-beds
            digest: sha256-every-form
      ---
      mode: script
      say: act {relation}, frostTender {frostTender}
      line: 2
      within: 1
      params:
        relation: find-beds
        frostTender: true
      values:
        frostTender:
          value: true
          type: boolean
          from:
            - step: 1
              pointer: /undoable
      chose:
        kind: form
        relation: find-beds
      guard:
        rung: L2
        form: sha256-find-beds
      outcome: done
      now:
        state:
          count: 2
      """
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    Then artie exits 0
    And the file "gen.heart.yaml" reads
      """yaml
      # Generated by artie generate from run.trace.yaml.
      # Every selection as that run made it, nested as it nested, with no model.
      # What it was offered is pinned in gen.pins.yaml, held to before every act.
      #   artie run gen.heart.yaml
      heart: 1
      kind: kept
      start: http://localhost:8395/gardens/2

      steps:
        - act: find-beds
          fields:
            frostTender: true
      """

  Scenario: A follow, a read again, a wait and a check, each written as data from the capture
    The capture of generate.feature's "Without the script" scenario. A
    follow that opens nothing stands alone; the block of an act that made a
    resource reads it again first, sync; the wait and the check are the
    capture's, never the Kotlin of a script: until a relation is offered,
    and a member's value checked. The merge's sha is read from the branch
    the merge is sent from, in a decide that keeps the branch again.
    Given the file "run.trace.yaml" is
      """
      ---
      run:
        inputs:
          owner:
            value: acme
            given: given
          stamp:
            value: 1018-2200
            given: default
            default: 1018-2200
      ---
      mode: script
      say: enter {entry}
      line: 1
      params:
        entry: http://localhost:8392/
      opens: true
      outcome: done
      now:
        state:
          title: Rockets
          hr:manifest:
            forms:
              repos-get:
                - sha256-repos
            digest: sha256-every-form
      ---
      mode: intent
      say: open the repository acme
      line: 2
      within: 1
      params:
        relation: repos-get
        owner: acme
      values:
        owner:
          value: acme
          type: string
          from:
            - input: owner
      reason:
        template: open the repository $owner
        slots:
          owner:
            value: acme
            from:
              - input: owner
      opens: true
      chose:
        kind: form
        relation: repos-get
      guard:
        rung: L2
        form: sha256-repos
      outcome: done
      now:
        state:
          name: rockets
          head_sha: abc123
      ---
      mode: intent
      say: follow its branches
      line: 3
      within: 2
      params:
        relation: branches
      reason:
        template: follow its branches
        slots: {}
      chose:
        kind: link
        relation: branches
        target: /repos/{owner}/branches
      guard:
        rung: L2
      outcome: done
      ---
      mode: intent
      say: start a branch named fix-1018-2200
      line: 4
      within: 2
      params:
        relation: start-branch
        name: fix-1018-2200
      values:
        name:
          value: fix-1018-2200
          type: string
          from:
            - parts:
                1018-2200:
                  input: stamp
      reason:
        template: start a branch named fix-$stamp
        slots:
          stamp:
            value: 1018-2200
            from:
              - input: stamp
      opens: true
      chose:
        kind: form
        relation: start-branch
      guard:
        rung: L2
        set:
          integrity: sha256-set1
        form: sha256-start
      outcome: new resource
      now:
        state:
          ref: fix-1018-2200
          sha: abc123
      ---
      mode: script
      say: until
      line: 5
      within: 4
      params: {}
      waited:
        for: offers("merge")
        reads: 2
      outcome: held
      ---
      mode: intent
      say: merge it
      line: 6
      within: 4
      params:
        relation: merge
        sha: abc123
        merge_method: squash
      values:
        sha:
          value: abc123
          type: string
          from:
            - step: 4
              pointer: /sha
            - step: 2
              pointer: /head_sha
        merge_method:
          value: squash
          type: string
          from:
            - chosen
      reason:
        template: merge it
        slots: {}
      chose:
        kind: form
        relation: merge
      guard:
        rung: L2
        set:
          integrity: sha256-set2
        form: sha256-merge
      outcome: done
      ---
      mode: script
      say: check
      line: 7
      within: 4
      params:
        facts:
          - member: merged
            test: eq true
            held: 'true'
            holds: true
      outcome: held
      ---
      mode: script
      say: return to {address}
      line: 4
      within: 2
      params:
        address: http://localhost:8392/repos/acme/branches
      outcome: done
      ---
      mode: script
      say: return to {address}
      line: 2
      within: 1
      params:
        address: http://localhost:8392/
      outcome: done
      """
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    Then artie exits 0
    And artie prints
      | line                                           |
      | wrote gen.heart.yaml: 1 value to review        |
      | wrote gen.pins.yaml: 3 forms and 1 link pinned |
    And the file "gen.heart.yaml" reads
      """yaml
      # Generated by artie generate from run.trace.yaml.
      # Every selection as that run made it, nested as it nested, with no model.
      # What it was offered is pinned in gen.pins.yaml, held to before every act.
      # A value marked "review:" holds a value the reasoner chose: check it before keeping the script.
      #   artie run gen.heart.yaml owner=acme
      heart: 1
      kind: kept
      start: http://localhost:8392/

      inputs:
        owner:
        stamp:
          default: 1018-2200

      steps:
        - act: repos-get
          fields:
            owner: ${owner}
          intent: open the repository ${owner}
          then:
            - follow: branches
              intent: follow its branches
            - act: start-branch
              fields:
                name: fix-${stamp}
              intent: start a branch named fix-${stamp}
              then:
                - sync: true
                - until:
                    offered: merge
                - decide:
                    steps:
                      - keep-as: sha
                      - act: merge
                        fields:
                          sha: ${sha.sha}
                          merge_method: squash # review: the reasoner chose it, asked "merge it"
                        intent: merge it
                - check:
                    - field: merged
                      is: true
      """
    And the file "gen.heart.yaml" is a script as data, by spec/schemas/heart-script.draft.schema.json

  Scenario: An act whose value the resource it acts on gave is written in a decide that keeps that resource again
    The run worked the role out from the role it read. Someone may change
    it between that read and the act: the act is then refused as stale, and
    a decide reads the resource again, keeps it again and works the value
    out anew from what is there now, rather than stopping.
    Given the file "run.trace.yaml" is
      """
      ---
      run:
        inputs: {}
        source: |-
          act(intent = "find Frodo")
          act(intent = "open Frodo Baggins")
          act(intent = "add retired to his role")
      ---
      mode: script
      say: enter {entry}
      params:
        entry: http://localhost:8392/
      opens: true
      outcome: done
      address: http://localhost:8392/
      ---
      mode: intent
      say: find Frodo
      line: 1
      params:
        relation: search
        name: Frodo
      values:
        name:
          value: Frodo
          type: string
          from:
            - words
      reason:
        template: find Frodo
        slots: {}
      opens: true
      chose:
        kind: form
        relation: search
      guard:
        rung: L0
        form: sha256-search
      outcome: done
      address: http://localhost:8392/employees?name=Frodo
      ---
      mode: intent
      say: open Frodo Baggins
      line: 2
      within: 1
      params:
        relation: item
        title: Frodo Baggins
      values:
        title:
          value: Frodo Baggins
          from:
            - words
      reason:
        template: open Frodo Baggins
        slots: {}
      opens: true
      chose:
        kind: link
        relation: item
        target: http://localhost:8392/employees/1
      outcome: done
      address: http://localhost:8392/employees/1
      now:
        state:
          id: 1
          name: Frodo Baggins
          role: ring bearer
      ---
      mode: intent
      say: add retired to his role
      line: 3
      within: 2
      params:
        relation: update
        role: ring bearer, retired
      values:
        role:
          value: ring bearer, retired
          type: string
          from:
            - parts:
                ring bearer:
                  step: 3
                  pointer: /role
              by: model
      reason:
        template: add retired to his role
        slots: {}
      chose:
        kind: form
        relation: update
      guard:
        rung: L2
        form: sha256-update
      outcome: done
      address: http://localhost:8392/employees/1
      """
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    Then artie exits 0
    And the file "gen.heart.yaml" reads
      """
      # Generated by artie generate from run.trace.yaml.
      # Every selection as that run made it, nested as it nested, with no model.
      # What it was offered is pinned in gen.pins.yaml, held to before every act.
      #   artie run gen.heart.yaml
      heart: 1
      kind: kept
      start: http://localhost:8392/

      steps:
        - act: search
          fields:
            name: Frodo
          inferred: find Frodo
          then:
            - follow: item
              title: Frodo Baggins
              inferred: open Frodo Baggins
              then:
                - decide:
                    steps:
                      - keep-as: role
                      - act: update
                        fields:
                          role: ${role.role}, retired
                        inferred: add retired to his role
      """
    And the file "gen.heart.yaml" is a script as data, by spec/schemas/heart-script.draft.schema.json

  Scenario: Parts of a model's value no one cited are the value as sent, not pieces of earlier answers
    A trace made before the model said where each value came from, or one
    whose model didn't say, still names the parts of a value that earlier
    answers happen to hold: the plan's number 6, a bed's 8 columns, the word
    columns. Read again, they would send another bed's numbers spliced in. A
    model's value is read from an earlier answer only where the model, or the
    goal's words, said it came from there.
    Given the file "run.trace.yaml" is
      """
      ---
      run:
        inputs: {}
        source: |-
          act(intent = "open the bed Ceres")
          act(intent = "set hoops over columns 6 to 8")
      ---
      mode: script
      say: enter {entry}
      params:
        entry: http://localhost:8395/
      opens: true
      outcome: done
      address: http://localhost:8395/
      ---
      mode: intent
      say: open the bed Ceres
      line: 1
      params:
        relation: sb:bed
        title: Ceres
      values:
        title:
          value: Ceres
          from:
            - words
      opens: true
      chose:
        kind: link
        relation: sb:bed
        target: http://localhost:8395/beds/ceres
      outcome: done
      address: http://localhost:8395/beds/ceres
      now:
        state:
          name: Ceres
          plan: 6
          columns: 8
          hoops:
            - run: columns 1 to 5
              along: columns
      ---
      mode: intent
      say: set hoops over columns 6 to 8
      line: 2
      within: 1
      params:
        relation: sb:set-hoops
        location: columns 6 to 8
      values:
        location:
          value: columns 6 to 8
          type: string
          from:
            - parts:
                '6':
                  step: 2
                  pointer: /plan
                '8':
                  step: 2
                  pointer: /columns
                columns:
                  step: 2
                  pointer: /hoops/0/along
      chose:
        kind: form
        relation: sb:set-hoops
      guard:
        rung: L2
        form: sha256-set-hoops
      outcome: done
      address: http://localhost:8395/beds/ceres
      """
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    Then artie exits 0
    And the file "gen.heart.yaml" has these lines
      | line                     |
      | location: columns 6 to 8 |
    And the file "gen.heart.yaml" mentions "${" nowhere

  Scenario: After an act, what it changed is checked, as the run saw it: what it sent, and text it changed to
    A kept script made from a run that did only part of its work, or run
    after a release that changed what an act does, would otherwise finish
    as if it were right. An act works on the resource the run holds; one
    whose form's method changes it (not GET), and that made no new resource,
    answers with that resource's next state. The members that answer changed
    from the state held before are checked: one the act sent, by the same
    value or reference; one it changed to text or a truth, by that value. A
    number, a time or a hash (a commit's, say) it changed to may differ every
    run, so it isn't checked unless the act sent it. No address is compared:
    a search, a GET form, goes elsewhere and is never checked.
    Given the file "run.trace.yaml" is
      """
      ---
      run:
        inputs: {}
        source: |-
          act(intent = "open Frodo Baggins")
          act(intent = "retire him, adding retired to his role")
      ---
      mode: script
      say: enter {entry}
      params:
        entry: http://localhost:8392/
      opens: true
      outcome: done
      address: http://localhost:8392/
      ---
      mode: intent
      say: open Frodo Baggins
      line: 1
      params:
        relation: item
        title: Frodo Baggins
      values:
        title:
          value: Frodo Baggins
          from:
            - words
      reason:
        template: open Frodo Baggins
        slots: {}
      opens: true
      chose:
        kind: link
        relation: item
        target: http://localhost:8392/employees/1
      outcome: done
      address: http://localhost:8392/employees/1
      now:
        state:
          id: 1
          role: ring bearer
          status: working
          version: 1
          revision: 2c7d4f0a91b3e8d6c5f4a3b2c1d0e9f8a7b6c5d4
          updatedAt: 2026-11-03T10:00:00Z
      ---
      mode: intent
      say: retire him, adding retired to his role
      line: 2
      within: 1
      params:
        relation: retire
        role: ring bearer, retired
      values:
        role:
          value: ring bearer, retired
          type: string
          from:
            - parts:
                ring bearer:
                  step: 2
                  pointer: /role
              by: model
      reason:
        template: retire him, adding retired to his role
        slots: {}
      chose:
        kind: form
        relation: retire
        method: PUT
      guard:
        rung: L2
        form: sha256-retire
      outcome: done
      address: http://localhost:8392/employees/1
      now:
        state:
          id: 1
          role: ring bearer, retired
          status: retired
          version: 2
          revision: 9f8e7d6c5b4a39281706f5e4d3c2b1a098f7e6d5
          updatedAt: 2026-11-03T10:00:05Z
      """
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    Then artie exits 0
    And the file "gen.heart.yaml" reads
      """
      # Generated by artie generate from run.trace.yaml.
      # Every selection as that run made it, nested as it nested, with no model.
      # What it was offered is pinned in gen.pins.yaml, held to before every act.
      # After an act, what it changed is checked: the run stops where that no longer holds.
      #   artie run gen.heart.yaml
      heart: 1
      kind: kept
      start: http://localhost:8392/

      steps:
        - follow: item
          title: Frodo Baggins
          inferred: open Frodo Baggins
          then:
            - decide:
                steps:
                  - keep-as: role
                  - act: retire
                    fields:
                      role: ${role.role}, retired
                    inferred: retire him, adding retired to his role
                    then:
                      - check:
                          - field: role
                            is: ${role.role}, retired
                          - field: status
                            is: retired
      """
    And the file "gen.heart.yaml" is a script as data, by spec/schemas/heart-script.draft.schema.json

  Scenario: What the run checks itself right after an act isn't checked twice
    A goal that says "Verify: he is retired" right after the act has the run
    check it there. The act's own check, of what it changed, leaves out each
    member that check holds, so the script says it once: the role, which
    only the act checks, stays in the act's check; the status is the run's.
    Given the file "run.trace.yaml" is
      """
      ---
      run:
        inputs: {}
        source: |-
          act(intent = "open Frodo Baggins")
          act(intent = "retire him, adding retired to his role")
          check("status" to "retired")
      ---
      mode: script
      say: enter {entry}
      params:
        entry: http://localhost:8392/
      opens: true
      outcome: done
      address: http://localhost:8392/
      ---
      mode: intent
      say: open Frodo Baggins
      line: 1
      params:
        relation: item
        title: Frodo Baggins
      values:
        title:
          value: Frodo Baggins
          from:
            - words
      reason:
        template: open Frodo Baggins
        slots: {}
      opens: true
      chose:
        kind: link
        relation: item
        target: http://localhost:8392/employees/1
      outcome: done
      address: http://localhost:8392/employees/1
      now:
        state:
          id: 1
          role: ring bearer
          status: working
      ---
      mode: intent
      say: retire him, adding retired to his role
      line: 2
      within: 1
      params:
        relation: retire
        role: ring bearer, retired
      values:
        role:
          value: ring bearer, retired
          type: string
          from:
            - parts:
                ring bearer:
                  step: 2
                  pointer: /role
              by: model
      reason:
        template: retire him, adding retired to his role
        slots: {}
      chose:
        kind: form
        relation: retire
        method: PUT
      guard:
        rung: L2
        form: sha256-retire
      outcome: done
      address: http://localhost:8392/employees/1
      now:
        state:
          id: 1
          role: ring bearer, retired
          status: retired
      ---
      mode: script
      say: return to {address}
      params:
        address: http://localhost:8392/employees/1
      outcome: done
      address: http://localhost:8392/employees/1
      ---
      mode: script
      say: check
      line: 3
      within: 1
      params:
        facts:
          - member: status
            test: eq retired
            held: retired
            holds: true
      outcome: held
      address: http://localhost:8392/employees/1
      """
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    Then artie exits 0
    And the file "gen.heart.yaml" reads
      """
      # Generated by artie generate from run.trace.yaml.
      # Every selection as that run made it, nested as it nested, with no model.
      # What it was offered is pinned in gen.pins.yaml, held to before every act.
      # After an act, what it changed is checked: the run stops where that no longer holds.
      #   artie run gen.heart.yaml
      heart: 1
      kind: kept
      start: http://localhost:8392/

      steps:
        - follow: item
          title: Frodo Baggins
          inferred: open Frodo Baggins
          then:
            - decide:
                steps:
                  - keep-as: role
                  - act: retire
                    fields:
                      role: ${role.role}, retired
                    inferred: retire him, adding retired to his role
                    then:
                      - check:
                          - field: role
                            is: ${role.role}, retired
            - check:
                - field: status
                  is: retired
      """

  Scenario Outline: A form taken at the entry doesn't say the rung the run read at
    The entry is a bookmark: the service's root, which answers at L0 whatever
    rung is asked, or an address the service handed over, which answers at
    the rung asked. A form taken at the entry answered at L0 says nothing of
    the rung, so a run whose only act was there pins none, and its script
    reads at whatever rung it is run at.
    Given the file "run.trace.yaml" is
      """
      ---
      run:
        inputs: {}
      ---
      mode: script
      say: enter {entry}
      line: 1
      params:
        entry: <entry>
      opens: true
      outcome: done
      address: <entry>
      ---
      mode: script
      say: act {relation}
      line: 2
      within: 1
      params:
        relation: close
      chose:
        kind: form
        relation: close
      guard:
        rung: <answered at>
        form: sha256-close
      outcome: done
      address: http://localhost:8392/issues/10
      """
    When artie is run with
      | argument       |
      | generate       |
      | run.trace.yaml |
      | --out          |
      | gen.heart.yaml |
      | --format       |
      | yaml           |
    Then artie exits 0
    And the file "gen.pins.yaml" has <count> lines that read "rung: <answered at>"

    Examples:
      | entry                           | answered at | count |
      | http://localhost:8392/          | L0          | 0     |
      | http://localhost:8392/issues/10 | L2          | 1     |
