# Ciné-Résa — Microservices Spring Boot

Plateforme de réservation de places de cinéma : le spectateur réserve des places sur une séance,
paie, puis reçoit son billet avec un QR code. L'annulation d'une séance déclenche l'annulation des
réservations et les remboursements.

> Cahier des charges complet : `Cahier_des_charges_Cine-Resa.pdf` (ou `.docx`).
> Conception : `docs/` (schéma d'architecture, diagrammes de classes, séquence V4).

---

## 1. Architecture

### Vue d'ensemble

L'image ci-dessous est intégrée depuis le dossier `docs/`. Elle présente les services, les
infrastructures et leurs échanges.

![Architecture globale de Ciné-Résa](docs/architecture-globale.png)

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
`cineresa_paiements`, `cineresa_notification`. Les services réservations et paiements stockent aussi
les clés et réponses idempotentes dans leur propre base. Aucune clé étrangère inter-services : `userId`,
`projectionId`, `reservationId` sont des identifiants validés par OpenFeign.

### Diagrammes de conception

Les images et leurs sources PlantUML sont dans [`docs/`](docs/). Les diagrammes de classes montrent
la structure métier de chaque service; la séquence V4 illustre le scénario de réservation.

![Séquence V4 : réservation](docs/sequence-v4.png)

<details>
<summary>Diagrammes de classes des services</summary>

#### Films

![Diagramme de classes — films](docs/classes-films.png)

#### Utilisateurs

![Diagramme de classes — utilisateurs](docs/classes-utilisateurs.png)

#### Réservations

![Diagramme de classes — réservations](docs/classes-reservations.png)

#### Paiements

![Diagramme de classes — paiements](docs/classes-paiements.png)

</details>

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
idempotentes, les rejeux V6, l'écriture transactionnelle des événements et la déduplication des notifications.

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
| POST | `/api/reservations` | Réserver (valide, réserve les places, encaisse, confirme ; `Idempotency-Key: <UUID>` obligatoire) |
| GET | `/api/reservations?userId=` | Lister les réservations d'un spectateur |
| GET | `/api/reservations/{id}` | Lire une réservation |
| GET | `/api/reservations/{id}/details` | Consultation **enrichie** (spectateur + film + séance + paiement) |
| PUT | `/api/reservations/{id}` | Modifier le nombre de places (avant paiement) |
| PATCH | `/api/reservations/{id}/cancel` | Annuler et rembourser |
| POST | `/api/payments` | Encaisser (`Idempotency-Key: <UUID>` obligatoire) |
| GET | `/api/payments?reservationId=` | Paiements d'une réservation |
| POST | `/api/payments/{id}/refund` | Rembourser (une seule fois) |

## 5. Collection Postman

Importer :

- `postman/Cine-Resa.postman_collection.json`
- `postman/Cine-Resa.local.postman_environment.json`

Sélectionner l'environnement **Ciné-Résa — local**, puis exécuter les dossiers dans l'ordre
(01 → 08). Les identifiants (`movieId`, `projectionId`, `smallProjectionId`…) sont chaînés
automatiquement : le dossier 04 crée une réservation payée puis la rembourse, le dossier 05 vérifie
le double remboursement refusé, le dossier 08 rejoue une création idempotente et contrôle les files
RabbitMQ.

Le dossier **09** se lance séparément, `service-films` arrêté : il prouve le `503`
`DEPENDENCY_UNAVAILABLE` sur la création et sur la consultation enrichie.

Validation complète en ligne de commande, pile démarrée :

```bash
npx newman run postman/Cine-Resa.postman_collection.json -e postman/Cine-Resa.local.postman_environment.json
```

Les créations de réservation et de paiement exigent un en-tête `Idempotency-Key` au format UUID.
La collection génère une clé unique par requête; le dossier 08 conserve volontairement la clé pour
rejouer la même création (même réponse, aucune seconde ressource) puis la réutilise avec un corps
différent (`409 IDEMPOTENCY_KEY_REUSED`).

Le paiement est **simulé** : au-delà de 1000 € (par exemple 2 places de la séance premium à 600 €),
l'encaissement est refusé volontairement afin de démontrer la compensation (libération des places,
réservation `ANNULEE`). Le plafond se règle par `cineresa.paiements.plafond` dans
`service-paiements/application.yml`. Les notifications n'exposent volontairement aucune API métier :
leur preuve se fait dans RabbitMQ, les logs de `service-notification` et sa table `notifications`.

## 6. Configuration externalisée (V3)

Les fichiers de `config-repo/` sont servis par le Config Server. Preuve de chargement :

```bash
curl http://localhost:8081/actuator/env/cineresa.demo.source
# -> "config-server" (cette valeur n'existe que dans config-repo/application.yml)
```

L'endpoint `env` masque les valeurs par défaut depuis Spring Boot 3.3 ; `service-films` active donc
`management.endpoint.env.show-values: always` dans le seul but de cette démonstration.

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

## 9. Résilience et idempotence (V6)

Les appels Feign de lecture **et d'écriture** (validation spectateur, séance, film, réservation de
places, encaissement, remboursement) passent par `RemoteCallProtector` : Circuit Breaker et Retry
configurables par dépendance (`films`, `utilisateurs`, `paiements`). Les délais de connexion/lecture
sont définis par client dans `application.yml` et `config-repo/`. Une dépendance absente du registre
ou injoignable produit un `503 DEPENDENCY_UNAVAILABLE`, jamais un `500`. Les transitions sont
journalisées; les endpoints de diagnostic sont exposés sur chaque service :

```text
/actuator/circuitbreakers
/actuator/circuitbreakerevents
/actuator/retries
/actuator/retryevents
```

Les créations `POST /reservations` et `POST /payments` nécessitent `Idempotency-Key` (UUID). Une
empreinte SHA-256 du corps et la réponse sont conservées dans `idempotency_records` de la base locale.
Une même clé et un même corps rejouent la réponse; une clé associée à un autre corps renvoie
`409 IDEMPOTENCY_KEY_REUSED`. Un rejeu reçu pendant le traitement renvoie
`409 IDEMPOTENCY_REQUEST_IN_PROGRESS` afin d'éviter un second effet métier.

## 10. Jalons

Un jalon V est une étape de développement, pas nécessairement une application ou un conteneur séparé.
Les chemins ci-dessous indiquent où ouvrir le code pendant la présentation.

| Jalon | Où le code est écrit | Rôle à expliquer | Preuve à montrer |
|---|---|---|---|
| **V0 — Conception** | [`docs/`](docs/) : architecture globale, diagrammes de classes et séquence V4 | Décrire les composants et les échanges avant d'entrer dans le code. | L'image d'architecture au début de ce README et les diagrammes PlantUML. |
| **V1 — Gestion métier** | [`service-films`](services/service-films/) et [`service-utilisateurs`](services/service-utilisateurs/) | CRUD des films, séances et utilisateurs, validation des données et erreurs métier. | API `/api/films/...` et `/api/users/...` via la Gateway. |
| **V2 — Découverte et accès** | [`eureka-server`](infrastructure/eureka-server/) et [`api-gateway`](infrastructure/api-gateway/) | Eureka découvre les services; la Gateway fournit un point d'entrée et route les requêtes. | Eureka sur `http://localhost:8761` et Gateway sur `http://localhost:8080`. |
| **V3 — Configuration** | [`config-server`](infrastructure/config-server/) et [`config-repo`](config-repo/) | Centraliser la configuration des applications Spring Boot. | `http://localhost:8888/service-films/default`. |
| **V4 — Réservation et paiement** | [`service-reservations`](services/service-reservations/) et [`service-paiements`](services/service-paiements/) | Valider une réservation, coordonner les appels interservices, encaisser ou compenser, puis fournir les détails et le QR code. | Créer une réservation via la Gateway; montrer ensuite ses détails ou une compensation. |
| **V5 — Événements et notifications** | [`service-notification`](services/service-notification/), les services réservation/paiement et [Docker Compose](docker-compose.yml) | RabbitMQ transporte les événements; l'outbox et le consommateur permettent de publier et traiter les notifications de façon fiable. | Montrer les files RabbitMQ et une notification après réservation ou remboursement. |
| **V6 — Résilience et idempotence** | [`RemoteCallProtector`](services/service-reservations/src/main/java/com/cineresa/reservations/remote/RemoteCallProtector.java), [`IdempotencyService`](services/service-reservations/src/main/java/com/cineresa/reservations/service/IdempotencyService.java), les gestionnaires d'erreurs et les `application.yml` des services | Retry, Circuit Breaker, timeouts, réponses d'erreur normalisées et protection contre les doublons. | Rejouer une requête avec la même `Idempotency-Key`, puis montrer le conflit avec un corps différent; Actuator expose l'état des circuits et des retries. |
| **V7 — Saga événementielle** | [`event-contracts`](shared/event-contracts/), les dossiers `messaging` et les services métier, plus [Docker Compose](docker-compose.yml) | Kafka transporte les événements qui coordonnent les étapes de la Saga entre services. | Kafka est configuré sur le port `9092`; les consommateurs et producteurs sont dans les services concernés. |

### Ce qui est lancé localement

`docker compose up -d` démarre **MySQL, RabbitMQ et Kafka**. Le fichier
[`docker-compose.yml`](docker-compose.yml) ne démarre pas les applications Spring Boot : lance-les
séparément dans IntelliJ avec leur configuration Spring Boot, ou avec les commandes Maven de la
section [Démarrage](#3-démarrage). Suis l'ordre indiqué : Config Server, Eureka, Gateway, puis les
services métier.

Pour la démonstration, tu peux suivre ce parcours :

1. Présenter l'image d'architecture et expliquer le rôle de chaque composant.
2. Ouvrir les dossiers du jalon concerné dans le tableau ci-dessus.
3. Vérifier la configuration avec le Config Server et l'inscription des services dans Eureka.
4. Envoyer une requête via la Gateway ou exécuter les scénarios de la
   [collection Postman](postman/Cine-Resa.postman_collection.json).
5. Pour V5/V7, montrer RabbitMQ/Kafka; pour V6, montrer le rejeu idempotent et les endpoints Actuator.

## 11. État vérifié

Exécuté sur cette machine, avec JDK 21 et MySQL 8 dans Docker :

| Vérification | Résultat |
|---|---|
| `./mvnw clean package` | 9 modules compilés, BUILD SUCCESS |
| `./mvnw clean test` | 36 tests, 0 échec (H2, sans Docker) |
| Collection Postman (newman) | 39 requêtes / 70 assertions, 0 échec (dossiers 01→08, puis 09 `service-films` arrêté) |
| Pile complète démarrée | config-server, eureka-server, api-gateway, service-films, service-utilisateurs, service-reservations, service-paiements, service-notification, RabbitMQ |
| `GET http://localhost:8888/service-films/default` | `server.port=8081`, `cineresa.demo.source=config-server` |
| `GET http://localhost:8761/eureka/apps` | `SERVICE-FILMS`, `SERVICE-UTILISATEURS`, `SERVICE-RESERVATIONS`, `SERVICE-PAIEMENTS`, `SERVICE-NOTIFICATION`, `API-GATEWAY` |
| `POST /api/films/movies` via Gateway | 201, film créé dans `cineresa_films` |
| `POST /api/films/projections` via Gateway | 201, 120 places |
| `POST /api/films/projections/{id}/seats/reserve` | 200, `placesRestantes` 120 → 118 |
| `POST /api/users` via Gateway | 201, puis `/validate` → 200 |
| `POST /api/reservations` (2 places, 24 €) | 201 `CONFIRMEE`, codeQR généré, paiement `ENCAISSE` |
| `GET /api/reservations/{id}/details` | spectateur + film + séance + paiement agrégés |
| `POST /api/reservations` (séance premium, 2 places à 600 €) | 409 `PAYMENT_FAILED`, réservation `ANNULEE`, stock rendu |
| `PATCH /api/reservations/{id}/cancel` | 200 `REMBOURSEE`, paiement `REMBOURSE`, stock rendu (120) |
| `POST /api/payments/{id}/refund` (2ᵉ fois) | 409 `REFUND_NOT_ALLOWED` |
| V5 — `POST /api/reservations` puis attente du relais | 1 notification `reservation.confirmed` avec le QR code, `outbox_events.published_at` renseigné |
| V5 — `PATCH /api/reservations/{id}/cancel` | notifications `payment.refunded` **et** `reservation.cancelled`, files RabbitMQ vidées, DLQ vide |
| V5 — rejeu d'un événement (test) | une seule ligne par `event_id`, contrainte unique respectée |
| V6 — `POST /api/reservations` rejoué avec la même `Idempotency-Key` | même `id`, une seule ligne en base, aucun second appel distant |
| V6 — même clé avec un corps différent | 409 `IDEMPOTENCY_KEY_REUSED` |
| V6 — `service-films` arrêté | 503 `DEPENDENCY_UNAVAILABLE` (retry puis circuit ouvert), aucune réservation partielle |
| V6 — `service-paiements` arrêté | 503 `DEPENDENCY_UNAVAILABLE`, compensation puis réservation `ANNULEE` |
| V6 — événement d'outbox > 255 octets | payload stocké intégralement (`TEXT`), relais et notification aboutis |
| Tests V5 | outbox confirmée/remboursée, doublon ignoré, DLQ déclarée durable |
| Tests V6 | rejeu succès/erreur, conflit de clé, 3 tentatives Retry, circuit `OPEN`, fallback 503 |
| `GET /api/films/movies/999999` | 404 `MOVIE_NOT_FOUND` |
| `POST seats/reserve` (500 places) | 409 `SEATS_UNAVAILABLE` |

## 12. Dépannage

| Symptôme | Cause probable | Solution |
|---|---|---|
| Service absent d'Eureka | Actuator non exposé, ou Eureka pas encore démarré | Démarrer Eureka d'abord, vérifier `defaultZone` |
| 404 via la Gateway | `StripPrefix` ou prédicat incorrect | Vérifier `spring.cloud.gateway.routes` |
| `Communications link failure` | MySQL non démarré | `docker compose up -d mysql` |
| Config non chargée | Nom de fichier ≠ `spring.application.name` | Renommer `config-repo/<nom>.yml` |
| Port déjà utilisé | Instance précédente | Arrêter le processus ou changer `server.port` |
