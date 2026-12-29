package p3_controller;

import p1_persistence.model.Product;
import p2_dao.ProductRepository;
import p4_fault.ProductNotFoundFault;
import p4_fault.ValidationFault;

import static p3_controller.ProductSoapSupport.*;

import jakarta.jws.*;
import lombok.RequiredArgsConstructor;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@WebService(serviceName = "ProductService", targetNamespace = "http://example.com/products")
public class ProductSoapService {
    private final ProductRepository repository;

    @WebMethod
    public Product getProduct(@WebParam(name = "id") int id) throws ValidationFault, ProductNotFoundFault {
        validateId(id);
        return repository.find(id).orElseThrow(() -> notFound(id));
    }
    
    @WebMethod
    public List<Product> listProducts() { return repository.findAll(); }

    @WebMethod
    public Product createProduct(@WebParam(name = "name") String name,
                                 @WebParam(name = "price") float price) throws ValidationFault {
        validateProduct(name, price);
        return repository.create(name.strip(), price);
    }
    @WebMethod
    public Product updateProduct(@WebParam(name = "id") int id,
                                 @WebParam(name = "name") String name,
                                 @WebParam(name = "price") float price)
            throws ValidationFault, ProductNotFoundFault {
        validateId(id);
        validateProduct(name, price);
        if (!repository.update(id, name.strip(), price)) throw notFound(id);
        return new Product(id, name.strip(), price);
    }

}
