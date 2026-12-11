# Souqly

A classifieds platform — post an advert, search the catalogue, save what you like. Spring Boot
API, Angular front end, PostgreSQL full-text search, one `docker compose up`.

Built as a **single deployable application**, not as microservices. That is the interesting
decision in this project and the reasoning is in [Design decisions](#design-decisions), along
with the ones I would do differently at scale.

---

## What it does

- **Search** across title and description with PostgreSQL full-text ranking, combined with
  filters for category, governorate, condition, price range and negotiability, and four sort
  orders — all in one query that can still be paginated and counted.
- **Post an advert** with up to eight photos. Uploads are validated by their actual bytes,
  thumbnails are generated on the server, and the client's filename is thrown away.
- **A lifecycle**: draft → active for 30 days → sold, expired or withdrawn, with renewal.
  Expiry is a scheduled job, not something a user has to remember.
- **Save listings**, with a counter that cannot drift because the primary key makes the
  operation idempotent.
- **View counts** buffered in Redis and flushed in batches, so a popular advert is not a hot row.

---

## Architecture

```mermaid
flowchart LR
    browser([Browser])

    subgraph web["web · nginx"]
        angular["Angular 20<br/>standalone, signals, lazy routes"]
    end

    subgraph api["api · Spring Boot 3.4"]
        direction TB
        auth["auth<br/>accounts, JWT"]
        catalog["catalog<br/>category tree"]
        listing["listing<br/>adverts, search, jobs"]
        media["media<br/>uploads, thumbnails"]
        favorite["favorite<br/>saved adverts"]
    end

    pg[("PostgreSQL 16<br/>tsvector + GIN")]
    redis[("Redis<br/>view buffer")]
    disk[("Volume<br/>images")]

    browser --> angular
    angular -->|"/api"| api
    listing --- pg
    auth --- pg
    catalog --- pg
    favorite --- pg
    listing --- redis
    media --- disk
```

The packages inside the API are the module boundaries. Each owns its entities and exposes a
service; none reaches into another's repositories. Where the listing module needs something from
the favourite module it asks through a one-method interface (`FavoriteLookup`) that the favourite
module implements — so the dependency is explicit and points one way. Those boundaries are where
this would be cut into services if it ever needed to be.

| Module | Owns |
|---|---|
| `auth` | accounts, password hashing, token issuance |
| `catalog` | the two-level category tree |
| `listing` | adverts, search, lifecycle, the scheduled jobs |
| `media` | image validation, storage and thumbnails |
| `favorite` | saved adverts and their counter |
| `shared` | the error shape, security plumbing, paging envelope |

---

## Tech stack

**Backend** — Java 21, Spring Boot 3.4, Spring Security, Spring Data JPA, Flyway, JJWT
**Frontend** — Angular 20 (standalone components, signals, lazy-loaded routes), TypeScript
**Data** — PostgreSQL 16 (`tsvector`, GIN, generated columns, partial indexes), Redis 7
**Testing** — JUnit 5, AssertJ, MockMvc, JaCoCo, against a real PostgreSQL
**Ops** — Docker multi-stage builds, Docker Compose, nginx, GitHub Actions

---

## Running it

```bash
git clone https://github.com/USERNAME/souqly.git
cd souqly
cp .env.example .env        # then change SOUQLY_JWT_SECRET
docker compose up --build
```

| What | Where |
|---|---|
| App | http://localhost:4200 |
| API | http://localhost:8080/api |
| Swagger | http://localhost:8080/swagger-ui.html |

### Without Docker

Needs Java 21, Node 22, and PostgreSQL and Redis on their default ports.

```bash
createdb souqly && createdb souqly_test

cd backend  && mvn spring-boot:run     # API on :8080, Flyway builds the schema
cd frontend && npm install && npm start # app on :4200, proxying /api to :8080
```

### Tests

```bash
cd backend && mvn verify                       # 70 tests
open target/site/jacoco/index.html             # coverage
```

The integration tests need PostgreSQL and Redis running — `docker compose up db redis` is
enough. They are not run against H2: see [Design decisions](#design-decisions).

---

## Walking through the API

```bash
API=http://localhost:8080/api

# 1. Register and keep the token
TOKEN=$(curl -s -X POST $API/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"ahmed@example.com","password":"SecurePass123",
       "displayName":"Ahmed Ehab","phone":"01012345678"}' | jq -r .accessToken)

# 2. Post a draft
REF=$(curl -s -X POST $API/listings -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"categorySlug":"cars","title":"Honda Civic 2019 low mileage",
       "description":"Clean car, one owner since new, full service history.",
       "price":850000,"negotiable":true,"condition":"USED_GOOD",
       "governorate":"ALEXANDRIA","area":"Smouha"}' | jq -r .reference)

# 3. Add a photo, then publish — a listing with no photo cannot go live
curl -X POST $API/listings/$REF/images -H "Authorization: Bearer $TOKEN" -F "file=@car.jpg"
curl -X PATCH $API/listings/$REF/publish -H "Authorization: Bearer $TOKEN"

# 4. Search it, with and without filters
curl "$API/listings?q=civic"
curl "$API/listings?q=honda&category=vehicles&maxPrice=900000&sort=PRICE_ASC"
curl "$API/listings?q=%22full+service%22"       # quoted phrase
curl "$API/listings?q=honda+-scooter"           # exclude a term
```

---

## Design decisions

**A monolith, on purpose.**
Six services would mean six deployments, network calls between them, and a distributed
transaction every time an advert and its images are written together — to buy independent
scaling that a classifieds site of this size will never need. The module boundaries are real
and enforced in code, so the split stays available; it just has not been paid for yet.

**Full-text search through registered Hibernate functions, not a native query.**
`tsvector` and `ts_rank` are PostgreSQL-only, and the Criteria API cannot express `@@`. The
alternative — a hand-written native query — means every optional filter becomes string
concatenation, which is how injection bugs are born. Registering `fts_matches` and `fts_rank`
through a `FunctionContributor` keeps a single type-safe `Specification` for keyword, category,
price, governorate and condition together, and Spring Data can still count it for pagination.

**`websearch_to_tsquery`, not `to_tsquery`.**
`to_tsquery` throws a syntax error on input a person would reasonably type — a stray `&`, an
unbalanced quote. `websearch_to_tsquery` parses quoted phrases, `or`, and a leading `-` to
exclude, and never throws. There is a test that fires malformed queries at it.

**The search vector is a generated column.**
`search_vector` is `GENERATED ALWAYS AS ... STORED`, so PostgreSQL recomputes it on every write.
An application-maintained column drifts the first time a row is updated by anything other than
the one code path that remembers to refresh it; a trigger works but hides the behaviour in the
schema. On the Java side it is mapped as a `@Formula`, because a `@Column` of type `tsvector`
fails Hibernate's schema validation and a formula is read-only by nature — which is correct here.

**Title outranks description.**
`setweight(..., 'A')` on the title and `'B'` on the description, so a keyword in the title ranks
the advert higher than the same word buried in a paragraph. The text search configuration is
`simple`, not `english`: listings are a mix of Arabic and English, and the English stemmer would
mangle Arabic terms while helping only half the corpus.

**View counts are buffered in Redis.**
Incrementing `view_count` on every page view makes a popular advert a single hot row that every
viewer queues behind, and turns an almost read-only table into a write-heavy one. A view is one
`INCR`; a job moves the totals across every minute with `GETDEL`, which is what makes it safe to
drain while views keep arriving. The cost is a count up to a minute stale, and views lost if
Redis dies — for a view counter, the right trade.

**Images are identified by their bytes, not their name or declared type.**
Both of those come from the client. The storage key is generated server-side, so a file called
`../../../etc/passwd.jpg` loses everything but its contents, and reads resolve the key and then
*prove* it stayed under the storage root rather than trusting `resolve`.

**Favouriting is idempotent by primary key.**
`(user_id, listing_id)` is the key, so a double tap or two tabs cannot create two rows and the
counter cannot drift. The resulting constraint violation is caught and treated as success — the
user's intent already holds.

**Governorate is an enum, not free text.**
A text field fills up with "Alex", "alexandria" and "اسكندرية", and then no filter matches
reliably. Fixing the list costs a migration when one is added and buys a filter that works.

**The token is in localStorage.**
Honest trade-off: it survives a refresh, and an XSS bug becomes a stolen session. An HttpOnly
cookie would be safer but needs the API and the app on one origin and brings CSRF back. Written
down rather than left as an accident.

**Tests run against real PostgreSQL.**
H2 has no `tsvector`, no generated columns and no partial indexes, so testing against it would
mean either not testing the search or testing a different implementation than the one that
ships. CI starts PostgreSQL and Redis as service containers.

---

## Known gaps

- **No refresh tokens.** The access token lasts two hours and then the user signs in again.
- **Images are served by the application.** Behind a CDN with signed URLs in production; the
  long immutable cache header makes it survivable here.
- **No messaging between buyer and seller.** The phone number is the contact channel, which is
  how classifieds in Egypt actually work, but in-app chat would be the real product.
- **No moderation queue.** Adverts go live immediately; there is no reporting or review.
- **Search has no synonyms or typo tolerance.** "موبايل" does not match "mobile", and
  "labtop" matches nothing. A dictionary or a trigram index would fix each.
- **No frontend tests.** The backend is covered; the Angular app is checked by compiling and by
  hand. Component tests are the obvious next thing.
- **The daily posting limit is per account**, so it slows a spammer rather than stopping one.

---

## Project layout

```
souqly/
├── backend/
│   └── src/main/java/io/souqly/
│       ├── auth/        accounts, registration, login, JWT issuance
│       ├── catalog/     category tree
│       ├── listing/     adverts, lifecycle, scheduled jobs
│       │   └── search/  Hibernate functions, specifications, query model
│       ├── media/       upload validation, storage, thumbnails
│       ├── favorite/    saved adverts
│       └── shared/      error shape, security, paging
├── frontend/
│   └── src/app/
│       ├── core/        services, models, interceptor, guard
│       ├── features/    search, detail, post/edit, my listings, saved, auth
│       └── shared/      listing card, pager, alert
├── docker-compose.yml
└── .github/workflows/ci.yml
```
