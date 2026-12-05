package workflow.mvc;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import linkforms.NoMcp;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import workflow.Workflow;
import workflow.Workflow.Reassign;
import workflow.Workflow.Status;

/** The workflow service on Spring MVC: a stock Spring Boot application with Spring HATEOAS. */
@SpringBootApplication
public class MvcWorkflow {
    public static void main(String[] args) {
        SpringApplication.run(MvcWorkflow.class, args);
    }

    @Bean
    Workflow.Store workflowStore() {
        return new Workflow.Store();
    }

    @RestController
    @RequiredArgsConstructor
    static class Runs {
        private final Workflow.Store store;

        private static String base() {
            return ServletUriComponentsBuilder.fromCurrentContextPath().toUriString();
        }

        @GetMapping("/runs/{id}")
        RepresentationModel<?> run(@PathVariable String id) {
            return Workflow.run(store.run(id), base());
        }

        @GetMapping(path = "/runs/{id}/log", produces = MediaType.TEXT_PLAIN_VALUE)
        String log(@PathVariable String id) {
            return store.run(id).getLog();
        }

        @GetMapping("/runs/{id}/steps/{name}")
        EntityModel<?> step(@PathVariable String id, @PathVariable String name) {
            return Workflow.step(store.run(id), store.step(id, name), base());
        }

        @Operation(summary = "Restart a step", description = "Run a failed step again.")
        @PostMapping("/runs/{id}/steps/{name}/restart")
        EntityModel<?> restart(@PathVariable String id, @PathVariable String name) {
            store.step(id, name).setStatus(Status.RUNNING);
            return step(id, name);
        }

        @Operation(summary = "Cancel a step", description = "Stop a running step. It counts as failed.")
        @PostMapping("/runs/{id}/steps/{name}/cancel")
        EntityModel<?> cancel(@PathVariable String id, @PathVariable String name) {
            store.step(id, name).setStatus(Status.FAILED);
            return step(id, name);
        }

        @Operation(summary = "Reassign a run", description = "Give the run to someone else. Only an unfinished run.")
        @PostMapping("/runs/{id}/assignment")
        RepresentationModel<?> reassign(@PathVariable String id, @Valid @RequestBody Reassign body) {
            store.run(id).setOwner(body.getOwner());
            return run(id);
        }

        // Discarding a run can't be undone, so an agent may not do it. HTTP clients still get its form.
        @NoMcp
        @Operation(summary = "Discard a run", description = "Removes the run and its log. This cannot be undone.")
        @DeleteMapping("/runs/{id}")
        ResponseEntity<Void> discard(@PathVariable String id) {
            store.discard(id);
            return ResponseEntity.noContent().build();
        }
    }
}
