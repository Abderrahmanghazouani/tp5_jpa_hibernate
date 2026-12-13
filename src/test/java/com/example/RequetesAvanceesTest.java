package com.example;

import com.example.model.Salle;
import com.example.repository.SalleRepositoryImpl;
import com.example.service.SalleService;
import com.example.service.SalleServiceImpl;
import com.example.util.PaginationResult;
import org.junit.jupiter.api.*;

import javax.persistence.EntityManager;
import javax.persistence.EntityManagerFactory;
import javax.persistence.Persistence;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RequetesAvanceesTest {

    static EntityManagerFactory emf;
    static EntityManager em;
    static SalleService service;

    static final LocalDateTime H9 = LocalDateTime.of(2024, 6, 1, 9, 0);
    static final LocalDateTime H11 = LocalDateTime.of(2024, 6, 1, 11, 0);

    @BeforeAll
    static void init() {
        System.setProperty("net.bytebuddy.experimental", "true");
        emf = Persistence.createEntityManagerFactory("SallePU");
        em = emf.createEntityManager();
        DataInitializer.charger(em);
        service = new SalleServiceImpl(new SalleRepositoryImpl(em));
    }

    @AfterAll
    static void close() {
        em.close();
        emf.close();
    }

    private static List<String> noms(List<Salle> salles) {
        return salles.stream().map(Salle::getNom).toList();
    }

    @Test
    void jpqlExclutLesSallesQuiChevauchentLeCreneau() {
        List<String> dispo = noms(service.getAvailableRooms(H9, H11));
        assertEquals(9, dispo.size());
        assertFalse(dispo.contains("Salle 01"), "8h-10h chevauche");
        assertFalse(dispo.contains("Salle 03"), "10h-12h chevauche");
        assertFalse(dispo.contains("Salle 10"), "journee entiere");
        assertTrue(dispo.contains("Salle 05"), "11h-13h est contigu, donc libre");
        assertTrue(dispo.contains("Salle 08"), "7h-9h est contigu, donc libre");
    }

    @Test
    void creneauInvalideRefuse() {
        assertThrows(IllegalArgumentException.class, () -> service.getAvailableRooms(H11, H9));
    }

    @Test
    void criteriaSansFiltreRetourneTout() {
        assertEquals(12, service.countRooms(null, null, null, null));
    }

    @Test
    void criteriaFiltreParNomInsensibleALaCasse() {
        assertEquals(List.of("Amphi 11", "Amphi 12"), noms(service.searchRooms("AMPHI", null, null, null, 1, 10)));
    }

    @Test
    void criteriaFiltreParCapaciteMinimale() {
        List<Salle> grandes = service.searchRooms(null, 50, null, null, 1, 50);
        assertEquals(4, grandes.size());
        assertTrue(grandes.stream().allMatch(s -> s.getCapacite() >= 50));
    }

    @Test
    void criteriaCombineLesTroisCriteres() {
        // 'salle' + capacite >= 20 + libre 9h-11h : Salle 04, 05, 06, 07, 08, 09 (03 et 10 sont reservees)
        assertEquals(List.of("Salle 04", "Salle 05", "Salle 06", "Salle 07", "Salle 08", "Salle 09"),
                noms(service.searchRooms("salle", 20, H9, H11, 1, 50)));
        assertEquals(6, service.countRooms("salle", 20, H9, H11));
    }

    @Test
    void paginationDecoupeLesResultats() {
        PaginationResult<Salle> p1 = service.searchRoomsPaginated(null, null, null, null, 1, 5);
        PaginationResult<Salle> p3 = service.searchRoomsPaginated(null, null, null, null, 3, 5);
        assertEquals(12, p1.getTotalItems());
        assertEquals(3, p1.getTotalPages());
        assertEquals(5, p1.getItems().size());
        assertEquals(2, p3.getItems().size(), "derniere page incomplete");
        assertFalse(p3.hasNext());
        assertEquals(List.of("Amphi 11", "Amphi 12", "Salle 01", "Salle 02", "Salle 03"), noms(p1.getItems()));
    }

    @Test
    void paginationAvecFiltresGardeUnComptageCoherent() {
        PaginationResult<Salle> p = service.searchRoomsPaginated("salle", 20, H9, H11, 2, 4);
        assertEquals(6, p.getTotalItems());
        assertEquals(2, p.getTotalPages());
        assertEquals(List.of("Salle 08", "Salle 09"), noms(p.getItems()));
    }
}
