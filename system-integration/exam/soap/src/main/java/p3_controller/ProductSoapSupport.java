package p3_controller;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import p4_fault.ProductNotFoundFault;
import p4_fault.ValidationFault;

// Validerer input og opretter SOAP-fejl til produktservicen.
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ProductSoapSupport {

    static void validateId(int id) throws ValidationFault {
        if (id <= 0) throw invalid("id", "Id skal være positivt.");
    }

    static void validateProduct(String name, float price) throws ValidationFault {
        if (name == null || name.isBlank() || name.strip().length() > 100)
            throw invalid("name", "Navn skal indeholde 1-100 tegn.");
        
        // Afviser markup for at begrænse XSS-forsøg
        if (name.contains("<") || name.contains(">") || name.chars().anyMatch(Character::isISOControl))
            throw invalid("name", "Navn må ikke indeholde markup eller kontroltegn.");

        if (!Float.isFinite(price) || price < 0 || price > 99999999.99
                || new java.math.BigDecimal(Float.toString(price)).stripTrailingZeros().scale() > 2)
            throw invalid("price", "Pris skal være 0-99999999.99 med højst to decimaler.");
    }

    private static ValidationFault invalid(String field, String message) {
        return new ValidationFault(message, new ValidationFault.Detail(field));
    }
    static ProductNotFoundFault notFound(int id) {
        return new ProductNotFoundFault("Produktet findes ikke.", new ProductNotFoundFault.Detail(id));
    }
}
