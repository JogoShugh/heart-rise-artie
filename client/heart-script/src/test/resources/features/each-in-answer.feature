Feature: A loop over a list an act's answer held acts once for each entry, back where the act was made
  A frost night: each bed's search for cells to water answers with the
  places it found, but the answer offers no act of its own. Watering is
  the bed's. So a kept script searches the bed, and back at the bed waters
  once for each place the search's answer listed, read from the last
  answer that act gave: no model to work out where, and nothing watered
  where the search found nothing.

  Background:
    Given a service holds these resources
      | address        | title  | state |
      | /              | Garden |       |
      | /beds/1        | Earth  |       |
      | /beds/2        | Pluto  |       |
      | /beds/1/found  | Found  |       |
      | /beds/2/found  | Found  |       |
    And these links
      | at | relation | title | to      |
      | /  | item     | Earth | /beds/1 |
      | /  | item     | Pluto | /beds/2 |
    And these forms
      | at      | relation   | leads to      | outcome |
      | /beds/1 | find-cells | /beds/1/found | done    |
      | /beds/2 | find-cells | /beds/2/found | done    |
      | /beds/1 | water      | /beds/1       | done    |
      | /beds/2 | water      | /beds/2       | done    |
    And the resource at "/beds/1/found" holds
      """
      {"toTend": [{"location": "A1 to B4"}, {"location": "C1"}]}
      """
    And the resource at "/beds/2/found" holds
      """
      {"toTend": []}
      """

  Scenario: Each place a bed's search found is watered at the bed, and a bed whose search found none is left dry, as data
    When this script held as data runs
      """yaml
      heart: 1
      kind: kept
      start: scripted://service/
      steps:
        - for-each: bed
          then:
            - act: find-cells
              then: []
            - for-each: spot
              in: toTend
              of: find-cells
              then:
                - act: water
                  fields:
                    location: ${spot.location}
      """
    Then the script finished
    And the client's acts and reasons, joined, are 'act find-cells; act water {"location":"A1 to B4"}; act water {"location":"C1"}; act find-cells'

  Scenario: The same in Kotlin
    When this script runs
      """kotlin
      heart("scripted://service/") {
          each("bed") {
              act("find-cells") {}
              eachIn("spot", "toTend", of = "find-cells") { spot ->
                  act("water", "location" to spot["location"])
              }
          }
      }
      """
    Then the script finished
    And the client's acts and reasons, joined, are 'act find-cells; act water {"location":"A1 to B4"}; act water {"location":"C1"}; act find-cells'
