# Ciné-Résa — Microservices Spring Boot

Plateforme de réservation de places de cinéma : le spectateur réserve des places sur une séance,
paie, puis reçoit son billet avec un QR code. L'annulation d'une séance déclenche l'annulation des
réservations et les remboursements.

> Cahier des charges complet : `Cahier_des_charges_Cine-Resa.pdf` (ou `.docx`).
> Conception : `docs/` (schéma d'architecture, diagrammes de classes, séquence V4).

---

## 1. Architecture

| Composant | Port | Rôle | Jalon |
|---|---|---|---|
| config-server | 8888 | Configuration externalisée (`config-repo/`) | V3 |
| eureka-server | 8761 | Service Discovery | V2 |
| api-gateway | 8080 | Point d'entrée unique, routage, load balancing | V2 |
| service-films | 8081 | Films et séances (stock de places) | V1 |
| service-reservations | 8082 | Réservations, QR code, orchestration | V4 |
| service-paiements | 8083 | Encaissements et remboursements | V4 |
| service-utilisateurs | 8084 | Référentiel des spectateurs | V1 |
| service-notification | 8085 | Consommation des événements, notifications | V5 |
| MySQL | 3306 | Une base par service | V1 |
| RabbitMQ | 5672 / 15672 | Événements métier | V5 |
| Kafka | 9092 | Saga événementielle | V7 |

Une base par service : `cineresa_films`, `cineresa_utilisateurs`, `cineresa_reservations`,
`cineresa_paiements`, `cineresa_notification`. Aucune clé étrangère inter-services : `userId`,
`projectionId`, `reservationId` sont des identifiants validés par OpenFeign.

## 2. Prérequis

- JDK 21 (ou 17)
- Maven 3.9 (ou le wrapper `mvnw` fourni)
- Docker Desktop (MySQL, RabbitMQ, Kafka)

> Kafka utilise l'image officielle `apache/kafka:3.7.1` (les images `bitnami/kafka` versionnées
> ne sont plus publiées sur Docker Hub depuis août 2025).

## 3. Démarrage

### 3.1 Infrastructure de données

```bash
docker compose up -d
```

MySQL crée automatiquement les cinq bases (script `docker/mysql-init/01-databases.sql`).

### 3.2 Compilation

```bash
mvn clean package -DskipTests
```
(sous Windows : `.\mvnw.cmd clean package -DskipTests`)

### 3.3 Ordre de démarrage (impératif)

```bash
# 1. configuration
mvn -pl infrastructure/config-server spring-boot:run
# 2. annuaire
mvn -pl infrastructure/eureka-server spring-boot:run
# 3. point d'entrée
mvn -pl infrastructure/api-gateway spring-boot:run
# 4. services métier
mvn -pl services/service-utilisateurs spring-boot:run
mvn -pl services/service-films spring-boot:run
mvn -pl services/service-paiements spring-boot:run
mvn -pl services/service-reservations spring-boot:run
mvn -pl services/service-notification spring-boot:run
```

Vérifications :

- Config Server : <http://localhost:8888/service-films/default>
- Eureka : <http://localhost:8761> (tous les services doivent être `UP`)
- Gateway : <http://localhost:8080/actuator/health>

### 3.4 Tests

```bash
./mvnw test          # Windows : .\mvnw.cmd test
```

Les tests d'intégration tournent sur H2 en mémoire : aucun Docker ni MySQL n'est nécessaire.
Ils couvrent le CRUD, les erreurs normalisées, l'orchestration V4, les opérations de stock
idempotentes, l'écriture transactionnelle des événements et la déduplication des notifications.

## 4. API (via la Gateway uniquement)

| Méthode | URL | Description |
|---|---|---|
| POST | `/api/films/movies` | Créer un film |
| GET | `/api/films/movies` | Lister / filtrer (`?genre=`, `?titre=`) |
| GET | `/api/films/movies/{id}` | Lire un film |
| PUT | `/api/films/movies/{id}` | Modifier un film |
| DELETE | `/api/films/movies/{id}` | Supprimer un film (409 si référencé) |
| POST | `/api/films/projections` | Créer une séance |
| GET | `/api/films/projections?filmId=` | Lister les séances |
| PATCH | `/api/films/projections/{id}/cancel` | Annuler une séance |
| POST | `/api/films/projections/{id}/seats/reserve` | Réserver N places (interne) |
| POST | `/api/films/projections/{id}/seats/release` | Libérer N places (interne) |
| POST | `/api/users` | Créer un utilisateur |
| GET | `/api/users?actif=` | Lister / filtrer |
| GET | `/api/users/{id}/validate` | Vérifier existence + actif |
| PATCH | `/api/users/{id}/deactivate` | Désactiver |
| POST | `/api/reservations` | Réserver (valide, réserve les places, encaisse, confirme) |
| GET | `/api/reservations?userId=` | Lister les réservations d'un spectateur |
| GET | `/api/reservations/{id}` | Lire une réservation |
| GET | `/api/reservations/{id}/details` | Consultation **enrichie** (spectateur + film + séance + paiement) |
| PUT | `/api/reservations/{id}` | Modifier le nombre de places (avant paiement) |
| PATCH | `/api/reservations/{id}/cancel` | Annuler et rembourser |
| GET | `/api/payments?reservationId=` | Paiements d'une réservation |
| POST | `/api/payments/{id}/refund` | Rembourser (une seule fois) |

## 5. Collection Postman

Importer :

- `postman/Cine-Resa.postman_collection.json`
- `postman/Cine-Resa.local.postman_environment.json`

Sélectionner l'environnement **Ciné-Résa — local**, puis exécuter les dossiers dans l'ordre
(01 → 07). Les identifiants (`movieId`, `projectionId`, `userId`, `reservationId`, `paymentId`)
sont chaînés automatiquement : le dossier 04 crée une réservation payée, le dossier 05 vérifie
le remboursement (et le double remboursement refusé).

Le paiement est **simulé** : au-delà de 100 € (soit 9 places à 12 €), l'encaissement est refusé
volontairement afin de démontrer la compensation (libération des places, réservation `ANNULEE`).
Le plafond se règle par `cineresa.paiements.plafond` dans `service-paiements/application.yml`.
Le dossier Postman valide les flux REST jusqu'au paiement. Les notifications n'exposent volontairement
aucune API métier : leur preuve se fait dans RabbitMQ, les logs de `service-notification` et sa table
`notifications`.

## 6. Configuration externalisée (V3)

Les fichiers de `config-repo/` sont servis par le Config Server. Preuve de chargement :

```bash
curl http://localhost:8081/actuator/env/cineresa.demo.source
# -> "config-server" (cette valeur n'existe que dans config-repo/application.yml)
```

## 7. Notifications asynchrones (V5)

Les services `service-reservations` et `service-paiements` écrivent chaque événement dans leur
propre table `outbox_events`, dans la même transaction que le changement métier. Un relais publie
ensuite vers l'exchange durable `cineresa.events` et ne marque l'événement comme publié qu'après
confirmation et routage par RabbitMQ. Un rejeu après panne est sans effet grâce à `eventId`.

`service-notification` consomme les trois routages :

| Événement | File |
|---|---|
| `reservation.confirmed` | `notification.reservation-confirmed` |
| `reservation.cancelled` | `notification.reservation-cancelled` |
| `payment.refunded` | `notification.payment-refunded` |

Les files sont durables et redirigent les messages rejetés après trois tentatives vers
`cineresa.events.dlq` via `cineresa.events.dlx`. Le consommateur inscrit chaque événement dans
`cineresa_notification.notifications` avec une contrainte unique sur `event_id`, puis écrit une
ligne de log `[NOTIFICATION]`. Seul ce service simule l'envoi au spectateur.

Pour la démonstration, démarrer RabbitMQ avec `docker compose up -d rabbitmq`, ouvrir
<http://localhost:15672> (`guest` / `guest`), créer une réservation ou un remboursement, puis vérifier
les files, les logs du consommateur et la table `notifications`. Les tests automatiques testent la
topologie déclarée, l'outbox et la déduplication sur H2 ; ils ne nécessitent pas de broker.

## 8. Erreurs

Format unique, produit par `@RestControllerAdvice` :

```json
{
  "timestamp": "2026-12-13T20:15:00",
  "status": 409,
  "error": "CONFLICT",
  "code": "SEATS_UNAVAILABLE",
  "message": "places insuffisantes : demandé 500, disponible 118",
  "path": "/projections/1/seats/reserve"
}
```

## 9. Jalons

| Jalon | État dans ce dépôt |
|---|---|
| V0 | `docs/` : architecture, 4 diagrammes de classes, séquence V4 |
| V1 | `service-films` et `service-utilisateurs` complets (CRUD, DTO, validation, erreurs) |
| V2 | `eureka-server` + `api-gateway` configurés (`lb://`, `StripPrefix`) |
| V3 | `config-server` + `config-repo` (un fichier par service) |
| V4 | Feign, calcul serveur, compensations, QR code, consultation enrichie et opérations de stock idempotentes |
| V5 | RabbitMQ, outbox transactionnelle, notifications persistées/dédupliquées et DLQ |
| V6 | à ajouter : Resilience4j, idempotence |
| V7 | branche dédiée depuis le tag V3, avec Kafka |

## 10. État vérifié (13/12/2026)

Exécuté sur cette machine, avec JDK 21 et MySQL 8 dans Docker :

| Vérification | Résultat |
|---|---|
| `./mvnw clean package` | 9 modules compilés, BUILD SUCCESS |
| `./mvnw test` | 29 tests, 0 échec (H2, sans Docker) |
| Pile complète démarrée | config-server, eureka-server, api-gateway, service-films (2 instances), service-utilisateurs, service-reservations, service-paiements |
| `GET http://localhost:8888/service-films/default` | `server.port=8081`, `cineresa.demo.source=config-server` |
| `GET http://localhost:8761/eureka/apps` | `SERVICE-FILMS(2)`, `SERVICE-UTILISATEURS`, `SERVICE-RESERVATIONS`, `SERVICE-PAIEMENTS`, `API-GATEWAY` |
| `POST /api/films/movies` via Gateway | 201, film créé dans `cineresa_films` |
| `POST /api/films/projections` via Gateway | 201, 120 places |
| `POST /api/films/projections/{id}/seats/reserve` | 200, `placesRestantes` 120 → 118 |
| `POST /api/users` via Gateway | 201, puis `/validate` → 200 |
| `POST /api/reservations` (2 places, 24 €) | 201 `CONFIRMEE`, codeQR généré, paiement `ENCAISSE` |
| `GET /api/reservations/{id}/details` | spectateur + film + séance + paiement agrégés |
| `POST /api/reservations` (10 places, 120 €) | 409 `PAYMENT_FAILED`, réservation `ANNULEE`, stock rendu (118) |
| `PATCH /api/reservations/{id}/cancel` | 200 `REMBOURSEE`, paiement `REMBOURSE`, stock rendu (120) |
| `POST /api/payments/{id}/refund` (2ᵉ fois) | 409 `REFUND_NOT_ALLOWED` |
| Tests V5 | outbox confirmée/remboursée, doublon ignoré, DLQ déclarée durable |
| `GET /api/films/movies/999999` | 404 `MOVIE_NOT_FOUND` |
| `POST seats/reserve` (500 places) | 409 `SEATS_UNAVAILABLE` |

## 11. Dépannage

| Symptôme | Cause probable | Solution |
|---|---|---|
| Service absent d'Eureka | Actuator non exposé, ou Eureka pas encore démarré | Démarrer Eureka d'abord, vérifier `defaultZone` |
| 404 via la Gateway | `StripPrefix` ou prédicat incorrect | Vérifier `spring.cloud.gateway.routes` |
| `Communications link failure` | MySQL non démarré | `docker compose up -d mysql` |
| Config non chargée | Nom de fichier ≠ `spring.application.name` | Renommer `config-repo/<nom>.yml` |
| Port déjà utilisé | Instance précédente | Arrêter le processus ou changer `server.port` |
