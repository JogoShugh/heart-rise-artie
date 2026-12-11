Feature: Findings from SonarQube and Veracode, in the finding profile's words
  A security team reads its findings in two tools. Each gateway serves one of
  them as the profile finding says it: a finding's fields are the profile's,
  each mapped from the tool's own (its state is open, pending, dismissed or
  fixed, its severity critical, high, medium, low or info), and the tool's
  fields no profile field is made from are kept under unmapped, as OCSF keeps
  them. A field a tool has nothing for is left out. Its acts are the
  profile's: comment, dismiss, and what each tool does besides.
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

  Scenario: A finding says the profile's fields, whichever tool it is from
    A blank cell: the finding has no such field, since its tool has nothing for it.
    Given each tool's gateway with its shipped connector
    And the tools hold these findings
      | tool      | id        | status upstream                        | severity upstream | assignee |
      | SonarQube | AZy1-Lp0e | FALSE_POSITIVE                         | CRITICAL          | miller   |
      | Veracode  | 1235      | OPEN PROPOSED POTENTIAL_FALSE_POSITIVE | 4                 |          |
    When a client reads each finding by its id, through its tool's gateway
    Then the findings hold, by tool
      | pointer     | SonarQube                                                                         | Veracode                           |
      | /id         | AZy1-Lp0e                                                                         | 1235                               |
      | /title      | Change this code to not construct SQL queries directly from user-controlled data. | SQL Injection                      |
      | /kind       | vulnerability                                                                     | vulnerability                      |
      | /state      | dismissed                                                                         | pending                            |
      | /severity   | high                                                                              | high                               |
      | /reason     | false-positive                                                                    | false-positive                     |
      | /rule       | javasecurity:S3649                                                                | CWE-89                             |
      | /file       | src/main/java/acme/web/Orders.java                                                | src/main/java/acme/web/Orders.java |
      | /line       | 42                                                                                | 42                                 |
      | /assignee   | miller                                                                            |                                    |
      | /first_seen | 2026-11-02T10:00:00Z                                                              | 2026-11-02T10:00:00Z               |
      | /last_seen  |                                                                                   | 2026-12-08T10:00:00Z               |

  Scenario: A finding keeps the tool's other fields under unmapped, and nothing else beside the profile's
    A blank cell: the finding has no such member. A field a profile field is made from is not kept twice.
    Given each tool's gateway with its shipped connector
    And the tools hold these findings
      | tool      | id        | status upstream | severity upstream |
      | SonarQube | AZy1-Lp0c | OPEN            | CRITICAL          |
      | Veracode  | 1234      | OPEN NONE       | 4                 |
    When a client reads each finding by its id, through its tool's gateway
    Then each finding's members are among these
      | member     |
      | id         |
      | title      |
      | kind       |
      | state      |
      | severity   |
      | reason     |
      | rule       |
      | file       |
      | line       |
      | assignee   |
      | first_seen |
      | last_seen  |
      | unmapped   |
      | _links     |
      | _forms     |
    And the findings hold, by tool
      | pointer                            | SonarQube                | Veracode |
      | /unmapped/project                  | acme:web                 |          |
      | /unmapped/type                     | VULNERABILITY            |          |
      | /unmapped/status                   | OPEN                     |          |
      | /unmapped/updateDate               | 2026-12-08T10:00:00+0000 |          |
      | /unmapped/impacts/0/severity       | HIGH                     |          |
      | /unmapped/scan_type                |                          | STATIC   |
      | /unmapped/finding_status/new       |                          | false    |
      | /unmapped/finding_details/module   |                          | web.jar  |
      | /unmapped/key                      |                          |          |
      | /unmapped/issueStatus              |                          |          |
      | /unmapped/issue_id                 |                          |          |
      | /unmapped/finding_status/status    |                          |          |
      | /unmapped/finding_details/severity |                          |          |

  Scenario Outline: Asked for its provenance, a finding carries the tool's whole record as raw_data
    Given the <tool> gateway with the shipped connector
    And <tool> holds the finding "<id>", "<status upstream>", of severity "<severity upstream>"
    When a client follows "finding:find-by-id" with "<id>", preferring "provenance", through the <tool> gateway
    Then the <tool> gateway answers 200
    And the answer says it applied the preference "provenance"
    And the finding holds
      | pointer       | value               |
      | /id           | <id>                |
      | /severity     | high                |
      | <id at>       | <id>                |
      | <severity at> | <severity upstream> |

    Examples:
      | tool      | id        | status upstream | severity upstream | id at              | severity at                        |
      | SonarQube | AZy1-Lp0c | OPEN            | CRITICAL          | /raw_data/key      | /raw_data/severity                 |
      | Veracode  | 1234      | OPEN NONE       | 4                 | /raw_data/issue_id | /raw_data/finding_details/severity |

  Scenario: Both gateways serve one finding profile, its fields and its relations
    The profile says what a finding is and what may be done with one, whichever tool holds it.
    Given each tool's gateway with its shipped connector
    When a client reads the finding profile through each gateway
    Then the two profiles are the same document
    And the profile's type "Finding" has these fields
      | field      |
      | id         |
      | title      |
      | kind       |
      | state      |
      | severity   |
      | reason     |
      | rule       |
      | file       |
      | line       |
      | assignee   |
      | first_seen |
      | last_seen  |
    And the profile has these relations
      | relation          | type   |
      | find-by-id        | safe   |
      | find              | safe   |
      | comment           | unsafe |
      | dismiss           | unsafe |
      | reopen            | unsafe |
      | assign            | unsafe |
      | approve-dismissal | unsafe |
      | reject-dismissal  | unsafe |

  Scenario Outline: A finding links its profile, its type, and the tool's answer it was read from
    Links named as the IANA registry names them: profile (RFC 6906), type (RFC 6903) and via (RFC 4287).
    Given the <tool> gateway with the shipped connector
    And <tool> holds the finding "<id>", "<status upstream>", of severity "<severity upstream>"
    When a client follows "finding:find-by-id" with "<id>" through the <tool> gateway
    Then the finding links these, in its body and in its Link header
      | relation | href                      |
      | profile  | /profiles/finding         |
      | type     | /profiles/finding#Finding |
      | via      | <via>                     |

    Examples:
      | tool      | id        | status upstream | severity upstream | via                                                                                       |
      | SonarQube | AZy1-Lp0c | OPEN            | CRITICAL          | http://localhost:9000/api/issues/search?issues=AZy1-Lp0c                                  |
      | Veracode  | 1234      | OPEN NONE       | 4                 | https://api.veracode.com/appsec/v2/applications/f3b7c2a0-5d1e-4c8a-9b6f-2e4d8a1c7b90/findings |

  Scenario: A finding links the mapping it was made by, as OpenLineage's lineage of each of its fields
    The mapping is an OpenLineage job event: lineage known by design, which lineage tools such as Marquez read.
    The gateway's connector is the job, the tool's records its input, the profile its output, and each field of
    the output names the input's fields it is made from, and how (OpenLineage's column lineage).
    Given each tool's gateway with its shipped connector
    And the tools hold these findings
      | tool      | id        | status upstream | severity upstream |
      | SonarQube | AZy1-Lp0c | OPEN            | CRITICAL          |
      | Veracode  | 1234      | OPEN NONE       | 4                 |
    When a client reads each finding by its id, through its tool's gateway
    And the client follows each finding's "describedby" link
    And a client reads the finding profile through each gateway
    Then each mapping is an OpenLineage job event
      | tool      | job namespace | job name  | input namespace          | input name                                                            | output namespace                     | output name |
      | SonarQube | heart-gateway | sonarqube | http://localhost:9000    | api/issues/search                                                     | https://w3id.org/heart-rise/profiles | finding     |
      | Veracode  | heart-gateway | veracode  | https://api.veracode.com | appsec/v2/applications/f3b7c2a0-5d1e-4c8a-9b6f-2e4d8a1c7b90/findings | https://w3id.org/heart-rise/profiles | finding     |
    And each mapping names its schema "https://openlineage.io/spec/2-0-2/OpenLineage.json#/$defs/JobEvent"
    And each mapping's output has the profile's fields as its schema
      | field      | type     |
      | id         | string   |
      | title      | string   |
      | kind       | Kind     |
      | state      | State    |
      | severity   | Severity |
      | reason     | Reason   |
      | rule       | string   |
      | file       | string   |
      | line       | integer  |
      | assignee   | string   |
      | first_seen | datetime |
      | last_seen  | datetime |
    And each mapping's output field says what it means, as the profile does
    And each mapping's output fields are made from these input fields
      | tool      | field      | from                             | type   | subtype        |
      | SonarQube | id         | key                              | DIRECT | IDENTITY       |
      | SonarQube | title      | message                          | DIRECT | IDENTITY       |
      | SonarQube | kind       | impacts.0.softwareQuality        | DIRECT | TRANSFORMATION |
      | SonarQube | state      | issueStatus                      | DIRECT | TRANSFORMATION |
      | SonarQube | severity   | severity                         | DIRECT | TRANSFORMATION |
      | SonarQube | reason     | issueStatus                      | DIRECT | TRANSFORMATION |
      | SonarQube | rule       | rule                             | DIRECT | IDENTITY       |
      | SonarQube | file       | component                        | DIRECT | TRANSFORMATION |
      | SonarQube | line       | line                             | DIRECT | IDENTITY       |
      | SonarQube | assignee   | assignee                         | DIRECT | IDENTITY       |
      | SonarQube | first_seen | creationDate                     | DIRECT | TRANSFORMATION |
      | Veracode  | id         | issue_id                         | DIRECT | IDENTITY       |
      | Veracode  | title      | finding_details.cwe.name         | DIRECT | IDENTITY       |
      | Veracode  | state      | finding_status.status            | DIRECT | TRANSFORMATION |
      | Veracode  | state      | finding_status.resolution_status | DIRECT | TRANSFORMATION |
      | Veracode  | severity   | finding_details.severity         | DIRECT | TRANSFORMATION |
      | Veracode  | reason     | finding_status.resolution_status | DIRECT | TRANSFORMATION |
      | Veracode  | reason     | finding_status.resolution        | DIRECT | TRANSFORMATION |
      | Veracode  | rule       | finding_details.cwe.id           | DIRECT | TRANSFORMATION |
      | Veracode  | file       | finding_details.file_path        | DIRECT | IDENTITY       |
      | Veracode  | line       | finding_details.file_line_number | DIRECT | IDENTITY       |
      | Veracode  | first_seen | finding_status.first_found_date  | DIRECT | TRANSFORMATION |
      | Veracode  | last_seen  | finding_status.last_seen_date    | DIRECT | TRANSFORMATION |
    And no mapping names an input field for these
      | tool      | field     |
      | SonarQube | last_seen |
      | Veracode  | kind      |
      | Veracode  | assignee  |
    And each mapping's input lists every field the output is made from, as its schema

  Scenario: A gateway told where its connector's files are names the file its mapping is written in
    A mapping's job says where its code is, in OpenLineage's sourceCodeLocation job facet, so a lineage tool can
    open it: Marquez shows it as the job's location. The gateway is told the address of its connector's folder
    (GATEWAY_CONNECTOR_URL), such as the folder on GitHub at the commit it runs, and names the file in it that
    holds the mapping.
    Given each tool's gateway with its shipped connector, its folder under "https://github.com/acme/gateways/blob/4f2c9e1/connectors"
    When a client reads each gateway's mapping
    Then each mapping's job says where its code is
      | tool      | type | url                                                                                      |
      | SonarQube | git  | https://github.com/acme/gateways/blob/4f2c9e1/connectors/sonarqube/finding.resource.yaml |
      | Veracode  | git  | https://github.com/acme/gateways/blob/4f2c9e1/connectors/veracode/finding.resource.yaml  |
    And each mapping's job names the facet's schema "https://openlineage.io/spec/facets/1-0-1/SourceCodeLocationJobFacet.json"

  Scenario: Each gateway sends its mapping to a lineage server when it starts, as a job and one run of it
    A lineage server such as Marquez learns the mapping without anyone posting it for the gateway. The gateway
    sends the job event it serves at /mappings/finding, then one run of that job, started and completed, so the
    server keeps a version of the output field by field. It posts them where OpenLineage's own clients do, under
    the server's address (OPENLINEAGE_URL). Each output field also says how it was made in the members OpenLineage
    has since deprecated, transformationType and transformationDescription, which Marquez 0.50.0 still reads.
    Given a lineage server that takes OpenLineage events
    When each tool's gateway starts with its shipped connector, sending its lineage to the lineage server
    Then the lineage server was sent these events, in order
      | tool      | job       | event type | schema                                                             |
      | SonarQube | sonarqube |            | https://openlineage.io/spec/2-0-2/OpenLineage.json#/$defs/JobEvent |
      | SonarQube | sonarqube | START      | https://openlineage.io/spec/2-0-2/OpenLineage.json#/$defs/RunEvent |
      | SonarQube | sonarqube | COMPLETE   | https://openlineage.io/spec/2-0-2/OpenLineage.json#/$defs/RunEvent |
      | Veracode  | veracode  |            | https://openlineage.io/spec/2-0-2/OpenLineage.json#/$defs/JobEvent |
      | Veracode  | veracode  | START      | https://openlineage.io/spec/2-0-2/OpenLineage.json#/$defs/RunEvent |
      | Veracode  | veracode  | COMPLETE   | https://openlineage.io/spec/2-0-2/OpenLineage.json#/$defs/RunEvent |
    And each event was posted to "/api/v1/lineage" as "application/json"
    And each gateway's two run events name one run, a different one for each gateway
    And each event sent has the inputs and outputs of the mapping its gateway serves
    And each output field sent says how it was made in the deprecated members too, as its transformations say
      | tool      | field     | transformationType |
      | SonarQube | id        | IDENTITY           |
      | SonarQube | state     | TRANSFORMATION     |
      | SonarQube | file      | TRANSFORMATION     |
      | Veracode  | state     | TRANSFORMATION     |
      | Veracode  | line      | IDENTITY           |
      | Veracode  | last_seen | TRANSFORMATION     |

  Scenario: A gateway whose lineage server is down sends no more, and serves all the same
    Given a lineage server that answers every event with 503
    And Veracode holds the finding "1234", "OPEN NONE", of severity "4"
    When the Veracode gateway starts with its shipped connector, sending its lineage to the lineage server
    And a client follows "finding:find-by-id" with "1234" through the Veracode gateway
    Then the Veracode gateway answers 200
    And the lineage server was sent the job event alone

  Scenario Outline: A finding's form keeps its tool's own words, beside the profile's
    Given the <tool> gateway with the shipped connector
    And <tool> holds the finding "<id>", "<status upstream>", of severity "<severity upstream>"
    When a client follows "finding:find-by-id" with "<id>" through the <tool> gateway
    Then the finding's form "finding:dismiss" says "<description>"

    Examples:
      | tool      | id        | status upstream | severity upstream | description                                                                          |
      | SonarQube | AZy1-Lp0c | OPEN            | CRITICAL          | Dismiss the finding, saying why. SonarQube dismisses it at once.                     |
      | Veracode  | 1234      | OPEN NONE       | 4                 | Propose that the finding needs no fix, saying why. An approver accepts or rejects it. |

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
    And the search found these findings
      | id      |
      | <one>   |
      | <three> |
      | <four>  |

    Examples:
      | tool      | field      | value    | open      | high     | low   | one       | two       | three     | four      |
      | SonarQube | severities | CRITICAL | OPEN      | CRITICAL | MINOR | AZy1-Lp0c | AZy1-Lp0d | AZy1-Lp0e | AZy1-Lp0f |
      | Veracode  | severity   | 4        | OPEN NONE | 4        | 2     | 1234      | 1235      | 1236      | 1237      |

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

  Scenario: A finding offers the acts its tool allows now, and says why the others are absent
    Given each tool's gateway with its shipped connector
    And the tools hold these findings
      | tool      | id        | status upstream | severity upstream |
      | SonarQube | AZy1-Lp0c | OPEN            | CRITICAL          |
      | SonarQube | AZy1-Lp0e | FALSE_POSITIVE  | BLOCKER           |
      | SonarQube | AZy1-Lp0g | FIXED           | INFO              |
      | Veracode  | 1234      | OPEN NONE       | 4                 |
      | Veracode  | 1235      | OPEN PROPOSED   | 5                 |
      | Veracode  | 1236      | OPEN APPROVED   | 3                 |
      | Veracode  | 1238      | CLOSED NONE     | 0                 |
    When a client reads each finding by its id, through its tool's gateway
    Then each finding offers these acts, and says why the others are absent
      | tool      | id        | act               | offered | because                                                                   |
      | SonarQube | AZy1-Lp0c | comment           | yes     |                                                                           |
      | SonarQube | AZy1-Lp0c | dismiss           | yes     |                                                                           |
      | SonarQube | AZy1-Lp0c | assign            | yes     |                                                                           |
      | SonarQube | AZy1-Lp0c | reopen            | no      | The finding is open; there is nothing to reopen.                          |
      | SonarQube | AZy1-Lp0e | comment           | yes     |                                                                           |
      | SonarQube | AZy1-Lp0e | reopen            | yes     |                                                                           |
      | SonarQube | AZy1-Lp0e | assign            | yes     |                                                                           |
      | SonarQube | AZy1-Lp0e | dismiss           | no      | The finding is already dismissed.                                         |
      | SonarQube | AZy1-Lp0g | comment           | yes     |                                                                           |
      | SonarQube | AZy1-Lp0g | reopen            | no      | SonarQube closes a fixed finding itself; a scan that finds it reopens it. |
      | SonarQube | AZy1-Lp0g | dismiss           | no      | The finding is fixed: the last scan no longer found it.                   |
      | SonarQube | AZy1-Lp0g | assign            | no      | The finding is fixed; there is nothing left to do.                        |
      | Veracode  | 1234      | comment           | yes     |                                                                           |
      | Veracode  | 1234      | dismiss           | yes     |                                                                           |
      | Veracode  | 1234      | approve-dismissal | no      | No dismissal is proposed.                                                 |
      | Veracode  | 1234      | reject-dismissal  | no      | No dismissal is proposed.                                                 |
      | Veracode  | 1235      | comment           | yes     |                                                                           |
      | Veracode  | 1235      | approve-dismissal | yes     |                                                                           |
      | Veracode  | 1235      | reject-dismissal  | yes     |                                                                           |
      | Veracode  | 1235      | dismiss           | no      | A dismissal is already proposed; an approver accepts or rejects it.       |
      | Veracode  | 1236      | comment           | yes     |                                                                           |
      | Veracode  | 1236      | dismiss           | no      | The finding is already dismissed.                                         |
      | Veracode  | 1236      | approve-dismissal | no      | The dismissal is already approved.                                        |
      | Veracode  | 1236      | reject-dismissal  | no      | The dismissal is already approved.                                        |
      | Veracode  | 1238      | comment           | yes     |                                                                           |
      | Veracode  | 1238      | dismiss           | no      | The finding is fixed: the last scan no longer found it.                   |
      | Veracode  | 1238      | approve-dismissal | no      | No dismissal is proposed.                                                 |
      | Veracode  | 1238      | reject-dismissal  | no      | No dismissal is proposed.                                                 |
