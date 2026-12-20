package p3_controller;

import com.netflix.graphql.dgs.*;
import p1_persistence.model.Book;
import p2_dao.BookRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.List;

@DgsComponent
public class BookController {
    private final BookRepository books;

    public BookController(BookRepository books) { this.books = books; }

    @DgsQuery
    public List<Book> books() {
        return books.findAll(org.springframework.data.domain.Sort.by("id"));
    }

    @DgsQuery
    public Book book(@InputArgument("id") String id) {
        return books.findById(Integer.valueOf(id)).orElse(null);
    }

    @DgsMutation
    @PreAuthorize("isAuthenticated()")
    public Book createBook(@InputArgument("title") String title, @InputArgument("author") String author) {
        return books.save(new Book(validateText(title, 150), validateText(author, 100)));
    }

    @DgsMutation
    @PreAuthorize("isAuthenticated()")
    public boolean deleteBook(@InputArgument("id") String id) {
        int bookId = Integer.valueOf(id);
        if (!books.existsById(bookId)) return false;
        books.deleteById(bookId);
        return true;
    }

    // API'et accepterer kun almindelig tekst.
    static String validateText(String value, int max) {
        if (value == null || value.isBlank() || value.length() > max
                || value.contains("<") || value.contains(">")
                || value.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid plain-text input");
        }
        return value.strip();
    }
}
