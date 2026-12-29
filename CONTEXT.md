# PlanIt, Domain Glossary

What each word means. How it behaves is in the code and its tests; decisions the code does not explain
are in `docs/adr/`.

## People

| Term | Definition |
|------|------------|
| **User** | Registered person, with the `USER` or `ADMIN` role. |
| **Owner** | The User a Plan belongs to; `administrator` in the code. Not to be confused with an admin. |
| **Participant** | User who joined a Plan and can see its detail. |
| **Editor** | Participant who can also change the Plan and its itinerary, and invite. |
| **Banned User** | User who cannot open a given Plan or join it again until the ban is lifted. |
| **Seguidor / Seguido** | Follower and followed: a one-way relation between two Users. It gives no extra access. |

## Plans

| Term | Definition |
|------|------------|
| **Plan** | An outing: a list of places with a schedule, owned by a User, public or private. |
| **City** | One of a fixed list. A Place is in one; a Plan has one, and takes its map, currency and "today" from it. |
| **Public plan** | Anyone with the link can open it, without an account. |
| **Private plan** | Only its owner and participants can open it. |
| **Inactive plan** | Taken out of circulation by an admin. Only its owner and participants still open it. |
| **Itinerary** | The ordered stops of a Plan. |
| **Stop** (`PlanPlace`) | A Place inside a Plan, with its order, date and time. |
| **Pinned time** | A stop's time fixed by hand instead of derived from the order. |
| **Leg** | The trip between a stop and the next one, with its transport mode and minutes. |
| **Plan budget** | Optional estimated range per person, in the currency of the Plan’s city, for the whole Plan. Zero is free; empty is not estimated. |
| **Short Code** | Eight-character code to join a Plan. |
| **Plan invitation** | A User's pending offer to another to join a Plan, as Participant or Editor. |
| **Join request** | A User's pending request to join a private Plan. |
| **Plan settings** | Who can invite and who can answer join requests. |
| **PlanIt plan** | A Plan published by the platform itself. |
| **Surprise plan** | A private Plan the app fills with places from a few answers ("Sorprendeme"). |

## Places

| Term | Definition |
|------|------------|
| **Place** | A location people can add to a Plan, with category, address and coordinates. |
| **Category** | `RESTAURANT`, `BAR`, `CAFE`, `MUSEUM`, `PARK`, `SHOPPING`, `NIGHTLIFE`, `CULTURE`, `SPORT` or `OTHER`. |
| **POI** (`MapPoi`) | A point read from OpenStreetMap by the importer. It becomes a Place when an admin creates it. |
| **Marker** | The pin of a Place on the map. |

## Discovering

| Term | Definition |
|------|------------|
| **Feed** | The list of public plans at `/for-you`, shown as "Planes públicos". Its scopes are "Todos" and "Siguiendo". |
| **Popularity** | The feed's default order, from ratings and participants. |
| **Rating** | The 1 to 5 stars a User gives to a public Plan, one per User and Plan. |
| **Bookmark** | "Guardados": a User's private save of a public Plan, to clone it later. |
| **Bookmark snapshot** | The copy of the Plan a Bookmark keeps, for when the original is no longer available. |
| **Clone** | A new private Plan copied from another. |
| **Notificación** | A message inside the app about something that happened to a User. |
| **User calendar** | The month view of the Plans a User owns or joined. |
