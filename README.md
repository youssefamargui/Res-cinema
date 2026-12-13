# Ciné-Résa — Microservices Spring Boot

Plateforme de réservation de places de cinéma (films, séances, spectateurs, réservations).

**Jalon courant : V2 — Service Discovery et API Gateway.** Les clients n'appellent plus les
services directement : tout passe par une porte d'entrée unique qui résout les instances
auprès d'Eureka et répartit la charge.

## Composants

| Composant | Port | Rôle |
|---|---|---|
| eureka-server | 8761 | Annuaire de services |
| api-gateway | 8080 | Routage `lb://`, load balancing, corrélation |
| service-films | 8081 | Films et séances (stock de places) |
| service-utilisateurs | 8084 | Spectateurs |

Les services déclarent `spring.application.name` et s'enregistrent automatiquement ; la Gateway
utilise `lb://service-films` et `lb://service-utilisateurs`, avec `StripPrefix` pour exposer
une API stable (`/api/films/movies`, `/api/users`).

## API (via la Gateway, port 8080)

| Méthode | URL |
|---|---|
| POST / GET / PUT / DELETE | `/api/films/movies[/{id}]` |
| POST / GET / PATCH | `/api/films/projections[/{id}/cancel]` |
| POST | `/api/films/projections/{id}/seats/reserve` et `/release` |
| POST / GET / PATCH | `/api/users[/{id}/validate]`, `/api/users/{id}/deactivate` |

## Démarrage (ordre impératif)

```bash
docker compose up -d
./mvnw clean package -DskipTests

java -jar infrastructure/eureka-server/target/eureka-server-1.0.0.jar
java -jar infrastructure/api-gateway/target/api-gateway-1.0.0.jar
java -jar services/service-utilisateurs/target/service-utilisateurs-1.0.0.jar
java -jar services/service-films/target/service-films-1.0.0.jar
```

Vérifications :

- annuaire : <http://localhost:8761> (les 4 applications doivent être `UP`) ;
- santé Gateway : <http://localhost:8080/actuator/health> ;
- routage : `GET http://localhost:8080/api/films/movies`.

## Preuve du load balancing

Démarrer une seconde instance du même service :

```bash
java -jar services/service-films/target/service-films-1.0.0.jar --server.port=8091
```

Eureka affiche alors `SERVICE-FILMS` avec **2 instances** (`/eureka/apps`) et la Gateway
répartit les requêtes en round-robin.

## Tests

```bash
./mvnw test
```

11 tests d'intégration sur H2 (CRUD, validation, erreurs, stock de places).

## Jalons

- **V0** ✅ Conception
- **V1** ✅ CRUD films + utilisateurs
- **V2** ✅ Eureka + Gateway (ce jalon)
- **V3** Config Server
- **V4** Réservations + paiements
- **V5** Notifications RabbitMQ
- **V6** Résilience et idempotence
- **V7** Saga Kafka
