# Architecture

From the outside to the inside, in the levels of the [C4 model](https://c4model.com). A change that makes one of these
diagrams wrong also changes the diagram, in the same pull request.

## 1. Context

```mermaid
flowchart LR
    person(["Person<br/><i>keeps track of expenses and incomes</i>"])
    finances["Finances Manager<br/><i>website and API</i>"]
    person -->|"uses, in the browser"| finances
```

## 2. Containers

```mermaid
flowchart LR
    person(["Person"])
    subgraph finances ["Finances Manager"]
        site["Website<br/><i>Angular, finances-frontend</i>"]
        api["API<br/><i>Java 25, Spring Boot, this repository</i>"]
        database[("PostgreSQL<br/><i>accounts and transactions</i>")]
        redis[("Redis<br/><i>logins and counts of attempts</i>")]
    end
    person -->|HTTPS| site
    site -->|"JSON over HTTPS, with the login in a cookie"| api
    api -->|"JDBC over TLS"| database
    api -->|"which login works, how many attempts"| redis
```

The API keeps no login or attempt in its own memory, so it can restart, or have many instances, and nothing is lost. The
exception is the limit of requests per minute, which each instance counts by itself, to be cheap.

What is in Redis can be lost: everyone would only have to log in again. What is in PostgreSQL can't.

## 3. Components of the API

```mermaid
flowchart TD
    request(["Request"]) --> limit["RequestLimitFilter<br/><i>size of the body, requests per minute</i>"]
    limit --> auth["JwtAuthenticationFilter<br/><i>who is asking</i>"]
    auth --> controllers["Controllers<br/><i>auth, user, transactions, health</i>"]
    controllers --> services["UserService<br/>FinancialTransactionService<br/>AuthenticationService"]
    controllers --> limits["LoginAttemptService<br/>SignupLimitService"]
    controllers --> jwt["JwtService<br/><i>signs and reads the tokens</i>"]
    auth --> jwt
    jwt --> sessions["SessionService<br/><i>which login of each account works</i>"]
    services --> sessions
    services --> repositories["Repositories<br/><i>Spring Data JPA</i>"]
    auth --> repositories
    limits --> counter["AttemptCounter"]
    repositories --> database[("PostgreSQL")]
    sessions --> redis[("Redis")]
    counter --> redis
```

## 4. How a login works

The token (JWT) says who the person is, and Redis says if that login still works.

- It ends after 30 minutes without use, and 8 hours after it started, even if used.
- Each account has one login. A new one ends the one before, which finds out in its next request.
- Logging out, changing the password and deleting the account also end it.
- Without Redis nobody gets in: the API answers 503 until it is back.

```mermaid
sequenceDiagram
    actor A as Computer
    actor B as Phone
    participant API
    participant Redis
    A->>API: logs in
    API->>Redis: the login of this account is A, for 30 min
    API-->>A: token of A, for up to 8 h
    A->>API: any request, with the token of A
    API->>Redis: is it still A? If so, 30 min more
    Redis-->>API: yes
    API-->>A: answer
    B->>API: logs in with the same account
    API->>Redis: the login of this account is B, for 30 min
    API-->>B: token of B
    A->>API: any request, with the token of A
    API->>Redis: is it still A?
    Redis-->>API: no, there is another one
    API-->>A: 401, "You logged in somewhere else."
```

## 5. Data

```mermaid
erDiagram
    USER ||--o{ FINANCIAL_TRANSACTION : has
```

Redis has only names that expire by themselves. The emails and addresses in them are hashed.

| Name | What it is | Lasts |
|---|---|---|
| `finances:session:{account}` | Id of the login that works | 30 min after the last use |
| `finances:attempts:{hash}` | How many wrong passwords, or new accounts | 15 min, or 1 h |

## 6. From a change to production

```mermaid
flowchart LR
    branch["Branch"] -->|"pull request, CI"| dev
    dev -->|"release pull request, CI"| main
    main --> host["Host of the API"]
    main --> tag["Tag and GitHub release"]
    main --> registry["Docker Hub and Amazon ECR"]
```
