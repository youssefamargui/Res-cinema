# CAHIER DES CHARGES

## Ciné-Résa — Plateforme de réservation de places de cinéma

### Architecture microservices Spring Boot / Spring Cloud

| Rubrique | Information |
| --- | --- |
| Module | Architecture JEE avancée — Spring Boot en microservices |
| Filière | 5ᵉ année ingénierie — ISDI, EMSI |
| Sujet retenu | Fiche 2 — Ciné-Résa (gestion de salle de cinéma) |
| Encadrant | M. Khalil Salim |
| Équipe projet | Youssef Amargui, [membre 2], [membre 3] |
| Version du document | 1.0 |
| Date | 13 décembre 2026 |
| Portée de l'évaluation | Contrôle 1 — jalons V0 à V6 (10 points) |
| Suivi | Jalon V7 (Kafka) traité en section 9 comme extension obligatoire de la fiche |

> **Objet du document.** Ce cahier des charges décrit le besoin, l'architecture, les modèles de données, les contrats d'API et — surtout — **le contenu attendu de chaque jalon V0 à V7**, avec les livrables, les critères d'acceptation et les preuves à produire. Il sert de référence unique pour le développement et pour la soutenance.

> **Comment l'utiliser.** La section 10 est le plan de travail opérationnel : chaque jalon y est décrit en quatre blocs (travaux à réaliser, livrables, critères d'acceptation, pièges à éviter). La section 13 reprend mot pour mot la grille d'évaluation et indique où chaque point est traité et prouvé.

---

## Sommaire

1. [Contexte et objectifs](#1-contexte-et-objectifs)
2. [Exigences fonctionnelles](#2-exigences-fonctionnelles)
3. [Architecture cible](#3-architecture-cible)
4. [Modèle de données](#4-modèle-de-données)
5. [Spécification des API REST](#5-spécification-des-api-rest)
6. [Communication synchrone — OpenFeign (V4)](#6-communication-synchrone--openfeign-v4)
7. [Communication asynchrone — RabbitMQ (V5)](#7-communication-asynchrone--rabbitmq-v5)
8. [Résilience, erreurs et idempotence (V6)](#8-résilience-erreurs-et-idempotence-v6)
9. [Architecture événementielle — Kafka (V7)](#9-architecture-événementielle--kafka-v7)
10. [Plan de réalisation par jalon](#10-plan-de-réalisation-par-jalon)
11. [Organisation, planning et gestion de version](#11-organisation-planning-et-gestion-de-version)
12. [Stratégie de tests et collection Postman](#12-stratégie-de-tests-et-collection-postman)
13. [Grille d'auto-évaluation](#13-grille-dauto-évaluation)
14. [Annexes](#14-annexes)

---

# 1. Contexte et objectifs

## 1.1 Le module

Le module *Architecture JEE avancée — Spring Boot en microservices* demande la conception et l'implémentation d'une application répartie selon les principes suivants, imposés mais non figés dans leur mise en œuvre :

- découpage en microservices autonomes, chacun responsable de ses données ;
- communication **synchrone** entre services via **OpenFeign** ;
- communication **asynchrone** via **RabbitMQ** (événements métier, notifications) ;
- infrastructure Spring Cloud : **Eureka** (Service Discovery), **API Gateway** (routage, load balancing), **Config Server** (configuration externalisée) ;
- **résilience** : Circuit Breaker, Retry, Timeout, gestion centralisée des erreurs, idempotence des créations ;
- *(jalon suivant)* orchestration événementielle avec **Apache Kafka**, transactions distribuées et compensations.

L'évaluation porte sur la **solidité de l'architecture distribuée**, la cohérence des échanges interservices et la qualité de la mise en œuvre, plus que sur le respect littéral d'un scénario.

## 1.2 Le projet Ciné-Résa

> Le spectateur réserve des places sur une séance de cinéma, paie, puis reçoit son billet muni d'un QR code. L'annulation d'une séance déclenche l'annulation des réservations concernées et les remboursements.

Ciné-Résa est donc une plateforme de billetterie : catalogue de films, planification des séances, réservation de places, encaissement, génération de billet, notification et compensation. L'application est **API-first** : la validation se fait exclusivement par requêtes HTTP (Postman), aucune interface graphique n'est exigée. L'écran « plan de salle » Angular est un bonus explicitement optionnel.

## 1.3 Unité de traitement

L'unité de traitement est la **Réservation**, avec le cycle de vie suivant :

```
EN_ATTENTE_PAIEMENT  →  CONFIRMEE  →  ANNULEE  →  REMBOURSEE
                       (paiement OK)  (échec / annulation)
```

Formule métier de référence :

> **Une Réservation = 1 spectateur + 1 projection + N places + 1 QR code**

Le statut est porté par **service-reservations**, seul service autorisé à le modifier. Toute autre transition est refusée (HTTP 409).

## 1.4 Objectifs du projet

| # | Objectif | Jalon |
| --- | --- | --- |
| O1 | Documenter l'architecture (schéma global, diagrammes de classes, README exhaustif) | V0 |
| O2 | Implémenter quatre services métier avec une base par service et une architecture en couches | V1 |
| O3 | Enregistrer dynamiquement tous les services dans Eureka et router via la Gateway | V2 |
| O4 | Externaliser toute la configuration dans un Config Server | V3 |
| O5 | Faire communiquer les services en synchrone (OpenFeign) avec validation des références distantes | V4 |
| O6 | Publier et consommer des événements métier avec RabbitMQ | V5 |
| O7 | Rendre le système résilient et les créations idempotentes | V6 |
| O8 | Réimplémenter les transactions distribuées en architecture événementielle (Kafka) | V7 |

## 1.5 Périmètre

| Inclus dans le périmètre | Exclu du périmètre |
| --- | --- |
| CRUD des films, séances et utilisateurs | Interface web / mobile (validation par Postman) |
| Réservation, paiement simulé, remboursement, QR code | Intégration d'un prestataire de paiement réel |
| Notifications de confirmation, annulation, remboursement | Envoi réel de courriels (simulation console/fichier) |
| Annulation d'une séance et compensation des réservations | Choix nominatif des sièges (seul le **nombre** de places est géré) |
| Eureka, Gateway, Config Server, RabbitMQ, résilience | Authentification avancée OAuth2/JWT (facultatif) |
| Collection Postman complète et rejouable | Haute disponibilité multi-nœuds, Kubernetes |

**Hypothèses à valider avec l'encadrant :** paiement simulé (aucun appel externe), contrôle de l'âge minimum informatif, un seul tarif par séance, pas de gestion de séances récurrentes.

## 1.6 Acteurs

| Acteur | Rôle |
| --- | --- |
| Spectateur | Consulte les séances, réserve des places, paie, reçoit son billet et ses notifications |
| Administrateur | Gère le catalogue de films, les séances et les utilisateurs ; annule une séance |
| Système | Valide les références distantes, réserve les places, encaisse, rembourse, génère le QR code, notifie |
| Service de notification | Consomme les événements et envoie les messages au spectateur (acteur interne) |

## 1.7 Glossaire

| Terme | Définition |
| --- | --- |
| Projection | Une séance : film + salle + horaire, avec un tarif et un stock de places |
| Réservation | Demande de N places sur une projection par un spectateur, avec montant et QR code |
| Référence distante | Identifiant d'une entité appartenant à un autre service (jamais une clé étrangère JPA) |
| Saga | Suite de transactions locales coordonnées par événements, avec compensations |
| Compensation | Action inverse qui annule un effet déjà produit (libérer des places, rembourser) |
| Idempotence | Rejouer une requête ou un message ne produit aucun effet supplémentaire |
| Outbox | Table locale où l'événement est écrit dans la même transaction que la donnée, puis publié |
| Circuit Breaker | Coupe-circuit qui arrête les appels vers une dépendance en échec |
| DLQ | Dead Letter Queue : file des messages non traités après échecs répétés |
| QR code | Code unique du billet, généré uniquement à la confirmation |

---

# 2. Exigences fonctionnelles

## 2.1 Besoins par acteur

**Spectateur**

- Consulter les films à l'affiche et les séances disponibles (film, salle, horaire, tarif, places restantes).
- Réserver N places sur une séance et payer le montant calculé par le serveur.
- Recevoir un billet avec QR code après confirmation.
- Être notifié en cas de confirmation, d'annulation de séance ou de remboursement.
- Annuler sa réservation et être remboursé si le paiement a été encaissé.

**Administrateur**

- Gérer les films (création, consultation, modification, suppression).
- Planifier et modifier les séances d'un film.
- Gérer le référentiel des utilisateurs (création, modification, désactivation).
- Annuler une séance ; le système annule alors les réservations et déclenche les remboursements.

## 2.2 Catalogue des exigences

| ID | Acteur | Exigence | Jalon |
| --- | --- | --- | --- |
| EF-01 | Admin | Créer, lire, modifier, supprimer un film (*Movie*) | V1 |
| EF-02 | Admin | Créer, lire, modifier, supprimer une séance (*Projection*) rattachée à un film existant | V1 |
| EF-03 | Admin | Créer, lire, modifier, désactiver un utilisateur (*User*, email unique) | V1 |
| EF-04 | Admin | Définir pour une séance : salle, date/heure, tarif unitaire, places totales | V1 |
| EF-05 | Spectateur | Consulter le catalogue des films et les séances disponibles | V2 |
| EF-06 | Spectateur | Réserver N places sur une séance | V4 |
| EF-07 | Système | Vérifier l'existence, le rôle attendu et l'état actif du spectateur | V4 |
| EF-08 | Système | Réserver **atomiquement** les N places avant tout encaissement | V4 |
| EF-09 | Système | Calculer le montant (`tarif × places`) côté serveur, jamais depuis le client | V4 |
| EF-10 | Système | Encaisser via *service-paiements*, qui vérifie l'existence de la réservation | V4 |
| EF-11 | Système | Confirmer la réservation et générer un QR code unique après paiement réussi | V4 |
| EF-12 | Système | En cas d'échec : libérer les places réservées et rembourser tout encaissement | V4 |
| EF-13 | Spectateur | Consulter une réservation enrichie (utilisateur, film, séance, paiement) | V4 |
| EF-14 | Admin | Annuler une séance (statut `ANNULEE`, plus aucune réservation possible) | V4 |
| EF-15 | Système | Annuler toutes les réservations d'une séance annulée et rembourser les encaissements | V7 |
| EF-16 | Système | Notifier le spectateur : confirmation, annulation de séance, remboursement | V5 |
| EF-17 | Système | Rendre les créations idempotentes (aucune double réservation ni double encaissement) | V6 |
| EF-18 | Système | Rester cohérent et disponible en cas de panne d'un service distant | V6 |
| EF-19 | Système | Refuser une réservation si `placesRestantes < nombrePlaces` | V4 |
| EF-20 | Spectateur | Annuler sa réservation ; remboursement uniquement si le paiement a été encaissé | V4 |

## 2.3 Règles de gestion

| ID | Règle |
| --- | --- |
| RG-01 | `montant = tarifUnitaire × nombrePlaces`, calculé par le serveur ; toute valeur envoyée par le client est ignorée. |
| RG-02 | Une réservation n'est acceptée que si la projection est `PROGRAMMEE` et si `placesRestantes ≥ nombrePlaces`. |
| RG-03 | L'âge minimum du film est une information affichée ; son contrôle n'est pas bloquant. |
| RG-04 | Une réservation ne passe à `CONFIRMEE` qu'après **réservation des places ET paiement réussi**. |
| RG-05 | Un paiement n'est remboursable que s'il a été effectivement encaissé (`ENCAISSE`). |
| RG-06 | Un succès de paiement reçu tardivement, après annulation, doit être remboursé et non réactiver la réservation. |
| RG-07 | Le QR code est unique par réservation et n'est généré qu'à la confirmation. |
| RG-08 | Les places ne sont libérées qu'une seule fois (idempotence de la libération). |
| RG-09 | `0 ≤ placesRestantes ≤ placesTotales` ; la décrémentation se fait de façon atomique. |
| RG-10 | Un film référencé par au moins une projection ne peut pas être supprimé (409). |
| RG-11 | Une séance annulée ne peut plus être reprogrammée : on crée une nouvelle séance. |
| RG-12 | L'email d'un utilisateur est unique ; la désactivation (`actif = false`) est préférée à la suppression. |
| RG-13 | Une réservation `REMBOURSEE` est un état terminal : aucune transition ultérieure n'est acceptée. |
| RG-14 | Aucun service n'accède directement à la base d'un autre service. |

## 2.4 Scénarios de référence

Ces scénarios constituent le jeu de recette minimal, repris dans la collection Postman (section 12).

| ID | Scénario | Résultat attendu | Jalon |
| --- | --- | --- | --- |
| S1 | Réservation nominale : utilisateur actif, 2 places disponibles, paiement accepté | 201, réservation `CONFIRMEE`, QR code généré, places décrémentées de 2, notification de confirmation | V4/V5 |
| S2 | Places insuffisantes (demande 5, reste 2) | 409 `SEATS_UNAVAILABLE`, aucune réservation créée, aucun encaissement | V4 |
| S3 | Utilisateur inconnu ou inactif | 404 / 403, aucune place réservée | V4 |
| S4 | Paiement refusé | Réservation `ANNULEE`, places libérées, aucune somme encaissée | V4 |
| S5 | *service-films* indisponible pendant la réservation | 503, aucune réservation partielle en base | V4/V6 |
| S6 | Annulation de la séance | Toutes les réservations passent `ANNULEE` puis `REMBOURSEE`, places restituées, notifications | V7 |
| S7 | Succès de paiement reçu après annulation | Remboursement automatique, réservation non réactivée | V7 |
| S8 | Double envoi de la même création (`Idempotency-Key` identique) | Une seule ressource créée, même réponse renvoyée | V6 |

---

# 3. Architecture cible

## 3.1 Vue d'ensemble

Le client n'appelle **jamais** un service métier directement : il s'adresse à l'API Gateway, qui route vers l'instance découverte dans Eureka. Chaque service métier possède **sa propre base de données**. Les échanges interservices sont synchrones (OpenFeign) pour les validations et les opérations de la section 6, et asynchrones (RabbitMQ puis Kafka) pour les notifications et les sagas.

| Composant | Type | Port | Responsabilité | Jalon |
| --- | --- | --- | --- | --- |
| config-server | Infrastructure | 8888 | Sert les configurations externalisées (dépôt `config-repo`) | V3 |
| eureka-server | Infrastructure | 8761 | Annuaire des instances (Service Discovery) | V2 |
| api-gateway | Infrastructure | 8080 | Point d'entrée unique, routage, load balancing, Rate Limiting | V2 / V6 |
| service-films | Métier | 8081 | Catalogue des films, séances, stock de places | V1 |
| service-utilisateurs | Métier | 8084 | Référentiel des spectateurs | V1 |
| service-reservations | Métier (principal) | 8082 | Cycle de vie des réservations, QR code, orchestration | V4 |
| service-paiements | Métier | 8083 | Encaissements et remboursements | V4 |
| service-notification | Support | 8085 | Consommation des événements, envoi des notifications | V5 |
| RabbitMQ | Broker | 5672 / 15672 | Transport des événements métier (V5) | V5 |
| Kafka | Broker | 9092 | Transactions événementielles et saga (V7) | V7 |
| MySQL (ou PostgreSQL) | Données | 3306 / 5432 | Une base par service | V1 |

```mermaid
flowchart LR
  C[Client / Postman] --> G[api-gateway :8080]
  G --> F[service-films :8081]
  G --> U[service-utilisateurs :8084]
  G --> R[service-reservations :8082]
  G --> P[service-paiements :8083]
  F --- DBF[(cineresa_films)]
  U --- DBU[(cineresa_utilisateurs)]
  R --- DBR[(cineresa_reservations)]
  P --- DBP[(cineresa_paiements)]
  N[service-notification :8085] --- DBN[(cineresa_notification)]
  F & U & R & P -. Eureka .-> E[eureka-server :8761]
  G -. Eureka .-> E
  F & U & R & P & N -. Config .-> CS[config-server :8888]
  R -->|OpenFeign| F
  R -->|OpenFeign| U
  R -->|OpenFeign| P
  P -->|OpenFeign| R
  R & P & F -->|RabbitMQ| MQ[(cineresa.events)]
  MQ --> N
```

## 3.2 Principes d'architecture

1. **Un service, une responsabilité, une base.** Aucun accès croisé aux bases ; aucune clé étrangère inter-services.
2. **Références distantes par identifiant.** `filmId`, `userId`, `projectionId`, `reservationId` sont des valeurs validées par appel Feign, jamais des associations JPA.
3. **DTO systématiques.** Aucune entité n'est exposée en sortie ; les entrées sont validées (`@Valid`) et mappées.
4. **Orchestration par le service principal.** *service-reservations* pilote la réservation ; les autres services exécutent leur part et savent la défaire (compensation).
5. **Publication après commit.** Un événement n'est publié qu'une fois la transaction locale validée.
6. **Configuration externalisée.** Aucune valeur propre à un environnement (URL, identifiants, seuils) n'est codée en dur dans les services.
7. **Erreurs normalisées.** Un format d'erreur unique, produit par un `@ControllerAdvice` dans chaque service.
8. **Traçabilité.** Chaque requête reçoit un `traceId` propagé entre services et dans les événements (`correlationId`).

## 3.3 Cartographie des services

| Service | Entités | Ne fait pas | Dépendances |
| --- | --- | --- | --- |
| service-films | Movie, Projection | Ne connaît ni les réservations ni les paiements | Aucune (autonome) |
| service-utilisateurs | User | Ne gère pas d'authentification avancée | Aucune (autonome) |
| service-reservations | Reservation | Ne stocke ni films ni paiements ; ne décrémente pas les places localement | Feign : films, utilisateurs, paiements |
| service-paiements | Payment | Ne modifie pas le statut d'une réservation | Feign : reservations |
| service-notification | Notification (journal) | N'expose aucune API métier | RabbitMQ puis Kafka |

## 3.4 Flux de communication

| Flux | Transport | Jalon | Usage |
| --- | --- | --- | --- |
| Client → Gateway | HTTP | V2 | Point d'entrée unique |
| Gateway → services | HTTP + Eureka (`lb://`) | V2 | Routage et répartition de charge |
| reservations → utilisateurs, films | OpenFeign | V4 | Validation des références, tarif, réservation des places |
| reservations → paiements | OpenFeign | V4 | Encaissement |
| paiements → reservations | OpenFeign | V4 | Vérification de l'existence de la réservation |
| services métier → RabbitMQ | AMQP | V5 | Événements de confirmation, annulation, remboursement |
| RabbitMQ → notification | AMQP | V5 | Envoi des messages au spectateur |
| services métier → Kafka | Kafka | V7 | Saga de réservation, compensations, projections |

## 3.5 Stack technique

| Élément | Choix proposé | Remarque |
| --- | --- | --- |
| Langage / JDK | Java 21 (LTS) | Compatible Spring Boot 3.x |
| Framework | Spring Boot 3.3.x | Web, Data JPA, Validation, Actuator |
| Cloud | Spring Cloud 2023.0.x | Netflix Eureka, Gateway, Config, OpenFeign |
| Résilience | Resilience4j (Spring Cloud Circuit Breaker) | Circuit Breaker, Retry, TimeLimiter |
| Bases | MySQL 8 (ou PostgreSQL 16) | Une base par service, `ddl-auto=update` ou Flyway |
| Messagerie | RabbitMQ 3.13 (management) puis Apache Kafka 3.7 | V5 puis V7 |
| Build | Maven multi-modules | Un module par service |
| Conteneurs | Docker Compose | Bases, brokers, services |
| Documentation API | springdoc-openapi (optionnel) | Swagger UI par service |
| Tests | JUnit 5, Mockito, Testcontainers (optionnel) | Tests de service et d'intégration |

## 3.6 Arborescence du dépôt

```
cine-resa/
├─ README.md
├─ docker-compose.yml
├─ docs/
│  ├─ architecture-globale.png
│  ├─ classes-films.png
│  ├─ classes-utilisateurs.png
│  ├─ classes-reservations.png
│  ├─ classes-paiements.png
│  └─ sequence-v4.png
├─ config-repo/
│  ├─ application.yml
│  ├─ service-films.yml
│  ├─ service-utilisateurs.yml
│  ├─ service-reservations.yml
│  ├─ service-paiements.yml
│  └─ service-notification.yml
├─ postman/
│  ├─ Cine-Resa.postman_collection.json
│  └─ Cine-Resa.local.postman_environment.json
├─ infrastructure/
│  ├─ eureka-server/
│  ├─ api-gateway/
│  └─ config-server/
└─ services/
   ├─ service-films/
   ├─ service-utilisateurs/
   ├─ service-reservations/
   ├─ service-paiements/
   └─ service-notification/
```

---

# 4. Modèle de données

## 4.1 Principes

Chaque service possède ses entités et **sa** base. Trois liens traversent les services (`Reservation.userId`, `Reservation.projectionId`, `Payment.reservationId`) : ce sont de simples identifiants contrôlés par appel OpenFeign. Seul `Projection.filmId` est une vraie relation, car `Movie` et `Projection` vivent dans la même base (*service-films*). Ce modèle est la base des diagrammes de classes exigés en V0.

| Base | Service | Tables |
| --- | --- | --- |
| `cineresa_films` | service-films | `movies`, `projections` |
| `cineresa_utilisateurs` | service-utilisateurs | `users` |
| `cineresa_reservations` | service-reservations | `reservations`, `idempotency_records` |
| `cineresa_paiements` | service-paiements | `payments` |
| `cineresa_notification` | service-notification | `notifications` |

## 4.2 service-films

**Movie** — catalogue des films à l'affiche.

| Attribut | Type | Contraintes |
| --- | --- | --- |
| id | Long | Clé primaire générée |
| titre | String | Obligatoire, 1 à 150 caractères |
| dureeMinutes | int | > 0 |
| genre | String | Obligatoire |
| ageMinimum | int | ≥ 0, informatif |
| synopsis | String | Optionnel, ≤ 500 caractères |

**Projection** — une séance (film + salle + horaire).

| Attribut | Type | Contraintes |
| --- | --- | --- |
| id | Long | Clé primaire générée |
| filmId | Long | Référence **locale** vers Movie, obligatoire |
| nomSalle | String | Obligatoire |
| dateHeure | LocalDateTime | Obligatoire, dans le futur à la création |
| tarifUnitaire | BigDecimal | ≥ 0, précision 10.2 |
| placesTotales | int | > 0 |
| placesRestantes | int | `0 ≤ valeur ≤ placesTotales` |
| statut | enum | `PROGRAMMEE`, `ANNULEE` |

## 4.3 service-utilisateurs

**User** — référentiel des spectateurs.

| Attribut | Type | Contraintes |
| --- | --- | --- |
| id | Long | Clé primaire générée |
| nom | String | Obligatoire, 1 à 100 caractères |
| email | String | Obligatoire, format valide, **unique** |
| role | enum | `SPECTATEUR`, `ADMIN` |
| actif | boolean | `true` par défaut |

## 4.4 service-reservations

**Reservation** — réservation de places + QR code.

| Attribut | Type | Contraintes |
| --- | --- | --- |
| id | Long | Clé primaire générée |
| userId | Long | Référence **distante**, utilisateur actif |
| projectionId | Long | Référence **distante**, séance `PROGRAMMEE` |
| nombrePlaces | int | ≥ 1 |
| codeQR | String | Nul jusqu'à `CONFIRMEE`, puis unique |
| montant | BigDecimal | `tarifUnitaire × nombrePlaces`, calculé côté serveur |
| statut | enum | `EN_ATTENTE_PAIEMENT`, `CONFIRMEE`, `ANNULEE`, `REMBOURSEE` |
| dateCreation | LocalDateTime | Renseignée à la création |
| reference | String | Identifiant fonctionnel (`CR-2026-000042`), unique |

**IdempotencyRecord** (V6) — mémorisation des clés d'idempotence.

| Attribut | Type | Contraintes |
| --- | --- | --- |
| id | Long | Clé primaire |
| idempotencyKey | String | **Unique**, en-tête `Idempotency-Key` |
| requestHash | String | Empreinte du corps de la requête |
| responseStatus | int | Statut renvoyé lors du premier appel |
| responseBody | Text | Corps de la réponse rejouée |
| createdAt | LocalDateTime | Date du premier appel |

## 4.5 service-paiements

**Payment** — encaissement / remboursement.

| Attribut | Type | Contraintes |
| --- | --- | --- |
| id | Long | Clé primaire générée |
| reservationId | Long | Référence **distante**, une réservation à la fois |
| montant | BigDecimal | > 0 |
| moyen | enum | `CARTE`, `ESPECES`, `EN_LIGNE` (paiement simulé) |
| statut | enum | `EN_ATTENTE`, `ENCAISSE`, `ECHOUE`, `REMBOURSE` |
| datePaiement | LocalDateTime | Renseignée à l'encaissement |
| referenceExterne | String | Identifiant de transaction simulé, unique |

## 4.6 service-notification

**Notification** — journal des messages émis.

| Attribut | Type | Contraintes |
| --- | --- | --- |
| id | Long | Clé primaire |
| eventId | String | Identifiant de l'événement consommé, **unique** (déduplication) |
| type | String | `RESERVATION_CONFIRMED`, `RESERVATION_CANCELLED`, `PAYMENT_REFUNDED` |
| destinataire | String | Email du spectateur |
| sujet | String | Objet du message |
| contenu | Text | Corps du message (billet, montant, QR code) |
| statut | String | `ENVOYEE`, `ECHEC` |
| dateEnvoi | LocalDateTime | Horodatage |

## 4.7 Références distantes

| Référence | Service source | Service cible | Validation | Moment |
| --- | --- | --- | --- | --- |
| Reservation.userId | reservations | utilisateurs | Existe, rôle attendu, `actif = true` | Création et mise à jour |
| Reservation.projectionId | reservations | films | Existe, `PROGRAMMEE`, places suffisantes | Création |
| Payment.reservationId | paiements | reservations | Existe, statut `EN_ATTENTE_PAIEMENT` | Création |
| Projection.filmId | films | films | Association JPA locale | Création |

**Règle V4 :** vérifier les références distantes à la création **et** lors de leur modification ; une référence introuvable ou non validable produit une erreur explicite **sans enregistrer** la modification.

---

# 5. Spécification des API REST

## 5.1 Conventions

| Élément | Convention |
| --- | --- |
| Point d'entrée | La Gateway expose `/api/**` ; aucun port métier n'est appelé en direct par le client |
| Préfixes | `/api/films/**`, `/api/users/**`, `/api/reservations/**`, `/api/payments/**` |
| Ressources | Noms au pluriel, chemins en minuscules, verbes HTTP respectés |
| Format | JSON, `Content-Type: application/json` |
| Identifiants | `Long`, générés par la base |
| Erreurs | Objet normalisé (section 5.7) |
| Pagination | `?page=0&size=20&sort=dateHeure,asc` sur les listes |
| Idempotence | En-tête `Idempotency-Key` sur les créations sensibles (V6) |
| Traçabilité | En-tête `X-Correlation-Id` accepté et propagé |

## 5.2 service-films — `/api/films`

| Méthode | Chemin | Description | Codes |
| --- | --- | --- | --- |
| POST | `/movies` | Créer un film | 201, 400 |
| GET | `/movies` | Lister / filtrer (`?genre=`, `?titre=`) | 200 |
| GET | `/movies/{id}` | Lire un film | 200, 404 |
| PUT | `/movies/{id}` | Modifier un film | 200, 400, 404 |
| DELETE | `/movies/{id}` | Supprimer un film | 204, 404, 409 |
| POST | `/projections` | Créer une séance (film obligatoire, date future) | 201, 400, 404 |
| GET | `/projections` | Lister (`?filmId=`, `?date=`, `?statut=`) | 200 |
| GET | `/projections/{id}` | Lire une séance | 200, 404 |
| PUT | `/projections/{id}` | Modifier une séance programmée | 200, 400, 404, 409 |
| DELETE | `/projections/{id}` | Supprimer une séance sans réservation | 204, 404, 409 |
| POST | `/projections/{id}/seats/reserve` | **Interne** — réserver atomiquement N places | 200, 404, 409 |
| POST | `/projections/{id}/seats/release` | **Interne** — libérer N places (idempotent) | 200, 404 |
| PATCH | `/projections/{id}/cancel` | Annuler la séance (V7 : publie `screening-cancelled`) | 200, 404, 409 |
| GET | `/projections/{id}/availability` | Places restantes et statut | 200, 404 |

## 5.3 service-utilisateurs — `/api/users`

| Méthode | Chemin | Description | Codes |
| --- | --- | --- | --- |
| POST | `/users` | Créer un utilisateur (email unique) | 201, 400, 409 |
| GET | `/users` | Lister (`?actif=`, `?role=`) | 200 |
| GET | `/users/{id}` | Lire un utilisateur | 200, 404 |
| PUT | `/users/{id}` | Modifier un utilisateur | 200, 400, 404 |
| PATCH | `/users/{id}/deactivate` | Désactiver (`actif = false`) | 200, 404 |
| DELETE | `/users/{id}` | Supprimer un utilisateur sans réservation | 204, 404, 409 |
| GET | `/users/{id}/validate` | **Interne** — existence, rôle, état actif | 200, 404 |

## 5.4 service-reservations — `/api/reservations`

| Méthode | Chemin | Description | Codes |
| --- | --- | --- | --- |
| POST | `/reservations` | Créer une réservation (orchestration V4) ; `Idempotency-Key` en V6 | 201, 400, 404, 409, 503 |
| GET | `/reservations/{id}` | Lire une réservation | 200, 404 |
| GET | `/reservations` | Lister (`?userId=`, `?projectionId=`, `?statut=`) | 200 |
| GET | `/reservations/{id}/details` | **DTO enrichi** : réservation + utilisateur + film + séance + paiement | 200, 404 |
| POST | `/reservations/{id}/confirm` | **Interne** — confirmer + générer le QR code | 200, 409 |
| POST | `/reservations/{id}/cancel` | Annuler (libère les places, rembourse si encaissé) | 200, 404, 409 |
| PATCH | `/reservations/{id}/status` | **Interne** — transition contrôlée | 200, 409 |
| GET | `/reservations/{id}/exists` | **Interne** — vérification pour *service-paiements* | 200, 404 |

## 5.5 service-paiements — `/api/payments`

| Méthode | Chemin | Description | Codes |
| --- | --- | --- | --- |
| POST | `/payments` | Encaisser ; vérifie la réservation par Feign | 201, 400, 404, 409, 503 |
| GET | `/payments/{id}` | Lire un paiement | 200, 404 |
| GET | `/payments?reservationId={id}` | Paiement(s) d'une réservation | 200 |
| POST | `/payments/{id}/refund` | Rembourser un paiement `ENCAISSE` uniquement | 200, 409 |
| GET | `/payments/{id}/receipt` | Reçu simulé (optionnel) | 200, 404 |

## 5.6 service-notification — `/api/notifications`

| Méthode | Chemin | Description | Codes |
| --- | --- | --- | --- |
| GET | `/notifications` | Journal des notifications (preuve de démonstration) | 200 |
| GET | `/notifications?destinataire=` | Notifications d'un spectateur | 200 |
| GET | `/actuator/health` | Santé / enregistrement Eureka | 200 |

Aucune API métier : le service **consomme** les événements et envoie les messages.

## 5.7 Format d'erreur unifié

Produit par un `@ControllerAdvice` dans **chaque** service (exigence V6, mis en place dès V1 sous forme simple).

```json
{
  "timestamp": "2026-12-13T20:15:00Z",
  "status": 409,
  "error": "CONFLICT",
  "code": "SEATS_UNAVAILABLE",
  "message": "Places insuffisantes pour la projection 12 : demandé 5, disponible 2",
  "path": "/api/reservations",
  "traceId": "b1f2c3d4"
}
```

| Code métier | HTTP | Situation |
| --- | --- | --- |
| `VALIDATION_ERROR` | 400 | DTO invalide (champ manquant, format, borne) |
| `MOVIE_NOT_FOUND` | 404 | Film inexistant |
| `PROJECTION_NOT_FOUND` | 404 | Séance inexistante |
| `USER_NOT_FOUND` | 404 | Utilisateur inexistant |
| `USER_INACTIVE` | 403 | Utilisateur désactivé |
| `SEATS_UNAVAILABLE` | 409 | Places insuffisantes |
| `SCREENING_CANCELLED` | 409 | Séance annulée |
| `INVALID_STATUS_TRANSITION` | 409 | Transition de statut interdite |
| `PAYMENT_ALREADY_REFUNDED` | 409 | Double remboursement |
| `RESOURCE_IN_USE` | 409 | Suppression impossible (dépendances) |
| `REMOTE_SERVICE_UNAVAILABLE` | 503 | Dépendance indisponible ou circuit ouvert |

## 5.8 Validation et mapping DTO

| DTO | Champs | Contrôles |
| --- | --- | --- |
| `MovieRequest` | titre, dureeMinutes, genre, ageMinimum, synopsis | `@NotBlank`, `@Min(1)`, `@Min(0)` |
| `ProjectionRequest` | filmId, nomSalle, dateHeure, tarifUnitaire, placesTotales | `@NotNull`, `@Future`, `@DecimalMin("0")`, `@Min(1)` |
| `UserRequest` | nom, email, role, actif | `@NotBlank`, `@Email`, `@NotNull` |
| `ReservationRequest` | userId, projectionId, nombrePlaces | `@NotNull`, `@Min(1)` |
| `PaymentRequest` | reservationId, montant, moyen | `@NotNull`, `@DecimalMin("0.01")` |
| `ReservationDetailsResponse` | reservation, utilisateur, film, projection, paiement | DTO composé, lecture seule |

Règles de mise en œuvre :

- un DTO **Request** par opération d'écriture, un DTO **Response** par représentation ;
- mapper explicite (classe `Mapper` ou MapStruct) : `toEntity`, `toResponse` ;
- jamais d'entité en entrée ni en sortie de contrôleur ;
- les champs calculés (`montant`, `codeQR`, `placesRestantes`, `statut`) sont **ignorés** s'ils sont fournis par le client.

---

# 6. Communication synchrone — OpenFeign (V4)

## 6.1 Clients Feign

| Client | Service cible | Méthodes utilisées | Appelé par |
| --- | --- | --- | --- |
| `UserClient` | service-utilisateurs | `getUser(id)`, `validate(id)` | reservations |
| `ProjectionClient` | service-films | `getProjection(id)`, `reserveSeats(id, n)`, `releaseSeats(id, n)` | reservations |
| `ReservationClient` | service-reservations | `getReservation(id)`, `exists(id)` | paiements |
| `PaymentClient` | service-paiements | `pay(request)`, `refund(id)` | reservations |

Règles :

- interface `@FeignClient(name = "service-films")` (résolution via Eureka, pas d'URL en dur) ;
- **DTO dédiés** côté client (`UserDto`, `ProjectionDto`, `PaymentDto`), jamais les entités du service distant ;
- `@Valid` sur les corps, erreurs distantes traduites en exceptions métier locales ;
- timeouts, retry et circuit breaker configurés en V6 (section 8).

## 6.2 Référencement des routes

```yaml
spring:
  cloud:
    openfeign:
      client:
        config:
          default:
            connect-timeout: 2000
            read-timeout: 3000
            logger-level: basic
```

## 6.3 Séquence nominale de réservation

1. `POST /api/reservations` avec `userId`, `projectionId`, `nombrePlaces`.
2. **reservations → utilisateurs** (Feign) : l'utilisateur existe, rôle `SPECTATEUR`, `actif = true`.
3. **reservations → films** (Feign) : lire la projection (tarif, statut) puis **réserver atomiquement** les N places.
4. **reservations** : enregistrer la réservation en `EN_ATTENTE_PAIEMENT` avec `montant` calculé.
5. **reservations → paiements** (Feign) : encaisser ; *paiements* vérifie la réservation par Feign.
6. **reservations** : si paiement `ENCAISSE`, générer le QR code et passer à `CONFIRMEE` ; publier l'événement (V5).
7. Réponse `201` avec la réservation confirmée.

> L'ordre est imposé par la fiche : **vérifier l'utilisateur → réserver les places → encaisser → confirmer**. La réservation doit exister **avant** l'appel au paiement, puisque *service-paiements* la vérifie.

## 6.4 Cas d'échec et compensation

| Situation | Détection | Action | Résultat |
| --- | --- | --- | --- |
| Utilisateur inconnu ou inactif | 404 / 403 Feign | Rien à défaire | 404 / 403, aucune réservation |
| Places insuffisantes | 409 `SEATS_UNAVAILABLE` | Aucun encaissement | 409, places inchangées |
| Séance annulée | 409 `SCREENING_CANCELLED` | Aucune place réservée | 409 |
| Paiement refusé | statut `ECHOUE` | **Libérer les places** | Réservation `ANNULEE`, 402/409 |
| Service distant indisponible | exception Feign / circuit ouvert | Libérer les places déjà réservées | 503 |
| Échec après encaissement | exception locale | **Rembourser puis libérer** | `ANNULEE` puis `REMBOURSEE` |
| Succès de paiement tardif | paiement reçu après annulation | Rembourser, ne pas réactiver | `REMBOURSEE` |

Chaque compensation est **idempotente** : la libération des places porte une référence de réservation et n'est appliquée qu'une fois (RG-08).

## 6.5 Consultation enrichie

`GET /api/reservations/{id}/details` renvoie un DTO composé, agrégé par appels Feign :

```json
{
  "id": 42,
  "reference": "CR-2026-000042",
  "statut": "CONFIRMEE",
  "nombrePlaces": 2,
  "montant": 24.00,
  "codeQR": "CR-42-8F3A",
  "utilisateur": { "id": 7, "nom": "Amal Benali", "email": "amal@example.com" },
  "projection": {
    "id": 12, "nomSalle": "Salle 3", "dateHeure": "2026-12-20T20:30:00",
    "film": { "id": 3, "titre": "Exemple", "dureeMinutes": 120 }
  },
  "paiement": { "id": 15, "statut": "ENCAISSE", "moyen": "CARTE" }
}
```

En cas d'indisponibilité d'un service distant, la réponse conserve les données locales et positionne la partie manquante à `null` avec un indicateur `"degraded": true` (dégradation contrôlée, V6).

---

# 7. Communication asynchrone — RabbitMQ (V5)

## 7.1 Principes

- Les services métier **publient** un événement **après validation** de l'opération métier (jamais avant le commit).
- Seul **service-notification** envoie les messages au spectateur (email simulé : log, fichier ou boîte MailHog).
- Le message contient les coordonnées utiles ou une référence **résoluble** (identifiant de réservation, email du destinataire).
- Consommation idempotente : `eventId` unique, doublon ignoré.

## 7.2 Topologie du broker

| Élément | Nom proposé | Rôle |
| --- | --- | --- |
| Exchange | `cineresa.events` (topic, durable) | Point d'entrée des événements métier |
| Routing key | `reservation.confirmed` | Billet confirmé |
| Routing key | `reservation.cancelled` | Annulation (réservation ou séance) |
| Routing key | `payment.refunded` | Remboursement effectué |
| Queue | `notification.reservation-confirmed` | Consommée par service-notification |
| Queue | `notification.reservation-cancelled` | Consommée par service-notification |
| Queue | `notification.payment-refunded` | Consommée par service-notification |
| DLQ | `cineresa.events.dlq` | Messages en échec après N tentatives |
| Dead-letter exchange | `cineresa.events.dlx` | Redirection vers la DLQ |

## 7.3 Événements et charges utiles

**`reservation.confirmed`** — publié par *service-reservations* après paiement réussi.

```json
{
  "eventId": "3f2a9c11-8b7e-4d02-9a51-1f0c7d2b6e44",
  "eventType": "reservation.confirmed",
  "occurredAt": "2026-12-13T20:15:00Z",
  "correlationId": "b1f2c3d4",
  "reservationId": 42,
  "userId": 7,
  "email": "amal@example.com",
  "nomSpectateur": "Amal Benali",
  "filmTitre": "Exemple",
  "nomSalle": "Salle 3",
  "dateHeure": "2026-12-20T20:30:00",
  "nombrePlaces": 2,
  "montant": 24.00,
  "codeQR": "CR-42-8F3A"
}
```

**`reservation.cancelled`** — annulation d'une réservation ou d'une séance.

```json
{
  "eventId": "9c4d1e77-2a35-4b8f-8e0c-77a1b9d5f310",
  "eventType": "reservation.cancelled",
  "occurredAt": "2026-12-14T09:00:00Z",
  "correlationId": "c9a1e2f0",
  "reservationId": 42,
  "userId": 7,
  "email": "amal@example.com",
  "motif": "SCREENING_CANCELLED",
  "montantRembourse": 24.00
}
```

**`payment.refunded`** — remboursement effectué par *service-paiements*.

```json
{
  "eventId": "e81b6a0c-55d2-4f19-a7c3-0d2e9b4a1c88",
  "eventType": "payment.refunded",
  "occurredAt": "2026-12-14T09:05:00Z",
  "correlationId": "c9a1e2f0",
  "paymentId": 15,
  "reservationId": 42,
  "email": "amal@example.com",
  "montant": 24.00
}
```

## 7.4 Implémentation

| Composant | Classe | Rôle |
| --- | --- | --- |
| Configuration | `RabbitConfig` | Déclaration exchange, queues, bindings, DLQ, `Jackson2JsonMessageConverter` |
| Publisher | `ReservationEventPublisher` | `convertAndSend` après commit de la transaction locale |
| Publisher | `PaymentEventPublisher` | Publication du remboursement |
| Consumer | `NotificationListener` | `@RabbitListener(queues = ...)`, déduplication par `eventId` |
| Émetteur | `NotificationSender` | Envoi simulé (log structuré + enregistrement en base) |

Configuration type :

```yaml
spring:
  rabbitmq:
    host: localhost
    port: 5672
    username: guest
    password: guest
    listener:
      simple:
        acknowledge-mode: auto
        default-requeue-rejected: false
        retry:
          enabled: true
          max-attempts: 3
```

## 7.5 Démonstration du cycle complet exigée

La soutenance doit montrer, dans l'ordre et avec captures :

1. Création d'une réservation via Postman → réponse `201`.
2. Passage à `CONFIRMEE` dans *service-reservations*.
3. Message visible dans l'exchange `cineresa.events` (console RabbitMQ → Queues → Get messages).
4. Consommation par *service-notification* (log « notification envoyée »).
5. Trace en base `cineresa_notification` : `eventId`, destinataire, contenu.
6. Annulation → message `reservation.cancelled` → nouvelle notification.
7. Message volontairement en échec → présence dans la DLQ.

## 7.6 Service de notification

- Ne publie rien, ne possède aucune logique métier.
- Enregistre chaque message traité pour prouver la consommation et assurer la déduplication.
- Simulation d'envoi : log clair `[NOTIFICATION] → amal@example.com | Billet CR-42-8F3A`, ou MailHog en option.

---

# 8. Résilience, erreurs et idempotence (V6)

## 8.1 Périmètre exigé

| Exigence | Mise en œuvre | Preuve attendue |
| --- | --- | --- |
| Circuit Breaker | Resilience4j sur **au moins 2 appels Feign** | Capture de l'état `OPEN` puis `HALF_OPEN` |
| Retry | Nombre de tentatives et backoff configurables | Log des tentatives |
| Timeout | `connect-timeout` et `read-timeout` par client | Arrêt propre de l'appel |
| Fallback | Méthode de repli pour chaque client protégé | Réponse dégradée explicite |
| Gestion centralisée des erreurs | `@RestControllerAdvice` par service | Réponses normalisées (section 5.7) |
| Idempotence des créations | `Idempotency-Key` + contrainte unique | Double POST → une seule ressource |

## 8.2 Configuration Resilience4j

```yaml
resilience4j:
  circuitbreaker:
    instances:
      films:
        sliding-window-size: 10
        failure-rate-threshold: 50
        wait-duration-in-open-state: 10s
        permitted-number-of-calls-in-half-open-state: 3
      utilisateurs:
        sliding-window-size: 10
        failure-rate-threshold: 50
        wait-duration-in-open-state: 10s
      paiements:
        sliding-window-size: 10
        failure-rate-threshold: 60
        wait-duration-in-open-state: 15s
  retry:
    instances:
      films:
        max-attempts: 3
        wait-duration: 500ms
        enable-exponential-backoff: true
        exponential-backoff-multiplier: 2
  timelimiter:
    instances:
      films:
        timeout-duration: 3s
```

## 8.3 Clients protégés

| Client | Circuit Breaker | Retry | Timeout | Fallback |
| --- | --- | --- | --- | --- |
| `ProjectionClient` | `films` | 3 tentatives | 3 s | Exception `REMOTE_SERVICE_UNAVAILABLE`, aucune place réservée |
| `UserClient` | `utilisateurs` | 2 tentatives | 2 s | Refus explicite, aucune réservation |
| `PaymentClient` | `paiements` | 2 tentatives | 5 s | Réservation `ANNULEE`, places libérées |
| `ReservationClient` | `reservations` | 2 tentatives | 3 s | Paiement refusé proprement |

> Les opérations **non idempotentes** (création de paiement, réservation de places) n'utilisent pas de retry aveugle : le retry est limité aux lectures et aux opérations protégées par une clé d'idempotence.

## 8.4 Gestion centralisée des erreurs

- `GlobalExceptionHandler` (`@RestControllerAdvice`) dans chaque service ;
- exceptions métier dédiées : `ResourceNotFoundException`, `BusinessRuleException`, `RemoteServiceException` ;
- traduction des erreurs Feign (`FeignException`) en codes métier locaux, sans fuite de la pile technique ;
- journalisation avec `traceId` et `correlationId` ;
- aucun `try/catch` silencieux dans les contrôleurs.

## 8.5 Idempotence des créations

| Élément | Règle |
| --- | --- |
| En-tête | `Idempotency-Key: <uuid>` obligatoire sur `POST /reservations` et `POST /payments` |
| Stockage | Table `idempotency_records` (clé unique, empreinte de la requête, réponse mémorisée) |
| Rejeu | Même clé + même corps → même réponse, aucune nouvelle ressource |
| Conflit | Même clé + corps différent → `409 IDEMPOTENCY_KEY_REUSED` |
| Doublons naturels | Contraintes uniques : `users.email`, `reservations.reference`, `payments.referenceExterne`, `notifications.eventId` |
| Consommateurs | Déduplication par `eventId` avant tout traitement |
| Libération des places | Porte la référence de réservation, appliquée une seule fois (RG-08) |

## 8.6 Rate Limiting de la Gateway

Préparé en V2, activé en V6/V7 : `RequestRateLimiter` adossé à Redis, limitation par IP ou par utilisateur, réponse `429 Too Many Requests`.

---

# 9. Architecture événementielle — Kafka (V7)

> Jalon de la fiche projet, évalué lors de la seconde phase. Il est décrit ici pour être anticipé : la branche V7 doit être créée **à partir de V3**, et le service de notification de V5 y est repris avec Kafka.

## 9.1 Principe

Les traitements métier répartis entre plusieurs services sont réimplémentés en chorégraphie événementielle. Les services propriétaires gardent la décision sur leurs propres données ; les références distantes et les consultations enrichies utilisent des **projections locales** alimentées par les événements des référentiels (initialisation et reconstruction prévues).

## 9.2 Topics et événements

| Événement | Producteur | Consommateur | Effet attendu |
| --- | --- | --- | --- |
| `reservation-requested` | reservations | films | Réserver atomiquement les places de la séance |
| `seats-reserved` | films | reservations | Poursuivre par une demande de paiement |
| `seats-rejected` | films | reservations | Annuler sans encaissement |
| `payment-requested` | reservations | paiements | Encaisser **une seule fois** le montant |
| `payment-succeeded` | paiements | reservations | Confirmer et générer le QR code |
| `payment-failed` | paiements | reservations | Annuler et émettre `reservation-cancelled` |
| `reservation-confirmed` | reservations | notification | Envoyer le billet (places déjà réservées) |
| `screening-cancelled` | films | reservations | Annuler chaque réservation concernée |
| `reservation-cancelled` | reservations | films, paiements, notification | Libérer les places, rembourser un paiement encaissé, aviser |
| `payment-refunded` | paiements | reservations, notification | Passer à `REMBOURSEE`, confirmer le remboursement |

Les événements séparés par « / » dans la fiche désignent des **messages distincts** selon le résultat.

## 9.3 Exigences techniques

| Thème | Exigence |
| --- | --- |
| Enveloppe | `eventId`, `correlationId`, identifiant métier, `version`, horodatage, données utiles |
| Publication fiable | Écriture dans une **outbox** dans la transaction locale, puis publication (reprise en cas d'échec) |
| Consommation | Idempotence par `eventId`, respect des versions, déduplication |
| Suivi | Table locale des opérations par `reservationId` et par étape |
| Atomicité | Contrôles et mises à jour appliqués atomiquement (transaction locale) |
| Délais | Timeouts, refus, compensations ; un résultat tardif ne réactive pas une opération annulée |
| Compensation | Toute opération déjà réalisée est défaite (libération, remboursement) |

## 9.4 Tables techniques

| Table | Service | Rôle |
| --- | --- | --- |
| `outbox_events` | tous les producteurs | Événements en attente de publication |
| `processed_events` | tous les consommateurs | `eventId` déjà traités (déduplication) |
| `reservation_steps` | reservations | Étape courante de la saga, version, statut |
| `seat_holds` | films | Réservations de places par réservation, avec référence unique |

## 9.5 Différences V4/V5 → V7

| Aspect | V4/V5 | V7 |
| --- | --- | --- |
| Réservation des places | Appel Feign synchrone | `reservation-requested` / `seats-reserved` |
| Paiement | Appel Feign synchrone | `payment-requested` / `payment-succeeded` |
| Notification | RabbitMQ | Kafka (même service-notification, broker remplacé) |
| Références distantes | Feign à chaque appel | Projections locales alimentées par événements |
| Transactions | Compensation en mémoire | Saga persistée, outbox, idempotence |

---

# 10. Plan de réalisation par jalon

Cette section est le **plan de travail**. Chaque jalon comporte : un objectif, les travaux à réaliser, les livrables exactement alignés sur la grille, les critères d'acceptation, les preuves à produire et les pièges à éviter.

**Découpage retenu.** La grille regroupe V2 et V3 en une seule phase d'infrastructure. Pour garder des jalons livrables et démontrables, le découpage suivant est adopté :

| Jalon | Contenu | Points de la grille |
| --- | --- | --- |
| V2 | Service Discovery (Eureka) + API Gateway (routage, load balancing) | 2 |
| V3 | Config Server + externalisation des routes de la Gateway | 1 |

## 10.1 Jalon V0 — Conception et documentation d'architecture

**Objectif.** Produire une conception complète, cohérente et lisible, permettant à un tiers de comprendre et de démarrer le projet sans assistance.

**Livrables attendus (V0 — 1 point).**

| Livrable | Contenu attendu | Fichier |
| --- | --- | --- |
| Schéma d'architecture globale | Tous les services, l'infrastructure (Eureka, Gateway, Config), les bases, les brokers, les ports, les flux synchrones et asynchrones | `docs/architecture-globale.png` |
| Diagrammes de classes par microservice | 4 diagrammes UML : films, utilisateurs, réservations, paiements ; entités, attributs, types, énumérations, cardinalités | `docs/classes-*.png` |
| Gestion des références distantes | Représentation **explicite** de `userId`, `projectionId`, `reservationId` comme identifiants externes (stéréotype ou note UML), et de `filmId` comme relation locale | Dans chaque diagramme |
| `README.md` exhaustif | Prérequis, versions, arborescence, schéma, ordre de démarrage, ports, configuration, import Postman, scénario de démonstration, dépannage | `README.md` |

**Travaux à réaliser.**

1. Rédiger la fiche de cadrage : objectifs, périmètre, acteurs, glossaire, règles de gestion.
2. Modéliser le domaine : 5 entités, énumérations, contraintes, cycle de vie de la réservation.
3. Produire le schéma d'architecture globale avec la légende des flux (Feign en trait plein, AMQP en pointillés, Eureka/Config en gris).
4. Produire les 4 diagrammes de classes en respectant la séparation des bases ; aucune clé étrangère inter-services.
5. Produire le diagramme de séquence du scénario nominal V4 (5 participants, 9 messages).
6. Rédiger le `README.md` : prérequis (JDK 21, Maven, Docker), commandes de lancement, **ordre de démarrage** (bases → config → eureka → gateway → services), tableau des ports, variables d'environnement, import de la collection Postman, jeu de données de démonstration.
7. Figer la nomenclature : noms de services, préfixes d'API, noms de bases, noms de files et de routing keys.
8. Versionner le tout dans `docs/` et `README.md` (tag `v0`).

**Critères d'acceptation.**

- Les 6 services et les 3 composants d'infrastructure figurent sur le schéma, avec ports et bases.
- Les 3 références distantes sont visibles et annotées sur les diagrammes ; aucune association JPA inter-services.
- Le `README.md` permet à un tiers de lancer le projet sans poser de question.
- Noms, ports et chemins sont **identiques** entre schéma, README, configuration et code.

**Preuves à fournir.** Captures des diagrammes dans le README, arborescence du dépôt, tableau des ports, tag Git `v0`.

**Pièges à éviter.** Dessiner des clés étrangères entre services ; oublier la base par service ; README sans ordre de démarrage ni version des outils ; diagrammes décorrélés du code réel.

**Charge estimée.** 2 jours.

## 10.2 Jalon V1 — Implémentation métier et modèle de données

**Objectif.** Livrer deux services autonomes et pleinement fonctionnels en CRUD, avec une architecture en couches propre et une base par service.

**Périmètre fonctionnel.**

- *service-films* : `Movie` (CRUD complet), `Projection` (CRUD complet, rattachée à un film existant).
- *service-utilisateurs* : `User` (CRUD, email unique, désactivation).
- Aucune communication interservice à ce stade : **chaque service est autonome**.

**Livrables attendus (V1 — 2 points).**

| Élément évalué | Livrable attendu |
| --- | --- |
| Architecture en couches | `Entity → Repository → Service → Controller` dans **chaque** service, sans logique métier dans le contrôleur |
| Isolation stricte des bases | Une base par service (`Database per Service`), aucun accès croisé, aucun schéma partagé |
| Validation et mapping DTO | DTO Request/Response, `@Valid`, contraintes de validation, mapper explicite, entités jamais exposées |
| CRUD autonomes opérationnels | Toutes les opérations fonctionnelles, y compris les cas d'erreur (400, 404, 409) |
| Collection Postman structurée | Collection pré-enregistrée, organisée par service, avec scénarios sauvegardés et assertions |

**Travaux à réaliser.**

1. Créer le projet Maven multi-modules (`parent` + un module par service).
2. Pour chaque service : `pom.xml`, `application.yml`, classe principale, profil `local`.
3. Créer les entités JPA avec les contraintes (`@Column(nullable = false, unique = true)`, `@Enumerated(EnumType.STRING)`), les audit fields (`createdAt`, `updatedAt`).
4. Créer les repositories `JpaRepository` avec les méthodes de recherche (`findByFilmId`, `findByEmail`, `existsByEmail`).
5. Créer la couche service : interfaces + implémentations, `@Transactional`, règles de gestion locales (RG-09, RG-10, RG-12).
6. Créer les DTO Request/Response et les mappers.
7. Créer les contrôleurs REST avec `@Valid`, `@PathVariable`, codes HTTP corrects (`201` + `Location`, `204`, `404`).
8. Mettre en place un premier `@RestControllerAdvice` (format d'erreur de la section 5.7).
9. Créer les bases (`cineresa_films`, `cineresa_utilisateurs`) et un jeu de données `data.sql`.
10. Construire la collection Postman : un dossier par service, variables d'environnement, un scénario sauvegardé par opération, assertions de code HTTP et de champs.

**Critères d'acceptation.**

- `POST`, `GET`, `PUT`, `DELETE` fonctionnent sur les 3 entités via l'URL directe du service.
- Un email déjà utilisé renvoie `409` ; un identifiant inconnu renvoie `404` ; un corps invalide renvoie `400` avec le détail des champs.
- La suppression d'un film référencé par une projection renvoie `409` (RG-10).
- `placesRestantes` ne peut jamais dépasser `placesTotales` ni devenir négatif.
- Aucun service ne contient d'URL vers un autre service.
- La collection Postman s'exécute de bout en bout (Collection Runner) sans erreur.

**Preuves à fournir.** Captures Postman des 3 CRUD, schéma des deux bases, extrait de code montrant les couches, `mvn clean package` réussi.

**Pièges à éviter.** Contrôleur qui appelle directement le repository ; entité renvoyée telle quelle ; validation uniquement côté client ; base unique partagée ; absence de scénarios Postman sauvegardés (point explicitement évalué).

**Charge estimée.** 5 jours.

## 10.3 Jalon V2 — Service Discovery et API Gateway

**Objectif.** Rendre les services découvrables dynamiquement et exposer un point d'entrée unique avec routage et répartition de charge.

**Livrables attendus (V2 — 2 points).**

| Élément évalué | Livrable attendu |
| --- | --- |
| Service Discovery | Enregistrement dynamique et effectif de **toutes** les instances dans Eureka, nommage cohérent (`spring.application.name`) et statut `UP` |
| Gateway et routage | Routage dynamique via l'API Gateway (`lb://service-films`) ou statique, avec **équilibrage de charge** |
| Validation Postman | Requêtes pré-enregistrées passant par la Gateway, dont une démonstration sur **2 instances** d'un même service |

**Travaux à réaliser.**

1. Créer `eureka-server` (port 8761) : `@EnableEurekaServer`, ne s'enregistre pas lui-même.
2. Ajouter `spring-cloud-starter-netflix-eureka-client` à chaque service et renseigner `eureka.client.service-url.defaultZone`.
3. Vérifier le nommage : `spring.application.name` = `service-films`, `service-utilisateurs`, `service-reservations`, `service-paiements`, `service-notification`.
4. Activer les endpoints Actuator (`health`, `info`) pour un statut `UP` fiable.
5. Créer `api-gateway` (port 8080) avec Spring Cloud Gateway.
6. Configurer les routes :

```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: films
          uri: lb://service-films
          predicates:
            - Path=/api/films/**
          filters:
            - StripPrefix=2
        - id: utilisateurs
          uri: lb://service-utilisateurs
          predicates:
            - Path=/api/users/**
          filters:
            - StripPrefix=2
```

7. Ajouter un filtre global de journalisation (`X-Correlation-Id`).
8. Lancer **deux instances** de *service-films* (`--server.port=8091`) et vérifier la répartition alternée des réponses.
9. Mettre à jour la collection Postman : toutes les requêtes passent par `http://localhost:8080`.

**Critères d'acceptation.**

- Le tableau de bord Eureka affiche tous les services `UP` avec les bons noms.
- Toutes les requêtes Postman fonctionnent via la Gateway, sans appel direct aux ports métier.
- L'arrêt d'une instance et sa reprise sont reflétés dans Eureka (délai de bail accepté).
- Deux instances d'un même service reçoivent des requêtes alternées (preuve : en-tête ou log d'instance).
- Une route inconnue renvoie `404` proprement.

**Preuves à fournir.** Capture du dashboard Eureka, capture Postman via la Gateway, log des deux instances, configuration des routes.

**Pièges à éviter.** URL en dur dans la Gateway ; `StripPrefix` mal réglé (404 en cascade) ; services non enregistrés faute d'Actuator ; oublier de tester le load balancing.

**Charge estimée.** 3 jours.

## 10.4 Jalon V3 — Config Server et configuration externalisée

**Objectif.** Externaliser toute la configuration dans un Config Server et faire charger chaque service depuis ce serveur.

**Livrables attendus (V3 — 1 point).**

| Élément évalué | Livrable attendu |
| --- | --- |
| Config Server | Configurations externalisées, **effectivement chargées** depuis le Config Server |
| Cohérence | Fichiers et noms cohérents avec les services (`service-films.yml`, etc.) |

**Travaux à réaliser.**

1. Créer `config-server` (port 8888) avec `@EnableConfigServer` et un backend `native` (dossier `config-repo/`) ou Git.
2. Créer un fichier par service, nommé **exactement** comme le `spring.application.name`.
3. Externaliser : ports, URLs de bases, identifiants, `defaultZone` Eureka, routes de la Gateway, timeouts, seuils, noms de files RabbitMQ.
4. Ajouter `spring-cloud-starter-config` aux services et un `bootstrap.yml` (ou `spring.config.import=configserver:`) pointant vers `http://localhost:8888`.
5. Démarrer les services dans l'ordre : Config → Eureka → Gateway → services, et vérifier le chargement.
6. Démontrer une modification : changer une valeur dans `config-repo`, redémarrer le service, constater la prise en compte (ou refresh via Actuator).
7. Déplacer les routes de la Gateway dans `api-gateway.yml`.

**Critères d'acceptation.**

- Aucune valeur d'environnement codée en dur dans les `application.yml` locaux (seul le lien vers le Config Server reste local).
- Les configurations sont bien servies : `GET http://localhost:8888/service-films/default` renvoie le fichier attendu.
- Un changement de configuration est visible après redémarrage.
- Le nommage des fichiers correspond exactement aux noms d'application.

**Preuves à fournir.** Capture de l'endpoint du Config Server, arborescence de `config-repo`, capture d'un service démarré avec sa configuration distante, démonstration du changement.

**Pièges à éviter.** Fichiers mal nommés (configuration silencieusement ignorée) ; `application.yml` local qui écrase la configuration distante ; Config Server démarré après les services.

**Charge estimée.** 2 jours.

## 10.5 Jalon V4 — Communication synchrone (OpenFeign)

**Objectif.** Implémenter la réservation complète : validation des références distantes, réservation atomique des places, encaissement, confirmation et QR code, avec compensation en cas d'échec.

**Périmètre fonctionnel.**

- *service-reservations* : CRUD et cycle de vie de `Reservation`.
- *service-paiements* : CRUD et opérations de `Payment`.
- Références distantes validées par OpenFeign.

**Livrables attendus (V4 — 2 points).**

| Élément évalué | Livrable attendu |
| --- | --- |
| Clients OpenFeign typés | Interfaces Feign avec **DTO dédiés**, intégrant la validation préalable des références distantes et la cohérence des créations interservices |
| Agrégation et consultation enrichie | Endpoints de consultation retournant un **DTO composé**, données agrégées depuis d'autres services via Feign |
| Validation Postman | Requêtes pré-enregistrées : nominal, utilisateur inconnu, places insuffisantes, paiement refusé |

**Travaux à réaliser.**

1. Créer les services `service-reservations` (8082) et `service-paiements` (8083) avec le même socle que V1.
2. Créer les entités `Reservation`, `Payment` avec les énumérations et les contraintes.
3. Implémenter les clients Feign `UserClient`, `ProjectionClient`, `ReservationClient` avec DTO dédiés.
4. Implémenter `POST /reservations` dans l'ordre imposé : valider l'utilisateur → lire la projection → réserver les places → enregistrer → payer → confirmer + QR.
5. Implémenter la réservation atomique des places côté *service-films* (mise à jour conditionnelle ou verrou optimiste) et l'endpoint de libération idempotent.
6. Implémenter `POST /payments` : vérifier la réservation par Feign, encaisser (statut `ENCAISSE`), refuser proprement (`ECHOUE`).
7. Implémenter les compensations de la section 6.4 et un état cohérent à chaque échec.
8. Implémenter `GET /reservations/{id}/details` (DTO composé) et `GET /reservations?userId=`.
9. Implémenter l'annulation de réservation et le remboursement conditionnel (RG-05).
10. Générer le QR code à la confirmation : contenu signé ou hash, unicité garantie par contrainte.
11. Compléter la collection Postman avec les scénarios S1 à S4.

**Critères d'acceptation.**

- S1 : `201`, `CONFIRMEE`, QR code présent, `placesRestantes` décrémenté du bon nombre, paiement `ENCAISSE`.
- S2 : `409 SEATS_UNAVAILABLE`, aucune réservation créée, places inchangées.
- S3 : `404` ou `403`, aucun appel au paiement.
- S4 : réservation `ANNULEE`, places restituées, aucun paiement `ENCAISSE`.
- Le montant est calculé côté serveur et identique à `tarif × places`.
- `GET /reservations/{id}/details` contient l'utilisateur, le film, la séance et le paiement.
- Aucun état intermédiaire incohérent n'est observable en base après un échec.

**Preuves à fournir.** Captures Postman des 4 scénarios, schéma de séquence, extraits de code Feign et compensation, contenu du DTO enrichi.

**Pièges à éviter.** Appeler le paiement avant d'enregistrer la réservation (le paiement échoue) ; décrémenter les places après le paiement (surréservation) ; oublier la libération en cas d'échec ; utiliser des entités au lieu de DTO dans les clients Feign ; QR code généré avant la confirmation.

**Charge estimée.** 6 jours.

## 10.6 Jalon V5 — Notifications asynchrones avec RabbitMQ

**Objectif.** Ajouter un service de notification qui consomme les événements métier et notifie le spectateur à la confirmation, à l'annulation et au remboursement.

**Livrables attendus (V5 — 1 point).**

| Élément évalué | Livrable attendu |
| --- | --- |
| Broker de messages | Implémentation conforme des composants **Publisher** et **Consumer** (RabbitMQ, ou Kafka) |
| Démonstration du cycle complet | Déclenchement de l'événement métier → passage dans le broker → consommation → confirmation de la réception et envoi du mail de notification |

**Travaux à réaliser.**

1. Créer `service-notification` (8085), client Eureka, Actuator, sans API métier.
2. Déclarer la topologie : exchange `cineresa.events`, 3 queues, bindings, DLQ (`section 7.2`).
3. Configurer `Jackson2JsonMessageConverter` et les paramètres d'écoute (retry, `default-requeue-rejected: false`).
4. Créer les publishers dans *service-reservations* et *service-paiements*, appelés **après** le commit de la transaction locale (ou via outbox simple).
5. Créer les `@RabbitListener` dans *service-notification*, avec déduplication par `eventId`.
6. Implémenter l'émetteur de notification (log structuré + enregistrement en base ; MailHog en option).
7. Tracer `correlationId` dans les logs de bout en bout.
8. Préparer la démonstration du cycle complet de la section 7.5.

**Critères d'acceptation.**

- Une réservation confirmée produit un message `reservation.confirmed` visible dans RabbitMQ.
- *service-notification* consomme le message et enregistre une ligne dans `cineresa_notification`.
- Le log affiche clairement le destinataire, le billet et le QR code.
- Une annulation puis un remboursement produisent les messages correspondants.
- Un message en échec répété aboutit dans la DLQ (preuve).
- Aucun service métier n'envoie d'email : seul *service-notification* le fait.

**Preuves à fournir.** Captures console RabbitMQ (exchange, queue, message), logs publisher et consumer, contenu de la table `notifications`, capture de la DLQ.

**Pièges à éviter.** Publier avant le commit ; consommer sans déduplication (doublons de mails) ; file non durable ; absence de DLQ ; service-notification qui appelle les services métier au lieu de lire le message.

**Charge estimée.** 3 jours.

## 10.7 Jalon V6 — Résilience, gestion d'erreurs et idempotence

**Objectif.** Rendre le système robuste aux pannes, propre dans ses erreurs et sûr face aux rejeux.

**Livrables attendus (V6 — 1 point).**

| Élément évalué | Livrable attendu |
| --- | --- |
| Résilience | Intégration de **Circuit Breaker**, **Retry** et **timeout** sur au moins **2 appels Feign** (cache Caffeine optionnel) |
| Gestion centralisée des erreurs | `ControllerAdvice` dans chaque service, format d'erreur unique |
| Idempotence des créations | Rejeu d'une même création sans effet supplémentaire |

**Travaux à réaliser.**

1. Ajouter `spring-cloud-starter-circuitbreaker-resilience4j` aux services concernés.
2. Configurer les instances `films`, `utilisateurs`, `paiements` (section 8.2).
3. Annoter les clients Feign ou les méthodes de service, écrire les fallbacks.
4. Tracer les transitions d'état du circuit (`CLOSED → OPEN → HALF_OPEN`).
5. Généraliser le `@RestControllerAdvice` et les exceptions métier dans tous les services.
6. Implémenter l'idempotence : filtre ou intercepteur lisant `Idempotency-Key`, table `idempotency_records`, réponse mémorisée.
7. Ajouter les contraintes uniques (email, référence de réservation, référence de paiement, `eventId`).
8. Tester : arrêt de *service-films* → `503` propre, aucune réservation partielle ; rejeu d'un `POST` → une seule ressource.
9. Activer le Rate Limiting de la Gateway (optionnel, mais recommandé).

**Critères d'acceptation.**

- Arrêt d'un service distant : erreur `503` normalisée, circuit `OPEN` visible dans Actuator, aucune donnée incohérente.
- Redémarrage du service : le circuit repasse `HALF_OPEN` puis `CLOSED`.
- Deux `POST` identiques avec la même clé : une seule ressource, même réponse.
- Même clé avec un corps différent : `409`.
- Toutes les erreurs suivent le format unique, sans pile d'exception exposée.
- Un paiement n'est jamais doublé après un retry.

**Preuves à fournir.** Capture Actuator `/actuator/circuitbreakers`, logs de retry, captures des deux POST idempotents, tableau des erreurs normalisées.

**Pièges à éviter.** Appliquer un retry sur une opération non idempotente ; fallback qui renvoie un succès fictif ; `ControllerAdvice` dans un seul service ; idempotence en mémoire (perdue au redémarrage).

**Charge estimée.** 3 jours.

## 10.8 Jalon V7 — Transactions métier événementielles avec Kafka

**Objectif.** Réimplémenter les traitements métier répartis en chorégraphie événementielle, sur une branche créée depuis V3.

**Livrables attendus.**

| Élément évalué | Livrable attendu |
| --- | --- |
| Topics et événements | Les 10 événements de la section 9.2, avec enveloppe normalisée |
| Saga | Enchaînement complet réservation → places → paiement → confirmation, avec compensations |
| Fiabilité | Outbox, idempotence des consommateurs, versions, gestion des résultats tardifs |
| Notification | service-notification repris avec Kafka à la place de RabbitMQ |
| Projections | Références distantes et consultation enrichie alimentées par événements |

**Travaux à réaliser.**

1. Créer la branche `feature/v7-kafka` depuis le tag `v3`.
2. Remplacer les appels Feign des traitements métier par des événements (les lectures simples peuvent rester synchrones).
3. Créer les topics, les producteurs, les consommateurs, les `@KafkaListener` avec groupes dédiés.
4. Implémenter l'outbox transactionnelle et le relais de publication.
5. Implémenter `processed_events` et la déduplication.
6. Implémenter les compensations (libération des places, remboursement, annulation).
7. Gérer les résultats tardifs (paiement après annulation) sans réactivation.
8. Alimenter les projections locales (utilisateurs, films) et prévoir leur reconstruction.
9. Reprendre le service de notification avec Kafka.
10. Rejouer les scénarios S1 à S7 sur la branche V7.

**Critères d'acceptation.**

- S1 complet sans appel Feign sur le chemin critique.
- Places insuffisantes : `seats-rejected` → aucune réservation confirmée, aucun encaissement.
- Paiement échoué : `payment-failed` → annulation et libération des places.
- Annulation de séance : toutes les réservations annulées et remboursées une seule fois.
- Rejeu d'un message : aucun effet supplémentaire.
- Aucun double décrément de places, aucun double remboursement.

**Preuves à fournir.** Capture des topics et des messages, log de la saga, table `processed_events`, démonstration d'un rejeu, tableau des compensations.

**Charge estimée.** 6 jours.

---

# 11. Organisation, planning et gestion de version

## 11.1 Stratégie Git

| Élément | Règle |
| --- | --- |
| Branche principale | `main` (stable, démontrable) |
| Branches de jalon | `feature/v0-conception`, `feature/v1-crud`, `feature/v2-eureka-gateway`, `feature/v3-config`, `feature/v4-feign`, `feature/v5-rabbitmq`, `feature/v6-resilience`, `feature/v7-kafka` |
| Tags | `v0`, `v1`, `v2`, `v3`, `v4`, `v5`, `v6`, `v7` sur les commits livrés |
| Commits | Conventionnels : `feat(films): crud movie`, `fix(reservations): libération idempotente` |
| Fusion | Merge request avec relecture croisée et description des tests effectués |
| Branche V7 | Créée **depuis le tag `v3`**, conformément à la fiche |

## 11.2 Planning indicatif

| Semaine | Jalon | Travaux principaux | Livrable de fin de semaine |
| --- | --- | --- | --- |
| S1 | V0 | Cadrage, modélisation, schémas, README | Dossier de conception + tag `v0` |
| S2 | V1 | service-films et service-utilisateurs, CRUD, Postman | CRUD autonomes + collection |
| S3 | V2 | Eureka, Gateway, load balancing | Infrastructure de base |
| S4 | V3 | Config Server, externalisation | Configuration centralisée |
| S5–S6 | V4 | reservations, paiements, Feign, compensations, details | Réservation de bout en bout |
| S7 | V5 | RabbitMQ, service-notification, démonstration | Cycle asynchrone complet |
| S8 | V6 | Resilience4j, erreurs, idempotence | Système résilient |
| S9 | V7 | Kafka, saga, outbox | Transaction événementielle |

## 11.3 Répartition des tâches (équipe de 3)

| Membre | Domaines | Jalons |
| --- | --- | --- |
| Membre 1 | service-films, service-notification, RabbitMQ | V1, V5 |
| Membre 2 | service-reservations, orchestration, résilience | V4, V6 |
| Membre 3 | service-utilisateurs, service-paiements, infrastructure, Postman | V1, V2, V3 |
| Tous | Conception, revue, démonstration | V0, V7 |

## 11.4 Definition of Done globale

Un jalon est terminé lorsque :

1. le code compile et les tests passent (`mvn clean verify`) ;
2. les services démarrent dans l'ordre documenté ;
3. les scénarios Postman du jalon passent en une exécution ;
4. les livrables du jalon sont présents dans le dépôt et le README est à jour ;
5. une démonstration de 5 minutes est possible sans manipulation manuelle de la base ;
6. le tag Git du jalon est posé.

---

# 12. Stratégie de tests et collection Postman

## 12.1 Structure de la collection

```
Cine-Resa (collection)
├─ 00 – Environnement et santé
│  ├─ GET eureka health
│  └─ GET gateway health
├─ 01 – Films (V1)
│  ├─ Créer un film
│  ├─ Lister les films
│  ├─ Lire un film
│  ├─ Modifier un film
│  ├─ Supprimer un film
│  ├─ Cas d'erreur : film inexistant (404)
│  └─ Cas d'erreur : film référencé (409)
├─ 02 – Utilisateurs (V1)
│  ├─ Créer un spectateur
│  ├─ Email en doublon (409)
│  ├─ Désactiver un utilisateur
│  └─ Valider un utilisateur (200 / 404)
├─ 03 – Séances (V1)
│  ├─ Créer une séance
│  ├─ Modifier une séance
│  ├─ Réserver des places (interne)
│  └─ Libérer des places (interne)
├─ 04 – Réservations (V4)
│  ├─ S1 Réservation nominale
│  ├─ S2 Places insuffisantes (409)
│  ├─ S3 Utilisateur inconnu (404)
│  ├─ S3 Utilisateur inactif (403)
│  ├─ S4 Paiement refusé
│  ├─ Consultation enrichie (details)
│  ├─ Annulation et remboursement
│  └─ S8 Rejeu idempotent (V6)
├─ 05 – Paiements (V4)
│  ├─ Encaisser
│  ├─ Paiement sur réservation inexistante (404)
│  ├─ Rembourser
│  └─ Double remboursement (409)
├─ 06 – Résilience (V6)
│  ├─ Service distant arrêté (503)
│  └─ Circuit breaker ouvert
└─ 07 – Notifications (V5)
   ├─ Vérifier la notification de confirmation
   └─ Vérifier la notification de remboursement
```

## 12.2 Variables d'environnement

| Variable | Valeur | Usage |
| --- | --- | --- |
| `gatewayUrl` | `http://localhost:8080` | Toutes les requêtes |
| `filmsUrl` | `http://localhost:8081` | Appels internes de démonstration |
| `reservationsUrl` | `http://localhost:8082` | Appels internes |
| `paiementsUrl` | `http://localhost:8083` | Appels internes |
| `userId` | créé par le scénario 02 | Chaînage |
| `projectionId` | créé par le scénario 03 | Chaînage |
| `reservationId` | créé par le scénario 04 | Chaînage |

## 12.3 Assertions types

```javascript
pm.test("Statut 201", () => pm.response.to.have.status(201));
pm.test("Réservation confirmée", () => {
  pm.expect(pm.response.json().statut).to.eql("CONFIRMEE");
});
pm.test("QR code généré", () => {
  pm.expect(pm.response.json().codeQR).to.be.a("string").and.not.empty;
});
pm.collectionVariables.set("reservationId", pm.response.json().id);
```

## 12.4 Checklist de recette par jalon

| Jalon | Vérification minimale |
| --- | --- |
| V1 | CRUD des 3 entités + erreurs 400/404/409 + collection exécutable |
| V2 | Tous les services `UP` dans Eureka + appels via Gateway + load balancing |
| V3 | `/service-films/default` du Config Server + service démarré avec configuration distante |
| V4 | S1 à S4 conformes + details enrichi + aucune donnée incohérente |
| V5 | Message publié, consommé, journalisé, notifié + DLQ |
| V6 | Circuit ouvert, retry visible, 503 propre, double POST sans doublon |
| V7 | Saga complète, compensations, rejeu sans effet |

---

# 13. Grille d'auto-évaluation

Reprise exacte de la grille officielle (10 points : 1 point par élément, 0,5 si partiel, 0 si non réalisé).

| Phase | Jalon | Livrable attendu | Traité en | Preuve | Point |
| --- | --- | --- | --- | --- | --- |
| V0 | Conception et documentation d'architecture | Schéma d'architecture globale, diagramme de classes par microservice avec gestion des références distantes, README exhaustif | § 3, § 4, § 10.1 | `docs/*.png`, `README.md`, tag `v0` | 1 |
| V1 | Implémentation métier | Architecture en couches (Entity-Repo-Service-Controller), isolation stricte des bases (Database per Service), validation et mapping DTO | § 4, § 5, § 10.2 | Code + schémas de bases | 1 |
| V1 | Implémentation métier | CRUD autonomes pleinement opérationnels, validés par une collection Postman structurée et pré-enregistrée | § 10.2, § 12 | Collection + captures | 1 |
| V2/V3 | Services de base | Service Discovery : enregistrement dynamique et effectif de toutes les instances dans Eureka, nommage cohérent et statut `UP` | § 10.3 | Dashboard Eureka | 1 |
| V2/V3 | Services de base | Gateway et routage : routage dynamique via l'API Gateway ou statique, avec équilibrage de charge, validé par des requêtes Postman | § 10.3 | Postman via 8080 + 2 instances | 1 |
| V2/V3 | Services de base | Config Server : configurations externalisées et effectivement chargées, fichiers et noms cohérents | § 10.4 | Endpoint 8888 + service démarré | 1 |
| V4 | Communication synchrone | Clients OpenFeign fortement typés avec DTO dédiés, validation préalable des références distantes et cohérence des créations | § 6, § 10.5 | Code Feign + scénarios S1-S4 | 1 |
| V4 | Communication synchrone | Agrégation et consultation enrichie : endpoints retournant un DTO composé, validés par Postman | § 6.5 | `GET /reservations/{id}/details` | 1 |
| V5 | Asynchrone | Broker de messages : Publisher et Consumer conformes, démonstration du cycle complet jusqu'à la notification | § 7, § 10.6 | Console RabbitMQ + logs + table | 1 |
| V6 | Résilience | Circuit Breaker, Retry, timeout sur au moins 2 appels Feign ; gestion centralisée des erreurs ; idempotence des créations | § 8, § 10.7 | Actuator + double POST | 1 |
| | | **Total** | | | **10** |

> **Stratégie de sécurisation des points.** Les trois points d'infrastructure (V2/V3) et les deux points V4 se démontrent uniquement par Postman et captures : ils doivent être préparés **avant** la soutenance, avec des scénarios nommés et rejouables en un clic.

---

# 14. Annexes

## 14.1 Fichier `application.yml` type (service métier)

```yaml
server:
  port: ${SERVER_PORT:8081}

spring:
  application:
    name: service-films
  config:
    import: optional:configserver:http://localhost:8888
  datasource:
    url: jdbc:mysql://localhost:3306/cineresa_films?createDatabaseIfNotExist=true
    username: ${DB_USER:cineresa}
    password: ${DB_PASSWORD:cineresa}
  jpa:
    hibernate:
      ddl-auto: update
    open-in-view: false
    properties:
      hibernate:
        format_sql: true

eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/
  instance:
    prefer-ip-address: true

management:
  endpoints:
    web:
      exposure:
        include: health,info,circuitbreakers,metrics
```

## 14.2 `docker-compose.yml` type

```yaml
services:
  mysql:
    image: mysql:8.0
    environment:
      MYSQL_ROOT_PASSWORD: root
      MYSQL_USER: cineresa
      MYSQL_PASSWORD: cineresa
    ports: ["3306:3306"]
    volumes: ["./data/mysql:/var/lib/mysql"]

  rabbitmq:
    image: rabbitmq:3.13-management
    ports: ["5672:5672", "15672:15672"]
    environment:
      RABBITMQ_DEFAULT_USER: guest
      RABBITMQ_DEFAULT_PASS: guest

  kafka:
    image: bitnami/kafka:3.7
    ports: ["9092:9092"]
    environment:
      KAFKA_CFG_NODE_ID: 0
      KAFKA_CFG_PROCESS_ROLES: controller,broker
      KAFKA_CFG_LISTENERS: PLAINTEXT://:9092,CONTROLLER://:9093
      KAFKA_CFG_ADVERTISED_LISTENERS: PLAINTEXT://localhost:9092
```

## 14.3 Ordre de démarrage

1. Bases de données et brokers (`docker compose up -d`).
2. `config-server` (8888).
3. `eureka-server` (8761).
4. `api-gateway` (8080).
5. `service-utilisateurs` (8084), `service-films` (8081).
6. `service-paiements` (8083), `service-reservations` (8082).
7. `service-notification` (8085).

## 14.4 Modèle de `README.md`

```markdown
# Ciné-Résa — Microservices Spring Boot

## 1. Présentation
## 2. Architecture (schéma + description des services)
## 3. Prérequis (JDK 21, Maven 3.9, Docker)
## 4. Démarrage (ordre, commandes, ports)
## 5. Configuration (Config Server, profils)
## 6. API (tableau des endpoints, collection Postman)
## 7. Scénario de démonstration pas à pas
## 8. Modèle de données et références distantes
## 9. Résilience et idempotence
## 10. Dépannage (erreurs fréquentes)
```

## 14.5 Checklist finale avant soutenance

| # | Vérification | Fait |
| --- | --- | --- |
| 1 | Les 4 diagrammes de classes sont dans `docs/` et dans le README | ☐ |
| 2 | Les 3 références distantes sont annotées sur les diagrammes | ☐ |
| 3 | Tous les services sont `UP` dans Eureka avant la démonstration | ☐ |
| 4 | Toutes les requêtes Postman passent par la Gateway | ☐ |
| 5 | Le Config Server sert bien les 6 fichiers de configuration | ☐ |
| 6 | S1 à S4 sont rejouables en un clic dans le Collection Runner | ☐ |
| 7 | La démonstration RabbitMQ (message → queue → notification) est préparée | ☐ |
| 8 | La capture du circuit ouvert et du double POST idempotent est prête | ☐ |
| 9 | Les tags Git `v0` à `v6` existent | ☐ |
| 10 | Le README permet un démarrage à froid sans assistance | ☐ |

## 14.6 Points à valider avec l'encadrant

1. Le paiement doit-il être totalement simulé ou un connecteur factice suffit-il ?
2. Le contrôle de l'âge minimum doit-il être bloquant ?
3. Faut-il un tarif unique par séance ou une grille tarifaire ?
4. Le Rate Limiting de la Gateway est-il attendu dès V6 ?
5. La branche V7 doit-elle être démontrée lors de la première évaluation ou seulement préparée ?

---

*Fin du cahier des charges — Ciné-Résa, version 1.0.*
