\# Rental Tracker



Console application for an owner who lends out items and tracks who has them.

Java 17, SQLite (JDBC), Maven, JUnit 5, JaCoCo.



\## Run



```

mvn exec:java -Dexec.mainClass=org.example.Main

```



The database file is `app.db` in the current folder. Pass another path as an

argument to use a different file: `-Dexec.args=demo.db`.

On first launch the app asks for a username; on later launches it loads the same account.



\## Features



1\. List an item (name, description, cost per day)

2\. View inventory (5 per page), delist or relist an item

3\. Record a rental (new renters are created, existing usernames are reused)

4\. Confirm a return (an item delisted while out stays `unlisted`)



\## Architecture



| Layer | Package | Responsibility |

|---|---|---|

| Transport | `transport` | Console input/output, menus, paging |

| Service | `service` | Business rules and the item state machine |

| Repository | `repository`, `repository.sqlite` | Interfaces and their SQLite implementations |

| Infrastructure | `infrastructure` | Connection, schema creation |

| Domain | `domain`, `exception` | Records, enums, exception types |



`org.example.Main` is the only place where the layers are wired together.

Dependencies point one way: transport -> service -> repository interfaces.



\## Item state machine



`available -> rented`, `available -> unlisted`, `rented -> available`,

`rented -> unlisted`, `unlisted -> available`. Everything else is rejected.



\## Database



Tables `users`, `listed\_items`, `rentals`; see `docs/er-diagram.md` and

`docs/er-diagram.png`. `app.db` is seeded with sample items (`sample-data.sql`).



\## Tests



```

mvn test

```



All tests run against a real SQLite file created in a temporary folder and

deleted afterwards; there are no mocks. Groups: data layer (CRUD), constraints

(specific exceptions for UNIQUE, foreign key, NOT NULL, CHECK) and behaviour

through the service layer. The JaCoCo report is committed in `docs/coverage/index.html`.

