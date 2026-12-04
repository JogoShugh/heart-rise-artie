// An owner left blank breaks the form's schema (minLength 1, from @NotBlank): ARTIE refuses before sending.
heart("http://localhost:8481/runs/1") {
    act("reassign", "owner" to "", intent = "Hand the run to no one")
}
