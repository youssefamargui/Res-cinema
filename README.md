# Ciné-Résa — Microservices Spring Boot

Plateforme de réservation de places de cinéma : le spectateur réserve des places sur une séance,
paie, puis reçoit son billet avec un QR code. L'annulation d'une séance déclenche l'annulation des
réservations et les remboursements.

**Jalon courant : V0 — cadrage et conception.** Ce jalon ne contient aucun code exécutable :
il fige le périmètre, l'architecture et le modèle de données des jalons suivants.

## Livrables de la V0

| Livrable | Fichier |
|---|---|
| Cahier des charges complet | `Cahier_des_charges_Cine-Resa.pdf` (`.docx`, `.md`) |
| Architecture globale | `docs/architecture-globale.png` (`.puml`) |
| Diagrammes de classes (4 services) | `docs/classes-films.png`, `classes-utilisateurs.png`, `classes-reservations.png`, `classes-paiements.png` |
| Séquence V4 (nominal + compensations) | `docs/sequence-v4.png` |

## Architecture cible

| Composant | Port | Rôle | Jalon |
|---|---|---|---|
| config-server | 8888 | Configuration externalisée (`config-repo/`) | V3 |
| eureka-server | 8761 | Service Discovery | V2 |
| api-gateway | 8080 | Point d'entrée unique, routage, load balancing | V2 |
| service-films | 8081 | Films et séances (stock de places) | V1 |
| service-reservations | 8082 | Réservations, QR code, orchestration | V4 |
| service-paiements | 8083 | Encaissements et remboursements | V4 |
| service-utilisateurs | 8084 | Référentiel des spectateurs | V1 |
| service-notification | 8085 | Événements, notifications | V5 |

## Modèle de données

`Movie`, `Projection`, `User`, `Reservation`, `Payment` — une base par service.

Aucune clé étrangère inter-services : `userId`, `projectionId` et `reservationId` sont des
**identifiants simples**, validés par OpenFeign. Seule la relation `Movie 1—* Projection` est
locale (même base) et donc modélisée en JPA.

## Cycle de vie d'une réservation

`EN_ATTENTE_PAIEMENT` → `CONFIRMEE` → `ANNULEE` / `REMBOURSEE`

## Jalons

- **V0** ✅ Cadrage, architecture, diagrammes (ce jalon)
- **V1** CRUD films + utilisateurs
- **V2** Eureka + Gateway
- **V3** Config Server
- **V4** Réservations + paiements (OpenFeign)
- **V5** Notifications RabbitMQ
- **V6** Résilience et idempotence
- **V7** Saga Kafka (branche depuis V3)
