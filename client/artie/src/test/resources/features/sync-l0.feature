Feature: Sync at L0: enter a service and read one collapsed response
  SPEC §6.1, §6.3, §6.4, §6.7. With no Prefer header the server sends state,
  forms and full schemas in one response. The client asks for the
  hal-schema-forms dialect by media type and profile, checks the profile the
  server names in Link, keeps state apart from the manifest, resolves each
  target against the URL it entered at, and holds the ETag for its next act.

  Background:
    Given the service answers GET "http://garden.test/beds/2" with:
      """
      200 OK
      Content-Type: application/hal+json
      ETag: "seq-1.hsf.L0"
      Link: <https://w3id.org/heart-rise/hal-schema-forms>; rel="profile", <https://w3id.org/heart-rise>; rel="profile"

      id: 2
      label: Bed 2
      status: PLANTED
      _links:
        self: {href: /beds/2}
      _forms:
        waterCell:
          _links:
            target: {href: /beds/2/actions/water-cell}
          method: POST
          contentType: application/json
          schema:
            $id: /schemas/6efcb63a723f14bc
            title: Water Cell
            type: object
            properties:
              milliliters: {type: integer, minimum: 1, maximum: 1000, description: Water to add}
            required: [milliliters]
      """

  Scenario: The client asks for the dialect and profile, at rung L0
    It names upstream HAL Schema Forms too, below HEART's profile, so a service that follows
    upstream alone serves it forms as well.

    When the client enters "http://garden.test/beds/2"
    Then the client sent GET "http://garden.test/beds/2" with headers:
      | Accept         | application/hal+json                                                                         |
      | Accept-Profile | <https://w3id.org/heart-rise/hal-schema-forms>, <https://github.com/jbadeau/hal-schema-forms>;q=0.5 |
    And that request had no "Prefer" header

  Scenario: State is held apart from the manifest
    When the client enters "http://garden.test/beds/2"
    Then the resource state contains:
      | key    | value   |
      | id     | 2       |
      | status | PLANTED |
    And the resource state does not contain the key "_forms"
    And the manifest offers exactly "waterCell"

  Scenario: Each target is resolved against the URL the client entered at
    When the client enters "http://garden.test/beds/2"
    Then the "waterCell" affordance is POST to "http://garden.test/beds/2/actions/water-cell"

  Scenario Outline: The schema keeps every JSON Schema keyword: <keyword>
    When the client enters "http://garden.test/beds/2"
    Then the "milliliters" field in the "waterCell" schema has the "<keyword>" keyword

    Examples:
      | keyword     |
      | minimum     |
      | maximum     |
      | description |

  Scenario: Required fields are captured
    When the client enters "http://garden.test/beds/2"
    Then the "waterCell" schema marks "milliliters" as required

  Scenario: The client holds the ETag for its next act
    When the client enters "http://garden.test/beds/2"
    Then the client holds the ETag "seq-1.hsf.L0"

  Scenario Outline: A response that does not name the hal-schema-forms profile is read as data only: <case>
    Given the service answers GET "http://garden.test/beds/9" with:
      """
      200 OK
      Content-Type: application/hal+json
      <profile header>

      id: 9
      """
    When the client enters "http://garden.test/beds/9"
    Then the resource state contains:
      | key | value |
      | id  | 9     |
    And the manifest offers exactly
      | act |

    Examples:
      | case                 | profile header                                                          |
      | another profile      | Link: <https://w3id.org/heart-rise/hal-forms>; rel="profile" |
      | no profile link      | Link: </beds/9>; rel="self"                                             |
      | withdrawn media-type | X-Note: profile only in Content-Type parameter                          |

  Scenario Outline: A service that names upstream HAL Schema Forms is read with its forms, by <how>
    A service that follows upstream HAL Schema Forms (https://github.com/jbadeau/hal-schema-forms)
    and names no HEART profile serves every form inline, as at L0. It may key a form by a plain
    name, and send no ETag.

    Given the service answers GET "http://workflow.test/runs/1/steps/unit-tests" with:
      """
      200 OK
      Content-Type: application/hal+json;profile="https://github.com/jbadeau/hal-schema-forms"
      <profile header>

      name: unit-tests
      status: FAILED
      _links:
        self: {href: /runs/1/steps/unit-tests}
        restart: {href: /runs/1/steps/unit-tests/restart}
        <profile link>
      _forms:
        restart:
          _links:
            target: {href: /runs/1/steps/unit-tests/restart}
          method: POST
          contentType: application/json
          schema: {type: object, additionalProperties: false}
      """
    When the client enters "http://workflow.test/runs/1/steps/unit-tests"
    Then the manifest offers exactly "restart"
    And the "restart" affordance is POST to "http://workflow.test/runs/1/steps/unit-tests/restart"

    Examples:
      | how             | profile header                                                     | profile link                                                   |
      | its Link header | Link: <https://github.com/jbadeau/hal-schema-forms>; rel="profile" | log: {href: /runs/1/log}                                       |
      | its own links   | X-Note: no Link header                                             | profile: {href: "https://github.com/jbadeau/hal-schema-forms"} |

  Scenario: An act on a resource that names only upstream HAL Schema Forms, with no ETag, carries no If-Match
    HEART asks a client to send If-Match even when it holds no ETag, so an act is never a blind write. A
    service that follows upstream HAL Schema Forms alone never asked for that, and may refuse an If-Match
    that matches nothing. With no ETag held, the client sends none.

    Given the service answers GET "http://workflow.test/runs/1/steps/unit-tests" with:
      """
      200 OK
      Content-Type: application/hal+json;profile="https://github.com/jbadeau/hal-schema-forms"
      Link: <https://github.com/jbadeau/hal-schema-forms>; rel="profile"

      name: unit-tests
      status: FAILED
      _links:
        self: {href: /runs/1/steps/unit-tests}
        restart: {href: /runs/1/steps/unit-tests/restart}
      _forms:
        restart:
          _links:
            target: {href: /runs/1/steps/unit-tests/restart}
          method: POST
          contentType: application/json
          schema: {type: object, additionalProperties: false}
      """
    And the service answers POST "http://workflow.test/runs/1/steps/unit-tests/restart" with:
      """
      200 OK
      Content-Type: application/hal+json;profile="https://github.com/jbadeau/hal-schema-forms"

      name: unit-tests
      status: RUNNING
      _links:
        self: {href: /runs/1/steps/unit-tests}
      """
    When the client enters "http://workflow.test/runs/1/steps/unit-tests"
    And the client acts on "restart" with:
      """yaml
      {}
      """
    Then the client sent POST "http://workflow.test/runs/1/steps/unit-tests/restart" with headers:
      | Content-Type | application/json |
    And that request had no "If-Match" header

  Scenario: A file a static host serves as plain JSON, naming the profile in its own links, is read with its links
    A static file host, such as GitHub Pages, sends no Link header and serves
    a .json file as application/json. A resource it serves that names the
    hal-schema-forms profile in its own _links.profile is HEART all the same
    (SPEC §6.1): its links are read, as they would be from a HEART service.
    Given the service answers GET "http://files.test/workspace.json" with:
      """
      200 OK
      Content-Type: application/json

      title: Workspace
      _links:
        self: {href: /workspace.json}
        profile: {href: "https://w3id.org/heart-rise/hal-schema-forms"}
        item:
          - {href: "http://garden.test/beds/2", title: Bed 2}
          - {href: "http://garden.test/beds/3", title: Bed 3}
      """
    When the client enters "http://files.test/workspace.json"
    Then the resource state contains:
      | key   | value     |
      | title | Workspace |
    And the resource links to "item" titled "Bed 2, Bed 3"
