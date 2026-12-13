package com.example;

import com.example.model.Reservation;
import com.example.model.Salle;

import javax.persistence.EntityManager;
import java.time.LocalDateTime;

/** Jeu de donnees : 12 salles et quelques reservations le 1er juin 2024. */
public final class DataInitializer {

    public static final LocalDateTime JOUR = LocalDateTime.of(2024, 6, 1, 0, 0);

    private DataInitializer() {}

    public static void charger(EntityManager em) {
        int[] capacites = {10, 15, 20, 25, 30, 40, 50, 60, 80, 100, 12, 35};
        em.getTransaction().begin();
        Salle[] salles = new Salle[capacites.length];
        for (int i = 0; i < capacites.length; i++) {
            String nom = (i < 10 ? "Salle " : "Amphi ") + String.format("%02d", i + 1);
            salles[i] = new Salle(nom, capacites[i]);
            em.persist(salles[i]);
        }
        // Reservations le 1er juin 2024
        reserver(em, salles[0], 8, 10);   // Salle 01 : 8h-10h  -> chevauche 9h-11h
        reserver(em, salles[2], 10, 12);  // Salle 03 : 10h-12h -> chevauche 9h-11h
        reserver(em, salles[4], 11, 13);  // Salle 05 : 11h-13h -> contigu a 9h-11h (libre)
        reserver(em, salles[7], 7, 9);    // Salle 08 : 7h-9h   -> contigu (libre)
        reserver(em, salles[9], 9, 18);   // Salle 10 : journee -> chevauche
        reserver(em, salles[11], 14, 16); // Amphi 12 : apres-midi
        em.getTransaction().commit();
        em.clear();
    }

    private static void reserver(EntityManager em, Salle salle, int hDebut, int hFin) {
        Reservation r = new Reservation(JOUR.withHour(hDebut), JOUR.withHour(hFin));
        salle.addReservation(r);
        em.persist(r);
    }
}
