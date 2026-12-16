# controller

**Purpose:** the HTTP endpoints the Android and web apps call. Controllers translate between HTTP and services.

**Keep in mind**
- Annotate with `@RestController` and a base path (`@RequestMapping("/api/postings")`).
- Keep them thin: read the request, call one service method, return a DTO. No business logic, no Firestore.
- Take request DTOs with `@Valid @RequestBody`; return response DTOs, never entities.
- Get the caller's identity from the verified Firebase ID token (Spring Security), never from a uid sent in the request body.
- Take the caller's uid with `@CurrentUid String uid`, and declare who may call an endpoint (on the method, or on the class when every endpoint is for one role):
  - `@ClientOnly` / `@RestaurantOnly`: that role **and** a finished profile. The default for client and restaurant endpoints.
  - `@ClientOnboarding` / `@RestaurantOnboarding`: that role, profile or not. Only for creating and reading your own profile.
  - `@AdminOnly`: admins.
  Services don't check roles or profiles; they only check ownership (`Ownership.requireRestaurant/requireClient`) and data rules.
- Use the right HTTP verbs and status codes: GET reads, POST creates (201), PUT/PATCH updates, DELETE removes (204); 400 invalid input, 403 not allowed, 404 not found, 409 wrong state.
- Map exceptions to error responses in one place (`@RestControllerAdvice`) instead of try/catch in every method.
