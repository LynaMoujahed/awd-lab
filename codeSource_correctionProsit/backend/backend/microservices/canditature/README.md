# Microservice candidature

Microservice de gestion des candidatures, réalisé dans le cadre du cours **AWD** (Workshop 3 : communication synchrone avec Eureka et OpenFeign).

Il permet à un candidat de postuler à une offre d'emploi. Le candidat et le job ne sont **pas** stockés ici : ils appartiennent aux microservices **candidat** et **job**. `candidature` les récupère par HTTP avec **OpenFeign**, en les retrouvant **par leur nom dans Eureka**, sans aucune URL ni port écrits en dur.

**Auteur :** Lyna Moujahed

---

## Sommaire

1. [Architecture](#1-architecture)
2. [Technologies](#2-technologies)
3. [Structure du projet](#3-structure-du-projet)
4. [Configuration](#4-configuration)
5. [Ordre de démarrage](#5-ordre-de-démarrage)
6. [Étape 1 : démonstration candidature → candidat](#6-étape-1--démonstration-candidature--candidat)
7. [Étape 2 : client OpenFeign vers job](#7-étape-2--client-openfeign-vers-job)
8. [Étape 3 : entité, règles métier et API REST](#8-étape-3--entité-règles-métier-et-api-rest)
9. [Gestion des erreurs distantes](#9-gestion-des-erreurs-distantes)
10. [Tests et résultats](#10-tests-et-résultats)
11. [Notes et choix techniques](#11-notes-et-choix-techniques)

---

## 1. Architecture

| Composant | Port | Nom Eureka | Rôle | Stockage |
|-----------|------|------------|------|----------|
| Eureka Server | 8761 | - | Annuaire des services | - |
| candidat | 8081 | CANDIDAT | Fournisseur : renvoie un candidat par id | H2 |
| job | 8082 | JOB | Fournisseur : renvoie une offre par id | MySQL (`job_db`) |
| candidature | 8085 | CANDITATURE | Consommateur : appelle candidat et job avec OpenFeign | H2 |

Déroulement d'un appel Feign (exemple `candidature → candidat`) :

1. **Appel Java** : le service appelle `candidatClient.findById(1)`.
2. **Feign** construit la requête `GET http://CANDIDAT/mic1/candidates/1` (nom de service, pas d'adresse).
3. **Spring Cloud LoadBalancer** lit le cache local du registre Eureka et remplace `CANDIDAT` par l'adresse d'une instance (par exemple `192.168.1.10:8081`).
4. **Appel direct** vers l'instance, puis conversion de la réponse JSON en objet Java (record DTO).

---

## 2. Technologies

- Java 17
- Spring Boot 3.2.5, Spring Cloud 2023.0.4
- Spring Web, Spring Data JPA, base H2
- Spring Cloud Netflix Eureka Client
- Spring Cloud OpenFeign (avec Spring Cloud LoadBalancer)
- Spring Boot Actuator
- springdoc-openapi (Swagger UI)

---

## 3. Structure du projet

```
candidature/
├── pom.xml
├── README.md
├── screenshots/                      # captures utilisées dans ce README
└── src/main/
    ├── java/esprit/canditature/
    │   ├── CanditatureApplication.java       # @EnableDiscoveryClient + @EnableFeignClients
    │   ├── CanditatureRestApi.java           # endpoints de démonstration (hello, candidat, job)
    │   ├── controller/
    │   │   └── ApplicationController.java    # API REST /mic3/candidature/applications
    │   ├── service/
    │   │   └── ApplicationService.java       # règles métier 1 à 5
    │   ├── entity/
    │   │   └── Application.java              # entité JPA
    │   ├── repository/
    │   │   └── ApplicationRepository.java
    │   ├── feignClient/
    │   │   ├── CandidatClient.java           # @FeignClient(name = "CANDIDAT")
    │   │   └── JobClient.java                # @FeignClient(name = "JOB")
    │   ├── dto/
    │   │   ├── Candidate.java, Address.java            # JSON reçu de CANDIDAT
    │   │   ├── JobResponse.java, CategoryResponse.java # JSON reçu de JOB
    │   │   ├── CandidatureRequest.java
    │   │   ├── CandidatureUpdateRequest.java
    │   │   └── CandidatureResponse.java
    │   └── exception/
    │       ├── ResourceNotFoundException.java
    │       ├── ConflictException.java
    │       ├── BadRequestException.java
    │       └── GlobalExceptionHandler.java
    └── resources/application.properties
```

![Structure du projet](screenshots/01-structure-projet.png)

---

## 4. Configuration

`application.properties` :

```properties
spring.application.name=canditature
server.port=8085

# Eureka
eureka.client.service-url.defaultZone=http://localhost:8761/eureka
eureka.client.register-with-eureka=true
eureka.client.fetch-registry=true
eureka.instance.prefer-ip-address=true

# H2
spring.datasource.url=jdbc:h2:mem:candidaturedb
spring.jpa.hibernate.ddl-auto=update
spring.h2.console.enabled=true
spring.h2.console.path=/h2

# Actuator
management.endpoints.web.exposure.include=health,info,metrics
management.endpoint.health.show-details=always
eureka.client.healthcheck.enabled=true

# Logs Feign
spring.cloud.openfeign.client.config.default.logger-level=basic
logging.level.esprit.canditature.feignClient=DEBUG
```

Le nom Eureka est volontairement `canditature` (orthographe du sujet), il apparaît donc en majuscules `CANDITATURE` dans le dashboard.

---

## 5. Ordre de démarrage

1. **MySQL** (pour job, via XAMPP)
2. **Eureka Server** (`:8761`)
3. **candidat** (`:8081`) et **job** (`:8082`)
4. **candidature** (`:8085`)

Attendre jusqu'à 30 s que CANDIDAT, JOB et CANDITATURE apparaissent dans le dashboard Eureka : `http://localhost:8761`.

> La base H2 de **candidat** est recréée à chaque démarrage (`ddl-auto=create`). Il faut donc recréer le candidat de test (`POST /mic1/candidates`) après chaque redémarrage de candidat.

### Dashboard Eureka

![Dashboard Eureka](screenshots/05-eureka-dashboard.png)

---

## 6. Étape 1 : démonstration candidature → candidat

Client OpenFeign vers candidat :

```java
@FeignClient(name = "CANDIDAT")   // nom du service dans Eureka
public interface CandidatClient {

    @GetMapping("/mic1/candidates/{id}")
    Candidate findById(@PathVariable("id") Long id);
}
```

Endpoint de démonstration : `GET http://localhost:8085/mic3/candidature/candidat/1`

La réponse contient le candidat complet, adresse comprise :

![Réponse JSON du candidat](screenshots/02-demo-feign-candidat.png)

La console de candidature affiche chaque appel Feign (`---> GET http://CANDIDAT/mic1/candidates/1`) :

![Log Feign dans la console](screenshots/03-log-feign-console.png)

---

## 7. Étape 2 : client OpenFeign vers job

```java
@FeignClient(name = "JOB")
public interface JobClient {

    @GetMapping("/api/jobs/{id}")
    JobResponse findById(@PathVariable("id") Long id);
}
```

Le JSON renvoyé par job est converti en records Java dont les noms correspondent exactement aux clés JSON :

```java
public record JobResponse(Long id, String name, String description, Boolean available,
                          LocalDate date, CategoryResponse category) {}
public record CategoryResponse(Long id, String name, String description) {}
```

Endpoint de démonstration : `GET http://localhost:8085/mic3/candidature/job/1`

![Appel Feign vers job](screenshots/04-feign-job.png)

---

## 8. Étape 3 : entité, règles métier et API REST

### Entité `Application`

| Champ | Type | Remarque |
|-------|------|----------|
| `id` | Long | Clé primaire |
| `candidateId` | Long | Identifiant d'un candidat de CANDIDAT (pas de `@ManyToOne`) |
| `jobId` | Long | Identifiant d'un job de JOB (pas de `@ManyToOne`) |
| `motivation` | String | Obligatoire |
| `applicationDate` | LocalDate | Facultative, date du jour par défaut |

Contrainte d'unicité sur le couple `(candidate_id, job_id)`.

### Règles métier (création)

| Règle | Description | Code si violée |
|-------|-------------|----------------|
| 1 | Le candidat doit exister (appel `CandidatClient`) | **404 Not Found** |
| 2 | Le job doit exister (appel `JobClient`) | **404 Not Found** |
| 3 | Le job doit être disponible (`available = true`) | **409 Conflict** |
| 4 | Un candidat ne peut postuler qu'une seule fois au même job | **409 Conflict** |
| 5 | `applicationDate` ne peut pas être dans le futur | **400 Bad Request** |

Si `candidateId`, `jobId` ou `motivation` manquent, la réponse est aussi **400 Bad Request**.

### API REST

| Méthode | URL | Description |
|---------|-----|-------------|
| GET | `/mic3/candidature/applications` | Liste des candidatures (filtres optionnels `candidateId`, `jobId`) |
| GET | `/mic3/candidature/applications/{id}` | Une candidature enrichie avec le candidat et le job (2 appels Feign) |
| POST | `/mic3/candidature/applications` | Postuler à un job (règles 1 à 5) |
| PUT | `/mic3/candidature/applications/{id}` | Modifier la motivation ou la date |
| DELETE | `/mic3/candidature/applications/{id}` | Retirer une candidature |

Swagger UI : `http://localhost:8085/swagger-ui.html`

Exemple de corps pour `POST` :

```json
{ "candidateId": 1, "jobId": 1, "motivation": "Très motivé par ce poste." }
```

---

## 9. Gestion des erreurs distantes

Toutes les erreurs sont centralisées dans `GlobalExceptionHandler` (`@RestControllerAdvice`) et renvoyées au format `ProblemDetail`.

| Situation | Exception | Réponse de candidature |
|-----------|-----------|------------------------|
| Candidat ou job introuvable | `FeignException.NotFound` | **404 Not Found** |
| Service arrêté ou absent d'Eureka | `RetryableException` / `FeignException` | **503 Service Unavailable** |
| Réponse JSON illisible pour le DTO | `DecodeException` | **502 Bad Gateway** |

Spring choisit toujours le gestionnaire le plus spécifique : `NotFound`, `DecodeException` et `RetryableException` sont prioritaires sur le `FeignException` générique.

---

## 10. Tests et résultats

Données de test : un candidat (id 1) créé dans candidat, et deux jobs ouverts (id 1 et 2) créés dans job.

| N° | Scénario | Résultat attendu | Capture |
|----|----------|------------------|---------|
| 1 | Postuler avec un candidat et un job existants | **201 Created** | `06-post-201.png` |
| 2 | Postuler une deuxième fois au même job | **409 Conflict** | `07-post-409-doublon.png` |
| 3 | Fermer le job (`PATCH /api/jobs/2/availability?available=false`) puis postuler | **409 Conflict** | `08-post-409-job-ferme.png` |
| 4 | Postuler avec un `candidateId` inexistant | **404 Not Found** | `09-post-404.png` |
| 5 | Arrêter candidat, attendre son retrait d'Eureka, puis postuler | **503 Service Unavailable** | `10-post-503.png` |
| 6 | Observer les appels Feign dans la console | Appels Feign visibles | `11-logs-feign.png` |

### Test 1 : candidature créée (201)

```json
{ "candidateId": 1, "jobId": 1, "motivation": "Très motivé par ce poste." }
```

![POST 201](screenshots/06-post-201.png)

### Test 2 : doublon (409)

Même corps que le test 1.

![POST 409 doublon](screenshots/07-post-409-doublon.png)

### Test 3 : job fermé (409)

```json
{ "candidateId": 1, "jobId": 2, "motivation": "Test job fermé." }
```

![POST 409 job fermé](screenshots/08-post-409-job-ferme.png)

### Test 4 : candidat inexistant (404)

```json
{ "candidateId": 999, "jobId": 1, "motivation": "Candidat inexistant." }
```

![POST 404](screenshots/09-post-404.png)

### Test 5 : service candidat arrêté (503)

![POST 503](screenshots/10-post-503.png)

### Test 6 : appels Feign dans la console

Chaque requête apparaît sous la forme `---> GET http://CANDIDAT/...` ou `---> GET http://JOB/...`, sans aucune adresse écrite en dur.

![Logs Feign](screenshots/11-logs-feign.png)

### Vérifications complémentaires

- `POST` avec `"applicationDate": "2099-01-01"` renvoie **400** (règle 5).
- `GET /mic3/candidature/applications` renvoie la liste.
- `GET /mic3/candidature/applications/1` renvoie la candidature avec le candidat et le job.
- `PUT /mic3/candidature/applications/1` avec `{ "motivation": "Nouvelle motivation" }` met à jour la candidature.
- `DELETE /mic3/candidature/applications/1` renvoie **204**.

---

## 11. Notes et choix techniques

- **Aucune URL en dur** : les clients Feign utilisent uniquement le nom Eureka (`CANDIDAT`, `JOB`).
- **Pas de `@ManyToOne`** : `candidateId` et `jobId` sont de simples identifiants, car candidat et job vivent dans leurs propres microservices et leurs propres bases.
- **Double protection contre les doublons** : la règle 4 est vérifiée dans le service, et la contrainte d'unicité en base sert de filet de sécurité en cas de requêtes simultanées.
- **Chemin du job** : le client utilise `/api/jobs/{id}`, qui est le chemin réel du contrôleur de job et celui du sujet.
- **Noms des DTO** : `Candidate`, `Address`, `JobResponse`, `CategoryResponse` reprennent les records fournis en cours, avec des noms identiques aux clés JSON.
- Les endpoints `/mic3/candidature/candidat/{id}` et `/mic3/candidature/job/{id}` sont conservés comme endpoints de démonstration de l'étape 1 et 2.

---

## Lancer le projet

```bash
git clone <url-du-repo>
cd candidature
./mvnw spring-boot:run
```

Prérequis : Java 17, Eureka Server, candidat et job démarrés et enregistrés (voir [Ordre de démarrage](#5-ordre-de-démarrage)).