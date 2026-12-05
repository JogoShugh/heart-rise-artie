package linkforms

/**
 * Opts a handler's plain `application/json` answers in to forms, or every handler's in a controller.
 *
 * An answer sent as `application/hal+json` says it is HAL, and gets forms when a client asks. An answer
 * sent as plain `application/json` doesn't say so, and a `_links` key there may mean something else, so
 * it gets forms only when the service opts in: by this annotation, or by the `linkforms.plain-json.paths`
 * setting. A path in `linkforms.plain-json.exclude-paths` stays out, marked or not.
 */
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@MustBeDocumented
annotation class PlainJsonForms
