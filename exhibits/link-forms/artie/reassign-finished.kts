// Run 2 has finished, so it carries no reassign link, and so no form: the act is not offered.
heart("http://localhost:8481/runs/2") {
    act("reassign", "owner" to "Lee Park", intent = "Hand the finished run to Lee Park")
}
