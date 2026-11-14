# entity

**Purpose:** the shape of the data stored in Firestore. One class = one kind of document (or a value embedded inside one).

**Keep in mind**
- Entities are plain data: fields, Lombok annotations, nested enums. No business logic. That goes in `service/`.
- Firestore's mapper needs a public no-arg constructor and getters/setters (`@Data @NoArgsConstructor`).
- Top-level documents extend `BaseEntity` (`id`, `createdAt`, `updatedAt`). Embedded values (`Location`, `Image`, `CartItem`, `WorkingHours`…) don't.
- Link documents with `String` IDs (`branchId`), not object fields. Firestore would copy the whole object instead of linking it.
- No growing lists of children on a parent (no `Restaurant.branches`). Query the child collection instead.
- Allowed field types: `String`, numbers, `boolean`, enums, `List`, `Map`, other POJOs, `com.google.cloud.Timestamp`. Not `LocalDate`/`LocalTime`: store those as `String` (`yyyy-MM-dd`, `HH:mm`) and convert in services/DTOs.
- Money is `long` in cents. Optional numbers use wrapper types (`Integer`) so `null` can mean "not set".
- Any `get…`/`is…` method is saved as a field unless marked `@Exclude`. Another reason to keep methods out.
- Don't put validation that throws in setters: Firestore calls setters when reading.
- Initialize lists (`= new ArrayList<>()`) so new objects don't throw on `.add()`.
- Renaming a field after data exists breaks old documents. Choose names carefully.
