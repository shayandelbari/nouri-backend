# exception

**Purpose:** the app's own exception types, and (later) the one place that turns them into HTTP error responses.

**Keep in mind**
- Extend `RuntimeException` (unchecked), so services and repositories don't need `throws` everywhere.
- Name them after what went wrong (`DocumentAlreadyExistsException`, `NotFoundException`), not where they're thrown.
- Don't catch them in controllers. A single `@RestControllerAdvice` class here maps each type to a status code (404, 409, 500...) and a consistent error body.
- Never put stack traces or internal details in the response; log them on the server instead.
