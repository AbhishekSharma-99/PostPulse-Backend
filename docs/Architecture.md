# Architecture

## Tech stack

| Layer | Choice |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 3.3.5 |
| Web | Spring MVC |
| Security | Spring Security, JWT via jjwt 0.13 |
| Persistence | Spring Data JPA, Hibernate |
| Database | PostgreSQL 16 |
| Migrations | Flyway 10 |
| Mapping | ModelMapper 3.2.6 |
| API docs | springdoc-openapi 2.5.0 |
| Testing | JUnit 5, Mockito, H2, Testcontainers 1.20.4, JaCoCo |
| Build | Maven wrapper 3.9.9 |
| Runtime | Docker |

## Layered flow

```text
Request
  -> JwtAuthenticationFilter
  -> Spring Security filter chain (SecurityConfig)
  -> Controller (HTTP mapping, validation)
  -> Service (business rules, transactions)
  -> Repository (Spring Data JPA)
  -> PostgreSQL
```

- Controllers map HTTP to service calls, apply Bean Validation, and return `ResponseEntity`.
- Services own business rules, transaction boundaries, ownership checks, and slug generation.
- Repositories are Spring Data interfaces. Custom behavior is JPQL with `JOIN FETCH` or `@Modifying`.
- DTOs under `payload/` are the API boundary. Entities never leave the service layer.

## Project structure

```text
src/main/java/com/postpulse/
  config/       SecurityConfig, ModelMapperConfig, OpenApiConfig, JpaAuditingConfig
  controller/   Auth, Category, Post, Comment
  service/      interfaces; impl/ holds implementations
  repository/   Spring Data JPA repositories
  entity/       BaseEntity, User, Role, Category, Post, Comment
  payload/      request and response DTOs by domain
  security/     JwtTokenProvider, JwtAuthenticationFilter, CustomUserDetails, entry point
  exception/    GlobalExceptionHandler, BlogAPIException, ResourceNotFoundException
  annotation/   CommonApiResponses
  seeder/       DemoDataSeeder and sub-seeders (gated by app.seed-data.enabled)
  utils/        AppConstants, SecurityUtils, SlugUtils
```

## Domain model

```mermaid
erDiagram
    users ||--o{ posts : writes
    users ||--o{ comments : writes
    users }o--o{ roles : users_roles
    categories ||--o{ posts : contains
    posts ||--o{ comments : has
```

- `BaseEntity` supplies `created_at` and `updated_at` through `AuditingEntityListener`.
- `posts.user_id` and `posts.category_id` are `NOT NULL`. `category_id` has `ON DELETE CASCADE`.
- `comments.post_id` has `ON DELETE CASCADE`. `comments.user_id` and `posts.user_id` do not cascade.
- Indexes: `idx_posts_user_id`, `idx_posts_category_id`, `idx_comments_user_id`, `idx_comments_post_id`.
- Unique constraints: `users.username`, `users.email`, `roles.name`, `categories.name`, `posts.title`, `posts.slug`.

## Request lifecycle and transactions

- Services are `@Transactional(readOnly = true)` at class level; write methods override with `@Transactional`.
- `getAllPosts` returns a paginated `PostPageResponse` of `PostSummary` without the `content` field.
- Comment reads use `JOIN FETCH c.user` (`CommentRepository`) so DTO mapping does not lazy-load per row.
- Authentication lookups use `JOIN FETCH u.roles` (`UserRepository`).
- Pagination defaults come from `AppConstants`: page 0, size 10, sort `id`, ascending.

## Schema migrations

| Version | File | Contents |
|---|---|---|
| V1 | `V1__Initial_Schema.sql` | `users`, `roles`, `users_roles`; seeds `ROLE_ADMIN` and `ROLE_USER` |
| V2 | `V2__Categories_and_Posts.sql` | `categories`, `posts`, indexes, foreign keys |
| V3 | `V3__Comments_and_Final_Constraints.sql` | `comments`, indexes, foreign keys |

Flyway runs at startup before the app accepts traffic. Hibernate is `ddl-auto=validate` and never modifies the schema.

## Profiles

| Profile | Datasource | Seed data | Notes |
|---|---|---|---|
| `dev` | `SPRING_DATASOURCE_URL` or `localhost:5432/postpulse` | on by default (`app.seed-data.enabled`) | SQL and security logging on |
| `prod` | `SPRING_DATASOURCE_*` env vars | off by default; set `app.seed-data.enabled=true` to opt in | quiet logging, `validate` |
| `test` | H2 in-memory | none | Flyway disabled, `create-drop`, dummy JWT secret |

Both `dev` and `prod` register the seeder components; `app.seed-data.enabled` gates execution.

Rationale for the main choices is in [Decisions.md](Decisions.md).
