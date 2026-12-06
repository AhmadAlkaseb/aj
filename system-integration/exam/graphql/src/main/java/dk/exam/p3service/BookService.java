package dk.exam.p3service;

import dk.exam.p1model.Book;
import dk.exam.p2repository.BookRepository;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class BookService {
    private final BookRepository books;

    public BookService(BookRepository books) { this.books = books; }

    public List<Book> findAll() { return books.findAll(org.springframework.data.domain.Sort.by("id")); }

    public Book findById(int id) { return books.findById(id).orElse(null); }

    public Book create(String title, String author) {
        return books.save(new Book(validateText(title, 150), validateText(author, 100)));
    }

    public boolean delete(int id) {
        if (!books.existsById(id)) return false;
        books.deleteById(id);
        return true;
    }

    // This API only accepts plain text
    static String validateText(String value, int max) {
        if (value == null || value.isBlank() || value.length() > max
                || value.contains("<") || value.contains(">")
                || value.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid plain-text input");
        }
        return value.strip();
    }
}
