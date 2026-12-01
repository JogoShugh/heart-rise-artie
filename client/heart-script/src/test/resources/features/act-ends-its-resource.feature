Feature: An act that ends the resource it was offered on
  Setting hoops over a bare stretch of a bed makes it a run of hoops: the
  stretch is no more, and reading it again is not found. Back from such an
  act, a script goes on from what the act led to, and notes that the
  resource it acted on is gone, instead of stopping at a resource the act
  itself ended.

  Background:
    Given a service holds these resources
      | address      | title           | state |
      | /            | Bed             |       |
      | /stretches/1 | columns 6 to 10 |       |
      | /runs/1      | columns 6 to 10 |       |
    And these links
      | at | relation | title           | to           |
      | /  | stretch  | columns 6 to 10 | /stretches/1 |
    And these forms
      | at           | relation  | leads to | outcome                 |
      | /stretches/1 | set-hoops | /runs/1  | new resource, ending it |

  Scenario: Back from an act that ended the stretch it was offered on, the script goes on from the run it made
    When this script runs
      """kotlin
      heart("scripted://service/") {
          each("stretch", "stretch") {
              act("set-hoops") {}
          }
      }
      """
    Then the script finished
    And the script noted "/stretches/1 is gone, ended by set-hoops: going on from /runs/1"

  Scenario: The trace says the stretch was gone when the script came back to it, not that the read was refused
    When this script runs, written to a trace
      """kotlin
      heart("scripted://service/") {
          each("stretch", "stretch") {
              act("set-hoops") {}
          }
      }
      """
    Then the trace has these steps
      | step | say                             | outcome      | at           |
      | 1    | enter {entry}                   | done         | /            |
      | 2    | follow {relation}, titled {title} | done       | /stretches/1 |
      | 3    | act {relation}                  | new resource | /runs/1      |
      | 4    | return to {address}             | gone         | /runs/1      |
      | 5    | return to {address}             | done         | /            |
