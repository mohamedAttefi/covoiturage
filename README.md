# Plateforme de covoiturage multi-étapes

API REST Spring Boot pour publier des trajets avec plusieurs points d’arrêt, rechercher un segment dans le bon sens et réserver des places. Cette phase ajoute les comptes utilisateurs et l’authentification HTTP Basic avec Spring Security.

## Démarrage local

Prérequis : Java 17+, Maven et Docker Compose.

```bash
docker compose up -d
./mvnw spring-boot:run
```

PostgreSQL écoute sur `localhost:5435` (base `covoiturage_db`, utilisateur/mot de passe locaux `postgres/postgres`). Liquibase crée les tables et les liens utilisateur/profil au premier démarrage. L’API écoute sur `http://localhost:8080`.

> Les identifiants du compose sont réservés au développement local. N’exposez pas l’API Basic Auth sur un réseau non chiffré : Basic Auth doit passer par HTTPS hors environnement local isolé.

## Authentification et comptes

Les inscriptions créent un enregistrement `Utilisateur` et un profil lié `Conducteur` ou `Passager`. Le rôle est choisi par la route, jamais par le corps de la requête. Le mot de passe est encodé en BCrypt avant stockage. Il n’est jamais retourné par l’API.

| Méthode | Route | Accès | Fonction |
|---|---|---|---|
| POST | `/api/auth/register/conducteur` | Public | Inscrire conducteur, réponse `201` |
| POST | `/api/auth/register/passager` | Public | Inscrire passager, réponse `201` |

Exemple d’inscription :

```bash
curl -i -X POST http://localhost:8080/api/auth/register/passager \
  -H 'Content-Type: application/json' \
  -d '{"nom":"Youssef","prenom":"Amrani","email":"youssef@example.test","telephone":"0612345678","motDePasse":"DemoPass123"}'
```

Champs requis : `nom`, `prenom`, `email`, `motDePasse` (8 caractères minimum) et, pour un conducteur, `numeroPermis`. L’e-mail doit être unique entre les deux rôles. Une adresse déjà utilisée produit `409 Conflict`; les champs invalides produisent `400 Bad Request`. Les anciens `POST /api/conducteurs` et `POST /api/passagers` ne créent plus de comptes.

## Routes et Basic Auth

Les routes `/api/auth/**`, Swagger UI et `/v3/api-docs/**` sont publiques. Toutes les autres routes nécessitent HTTP Basic. Le client envoie l’e-mail et le mot de passe à chaque requête ; les identifiants valides donnent accès, les identifiants absents ou incorrects renvoient `401 Unauthorized`.

```bash
curl -i -u 'youssef@example.test:DemoPass123' \
  http://localhost:8080/api/trajets
```

| Méthode | Route | Fonction |
|---|---|---|
| GET/PUT/DELETE | `/api/conducteurs/{id}` | Lire, modifier, supprimer un conducteur |
| GET | `/api/conducteurs` | Lister les conducteurs |
| GET | `/api/conducteurs/search?keyword=...` | Recherche conducteur |
| GET/PUT/DELETE | `/api/passagers/{id}` | Lire, modifier, supprimer un passager |
| GET | `/api/passagers` | Lister les passagers |
| GET | `/api/passagers/search?keyword=...` | Recherche passager |
| POST/GET | `/api/vehicules` | Ajouter et lister les véhicules |
| GET/PUT/DELETE | `/api/vehicules/{id}` | Lire, modifier, supprimer un véhicule |
| GET | `/api/vehicules/conducteur/{conducteurId}` | Véhicules d’un conducteur |
| POST/GET | `/api/trajets` | Publier et lister les trajets |
| GET | `/api/trajets/{id}` | Détail d’un trajet et de ses arrêts |
| GET | `/api/trajets/search?depart=Rabat&arrivee=Settat&date=2030-06-01&nombrePlaces=1&page=0&size=10&prixMax=100` | Recherche paginée d’un segment |
| PATCH | `/api/trajets/{id}/cancel` | Annuler le trajet et ses réservations confirmées |
| PATCH | `/api/trajets/{id}/finish` | Terminer après l’heure de départ |
| GET | `/api/trajets/{id}/reservations?conducteurId=...` | Réservations du conducteur propriétaire |
| POST | `/api/reservations` | Réserver un segment |
| GET | `/api/reservations/passager/{passagerId}?requestingPassagerId=...` | Historique d’un passager |
| PATCH | `/api/reservations/{id}/annuler?passagerId=...` | Annuler une réservation |

La création de véhicules, trajets et réservations reste protégée par Basic Auth. Les règles de propriété métier existantes continuent de comparer les identifiants propriétaires fournis aux propriétaires enregistrés ; une autorisation fine basée sur le `SecurityContext` est hors périmètre de ce mini POC.

Une réservation occupe le nombre de places demandé sur tout le trajet, conformément à la simplification du domaine. Le montant est `(prix de descente - prix de montée) × nombre de places`. Les arrêts sont ordonnés, leurs heures et prix augmentent strictement, et une ville ne peut apparaître deux fois dans le trajet.

### Parcours métier rapide

1. Inscrire un conducteur et un passager avec les deux routes publiques.
2. Créer un véhicule, puis publier un trajet avec au moins deux arrêts. Le premier arrêt a `ordre: 0` et `prixDepuisDepart: 0.00`.
3. Rechercher un segment dans le bon sens avec `/api/trajets/search`, puis réserver avec `POST /api/reservations` en Basic Auth.
4. Consulter l’historique du passager et annuler une réservation au moins 24 heures avant le départ.

## Swagger, Postman et tests

- Swagger UI : http://localhost:8080/swagger-ui/index.html
- OpenAPI : http://localhost:8080/v3/api-docs
- Actuator health : http://localhost:8080/actuator/health (protégé)
- Collection : [postman/security-basic-auth.postman_collection.json](postman/security-basic-auth.postman_collection.json)
- Théorie Spring Security : [docs/security-theory.md](docs/security-theory.md)
- Schémas et flux : [docs/flux-authentification.md](docs/flux-authentification.md)
- Diagramme UML avec `Utilisateur` : [docs/class-diagram-security.svg](docs/class-diagram-security.svg)

Importer la collection Postman puis exécuter les requêtes dans l’ordre. Les comptes de test sont générés avec une adresse unique à chaque exécution. Démarrer PostgreSQL avec `docker compose up -d`, puis exécuter `./mvnw test`; le test de contexte démarre l’application et nécessite la base.

Pour vérifier les hashes dans PostgreSQL sans afficher leur contenu :

```bash
PGPASSWORD=postgres psql -h localhost -p 5435 -U postgres -d covoiturage_db \
  -c "SELECT email, role, mot_de_passe LIKE '\$2a\$%' AS bcrypt FROM utilisateurs;"
```

Les lignes créées doivent retourner `bcrypt = true`. Le mot de passe en clair n’est pas présent en base.

## Architecture

Les couches suivent Controller → Service → Repository. Les DTO empêchent d’exposer les entités et le hash du mot de passe. `SecurityConfig` déclare la `SecurityFilterChain` stateless, Basic Auth et l’encodeur BCrypt. `CustomUserDetailsService` charge le compte depuis PostgreSQL. `AuthService` crée le compte et son profil dans une transaction. Les opérations de réservation conservent leurs verrous pour éviter les doubles réservations concurrentes.
