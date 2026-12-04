package linkforms.workflow

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.hateoas.EntityModel
import org.springframework.hateoas.Link
import org.springframework.hateoas.LinkRelation
import org.springframework.hateoas.RepresentationModel
import org.springframework.hateoas.mediatype.hal.HalModelBuilder

/**
 * A workflow engine as a stock Spring service writes one: runs of steps, and links that depend on
 * state. A failed step can be restarted, skipped by someone who knows what that does, a running
 * one cancelled, an unfinished run handed to someone else, discarded, or locked and prioritized
 * by an admin. Nothing here names a form.
 */
enum class Status { SUCCEEDED, FAILED, RUNNING }

class Step(val name: String, var status: Status)

class Run(val id: String, var owner: String, val steps: List<Step>, val log: String) {
    val finished: Boolean get() = steps.all { it.status == Status.SUCCEEDED }
    var locked: Boolean = false
    var prioritized: Boolean = false
}

/** What a client sends to hand a run to someone else. */
class Reassign(
    @field:NotBlank val owner: String? = null,
    @field:Size(max = 200) val note: String? = null,
)

class RunState(val id: String, val owner: String, val finished: Boolean)

class StepState(val name: String, val status: Status)

class WorkflowStore {
    private val runs = mutableMapOf<String, Run>()

    init {
        reset()
    }

    fun reset() {
        runs.clear()
        runs["1"] = Run(
            "1",
            "Dana Reyes",
            listOf(Step("checkout", Status.SUCCEEDED), Step("unit-tests", Status.FAILED), Step("lint", Status.RUNNING)),
            "checkout: ok\nunit-tests: 3 failed\n",
        )
        runs["2"] = Run("2", "Sam Ortiz", listOf(Step("checkout", Status.SUCCEEDED)), "checkout: ok\n")
    }

    fun run(id: String): Run = runs[id] ?: throw NoSuchElementException("no run $id")

    fun step(id: String, name: String): Step = run(id).steps.first { it.name == name }

    fun discard(id: String) {
        runs.remove(id)
    }
}

/** The HAL of a run and its steps, with the links each one's state allows. */
object WorkflowModels {
    fun run(run: Run, base: String): RepresentationModel<*> {
        val self = "$base/runs/${run.id}"
        val links = buildList {
            add(Link.of(self))
            add(Link.of("$self/log", "log"))
            add(Link.of("https://docs.example.com/workflows", "docs"))
            if (!run.finished) {
                add(Link.of("$self/assignment", "reassign"))
                add(Link.of(self, "discard"))
                add(Link.of("$base/admin/runs/${run.id}/lock", "lock"))
                add(Link.of("$base/admin/runs/${run.id}/priority", "prioritize"))
            }
        }
        return HalModelBuilder.halModelOf(RunState(run.id, run.owner, run.finished))
            .links(links)
            .embed(run.steps.map { step(run, it, base) }, LinkRelation.of("steps"))
            .build()
    }

    fun step(run: Run, step: Step, base: String): EntityModel<StepState> {
        val self = "$base/runs/${run.id}/steps/${step.name}"
        val links = buildList {
            add(Link.of(self))
            when (step.status) {
                Status.FAILED -> {
                    add(Link.of("$self/restart", "restart"))
                    add(Link.of("$self/skip", "skip"))
                }
                Status.RUNNING -> add(Link.of("$self/cancel", "cancel"))
                Status.SUCCEEDED -> Unit
            }
        }
        return EntityModel.of(StepState(step.name, step.status), links)
    }
}
