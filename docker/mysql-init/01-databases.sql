-- Une base par service (Database per Service)
CREATE DATABASE IF NOT EXISTS cineresa_films;
CREATE DATABASE IF NOT EXISTS cineresa_utilisateurs;
CREATE DATABASE IF NOT EXISTS cineresa_reservations;
CREATE DATABASE IF NOT EXISTS cineresa_paiements;
CREATE DATABASE IF NOT EXISTS cineresa_notification;

GRANT ALL PRIVILEGES ON cineresa_films.*        TO 'cineresa'@'%';
GRANT ALL PRIVILEGES ON cineresa_utilisateurs.* TO 'cineresa'@'%';
GRANT ALL PRIVILEGES ON cineresa_reservations.* TO 'cineresa'@'%';
GRANT ALL PRIVILEGES ON cineresa_paiements.*    TO 'cineresa'@'%';
GRANT ALL PRIVILEGES ON cineresa_notification.* TO 'cineresa'@'%';
FLUSH PRIVILEGES;
