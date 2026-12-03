# Challenges

## 1. @WebMvcTest failed with "JPA metamodel must not be empty!"

**Problem:** Every `@WebMvcTest` failed at context startup with a `BeanCreationException` on `jpaAuditingHandler`, caused by `IllegalArgumentException: JPA metamodel must not be empty!`.

**Investigation:** `@EnableJpaAuditing` sat on `PostPulseApplication`. A web slice does not load JPA auto-configuration or the entity set, but the main class is always treated as a configuration source, so the auditing infrastructure was still constructed against an empty metamodel. The failure was in slice context startup, not in any test body.

**Fix:** Move `@EnableJpaAuditing` into a standalone `JpaAuditingConfig` `@Configuration` class (`b1b3fdc`). Slice tests do not component-scan plain `@Configuration` classes, so `@WebMvcTest` no longer touches JPA. `@DataJpaTest` and `@SpringBootTest` still enable auditing when they need it.

**Lesson:** Keep infrastructure annotations off the application class. The main class is always loaded, so anything on it becomes a dependency of every slice test.

## 2. Repository tests could pass without proving the JOIN FETCH

**Problem:** `@DataJpaTest` wraps each test in a transaction, and the fixtures save entities in that same persistence context. A lazy association therefore resolves even when the query does not fetch it, so a naive repository test goes green without the `JOIN FETCH`.

**Investigation:** The tests were written around that risk. `UserRepositoryTest` documents it explicitly: `@DataJpaTest` would let lazy loading work, so the test asserts the association's real data, the role name, not just a non-null reference (`UserRepositoryTest.java:64-72, 90-96`). `CommentRepositoryTest` asserts the joined user's id and username, not just `getUser() != null` (`CommentRepositoryTest.java:133-147`). The fetch queries are `findByPostIdWithUser` and `findByIdWithUser` (`CommentRepository.java:14,17`) and `findByUsernameOrEmailWithRoles` (`UserRepository.java:12`).

**Current mitigation:** Assert concrete field values on the association so the data contract is pinned, and keep the roleless-user test that proves the inner `JOIN FETCH` returns nothing for a user with no roles (`UserRepositoryTest.java:145-166`).

**Limitation and next step:** The tests do not call `EntityManager.flush()` and `clear()` and do not assert `Hibernate.isInitialized()`, so they still do not strictly prove the JOIN ran; a managed association can resolve without it. The stricter guard is to flush, clear, reload, and assert the association is initialized, or to delete the `JOIN FETCH` and watch the test fail. That is a known gap, not current behavior.
