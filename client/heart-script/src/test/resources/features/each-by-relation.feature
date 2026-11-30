Feature: A loop over the members a resource links by a relation of its own
  A plan links each of its gardens as sb:garden, not as item. A kept
  script goes through every garden the plan links, by that relation, and
  acts in each, naming none: a garden added to the plan is gone through
  too, with no model.

  Background:
    Given a service holds these resources
      | address    | title     | state |
      | /          | Plan      |       |
      | /gardens/1 | Home      |       |
      | /gardens/2 | Community |       |
    And these links
      | at | relation | title     | to         |
      | /  | garden   | Home      | /gardens/1 |
      | /  | garden   | Community | /gardens/2 |
    And these forms
      | at         | relation  | leads to   | outcome |
      | /gardens/1 | find-beds | /gardens/1 | done    |
      | /gardens/2 | find-beds | /gardens/2 | done    |

  Scenario: Each garden the plan links is searched, as data
    When this script held as data runs
      """yaml
      heart: 1
      kind: kept
      start: scripted://service/
      steps:
        - for-each: garden
          follow: garden
          then:
            - act: find-beds
      """
    Then the script finished
    And the client's acts and reasons, joined, are 'act find-beds; act find-beds'

  Scenario: The same in Kotlin
    When this script runs
      """kotlin
      heart("scripted://service/") {
          each("garden", "garden") {
              act("find-beds")
          }
      }
      """
    Then the script finished
    And the client's acts and reasons, joined, are 'act find-beds; act find-beds'
