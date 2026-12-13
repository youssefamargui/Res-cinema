# Ciné-Résa — Microservices Spring Boot

Plateforme de réservation de places de cinéma : le spectateur réserve des places sur une séance,
paie, puis reçoit son billet avec un QR code.

**Jalon courant : V1 — CRUD fonctionnel** des référentiels : films, séances et spectateurs.
Aucune découverte de services ni configuration centralisée à ce stade : chaque service est
autonome et possède sa propre base MySQL.

## Services du jalon

| Service | Port | Base | Contenu |
|---|---|---|---|
| service-films | 8081 | `cineresa_films` | `Movie` (CRUD), `Projection` (CRUD + stock de places) |
| service-utilisateurs | 8084 | `cineresa_utilisateurs` | `User` (CRUD, unicité de l'email, désactivation) |

## API

| Méthode | URL | Description |
|---|---|---|
| POST | `/movies` | Créer un film |
| GET | `/movies?genre=&titre=` | Lister / filtrer |
| GET | `/movies/{id}` | Lire un film |
| PUT | `/movies/{id}` | Modifier |
| DELETE | `/movies/{id}` | Supprimer (409 si référencé par une séance) |
| POST | `/projections` | Créer une séance |
| GET | `/projections?filmId=` | Lister les séances |
| PATCH | `/projections/{id}/cancel` | Annuler une séance |
| POST | `/projections/{id}/seats/reserve` | Réserver N places (atomique) |
| POST | `/projections/{id}/seats/release` | Libérer N places (idempotent) |
| POST | `/users` | Créer un spectateur |
| GET | `/users?actif=&role=` | Lister |
| GET | `/users/{id}/validate` | Vérifier existence + état actif |
| PATCH | `/users/{id}/deactivate` | Désactiver |
| DELETE | `/users/{id}` | Supprimer |

Erreurs normalisées par `@RestControllerAdvice` : `MOVIE_NOT_FOUND`, `EMAIL_ALREADY_USED`,
`SEATS_UNAVAILABLE`, `RESOURCE_IN_USE`, `VALIDATION_ERROR`…

## Démarrage

```bash
docker compose up -d                 # MySQL + création des 5 bases
./mvnw clean package -DskipTests     # Windows : .\mvnw.cmd
java -jar services/service-utilisateurs/target/service-utilisateurs-1.0.0.jar
java -jar services/service-films/target/service-films-1.0.0.jar
```

Les appels se font directement sur les ports 8081 et 8084 (pas encore de Gateway).

## Tests

```bash
./mvnw test
```

11 tests d'intégration sur H2 (sans Docker) : CRUD, validation, erreurs 404/409,
unicité de l'email, réservation atomique et libération idempotente des places.

## Jalons

- **V0** ✅ Conception
- **V1** ✅ CRUD films + utilisateurs (ce jalon)
- **V2** Eureka + Gateway
- **V3** Config Server
- **V4** Réservations + paiements
- **V5** Notifications RabbitMQ
- **V6** Résilience et idempotence
- **V7** Saga Kafka
