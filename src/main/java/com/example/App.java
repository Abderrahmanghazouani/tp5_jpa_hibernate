package com.example;

import com.example.model.Salle;
import com.example.repository.SalleRepositoryImpl;
import com.example.service.SalleService;
import com.example.service.SalleServiceImpl;
import com.example.util.PaginationResult;

import javax.persistence.EntityManager;
import javax.persistence.EntityManagerFactory;
import javax.persistence.Persistence;
import java.time.LocalDateTime;
import java.util.List;

public class App {

    /** Les lignes de resultat sont re-affichees en fin d'execution, apres les logs SQL d'Hibernate. */
    private static final StringBuilder RESUME = new StringBuilder();

    private static void log(Object ligne) {
        System.out.println(ligne);
        RESUME.append(ligne).append(System.lineSeparator());
    }

    private static void logf(String format, Object... args) {
        log(String.format(format, args).stripTrailing());
    }

    private static void afficherResume() {
        System.out.println();
        System.out.println("################ RESUME DE L'EXECUTION ################");
        System.out.print(RESUME);
    }

    public static void main(String[] args) {
        // Permet a Hibernate 5.6 (ByteBuddy) de tourner sur un JDK recent (21/22)
        System.setProperty("net.bytebuddy.experimental", "true");

        EntityManagerFactory emf = Persistence.createEntityManagerFactory("SallePU");
        EntityManager em = emf.createEntityManager();
        DataInitializer.charger(em);

        // Injection manuelle (en JEE : CDI / EJB)
        SalleService salleService = new SalleServiceImpl(new SalleRepositoryImpl(em));

        LocalDateTime debut = LocalDateTime.of(2024, 6, 1, 9, 0);
        LocalDateTime fin = LocalDateTime.of(2024, 6, 1, 11, 0);

        // 1) JPQL : salles disponibles sur un creneau
        List<Salle> sallesDisponibles = salleService.getAvailableRooms(debut, fin);
        log("\n===== 1. Salles disponibles entre " + debut + " et " + fin + " =====");
        for (Salle salle : sallesDisponibles) {
            log("- " + salle.getNom() + " (Capacite: " + salle.getCapacite() + ")");
        }

        // 2) Criteria : recherche multi-criteres
        log("\n===== 2. Recherche multi-criteres (Criteria API) =====");
        log("nom contient 'amphi'                      : "
                + salleService.searchRooms("amphi", null, null, null, 1, 50));
        log("capacite >= 40                            : "
                + salleService.searchRooms(null, 40, null, null, 1, 50));
        log("'salle' + capacite >= 20 + libre 9h-11h   : "
                + salleService.searchRooms("salle", 20, debut, fin, 1, 50));

        // 3) Pagination : toutes les salles, 5 par page
        log("\n===== 3. Pagination (5 salles par page) =====");
        int page = 1;
        PaginationResult<Salle> resultat;
        do {
            resultat = salleService.searchRoomsPaginated(null, null, null, null, page++, 5);
            log(resultat);
        } while (resultat.hasNext());

        em.close();
        emf.close();
        afficherResume();
    }
}
