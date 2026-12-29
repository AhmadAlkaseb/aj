package p4_fault;

import jakarta.xml.bind.annotation.*;
import jakarta.xml.ws.WebFault;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@WebFault(name = "ValidationFault", targetNamespace = "http://example.com/products")
public class ValidationFault extends Exception {
    @Getter
    private final Detail faultInfo;

    public ValidationFault(String message, Detail faultInfo) {
        super(message);
        this.faultInfo = faultInfo;
    }
    
    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "ValidationDetail")
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Detail {
        public String field;
    }
}
