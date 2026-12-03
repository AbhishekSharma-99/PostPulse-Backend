# Security

## Authentication

1. `POST /api/v1/auth/login` reaches `AuthServiceImpl.login`.
2. `AuthenticationManager` authenticates a `UsernamePasswordAuthenticationToken`.
3. `CustomUserDetailsService` loads the user by username or email through `UserRepository.findByUsernameOrEmailWithRoles`, which uses `JOIN FETCH u.roles`.
4. `BCryptPasswordEncoder` compares the submitted password with the stored hash.
5. `JwtTokenProvider.generateToken` signs an HS256 token with the Base64-decoded secret and the configured expiry.

On every request, `JwtAuthenticationFilter` reads `Authorization: Bearer <token>`, validates it with `parseSignedClaims`, loads the user, and sets the `SecurityContext`. The session policy is `STATELESS`. No server-side session is created.

The secret must decode to at least 32 bytes for HS256. `JwtTokenProvider.key()` calls `Decoders.BASE64.decode(app.jwt-secret)`, so the value must be valid Base64. The default expiry is `604800000` ms, seven days.

## Authorization

`SecurityConfig` sets the request rules:

- Permit all: `/swagger-ui/**`, `/swagger-ui.html`, `/v3/api-docs/**`, `/api/v1/auth/**`.
- Permit all: `GET` on `/api/v1/posts/**` and `/api/v1/categories/**`.
- Everything else requires authentication.

Method-level rules:

- `@PreAuthorize("hasRole('ADMIN')")` on post and category `POST`, `PUT`, `DELETE`.
- `@PreAuthorize("isAuthenticated()")` on comment `POST`, `PUT`, `DELETE`.

## Access matrix

| Operation | Admin | User | Public |
|---|---|---|---|
| View posts, categories, comments | Yes | Yes | Yes |
| Create, update, delete post | Yes | No | No |
| Create, update, delete category | Yes | No | No |
| Create comment | Yes | Yes | No |
| Update or delete own comment | Yes | Yes | No |
| Update or delete any comment | Yes | No | No |

## Ownership enforcement

Comment update and delete call `CommentServiceImpl.validateCommentBelongsToUser` (`CommentServiceImpl.java:112`). It returns early for `ROLE_ADMIN`; otherwise it compares `comment.getUser().getId()` with the caller id and throws `BlogAPIException(FORBIDDEN)` on mismatch. `validateCommentBelongsToPost` rejects a comment fetched through the wrong post with a 400. The check lives in the service, so it applies to any caller, not only the HTTP path. See [Decisions.md](Decisions.md).

## Password storage

Passwords are hashed with `BCryptPasswordEncoder`. Plaintext is never stored or logged. Registration encodes the password in `AuthServiceImpl.register`.

## Error semantics

| Status | Trigger |
|---|---|
| 400 | Bean Validation failure, constraint violation, type mismatch, comment/post mismatch |
| 401 | Missing, malformed, expired, or bad-signature token |
| 403 | Authenticated but wrong role, or comment owner mismatch |
| 404 | Missing post, category, comment, or user |
| 409 | Duplicate category name, post title, or slug |
| 500 | Unhandled exception, safe message only |

All bodies are RFC 7807 `ProblemDetail` with a `type` anchor in [Errors.md](Errors.md). The authentication entry point delegates to `HandlerExceptionResolver` so 401s use the same shape instead of `sendError`.

## Known gaps

- Tokens are long-lived and there is no refresh or revocation list.
- The default JWT secret in `application.properties` exists only to keep local startup working; production must override `JWT_SECRET_KEY`.
- CORS is not configured; the API is intended for same-origin or server-to-server use.
- No rate limiting on login or registration.
