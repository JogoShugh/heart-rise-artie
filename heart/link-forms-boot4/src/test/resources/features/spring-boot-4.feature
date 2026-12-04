Feature: The same jar on Spring Boot 4
  link-forms is built against Spring Boot 3. A service on Spring Boot 4 (Spring Framework 7,
  Spring HATEOAS 3) adds the same jar, on MVC or on WebFlux, and its clients get the same
  answers: unchanged when they don't ask, with forms when they do.

  The workflow service is the one link-forms' own features read, built here on Spring Boot 4.

  Scenario Outline: A client that doesn't ask gets the answer unchanged, on Spring Boot 4
    Given the workflow service on <stack>
    When a client reads "/runs/1" without asking for forms
    Then the answer has no forms anywhere
    And the answer names no profile

    Examples:
      | stack   |
      | MVC     |
      | WebFlux |

  Scenario Outline: Each step offers forms for the acts its state allows, on Spring Boot 4
    Given the workflow service on <stack>
    When a client reads "/runs/1" asking for forms
    Then the steps offer these forms:
      | step       | form    | method | target                           |
      | unit-tests | restart | POST   | /runs/1/steps/unit-tests/restart |
      | lint       | cancel  | POST   | /runs/1/steps/lint/cancel        |
    And step "checkout" offers no forms
    And its "profile" link is "https://github.com/jbadeau/hal-schema-forms"

    Examples:
      | stack   |
      | MVC     |
      | WebFlux |

  Scenario Outline: Acts kept out by annotation or by setting get no form, on Spring Boot 4
    Given the workflow service on <stack>, configured with:
      | linkforms.exclude.operations | POST /runs/{id}/assignment |
    When a client reads "/runs/1" asking for forms
    Then these links of the run have no form:
      | link       |
      | reassign   |
      | lock       |
      | prioritize |
    And these links of step "unit-tests" have no form:
      | link |
      | skip |

    Examples:
      | stack   |
      | MVC     |
      | WebFlux |

  Scenario Outline: A form says what its act takes, on Spring Boot 4
    Given the workflow service on <stack>
    When a client reads "/runs/1" asking for forms
    Then the run offers a "reassign" form to POST "/runs/1/assignment" as "application/json"
    And the "reassign" form of the run has a schema that says:
      | pointer                    | value  |
      | /required/0                | owner  |
      | /properties/note/maxLength | 200    |

    Examples:
      | stack   |
      | MVC     |
      | WebFlux |
