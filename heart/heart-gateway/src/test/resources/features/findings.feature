Feature: Findings from SonarQube and Veracode, in the finding profile's words
  A security team reads its findings in two tools. Each gateway serves one of
  them as the profile finding says it: a finding's state is open, pending,
  dismissed or fixed, its severity critical, high, medium, low or info, and
  each member said otherwise keeps the tool's own value under upstream. Its
  acts are the profile's: comment, dismiss, and what each tool does besides.
  SonarQube dismisses a finding at once. Veracode only takes a proposal, which
  an approver accepts or rejects, so a dismissal there is pending, never
  dismissed. Neither tool reads one finding by its id, so the gateway reads it
  from the tool's list. Both gateways serve the same relations; the client
  never names the tool.

  Scenario Outline: The service index offers a finding by its id, and a search of the findings
    Given the <tool> gateway with the shipped connector
    When a client reads the service index through the <tool> gateway
    Then the index links these relations to templates
      | relation           |
      | finding:find-by-id |
      | finding:find       |

    Examples:
      | tool      |
      | SonarQube |
      | Veracode  |

  Scenario Outline: A finding read by its id is in the profile's words
    Given the <tool> gateway with the shipped connector
    And <tool> holds the finding "<id>", "<status upstream>", of severity "<severity upstream>"
    When a client follows "finding:find-by-id" with "<id>" through the <tool> gateway
    Then the <tool> gateway answers 200
    And the finding holds
      | pointer   | value      |
      | /state    | <state>    |
      | /severity | <severity> |

    Examples:
      | tool      | id        | status upstream | severity upstream | state     | severity |
      | SonarQube | AZy1-Lp0c | OPEN            | CRITICAL          | open      | high     |
      | SonarQube | AZy1-Lp0d | CONFIRMED       | MAJOR             | open      | medium   |
      | SonarQube | AZy1-Lp0e | FALSE_POSITIVE  | BLOCKER           | dismissed | critical |
      | SonarQube | AZy1-Lp0f | ACCEPTED        | MINOR             | dismissed | low      |
      | SonarQube | AZy1-Lp0g | FIXED           | INFO              | fixed     | info     |
      | Veracode  | 1234      | OPEN NONE       | 4                 | open      | high     |
      | Veracode  | 1235      | OPEN PROPOSED   | 5                 | pending   | critical |
      | Veracode  | 1236      | OPEN APPROVED   | 3                 | dismissed | medium   |
      | Veracode  | 1237      | OPEN REJECTED   | 2                 | open      | low      |
      | Veracode  | 1238      | CLOSED NONE     | 0                 | fixed     | info     |

  Scenario Outline: An id no finding has is not found
    Given the <tool> gateway with the shipped connector
    And <tool> holds the finding "<id>", "<status upstream>", of severity "<severity upstream>"
    When a client follows "finding:find-by-id" with "<other id>" through the <tool> gateway
    Then the <tool> gateway answers 404

    Examples:
      | tool      | id        | status upstream | severity upstream | other id  |
      | SonarQube | AZy1-Lp0c | OPEN            | CRITICAL          | AZy1-Zz99 |
      | Veracode  | 1234      | OPEN NONE       | 4                 | 9999      |

  Scenario Outline: A search by field and value finds every match, across the tool's pages
    The tools page their lists two to a page here, so the matches span pages.
    Given the <tool> gateway with the shipped connector
    And <tool> lists two findings a page
    And <tool> holds these findings
      | id      | status upstream | severity upstream |
      | <one>   | <open>          | <high>            |
      | <two>   | <open>          | <low>             |
      | <three> | <open>          | <high>            |
      | <four>  | <open>          | <high>            |
    When a client follows "finding:find" with "<field>" as "<value>" through the <tool> gateway
    Then the <tool> gateway answers 200
    And the search found the findings "<found>"

    Examples:
      | tool      | field      | value    | open      | high     | low   | one       | two       | three     | four      | found                         |
      | SonarQube | severities | CRITICAL | OPEN      | CRITICAL | MINOR | AZy1-Lp0c | AZy1-Lp0d | AZy1-Lp0e | AZy1-Lp0f | AZy1-Lp0c, AZy1-Lp0e, AZy1-Lp0f |
      | Veracode  | severity   | 4        | OPEN NONE | 4        | 2     | 1234      | 1235      | 1236      | 1237      | 1234, 1236, 1237              |

  Scenario Outline: An act is sent to the tool in its own words, and the finding says what it did
    Given the <tool> gateway with the shipped connector
    And <tool> holds the finding "<id>", "<status upstream>", of severity "<severity upstream>"
    When a client follows "finding:find-by-id" with "<id>" through the <tool> gateway
    And the client sends "finding:<act>" with <input> and the ETag it holds, through the <tool> gateway
    Then the <tool> gateway answers 200
    And <tool> was asked to POST "<path>" with <sent>, as <encoding>
    And the finding holds
      | pointer | value   |
      | /state  | <state> |

    Examples:
      | tool      | id        | status upstream | severity upstream | act               | input                                                              | path                      | sent                                                                                  | encoding | state     |
      | SonarQube | AZy1-Lp0c | OPEN            | CRITICAL          | dismiss           | {"reason":"false-positive"}                                        | /api/issues/do_transition | {"issue":"AZy1-Lp0c","transition":"falsepositive"}                                    | form     | dismissed |
      | SonarQube | AZy1-Lp0c | OPEN            | CRITICAL          | dismiss           | {"reason":"accepted-risk"}                                         | /api/issues/do_transition | {"issue":"AZy1-Lp0c","transition":"accept"}                                           | form     | dismissed |
      | SonarQube | AZy1-Lp0e | FALSE_POSITIVE  | BLOCKER           | reopen            | {}                                                                 | /api/issues/do_transition | {"issue":"AZy1-Lp0e","transition":"reopen"}                                           | form     | open      |
      | SonarQube | AZy1-Lp0c | OPEN            | CRITICAL          | comment           | {"comment":"The input is escaped before the query."}               | /api/issues/add_comment   | {"issue":"AZy1-Lp0c","text":"The input is escaped before the query."}                | form     | open      |
      | SonarQube | AZy1-Lp0c | OPEN            | CRITICAL          | assign            | {"assignee":"miller"}                                              | /api/issues/assign        | {"issue":"AZy1-Lp0c","assignee":"miller"}                                             | form     | open      |
      | Veracode  | 1234      | OPEN NONE       | 4                 | dismiss           | {"reason":"false-positive","comment":"The input is escaped."}      | /annotations              | {"issue_list":"1234","action":"FP","comment":"The input is escaped."}                 | json     | pending   |
      | Veracode  | 1234      | OPEN NONE       | 4                 | dismiss           | {"reason":"by-environment","comment":"Only reachable inside."}     | /annotations              | {"issue_list":"1234","action":"OSENV","comment":"Only reachable inside."}             | json     | pending   |
      | Veracode  | 1234      | OPEN NONE       | 4                 | comment           | {"comment":"Seen in review."}                                      | /annotations              | {"issue_list":"1234","action":"COMMENT","comment":"Seen in review."}                  | json     | open      |
      | Veracode  | 1235      | OPEN PROPOSED   | 5                 | approve-dismissal | {"comment":"Agreed: escaped."}                                     | /annotations              | {"issue_list":"1235","action":"ACCEPTED","comment":"Agreed: escaped."}                | json     | dismissed |
      | Veracode  | 1235      | OPEN PROPOSED   | 5                 | reject-dismissal  | {"comment":"Not escaped on the admin path."}                       | /annotations              | {"issue_list":"1235","action":"REJECTED","comment":"Not escaped on the admin path."}  | json     | open      |

  Scenario Outline: A finding offers the acts its tool allows now, and says why the others are absent
    Given the <tool> gateway with the shipped connector
    And <tool> holds the finding "<id>", "<status upstream>", of severity "<severity upstream>"
    When a client follows "finding:find-by-id" with "<id>" through the <tool> gateway
    Then the finding offers "<offered>"
    And the <tool> gateway says "finding:<absent>" is absent because "<reason>"

    Examples:
      | tool      | id        | status upstream | severity upstream | offered                                     | absent  | reason                                                                  |
      | SonarQube | AZy1-Lp0c | OPEN            | CRITICAL          | comment, dismiss, assign                    | reopen  | The finding is open; there is nothing to reopen.                        |
      | SonarQube | AZy1-Lp0e | FALSE_POSITIVE  | BLOCKER           | comment, reopen, assign                     | dismiss | The finding is already dismissed.                                       |
      | SonarQube | AZy1-Lp0g | FIXED           | INFO              | comment                                     | reopen  | SonarQube closes a fixed finding itself; a scan that finds it reopens it. |
      | Veracode  | 1234      | OPEN NONE       | 4                 | comment, dismiss                            | approve-dismissal | No dismissal is proposed.                                     |
      | Veracode  | 1235      | OPEN PROPOSED   | 5                 | comment, approve-dismissal, reject-dismissal | dismiss | A dismissal is already proposed; an approver accepts or rejects it.     |
      | Veracode  | 1236      | OPEN APPROVED   | 3                 | comment                                     | dismiss | The finding is already dismissed.                                       |
      | Veracode  | 1238      | CLOSED NONE     | 0                 | comment                                     | dismiss | The finding is fixed: the last scan no longer found it.                 |
