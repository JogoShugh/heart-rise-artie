---
start: "{gateway}"
inputs:
  gateway:  { default: "http://localhost:8095/" }
  id:       { question: "Which finding, by its id?" }
  severity: { default: MAJOR, question: "Which severity to search?" }
  note:     { default: "Same name on both sides on purpose; Miller checked it." }
---

Triage one finding: look it up, see what else is at its severity, dismiss it as a false positive with a note, then
reopen it so the next run finds it as it was.

- Find the findings of severity {severity} `as found`
- Find the finding {id} `as finding`
- Comment {note} on {finding}
- Dismiss {finding} as a false positive `as dismissed`
- Reopen {dismissed}
