package workflow.webflux;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.hateoas.config.EnableHypermediaSupport;
import org.springframework.hateoas.config.EnableHypermediaSupport.HypermediaType;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;
import workflow.Workflow;
import workflow.Workflow.Reassign;
import workflow.Workflow.Status;

/**
 * The workflow service on Spring WebFlux, on Netty. A WebFlux application turns HAL on itself, as
 * Spring HATEOAS documents; Spring Boot does that only for MVC.
 */
@SpringBootApplication
@EnableHypermediaSupport(type = HypermediaType.HAL)
public class WebFluxWorkflow {
    public static void main(String[] args) {
        SpringApplication.run(WebFluxWorkflow.class, args);
    }

    @Bean
    Workflow.Store workflowStore() {
        return new Workflow.Store();
    }

    @RestController
    @RequiredArgsConstructor
    static class Runs {
        private final Workflow.Store store;

        private static String base(ServerHttpRequest request) {
            return UriComponentsBuilder.fromUri(request.getURI()).replacePath(request.getPath().contextPath().value())
                .replaceQuery(null).toUriString();
        }

        @GetMapping("/runs/{id}")
        Mono<RepresentationModel<?>> run(@PathVariable String id, ServerHttpRequest request) {
            return Mono.fromCallable(() -> Workflow.run(store.run(id), base(request)));
        }

        @GetMapping(path = "/runs/{id}/log", produces = MediaType.TEXT_PLAIN_VALUE)
        Mono<String> log(@PathVariable String id) {
            return Mono.fromCallable(() -> store.run(id).getLog());
        }

        @GetMapping("/runs/{id}/steps/{name}")
        Mono<EntityModel<?>> step(@PathVariable String id, @PathVariable String name, ServerHttpRequest request) {
            return Mono.fromCallable(() -> Workflow.step(store.run(id), store.step(id, name), base(request)));
        }

        @PostMapping("/runs/{id}/steps/{name}/restart")
        Mono<EntityModel<?>> restart(@PathVariable String id, @PathVariable String name, ServerHttpRequest request) {
            store.step(id, name).setStatus(Status.RUNNING);
            return step(id, name, request);
        }

        @PostMapping("/runs/{id}/steps/{name}/cancel")
        Mono<EntityModel<?>> cancel(@PathVariable String id, @PathVariable String name, ServerHttpRequest request) {
            store.step(id, name).setStatus(Status.FAILED);
            return step(id, name, request);
        }

        @PostMapping("/runs/{id}/assignment")
        Mono<RepresentationModel<?>> reassign(
            @PathVariable String id, @Valid @RequestBody Mono<Reassign> body, ServerHttpRequest request) {
            return body.map(reassign -> {
                store.run(id).setOwner(reassign.getOwner());
                return Workflow.run(store.run(id), base(request));
            });
        }

        @DeleteMapping("/runs/{id}")
        Mono<ResponseEntity<Void>> discard(@PathVariable String id) {
            return Mono.fromCallable(() -> {
                store.discard(id);
                return ResponseEntity.noContent().<Void>build();
            });
        }
    }
}
