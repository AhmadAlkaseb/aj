import p3_controller.ProductSoapService;

import jakarta.xml.ws.Endpoint;
import jakarta.xml.ws.soap.SOAPBinding;
import org.apache.cxf.Bus;
import org.apache.cxf.jaxws.EndpointImpl;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.util.Map;

@SpringBootApplication(scanBasePackages = {"p1_persistence", "p2_dao", "p3_controller", "p4_fault", "p5_security"})
public class Main {
    private static final int PORT = 8081;

    // Starter Spring Boot og webserveren på den valgte port.
    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(Main.class);
        app.setDefaultProperties(Map.of("server.port", PORT));
        app.run(args);
    }

    @Bean
    Endpoint productsEndpoint(Bus bus, ProductSoapService service) {
        // Spring leverer begge parametre automatisk:
        // bus er CXF's centrale objekt, som forbinder SOAP-servicen med CXF's infrastruktur.
        // service er vores ProductSoapService, som behandler SOAP-kaldene.
        EndpointImpl endpoint = new EndpointImpl(bus, service);

        // Brug SOAP version 1.2 til beskederne.
        endpoint.setBindingUri(SOAPBinding.SOAP12HTTP_BINDING);

        endpoint.publish("/products");
        return endpoint;
    }
    
}

/*

definitions     Hele WSDL-dokumentet og dets navnerum.
types	        Alle XML-datatyper: produkter, parametre, svar og fejldetaljer.
message	        En definition pr. inputbesked, svarbesked eller fejlbesked.
portType	    Jeres 4 operationer med deres input, output og mulige fejl.
binding	        SOAP-opsætningen for operationerne.
service	        Adressen, klienten skal sende requests til.

*/