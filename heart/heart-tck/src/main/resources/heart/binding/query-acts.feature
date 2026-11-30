Feature: A QUERY act: a search with a JSON body, answered with its matches
  HTTP QUERY (draft-ietf-httpbis-safe-method-w-body) is a safe request with a
  body: a search whose criteria are too many for a URI. An act declared as a
  QUERY is served at its target like any act, by the binding alone. It is
  safe, so it asks for no If-Match and changes nothing. Its body is checked
  against its schema as any act's is, and it is answered only where the
  resource offers it. Its answer lists the matches the domain found, each an
  `item` link (RFC 6573), titled, as a search page lists them, so a client
  can go through them.

  Background:
    Given these shelves in the shelf server
      | id | label  | price | tags       |
      | 1  | Tea    | 450   | sale, loose |
      | 2  | Coffee | 900   | sale       |
      | 3  | Cocoa  | 300   | loose      |

  Scenario: A QUERY act answers its matches as item links, with no If-Match
    When a client queries {"tags":["sale"],"most":500} to "/shelves/2/actions/find-items" as hal-schema-forms with If-Match ""
    Then the response status is 200
    And the response lists these items
      | href       | title |
      | /shelves/1 | Tea   |

  Scenario: The same QUERY, in HAL-FORMS, answers the same matches
    When a client queries {"tags":["loose"]} to "/shelves/2/actions/find-items" as hal-forms with If-Match ""
    Then the response status is 200
    And the response lists these items
      | href       | title |
      | /shelves/1 | Tea   |
      | /shelves/3 | Cocoa |

  Scenario Outline: A QUERY's answer names its dialect, so a client takes its item links as links: <dialect>
    An answer that names no profile is data only, so a client would drop its links.
    When a client queries {"tags":["sale"]} to "/shelves/2/actions/find-items" as <dialect> with If-Match ""
    Then the response status is 200
    And the response has Content-Type "<type>"
    And the response has a Link to "<profile>" with rel "profile"

    Examples:
      | dialect          | type                           | profile                                      |
      | hal-schema-forms | application/hal+json           | https://w3id.org/heart-rise/hal-schema-forms |
      | hal-forms        | application/prs.hal-forms+json | https://w3id.org/heart-rise/hal-forms        |

  Scenario: A QUERY's answer holds, beside its matches, what the domain says of them
    The domain may say more of what it found than its links do: a garden's
    search for the cells that need water names them in the words its water
    form takes, so a client sends them on with nothing to work out.
    When a client queries {"tags":["loose"]} to "/shelves/2/actions/find-items" as hal-schema-forms with If-Match ""
    Then the response status is 200
    And the response member "labels" is "Tea, Cocoa"
    And the response lists these items
      | href       | title |
      | /shelves/1 | Tea   |
      | /shelves/3 | Cocoa |

  Scenario: A QUERY changes nothing
    When a client queries {"tags":["sale"]} to "/shelves/2/actions/find-items" as hal-schema-forms with If-Match ""
    And a client gets "/shelves/2" as hal-schema-forms
    Then the response has ETag "\"seq-1.hsf.L0.{digest}\""

  Scenario Outline: A QUERY whose body breaks the act's schema is refused: <body>
    When a client queries <body> to "/shelves/2/actions/find-items" as hal-schema-forms with If-Match ""
    Then the response status is 422

    Examples:
      | body                |
      | {"most":-1}         |
      | {"tags":"sale"}     |

  Scenario: A QUERY act asked by POST is not allowed, and says it is a QUERY
    When a client posts {"tags":["sale"]} to "/shelves/2/actions/find-items" as hal-schema-forms with If-Match ""
    Then the response status is 405
    And the response has Allow "QUERY"
