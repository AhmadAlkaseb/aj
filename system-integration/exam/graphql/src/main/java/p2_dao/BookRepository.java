package p2_dao;

import p1_persistence.model.Book;
import org.springframework.data.jpa.repository.JpaRepository;

// Bruges af BookController. Book er modellen, og Integer er typen på bogens id.
// JpaRepository giver os allerede findAll, findById, save, existsById og deleteById.
// Spring Data JPA laver implementeringen automatisk, så interfacet kan være tomt.
public interface BookRepository extends JpaRepository<Book, Integer> {
}
