---
start: "{gateway}"
inputs:
  gateway:  { default: "http://localhost:8096/" }
  id:       { question: "Which finding, by its id?" }
  severity: { default: "4", question: "Which severity to search, 0 to 5?" }
  note:     { default: "Input is checked upstream by the order form; Miller checked it." }
---

Triage one finding: look it up, see what else is at its severity, propose dismissing it as a false positive with a
note, then approve the dismissal as its reviewer.

- Find the findings of severity {severity} `as found`
- Find the finding {id} `as finding`
- Comment {note} on {finding}
- Dismiss {finding} as a false positive, saying {note} `as proposed`
- Approve the dismissal of {proposed}, saying {note}
