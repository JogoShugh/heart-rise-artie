Feature: Forms beside the links a resource offers now
  A service built on stock Spring HATEOAS already decides which links a resource carries in the
  state it is in. With link-forms on its classpath, a client that asks for HAL Schema Forms also
  gets a form beside each link that leads to an act: its method, its target, and the JSON Schema
  of what to send. A client that doesn't ask gets the answer the service always gave.

  The forms follow upstream HAL Schema Forms, https://github.com/jbadeau/hal-schema-forms. The
  workflow service below is stock Spring, once on MVC and once on WebFlux. Its code names no form
  and knows nothing of link-forms: run 1 has a step that failed and a step still running, and
  run 2 has finished.

  Scenario Outline: A client that doesn't ask gets the answer unchanged
    Given the workflow service on <stack>
    When a client reads "/runs/1" without asking for forms
    Then the answer has no forms anywhere
    And the answer names no profile
    And the answer has these headers:
      | header | value          |
      | Vary   | Accept-Profile |

    Examples:
      | stack   |
      | MVC     |
      | WebFlux |

  Scenario Outline: Each step offers forms for the acts its state allows
    Given the workflow service on <stack>
    When a client reads "/runs/1" with these headers:
      | <header> | <value> |
    Then the steps offer these forms:
      | step       | form    | method | target                           |
      | unit-tests | restart | POST   | /runs/1/steps/unit-tests/restart |
      | lint       | cancel  | POST   | /runs/1/steps/lint/cancel        |
    And step "checkout" offers no forms

    Examples:
      | stack   | header         | value                                                                      |
      | MVC     | Accept-Profile | <https://github.com/jbadeau/hal-schema-forms>                              |
      | MVC     | Accept         | application/hal+json;profile="https://github.com/jbadeau/hal-schema-forms" |
      | WebFlux | Accept-Profile | <https://github.com/jbadeau/hal-schema-forms>                              |
      | WebFlux | Accept         | application/hal+json;profile="https://github.com/jbadeau/hal-schema-forms" |

  Scenario Outline: The answer says which profile its forms follow
    Given the workflow service on <stack>
    When a client reads "/runs/1" asking for forms
    Then the answer has these headers:
      | header       | value                                                                      |
      | Content-Type | application/hal+json;profile="https://github.com/jbadeau/hal-schema-forms" |
      | Vary         | Accept-Profile                                                             |
    And its Link header names "https://github.com/jbadeau/hal-schema-forms" as its profile
    And its "profile" link is "https://github.com/jbadeau/hal-schema-forms"

    Examples:
      | stack   |
      | MVC     |
      | WebFlux |

  Scenario Outline: A form says what its act takes, from the type the handler reads
    Given the workflow service on <stack>
    When a client reads "/runs/1" asking for forms
    Then the run offers a "reassign" form to POST "/runs/1/assignment" as "application/json"
    And the "reassign" form of the run has a schema that says:
      | pointer                    | value  |
      | /type                      | object |
      | /required/0                | owner  |
      | /properties/owner/type     | string |
      | /properties/note/type      | string |
      | /properties/note/maxLength | 200    |

    Examples:
      | stack   |
      | MVC     |
      | WebFlux |

  Scenario Outline: An act that takes no body gets a form that sends nothing
    Given the workflow service on <stack>
    When a client reads "/runs/1" asking for forms
    Then the "restart" form of step "unit-tests" has a schema that says:
      | pointer               | value  |
      | /type                 | object |
      | /additionalProperties | false  |
    And the "restart" form of step "unit-tests" names the content type "application/json"

    Examples:
      | stack   |
      | MVC     |
      | WebFlux |

  Scenario Outline: A link to something to read, or to another service, gets no form
    Given the workflow service on <stack>
    When a client reads "/runs/1" asking for forms
    Then these links of the run have no form:
      | link    |
      | self    |
      | log     |
      | docs    |
      | discard |

    Examples:
      | stack   |
      | MVC     |
      | WebFlux |

  Scenario Outline: A target that answers more than one act gets a form only when the service says which
    The run's "discard" link and its "self" link have the same target, which answers GET and
    DELETE. Nothing in the code says which one "discard" means, so a setting says it.

    Given the workflow service on <stack>, configured with:
      | linkforms.methods.discard | DELETE |
    When a client reads "/runs/1" asking for forms
    Then the run offers a "discard" form to DELETE "/runs/1"
    And the "discard" form of the run names no content type
    And these links of the run have no form:
      | link |
      | self |

    Examples:
      | stack   |
      | MVC     |
      | WebFlux |

  Scenario Outline: A finished run offers no forms
    Given the workflow service on <stack>
    When a client reads "/runs/2" asking for forms
    Then the answer has no forms anywhere
    And its "profile" link is "https://github.com/jbadeau/hal-schema-forms"

    Examples:
      | stack   |
      | MVC     |
      | WebFlux |

  Scenario Outline: Acting through a form changes what the resource offers next
    Given the workflow service on <stack>
    And a client has restarted step "unit-tests" of run "1" through its form
    When a client reads "/runs/1" asking for forms
    Then the steps offer these forms:
      | step       | form   | method | target                          |
      | unit-tests | cancel | POST   | /runs/1/steps/unit-tests/cancel |
      | lint       | cancel | POST   | /runs/1/steps/lint/cancel       |

    Examples:
      | stack   |
      | MVC     |
      | WebFlux |

  Scenario Outline: An answer that isn't HAL is left as the service wrote it
    Given the workflow service on <stack>
    When a client reads "/runs/1/log" as plain text, asking for forms
    Then the answer is plain text:
      """
      checkout: ok
      unit-tests: 3 failed
      """

    Examples:
      | stack   |
      | MVC     |
      | WebFlux |
