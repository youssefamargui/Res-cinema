# Ciné-Résa — Microservices Spring Boot

Plateforme de réservation de places de cinéma (films, séances, spectateurs, réservations).

**Jalon courant : V3 — configuration externalisée.** Les fichiers de configuration ne sont plus
dans les services : ils vivent dans `config-repo/` et sont servis par le Config Server, qui les
distribue à chaque application au démarrage.

## Composants

| Composant | Port | Rôle |
|---|---|---|
| config-server | 8888 | Configuration centralisée (profil `native`, dossier `config-repo/`) |
| eureka-server | 8761 | Annuaire de services |
| api-gateway | 8080 | Point d'entrée unique, load balancing |
| service-films | 8081 | Films et séances |
| service-utilisateurs | 8084 | Spectateurs |

Chaque service déclare `spring.config.import: optional:configserver:http://localhost:8888` :
il démarre même si le Config Server est absent, mais récupère sa configuration dès qu'il répond.

## Configuration externalisée

`config-repo/application.yml` contient la configuration **commune** (Eureka, actuator, format de
logs, marqueur `cineresa.demo.source: config-server`), et un fichier par service
(`service-films.yml`, `service-utilisateurs.yml`, `api-gateway.yml`) porte le port et la datasource.

Preuve de chargement :

```bash
curl http://localhost:8888/service-films/default
curl http://localhost:8081/actuator/env/cineresa.demo.source
# -> "config-server" : cette propriété n'existe que dans config-repo/application.yml
```

## Démarrage (ordre impératif)

```bash
docker compose up -d

java -jar infrastructure/config-server/target/config-server-1.0.0.jar
java -jar infrastructure/eureka-server/target/eureka-server-1.0.0.jar
java -jar infrastructure/api-gateway/target/api-gateway-1.0.0.jar
java -jar services/service-utilisateurs/target/service-utilisateurs-1.0.0.jar
java -jar services/service-films/target/service-films-1.0.0.jar
```

## API (via la Gateway, port 8080)

`/api/films/movies`, `/api/films/projections`, `/api/users` — mêmes endpoints qu'en V2.

## Tests

```bash
./mvnw test
```

11 tests d'intégration sur H2.

## Jalons

- **V0** ✅ Conception
- **V1** ✅ CRUD films + utilisateurs
- **V2** ✅ Eureka + Gateway
- **V3** ✅ Config Server (ce jalon)
- **V4** Réservations + paiements
- **V5** Notifications RabbitMQ
- **V6** Résilience et idempotence
- **V7** Saga Kafka
