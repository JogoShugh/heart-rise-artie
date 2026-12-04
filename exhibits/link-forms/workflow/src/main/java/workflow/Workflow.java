package workflow;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.Link;
import org.springframework.hateoas.LinkRelation;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.hateoas.mediatype.hal.HalModelBuilder;

/**
 * A workflow engine, as a Spring team writes one: runs of steps, and HAL links that depend on state.
 * A failed step can be restarted, a running one cancelled, an unfinished run handed to someone else
 * or discarded. Nothing here names a form.
 */
public final class Workflow {
    private Workflow() {
    }

    public enum Status { SUCCEEDED, FAILED, RUNNING }

    @Data
    @AllArgsConstructor
    public static class Step {
        private String name;
        private Status status;
    }

    @Data
    @AllArgsConstructor
    public static class Run {
        private String id;
        private String owner;
        private List<Step> steps;
        private String log;

        public boolean isFinished() {
            return steps.stream().allMatch(step -> step.getStatus() == Status.SUCCEEDED);
        }
    }

    /** What a client sends to hand a run to someone else. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Reassign {
        @NotBlank
        private String owner;

        @Size(max = 200)
        private String note;
    }

    public record RunState(String id, String owner, boolean finished) {
    }

    public record StepState(String name, Status status) {
    }

    public static class Store {
        private final Map<String, Run> runs = new LinkedHashMap<>();

        public Store() {
            runs.put("1", new Run("1", "Dana Reyes", new ArrayList<>(List.of(
                new Step("checkout", Status.SUCCEEDED),
                new Step("unit-tests", Status.FAILED),
                new Step("lint", Status.RUNNING))), "checkout: ok\nunit-tests: 3 failed\n"));
            runs.put("2", new Run("2", "Sam Ortiz", List.of(new Step("checkout", Status.SUCCEEDED)), "checkout: ok\n"));
        }

        public Run run(String id) {
            Run run = runs.get(id);
            if (run == null) {
                throw new NoSuchElementException("no run " + id);
            }
            return run;
        }

        public Step step(String id, String name) {
            return run(id).getSteps().stream().filter(step -> step.getName().equals(name)).findFirst().orElseThrow();
        }

        public void discard(String id) {
            runs.remove(id);
        }
    }

    /** The HAL of a run and its steps, with the links each one's state allows. */
    public static RepresentationModel<?> run(Run run, String base) {
        String self = base + "/runs/" + run.getId();
        List<Link> links = new ArrayList<>();
        links.add(Link.of(self));
        links.add(Link.of(self + "/log", "log"));
        if (!run.isFinished()) {
            links.add(Link.of(self + "/assignment", "reassign"));
            links.add(Link.of(self, "discard"));
        }
        return HalModelBuilder.halModelOf(new RunState(run.getId(), run.getOwner(), run.isFinished()))
            .links(links)
            .embed(run.getSteps().stream().map(step -> step(run, step, base)).toList(), LinkRelation.of("steps"))
            .build();
    }

    public static EntityModel<StepState> step(Run run, Step step, String base) {
        String self = base + "/runs/" + run.getId() + "/steps/" + step.getName();
        List<Link> links = new ArrayList<>();
        links.add(Link.of(self));
        switch (step.getStatus()) {
            case FAILED -> links.add(Link.of(self + "/restart", "restart"));
            case RUNNING -> links.add(Link.of(self + "/cancel", "cancel"));
            case SUCCEEDED -> { }
        }
        return EntityModel.of(new StepState(step.getName(), step.getStatus()), links);
    }
}
