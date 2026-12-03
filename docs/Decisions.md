# Decisions

Each entry records a design choice, the options weighed, and the trade-off accepted.

## 1. Flyway owns the schema, Hibernate only validates

**Context:** Schema changes must be versioned, ordered, and reviewable. The project runs on a single database, PostgreSQL 16, and the schema is the source of truth for the entities.

**Options considered:**
- Hibernate `ddl-auto=update`: convenient, but non-deterministic. It adds columns but does not drop or rename them, cannot run data backfills, and leaves no ordered audit trail.
- Liquibase: built-in rollback and database-agnostic changelogs, at the cost of an XML/YAML/JSON layer over plain SQL.
- Flyway with plain SQL: ordered files, checksum verification, a `flyway_schema_history` table, and SQL reviewers already read.

**Choice:** Flyway owns all DDL. `spring.jpa.hibernate.ddl-auto=validate` (`application.properties`) makes Hibernate fail fast at startup if an entity and its table disagree, but never change the schema. Migrations live in `src/main/resources/db/migration/` as `V1__Initial_Schema.sql`, `V2__Categories_and_Posts.sql`, and `V3__Comments_and_Final_Constraints.sql`. Flyway runs before the app accepts traffic.

Checksums do not stop anyone from editing a migration. They make an already-applied migration fail validation on the next startup if its content changed. That is the guardrail: drift becomes loud instead of silent.

**Trade-off:** Every migration is hand-written, Flyway Community has no automatic undo, and `validate` catches entity/schema drift only at startup, not at compile time. In exchange the schema history is deterministic and reviewable, and environments cannot drift without a failing checksum.

> The current `V1`-`V3` set is a fresh PostgreSQL baseline. Earlier in the project the schema moved from `ddl-auto=update` to Flyway (`d58e59c`) and was later collapsed into these three files (`6ddf3a0`). There is no V4 or V5.

## 2. Ownership is enforced in the service layer

**Context:** Authentication answers who the caller is. Role checks answer what kind of user they are. Ownership is data-dependent: does this comment's `user_id` equal the caller's id? That needs the loaded entity.

**Options considered:**
- A `@PreAuthorize` SpEL expression backed by a bean, for example `@commentSecurity.isOwner(#commentId)`. Declarative, but the rule is a string that is not compile-checked, and it protects only the HTTP path.
- A controller-side check. Same HTTP-only scope.
- A service-layer check on the entity the service already loads.

**Choice:** `CommentServiceImpl.validateCommentBelongsToUser` (`CommentServiceImpl.java:112`) reads the caller id and authorities from `SecurityUtils`, returns early for `ROLE_ADMIN`, and otherwise compares `comment.getUser().getId()` with the caller id, throwing `BlogAPIException(FORBIDDEN)` on mismatch. Controllers only declare `@PreAuthorize("isAuthenticated()")` on comment writes (`CommentController.java:38,65,77`).

**Trade-off:** Authorization logic sits beside business logic instead of a visible annotation, and a future non-HTTP entry point (scheduled job, listener) must call the same method to stay safe. The benefit: the rule holds regardless of caller, is unit-testable with Mockito and no security context, and reuses the entity the service already loads for update or delete, so it adds no query.

## 3. Slugs are regenerated when the title changes

**Context:** A slug is a readable projection of the title. Posts are addressable by both `GET /posts/{id}` and `GET /posts/slug/{slug}`.

**Options considered:**
- Freeze the slug at creation. Stable links, but the URL stops describing the post after a retitle.
- Regenerate on every update. Simple, but churns the slug when only the body or category changes.
- Regenerate on title change with a history table and 301 redirects. Best link stability, but a new table and redirect layer.

**Choice:** `PostServiceImpl.updatePost` compares the incoming title with the stored title and regenerates only when they differ (`PostServiceImpl.java:107`). `SlugUtils.generateUniqueSlug` normalizes the title and appends `-1`, `-2`, and so on until `existsBySlugAndIdNot` passes. The `posts.slug` unique constraint (`V2`) is the final guard against a race.

**Trade-off:** A link to the old slug breaks after a retitle. The API still exposes the canonical `/{id}`, but there is no slug history and no 301 redirect, so this is a known gap. The next step would be a `post_slugs` history table plus a redirect from old slugs. Every title-change update also runs an existence check, backed by the unique index, so the extra cost is one indexed query.

## 4. All errors use RFC 7807 ProblemDetail

**Context:** Clients need one predictable error shape across auth, validation, authorization, and server failures, and each error needs a stable documentation anchor.

**Options considered:**
- A custom `ErrorResponse` DTO per handler. Full control, but duplicated shape and no standard.
- Bare maps or `ResponseEntity<String>`. Fast, inconsistent, and hard to document.
- Spring's `ProblemDetail`.

**Choice:** `GlobalExceptionHandler` extends `ResponseEntityExceptionHandler` and returns `ProblemDetail` for domain, validation, constraint, type-mismatch, auth, access-denied, conflict, and generic exceptions (`GlobalExceptionHandler.java`). `spring.mvc.problemdetails.enabled=true` (`application.properties`). Each `type` points at an anchor in `docs/Errors.md`, and `@CommonApiResponses` documents the same shapes in OpenAPI.

**Trade-off:** `ProblemDetail` is a fixed envelope, so per-error extra data has to go through `setProperty` (validation field errors do this). The `type` URIs are external links, so moving `docs/Errors.md` breaks them. In exchange the contract is standard, client libraries understand it, and the shape is documented in one place.

## 5. @EnableJpaAuditing lives in a dedicated config class

**Context:** `BaseEntity` uses `@CreatedDate` and `@LastModifiedDate` with `AuditingEntityListener`, which needs JPA auditing enabled.

**Options considered:**
- Keep `@EnableJpaAuditing` on `PostPulseApplication`. One line, but the main class is always a configuration source, so every slice test tries to initialize auditing against entities the slice did not load.
- Exclude the auditing config in each slice. Works, but repeats the workaround in every test.
- A standalone `@Configuration` class.

**Choice:** `JpaAuditingConfig` holds `@EnableJpaAuditing` (`config/JpaAuditingConfig.java`). Slice tests do not component-scan it, so `@WebMvcTest` never builds JPA auditing. `@DataJpaTest` imports it through `BaseRepositoryTest`, and full `@SpringBootTest` runs pick it up by scanning.

**Trade-off:** One more configuration class and a non-obvious rule that infrastructure annotations must stay off the main class. In exchange `@WebMvcTest` and `@DataJpaTest` start without the `JPA metamodel must not be empty!` failure, and the fix lives in one place instead of every slice.
