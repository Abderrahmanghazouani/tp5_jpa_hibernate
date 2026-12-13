package com.example.repository;

import com.example.model.Reservation;
import com.example.model.Salle;

import javax.persistence.EntityManager;
import javax.persistence.TypedQuery;
import javax.persistence.criteria.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * En Java EE on aurait @Stateless + @PersistenceContext(unitName = "SallePU").
 * Ici (Java SE), l'EntityManager est injecte par le constructeur.
 */
public class SalleRepositoryImpl implements SalleRepository {

    private final EntityManager entityManager;

    public SalleRepositoryImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** JPQL : salles sans aucune reservation qui chevauche [debut, fin[. */
    @Override
    public List<Salle> findAvailableRooms(LocalDateTime debut, LocalDateTime fin) {
        String jpql = "SELECT s FROM Salle s WHERE s.id NOT IN (" +
                "SELECT r.salle.id FROM Reservation r WHERE (:debut < r.fin AND :fin > r.debut)" +
                ") ORDER BY s.nom";
        return entityManager.createQuery(jpql, Salle.class)
                .setParameter("debut", debut)
                .setParameter("fin", fin)
                .getResultList();
    }

    /** Criteria API : filtres optionnels + pagination (setFirstResult / setMaxResults). */
    @Override
    public List<Salle> searchRooms(String nom, Integer capaciteMin, LocalDateTime debut, LocalDateTime fin,
                                   int page, int size) {
        if (page < 1 || size < 1) {
            throw new IllegalArgumentException("page et size doivent etre >= 1");
        }
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Salle> cq = cb.createQuery(Salle.class);
        Root<Salle> salle = cq.from(Salle.class);

        List<Predicate> predicates = buildPredicates(cb, cq, salle, nom, capaciteMin, debut, fin);
        cq.select(salle)
                .where(cb.and(predicates.toArray(new Predicate[0])))
                .orderBy(cb.asc(salle.get("nom")));          // ordre stable = pagination coherente

        TypedQuery<Salle> query = entityManager.createQuery(cq);
        query.setFirstResult((page - 1) * size);
        query.setMaxResults(size);
        return query.getResultList();
    }

    /** Requete de comptage avec EXACTEMENT les memes filtres. */
    @Override
    public long countRooms(String nom, Integer capaciteMin, LocalDateTime debut, LocalDateTime fin) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<Salle> countRoot = countQuery.from(Salle.class);
        List<Predicate> predicates = buildPredicates(cb, countQuery, countRoot, nom, capaciteMin, debut, fin);
        countQuery.select(cb.count(countRoot)).where(cb.and(predicates.toArray(new Predicate[0])));
        return entityManager.createQuery(countQuery).getSingleResult();
    }

    private List<Predicate> buildPredicates(CriteriaBuilder cb, AbstractQuery<?> query, Root<Salle> salle,
                                            String nom, Integer capaciteMin,
                                            LocalDateTime debut, LocalDateTime fin) {
        List<Predicate> predicates = new ArrayList<>();

        // Critere nom (contient, insensible a la casse)
        if (nom != null && !nom.isEmpty()) {
            predicates.add(cb.like(cb.lower(salle.get("nom")), "%" + nom.toLowerCase() + "%"));
        }

        // Critere capacite minimale
        if (capaciteMin != null) {
            predicates.add(cb.ge(salle.get("capacite"), capaciteMin));
        }

        // Critere disponibilite : exclure les salles reservees sur le creneau
        if (debut != null && fin != null) {
            Subquery<Long> subquery = query.subquery(Long.class);
            Root<Reservation> reservation = subquery.from(Reservation.class);
            subquery.select(reservation.get("salle").get("id"));
            subquery.where(cb.and(
                    cb.lessThan(reservation.get("debut"), fin),
                    cb.greaterThan(reservation.get("fin"), debut)));
            predicates.add(cb.not(salle.get("id").in(subquery)));
        }
        return predicates;
    }
}
