package p4_fault;

import jakarta.xml.bind.annotation.*;
import jakarta.xml.ws.WebFault;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@WebFault(name = "ProductNotFoundFault", targetNamespace = "http://example.com/products")
public class ProductNotFoundFault extends Exception {
    @Getter
    private final Detail faultInfo;
    
    public ProductNotFoundFault(String message, Detail faultInfo) {
        super(message);
        this.faultInfo = faultInfo;
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "ProductNotFoundDetail")
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Detail {
        public int productId;
    }
}
