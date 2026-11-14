# repository

**Purpose:** the only layer that talks to Firestore. Reads and writes documents and runs queries; nothing else.

**Keep in mind**
- One repository per collection (`UserRepository` → `users`, `PostingRepository` → `postings`). Annotate with `@Repository`.
- Common operations (`findById`, `save`, `deleteById`) can live in one generic base class so every repository behaves the same.
- No business rules here ("can this order be cancelled?" belongs in a service). A repository answers "get/save this".
- Saving: if the entity has no `id`, let Firestore generate one (`collection.document()`); for users/clients/restaurants, use the uid (`collection.document(uid)`).
- Set `updatedAt = null` right before every save so `@ServerTimestamp` refreshes it.
- Firestore calls return `ApiFuture`. Wait for them in one helper and turn the checked exceptions into unchecked ones, so services stay clean.
- A query that filters on one field and sorts/ranges on another needs a composite index. The first failing run prints a link that creates it.
- Subcollections (`clients/{uid}/favorites`) need the parent ID in every method.
