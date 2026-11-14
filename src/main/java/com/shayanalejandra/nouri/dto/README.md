# dto

**Purpose:** the objects the API sends and receives (Data Transfer Objects). They separate what clients see from how data is stored.

**Keep in mind**
- One request DTO and one response DTO per use case (`CreatePostingRequest`, `PostingResponse`). Java `record`s work well.
- Never return entities straight from controllers: it would expose internal fields and tie the API to the database shape.
- Validate incoming data here with Bean Validation (`@NotBlank`, `@Min(1) @Max(5)`, `@Positive`) and `@Valid` in the controller.
- Use `java.time` types here (`LocalDate`, `LocalTime`, `Instant`). Convert to and from the entity's storage types in the service.
- Only include what the client needs. The client never sends server-controlled fields (`id`, `status`, `createdAt`, prices it shouldn't set).
