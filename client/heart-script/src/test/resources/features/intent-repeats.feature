Feature: A reasoned step that repeats acts on the resource it is at until nothing more is asked there
  A frost night: each bed its search finds is covered, one cover for each
  run of hoops it holds. One bed holds two runs, another one, another none.
  A reasoned step makes one act, so a kept script would cover one run of a
  bed that holds two. With repeat, the step acts again on the same resource,
  read again, until the reasoner finds nothing more the words ask there (it
  asks, or what it chose is not offered), at most the times repeat says. A
  bed that needs nothing ends the step as quietly as one covered.

  Background:
    Given a service holds these resources
      | address    | title    | state       |
      | /          | Garden   |             |
      | /beds/1    | Earth    | two open    |
      | /beds/1a   | Earth    | one open    |
      | /beds/1b   | Earth    | covered     |
      | /beds/2    | Pluto    | nothing set |
    And these links
      | at | relation | title | to      |
      | /  | item     | Earth | /beds/1 |
      | /  | item     | Pluto | /beds/2 |
    And these forms
      | at       | relation | leads to | outcome |
      | /beds/1  | cover    | /beds/1a | done    |
      | /beds/1a | cover    | /beds/1b | done    |
    And the reasoner chooses, by the state it holds
      | intent       | holding  | selection | relation | fields |
      | cover it all | two open | act       | cover    | {}     |
      | cover it all | one open | act       | cover    | {}     |
    And the reasoner asks, by the state it holds
      | intent       | holding     | question                       |
      | cover it all | covered     | Every run here is covered.     |
      | cover it all | nothing set | This bed holds no hoops to cover. |

  Scenario Outline: Each bed is covered as often as it needs, and one needing nothing ends quietly: repeat <repeat>
    When this script held as data runs, allowed a reasoner, falling back to its words: no
      """yaml
      heart: 1
      kind: kept
      start: scripted://service/
      steps:
        - for-each: bed
          then:
            - intent: cover it all
              reasoned: true
              repeat: <repeat>
      """
    Then the script finished
    And the client's acts and reasons, joined, are "<made>"

    Examples:
      | repeat | made                                                                                                     |
      | 5      | reason cover it all; act cover; reason cover it all; act cover; reason cover it all; reason cover it all |
      | 1      | reason cover it all; act cover; reason cover it all                                                      |

  Scenario: The same in Kotlin, an act in words with repeat
    When this script runs, allowed a reasoner
      """kotlin
      heart("scripted://service/") {
          each("bed") {
              act(intent = "cover it all", repeat = 5)
          }
      }
      """
    Then the script finished
    And the client's acts and reasons, joined, are "reason cover it all; act cover; reason cover it all; act cover; reason cover it all; reason cover it all"
