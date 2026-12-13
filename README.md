# TP 5 : Requêtes avancées avec JPA (salles disponibles, recherche multi-critères et pagination)

**Étudiant :** Abderrahman Ghazouani. **Cours :** Hibernate & JPA (JEE).

## 1. Objectif

Ce TP met en place trois types de requêtes sur une application de gestion de salles :

1. une requête **JPQL** qui trouve les **salles disponibles** sur un créneau horaire ;
2. une **recherche multi-critères dynamique** avec l'**API Criteria** (nom, capacité minimale, disponibilité) ;
3. une **pagination côté serveur** (`setFirstResult` et `setMaxResults`), avec une requête de comptage cohérente.

Le code est organisé en couches : **Repository**, puis **Service**, puis **App**.

## 2. Technologies

- Java 17, Maven (`com.example:salle-management`).
- JPA 2.2, Hibernate 5.6.15.Final, H2 1.4.200, JUnit 5.

> L'énoncé utilise Hibernate 5.4.30. Ce TP utilise 5.6.15, qui a la même API et est compatible avec les JDK 17+.
>
> Ce TP tourne en **Java SE**, sans serveur d'application. Les annotations EJB/CDI de l'énoncé (`@Stateless`, `@PersistenceContext` et `@Inject`) sont donc remplacées par une **injection par constructeur** : `new SalleServiceImpl(new SalleRepositoryImpl(em))`. Le principe reste le même : le service dépend de l'interface du repository.

## 3. Structure du projet

```
jpa_tp5/
├── pom.xml
└── src
    ├── main
    │   ├── java/com/example
    │   │   ├── App.java                          # démonstration des 3 fonctionnalités
    │   │   ├── DataInitializer.java              # 12 salles + 6 réservations le 01/06/2024
    │   │   ├── model/Salle.java                  # @Table("salles"), OneToMany -> Reservation
    │   │   ├── model/Reservation.java            # @Table("reservations"), ManyToOne LAZY -> Salle
    │   │   ├── repository/SalleRepository.java   # interface
    │   │   ├── repository/SalleRepositoryImpl.java  # JPQL + Criteria + pagination
    │   │   ├── service/SalleService.java
    │   │   ├── service/SalleServiceImpl.java     # règles métier (créneau valide)
    │   │   └── util/PaginationResult.java        # items, page, taille, total, nb pages
    │   └── resources/META-INF/persistence.xml    # unité "SallePU"
    └── test/java/com/example/RequetesAvanceesTest.java  # 8 tests JUnit
```

## 4. Jeu de données (`DataInitializer`)

Le jeu de données contient 12 salles : `Salle 01` à `Salle 10`, puis `Amphi 11` et `Amphi 12`, avec des capacités de 10 à 100. Voici les réservations du 1er juin 2024, comparées au créneau recherché **9h-11h** :

| Salle | Réservation | Chevauche 9h-11h ? |
|---|---|---|
| Salle 01 | 8h-10h | **oui** |
| Salle 03 | 10h-12h | **oui** |
| Salle 05 | 11h-13h | non (contiguë) |
| Salle 08 | 7h-9h | non (contiguë) |
| Salle 10 | 9h-18h | **oui** |
| Amphi 12 | 14h-16h | non |

## 5. Étapes réalisées

### Étapes 1 à 4 : projet, dépendances, `persistence.xml` et entités

Les entités `Salle` et `Reservation` sont reprises de l'énoncé :
- `Salle` porte un `@OneToMany(mappedBy = "salle", cascade = ALL, fetch = LAZY)` ;
- `Reservation` porte un `@ManyToOne(fetch = LAZY)` et les champs `debut`/`fin` en `LocalDateTime`.

### Étape 5 : JPQL, les salles disponibles

```java
SELECT s FROM Salle s WHERE s.id NOT IN (
    SELECT r.salle.id FROM Reservation r WHERE (:debut < r.fin AND :fin > r.debut)
) ORDER BY s.nom
```

Deux intervalles **[a, b[** et **[c, d[** se chevauchent si et seulement si `a < d` et `c < b`. Un créneau qui **touche** une réservation (fin 9h et début 9h) n'est donc **pas** en conflit.

![SQL : salles disponibles](screenshots/02-sql-salles-disponibles.jpg)

### Étape 6 : API Criteria, la recherche multi-critères

Les prédicats ne sont ajoutés **que si le critère est renseigné** :
- `like lower(nom)` ;
- `ge(capacite)` ;
- `not(id in (sous-requête des réservations qui chevauchent))`.

La même méthode `buildPredicates()` sert à la requête de résultats **et** à la requête de comptage.

### Étape 7 : pagination

```java
query.setFirstResult((page - 1) * size);   // OFFSET
query.setMaxResults(size);                 // LIMIT
```

Le résultat est trié par nom (`orderBy`) pour que les pages restent stables. Le nombre total de pages se calcule ainsi : `ceil(total / size)`.

![Repository : Criteria et pagination](screenshots/01-repository-criteria-pagination.jpg)

Hibernate traduit la pagination en `limit ? offset ?` sur H2. La requête `count(...)` applique les mêmes filtres :

![SQL : pagination](screenshots/03-sql-pagination.jpg)

### Étapes 8 à 10 : Repository, Service et `PaginationResult`

- `SalleRepository` et `SalleRepositoryImpl` définissent `findAvailableRooms`, `searchRooms` et `countRooms`.
- `SalleServiceImpl` ajoute une **règle métier** : le début du créneau doit précéder la fin, sinon il lève une `IllegalArgumentException`.
- `searchRoomsPaginated()` renvoie un `PaginationResult<Salle>`, qui contient les éléments, la page courante, la taille, le total, le nombre de pages et `hasNext()`/`hasPrevious()`.

### Étapes 11 et 12 : exécution

![Résultats de App](screenshots/04-resultats-app.jpg)

- **Salles disponibles de 9h à 11h** : les 9 salles autres que Salle 01, Salle 03 et Salle 10.
- **`'salle'` + capacité ≥ 20 + libre de 9h à 11h** : Salle 04, 05, 06, 07, 08 et 09.
- **Pagination par 5** : la page 1 sur 3 contient 5 salles, la page 2 en contient 5 et la page 3 en contient 2.

## 6. Tests JUnit (8/8)

| Test | Ce qui est vérifié |
|---|---|
| `jpqlExclutLesSallesQuiChevauchentLeCreneau` | 9 salles libres ; les créneaux contigus (Salle 05, Salle 08) comptent comme libres |
| `creneauInvalideRefuse` | Un créneau avec `debut > fin` lève une `IllegalArgumentException` |
| `criteriaSansFiltreRetourneTout` | Sans critère, on obtient les 12 salles |
| `criteriaFiltreParNomInsensibleALaCasse` | `"AMPHI"` donne Amphi 11 et Amphi 12 |
| `criteriaFiltreParCapaciteMinimale` | Capacité ≥ 50 donne 4 salles |
| `criteriaCombineLesTroisCriteres` | La combinaison nom + capacité + disponibilité donne 6 salles |
| `paginationDecoupeLesResultats` | 12 éléments répartis en 3 pages ; la dernière page n'a que 2 éléments |
| `paginationAvecFiltresGardeUnComptageCoherent` | Filtres + page 2 de taille 4 : `total = 6` et `pages = 2` |

![Tests JUnit](screenshots/05-tests-junit.jpg)

## 7. Lancer le projet

```bash
mvn clean test
mvn compile exec:java      # com.example.App
```

## 8. Résumé pour le QCM

- **JPQL** porte sur les **entités et leurs attributs**, pas sur les tables. Exemple : `SELECT s FROM Salle s`, et non la table `salles`.
- **Paramètres nommés** : `:debut`, avec `setParameter("debut", ...)`. Ils protègent contre l'injection SQL. Les paramètres positionnels s'écrivent `?1`.
- **`TypedQuery<T>`** (`createQuery(jpql, Salle.class)`) évite les casts. `getSingleResult()` lève une `NoResultException` ou une `NonUniqueResultException` selon le cas.
- **Sous-requête** : `NOT IN (SELECT ...)` ou `NOT EXISTS`. La condition de chevauchement est `debut < finRecherche AND fin > debutRecherche`.
- **API Criteria** :
  - `CriteriaBuilder` (`em.getCriteriaBuilder()`) construit les prédicats (`like`, `ge`, `lessThan`, `and`, `not`, `count`) ;
  - `CriteriaQuery<T>` est la requête ;
  - `Root<T>` est l'entité du `FROM` ;
  - `Predicate` est une condition ;
  - `Subquery` est une sous-requête.
  
  Elle est idéale pour les **requêtes dynamiques**, car elle est typée et vérifiée à la compilation.
- **Pagination** :
  - `setFirstResult(offset)` correspond à `(page - 1) * size` ;
  - `setMaxResults(size)` correspond à `LIMIT` ;
  - il faut **toujours un `ORDER BY`** pour que les pages soient stables ;
  - le comptage se fait avec une requête `COUNT` qui applique **les mêmes filtres**.
- **Attention** : `setFirstResult`/`setMaxResults` combinés à un `JOIN FETCH` sur une collection font paginer **en mémoire** (avertissement HHH000104).
- **Architecture en couches** : le Repository gère l'accès aux données (EntityManager), le Service porte les règles métier, et l'App ou le contrôleur se charge de la présentation. En JEE, on utilise `@Stateless` (EJB) ou `@Inject` (CDI), et `@PersistenceContext` pour injecter l'`EntityManager`.
- **`FetchType.LAZY`** charge une relation seulement à son premier accès. Hibernate utilise un proxy, ce qui peut provoquer une `LazyInitializationException` si l'EntityManager est déjà fermé.
