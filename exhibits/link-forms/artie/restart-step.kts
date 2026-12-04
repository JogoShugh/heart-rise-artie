// Restart the failed step, then cancel it: each act is offered only in the state that allows it.
heart("http://localhost:8481/runs/1/steps/unit-tests") {
    act("restart", intent = "Restart the failed step") {
        act("cancel", intent = "Cancel it again")
    }
}
