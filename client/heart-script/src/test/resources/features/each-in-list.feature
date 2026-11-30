Feature: A loop over a list the resource holds acts once for each entry, with no model
  A frost night: each bed is covered once for each run of hoops it holds,
  and hoops are set over each stretch it has with none. One bed holds two
  runs, another one, another none. The bed lists them itself, so a kept
  script needs no model to work out how many acts a bed needs, or where:
  it acts once for each entry the list holds, each entry kept by the loop's
  name while its steps run. The list is the one the bed held when the loop
  began; after each entry the bed is read again, so the next act is made on
  the bed as it is now.

  Background:
    Given a service holds these resources
      | address  | title  | state |
      | /        | Garden |       |
      | /beds/1  | Earth  |       |
      | /beds/2  | Pluto  |       |
    And these links
      | at | relation | title | to      |
      | /  | item     | Earth | /beds/1 |
      | /  | item     | Pluto | /beds/2 |
    And these forms
      | at      | relation | leads to | outcome |
      | /beds/1 | cover    | /beds/1  | done    |
      | /beds/2 | cover    | /beds/2  | done    |
    And the resource at "/beds/1" holds
      """
      {"name": "Earth", "hoops": [{"run": "1 to 4"}, {"run": "6 to 9"}]}
      """
    And the resource at "/beds/2" holds
      """
      {"name": "Pluto", "hoops": []}
      """

  Scenario: Each run of hoops a bed holds is covered once, and a bed with none is left alone, as data
    When this script held as data runs
      """yaml
      heart: 1
      kind: kept
      start: scripted://service/
      steps:
        - for-each: bed
          then:
            - for-each: hoop
              in: hoops
              then:
                - act: cover
                  fields:
                    location: ${hoop.run}
      """
    Then the script finished
    And the client's acts and reasons, joined, are 'act cover {"location":"1 to 4"}; act cover {"location":"6 to 9"}'

  Scenario: The same in Kotlin
    When this script runs
      """kotlin
      heart("scripted://service/") {
          each("bed") {
              eachIn("hoop", "hoops") { hoop ->
                  act("cover", "location" to hoop["run"])
              }
          }
      }
      """
    Then the script finished
    And the client's acts and reasons, joined, are 'act cover {"location":"1 to 4"}; act cover {"location":"6 to 9"}'
