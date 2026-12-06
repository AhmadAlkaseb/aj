package dk.exam.p5graphql;

import com.netflix.graphql.dgs.*;
import dk.exam.p1model.Book;
import dk.exam.p3service.BookService;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.List;

@DgsComponent
public class BookDataFetcher {
    private final BookService books;

    public BookDataFetcher(BookService books) { this.books = books; }
    
    @DgsQuery
    public List<Book> books() { return books.findAll(); }

    @DgsQuery
    public Book book(@InputArgument("id") String id) { return books.findById(Integer.valueOf(id)); }

    @DgsMutation
    @PreAuthorize("isAuthenticated()")
    public Book createBook(@InputArgument("title") String title, @InputArgument("author") String author) {
        return books.create(title, author);
    }
    
    @DgsMutation
    @PreAuthorize("isAuthenticated()")
    public boolean deleteBook(@InputArgument("id") String id) { return books.delete(Integer.valueOf(id)); }
}
