# service

**Purpose:** the business logic. Services decide what is allowed and change entities through repositories.

**Keep in mind**
- Annotate with `@Service`; get dependencies through the constructor (`@RequiredArgsConstructor` + `private final` fields).
- Services call repositories, never Firestore directly, and never controllers.
- Check the current state before changing it (e.g. only a `PENDING` restaurant can be rejected) and throw a clear exception when it isn't allowed.
- Anything that must happen all-or-nothing across several documents (checkout: reduce stock + create the order + clear the cart) goes in one Firestore transaction (`firestore.runTransaction`).
- Use `java.time` here: convert the `String` dates/times stored in entities into `LocalDate`/`LocalTime` (zone `America/Montreal`).
- Calls to outside services (Stripe, FCM notifications) happen here, not in entities or controllers.
- Scheduled background work (expire postings, mark no-shows) is a `@Component` with `@Scheduled` methods, plus `@EnableScheduling` on a config class. It should call services, not hold logic itself.
- Keep methods small and named after what the user does (`approveRestaurant`, `cancelOrder`).
