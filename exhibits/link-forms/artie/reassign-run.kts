// Hand the run to someone else, with a body the form's schema describes.
heart("http://localhost:8481/runs/1") {
    act("reassign", "owner" to "Lee Park", "note" to "Back from leave", intent = "Hand the run to Lee Park")
}
