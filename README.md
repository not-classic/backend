# NOT CLASSIC — API et base de données

> **THINK DIFFERENT. WEAR DIFFERENT.**

API de la boutique NOT CLASSIC : catalogue, Studio Création, commandes, événements et billets, back-office.

Java 21 · Spring Boot 3.5 · PostgreSQL 16 · Flyway · Docker — monolithe modulaire (`com.notclassic.*`).

Site : [not-classic/frontend](https://github.com/not-classic/frontend)

## Démarrer

JDK 21 et Docker.

```bash
cp .env.example .env
docker compose up -d          # PostgreSQL (port 5433) et Mailpit, boîte e-mail de test : http://localhost:8025
./mvnw spring-boot:run        # http://localhost:8080 ; Flyway crée le schéma et les données de démonstration
```

Documentation de l'API (développement) : http://localhost:8080/swagger-ui

## Vérifier avant de pousser

```bash
./mvnw verify                                   # tests unitaires, intégration (PostgreSQL réel), couverture du domaine > 70 %
docker build -t notclassic-api:test . && ./scripts/smoke-image.sh   # image de production démarrée et testée
```

## Livraison

```
pull request ─► qualité, secrets, tests, image démarrée et analysée
fusion main  ─► même contrôle ─► image publiée (ghcr.io) ─► Render ─► vérification ─► retour arrière si échec
```

- **Un seul artefact** : le `.jar` testé est celui mis en image, puis en production. L'image porte l'empreinte du commit.
- **Infrastructure as Code** : [`render.yaml`](render.yaml) (service, base, variables). Aucun secret dans Git.
- **Retour arrière manuel** : Actions > Déploiement > Run workflow > empreinte du commit à remettre en ligne.
- Mise en service, secrets, surveillance, passage en production réelle : [`docs/DEPLOYMENT.md`](docs/DEPLOYMENT.md).

## Sécurité

Jetons JWT (accès 15 min, rafraîchissement à usage unique haché en base), BCrypt, limitation des tentatives, erreurs RFC 7807.
Signaler une faille : voir la [politique de sécurité](https://github.com/not-classic/.github/blob/main/SECURITY.md).

Conception : [`docs/dossier-conception.md`](docs/dossier-conception.md), diagrammes [`docs/uml`](docs/uml).

© NOT CLASSIC, tous droits réservés : la publication de ce dépôt ne vaut pas licence.
