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
// LÆSEHJÆLP: 
// WSDL er kontrakten, der beskriver data, metoder, beskeder og serveradresse.
// This XML file does not appear to have any style information associated with it. The document tree is shown below.
// HELE KONTRAKTEN
// definitions er den yderste WSDL-blok. name er servicens navn.
// xmlns giver forkortelser til navnerum: wsdl = WSDL, xsd = XML Schema,
// soap12 = SOAP 1.2-beskrivelsen, og tns = vores eget navnerum http://example.com/products.
// ns1 er endnu en navnerumsforkortelse; den bruges ikke i det viste uddrag.
// Navnerumsadresser identificerer begreber; de er ikke adressen til vores server.
// targetNamespace fortæller, at WSDL-definitionerne her tilhører http://example.com/products.
--
<wsdl:definitions xmlns:xsd="http://www.w3.org/2001/XMLSchema" xmlns:wsdl="http://schemas.xmlsoap.org/wsdl/" xmlns:tns="http://example.com/products" xmlns:soap12="http://schemas.xmlsoap.org/wsdl/soap12/" xmlns:ns1="http://schemas.xmlsoap.org/soap/http" name="ProductService" targetNamespace="http://example.com/products">
--

// DATA: Hvilke XML-elementer og datatyper kan beskederne indeholde?
--
<wsdl:types>
--

// schema indeholder reglerne for XML-data. xs og xsd betyder her det samme,
// fordi begge forkortelser peger på XML Schemas navnerum.
// targetNamespace er navnerummet for de globale elementer og typer i dette skema.
// elementFormDefault="unqualified" betyder, at lokale felter som name og price
// som udgangspunkt ikke skal have navnerumspræfiks; globale elementer tilhører http://example.com/products.
// attributeFormDefault="unqualified" siger det tilsvarende for lokale XML-attributter.
// version="1.0" er skemaets versionsmærke, ikke SOAP-versionen.
--
<xs:schema xmlns:xs="http://www.w3.org/2001/XMLSchema" xmlns:tns="http://example.com/products" attributeFormDefault="unqualified" elementFormDefault="unqualified" targetNamespace="http://example.com/products" version="1.0">
--

// Et globalt XML-element med navnet createProduct erklæres her.
// type peger på typen createProduct i vores navnerum; typen defineres længere nede.
// Elementet er navnet på XML-indpakningen, mens typen beskriver dens indhold.
// De næste elementer erklærer tilsvarende indpakninger til kald og svar.
--
<xs:element name="createProduct" type="tns:createProduct"/>
<xs:element name="createProductResponse" type="tns:createProductResponse"/>
<xs:element name="getProduct" type="tns:getProduct"/>
<xs:element name="getProductResponse" type="tns:getProductResponse"/>
<xs:element name="listProducts" type="tns:listProducts"/>
<xs:element name="listProductsResponse" type="tns:listProductsResponse"/>
<xs:element name="updateProduct" type="tns:updateProduct"/>
<xs:element name="updateProductResponse" type="tns:updateProductResponse"/>
--

// complexType definerer en sammensat type med flere felter.
// Her beskriver typen parametrene til Java-metoden createProduct(name, price).
--
<xs:complexType name="createProduct">
--

// sequence betyder, at felterne skal stå i den viste rækkefølge i XML.
--
<xs:sequence>
--

// name er et tekstfelt (xs:string). minOccurs="0" betyder, at XML-skemaet tillader,
// at feltet udelades. Java-valideringen kan stadig afvise et manglende navn.
// Uden minOccurs og maxOccurs er standarden præcis én forekomst.
--
<xs:element minOccurs="0" name="name" type="xs:string"/>
--

// price er et påkrævet kommatal og svarer til float i Java.
// xs:int, som ses ved id nedenfor, er et heltal og svarer til Java int.
--
<xs:element name="price" type="xs:float"/>
...
</xs:sequence>
...
</xs:complexType>
--

// Response er svarets indpakning. Her beskrives svaret fra createProduct.
--
<xs:complexType name="createProductResponse">
<xs:sequence>
--

// return er navnet på feltet med metodens returværdi.
// tns:Product peger på vores Product-type nedenfor. Feltet må udelades ifølge skemaet.
--
<xs:element minOccurs="0" name="return" type="tns:Product"/>
...
</xs:sequence>
...
</xs:complexType>
--

// Product beskriver produktdata fra Java-klassen Product: id, name og price.
// Det er strukturen af ét produkt, ikke et konkret produkt fra databasen.
--
<xs:complexType name="Product">
<xs:sequence>
<xs:element name="id" type="xs:int"/>
<xs:element minOccurs="0" name="name" type="xs:string"/>
<xs:element name="price" type="xs:float"/>
...
</xs:sequence>
...
</xs:complexType>
--

// ValidationDetail beskriver fejlens detaljer. field angiver feltet med fejlen,
// fx "price". Selve fejlbeskeden sendes som en del af SOAP-fejlen.
--
<xs:complexType name="ValidationDetail">
<xs:sequence>
<xs:element minOccurs="0" name="field" type="xs:string"/>
...
</xs:sequence>
...
</xs:complexType>
<xs:complexType name="listProducts">
--

// En tom sequence betyder, at kaldet ikke har parametre: listProducts().
--
<xs:sequence/>
...
</xs:complexType>
<xs:complexType name="listProductsResponse">
<xs:sequence>
--

// Her må return gentages nul eller flere gange: ét element pr. produkt i listen.
// unbounded betyder, at XML-skemaet ikke sætter en øvre grænse for antallet.
--
<xs:element maxOccurs="unbounded" minOccurs="0" name="return" type="tns:Product"/>
...
</xs:sequence>
...
</xs:complexType>
--

// updateProduct bruger samme mønster som createProduct, men har også id,
// så servicen ved, hvilket eksisterende produkt der skal ændres.
--
<xs:complexType name="updateProduct">
<xs:sequence>
<xs:element name="id" type="xs:int"/>
<xs:element minOccurs="0" name="name" type="xs:string"/>
<xs:element name="price" type="xs:float"/>
...
</xs:sequence>
...
</xs:complexType>
<xs:complexType name="updateProductResponse">
<xs:sequence>
<xs:element minOccurs="0" name="return" type="tns:Product"/>
...
</xs:sequence>
...
</xs:complexType>
--

// Denne fejltype indeholder productId: id på det produkt, der ikke blev fundet.
--
<xs:complexType name="ProductNotFoundDetail">
<xs:sequence>
<xs:element name="productId" type="xs:int"/>
...
</xs:sequence>
...
</xs:complexType>
--

// getProduct kræver kun produktets id. Svaret indeholder et Product
// på samme måde som createProductResponse.
--
<xs:complexType name="getProduct">
<xs:sequence>
<xs:element name="id" type="xs:int"/>
...
</xs:sequence>
...
</xs:complexType>
<xs:complexType name="getProductResponse">
<xs:sequence>
<xs:element minOccurs="0" name="return" type="tns:Product"/>
...
</xs:sequence>
...
</xs:complexType>
--

// Her erklæres XML-elementet til en valideringsfejls detaljer.
// nillable="true" tillader, at elementet findes med xsi:nil="true" (ingen værdi).
// Det er forskelligt fra minOccurs="0", som tillader at udelade et element helt.
// ProductNotFoundFault nedenfor bruger samme mønster med en anden detaljetype.
--
<xs:element name="ValidationFault" nillable="true" type="tns:ValidationDetail"/>
<xs:element name="ProductNotFoundFault" nillable="true" type="tns:ProductNotFoundDetail"/>
...
</xs:schema>
...
</wsdl:types>
--

// BESKEDER: message giver en besked et navn, som metoderne kan henvise til.
// Her er beskeden svaret fra updateProduct. De andre beskeder følger samme mønster.
--
<wsdl:message name="updateProductResponse">
--

// part forbinder beskeden med det globale XML-element, der definerer indholdet.
// parameters er delens navn; element peger tilbage på elementet i types-afsnittet.
// Fejlbeskeder bruger tilsvarende deres fejl-element som indhold.
--
<wsdl:part element="tns:updateProductResponse" name="parameters"> </wsdl:part>
...
</wsdl:message>
<wsdl:message name="ProductNotFoundFault">
<wsdl:part element="tns:ProductNotFoundFault" name="ProductNotFoundFault"> </wsdl:part>
...
</wsdl:message>
<wsdl:message name="listProductsResponse">
<wsdl:part element="tns:listProductsResponse" name="parameters"> </wsdl:part>
...
</wsdl:message>
<wsdl:message name="createProduct">
<wsdl:part element="tns:createProduct" name="parameters"> </wsdl:part>
...
</wsdl:message>
<wsdl:message name="listProducts">
<wsdl:part element="tns:listProducts" name="parameters"> </wsdl:part>
...
</wsdl:message>
<wsdl:message name="updateProduct">
<wsdl:part element="tns:updateProduct" name="parameters"> </wsdl:part>
...
</wsdl:message>
<wsdl:message name="createProductResponse">
<wsdl:part element="tns:createProductResponse" name="parameters"> </wsdl:part>
...
</wsdl:message>
<wsdl:message name="ValidationFault">
<wsdl:part element="tns:ValidationFault" name="ValidationFault"> </wsdl:part>
...
</wsdl:message>
<wsdl:message name="getProduct">
<wsdl:part element="tns:getProduct" name="parameters"> </wsdl:part>
...
</wsdl:message>
<wsdl:message name="getProductResponse">
<wsdl:part element="tns:getProductResponse" name="parameters"> </wsdl:part>
...
</wsdl:message>
--

// METODER: portType er oversigten over de handlinger, servicen tilbyder.
// Navnet portType betyder her en grænseflade, ikke portnummeret 8081.
--
<wsdl:portType name="ProductSoapService">
--

// operation beskriver én metode: her createProduct.
--
<wsdl:operation name="createProduct">
--

// input er beskeden fra klienten til servicen. message peger på en wsdl:message.
// name er navnet på inputtet i denne operation.
--
<wsdl:input message="tns:createProduct" name="createProduct"> </wsdl:input>
--

// output er det normale svar til klienten og peger på svarbeskeden.
--
<wsdl:output message="tns:createProductResponse" name="createProductResponse"> </wsdl:output>
--

// fault angiver en forventet SOAP-fejl, som metoden kan returnere i stedet for svaret.
// Det svarer her til throws ValidationFault i Java. Nogle metoder kan også
// give ProductNotFoundFault. Det er ikke en liste over alle tænkelige serverfejl.
--
<wsdl:fault message="tns:ValidationFault" name="ValidationFault"> </wsdl:fault>
...
</wsdl:operation>
<wsdl:operation name="listProducts">
<wsdl:input message="tns:listProducts" name="listProducts"> </wsdl:input>
<wsdl:output message="tns:listProductsResponse" name="listProductsResponse"> </wsdl:output>
...
</wsdl:operation>
<wsdl:operation name="updateProduct">
<wsdl:input message="tns:updateProduct" name="updateProduct"> </wsdl:input>
<wsdl:output message="tns:updateProductResponse" name="updateProductResponse"> </wsdl:output>
<wsdl:fault message="tns:ValidationFault" name="ValidationFault"> </wsdl:fault>
<wsdl:fault message="tns:ProductNotFoundFault" name="ProductNotFoundFault"> </wsdl:fault>
...
</wsdl:operation>
<wsdl:operation name="getProduct">
<wsdl:input message="tns:getProduct" name="getProduct"> </wsdl:input>
<wsdl:output message="tns:getProductResponse" name="getProductResponse"> </wsdl:output>
<wsdl:fault message="tns:ValidationFault" name="ValidationFault"> </wsdl:fault>
<wsdl:fault message="tns:ProductNotFoundFault" name="ProductNotFoundFault"> </wsdl:fault>
...
</wsdl:operation>
...
</wsdl:portType>
--

// OVERFØRSEL: binding forbinder metodeoversigten med et konkret beskedformat.
// type peger på portType ovenfor. Metoderne gentages nu for at beskrive overførslen.
--
<wsdl:binding name="ProductServiceSoapBinding" type="tns:ProductSoapService">
--

// soap12 vælger SOAP 1.2. document betyder, at SOAP-body indeholder XML-dokumentelementer.
// transport angiver SOAP over HTTP; værdien er en protokolidentifikator, ikke serveradressen.
--
<soap12:binding style="document" transport="http://schemas.xmlsoap.org/soap/http"/>
<wsdl:operation name="createProduct">
--

// SOAP-indstillinger for denne operation. soapAction er tom, så her angives ingen
// særskilt action-værdi. document er samme beskedstil som ovenfor.
--
<soap12:operation soapAction="" style="document"/>
--

// I binding-afsnittet beskriver input og output, hvordan metodens kald og svar pakkes.
--
<wsdl:input name="createProduct">
--

// literal betyder, at indholdet i SOAP-body følger XML-skemaets elementer og typer
// direkte. Det samme gælder både kald og svar.
--
<soap12:body use="literal"/>
...
</wsdl:input>
<wsdl:output name="createProductResponse">
<soap12:body use="literal"/>
...
</wsdl:output>
<wsdl:fault name="ValidationFault">
--

// Fejlens detaljer følger også XML-skemaet. name forbinder denne SOAP-fejl
// med den navngivne fault i operationen. De øvrige metoder følger samme mønster.
--
<soap12:fault name="ValidationFault" use="literal"/>
...
</wsdl:fault>
...
</wsdl:operation>
<wsdl:operation name="listProducts">
<soap12:operation soapAction="" style="document"/>
<wsdl:input name="listProducts">
<soap12:body use="literal"/>
...
</wsdl:input>
<wsdl:output name="listProductsResponse">
<soap12:body use="literal"/>
...
</wsdl:output>
...
</wsdl:operation>
<wsdl:operation name="updateProduct">
<soap12:operation soapAction="" style="document"/>
<wsdl:input name="updateProduct">
<soap12:body use="literal"/>
...
</wsdl:input>
<wsdl:output name="updateProductResponse">
<soap12:body use="literal"/>
...
</wsdl:output>
<wsdl:fault name="ValidationFault">
<soap12:fault name="ValidationFault" use="literal"/>
...
</wsdl:fault>
<wsdl:fault name="ProductNotFoundFault">
<soap12:fault name="ProductNotFoundFault" use="literal"/>
...
</wsdl:fault>
...
</wsdl:operation>
<wsdl:operation name="getProduct">
<soap12:operation soapAction="" style="document"/>
<wsdl:input name="getProduct">
<soap12:body use="literal"/>
...
</wsdl:input>
<wsdl:output name="getProductResponse">
<soap12:body use="literal"/>
...
</wsdl:output>
<wsdl:fault name="ValidationFault">
<soap12:fault name="ValidationFault" use="literal"/>
...
</wsdl:fault>
<wsdl:fault name="ProductNotFoundFault">
<soap12:fault name="ProductNotFoundFault" use="literal"/>
...
</wsdl:fault>
...
</wsdl:operation>
...
</wsdl:binding>
--

// ADRESSE: service samler de konkrete steder, hvor servicen kan kontaktes.
--
<wsdl:service name="ProductService">
--

// port er et navngivet endpoint, som forbinder bindingen med en serveradresse.
// Det er et WSDL-begreb; selve netværksporten står som 8081 i adressen nedenfor.
--
<wsdl:port binding="tns:ProductServiceSoapBinding" name="ProductSoapServicePort">
--

// location er adressen, klienten sender SOAP-kald til.
// localhost = din computer, 8081 = porten, /services/products = stien.
// Tilføj ?wsdl for at hente beskrivelsen; selve SOAP-kaldet sendes uden ?wsdl.
--
<soap12:address location="http://localhost:8081/services/products"/>
...
</wsdl:port>
...
</wsdl:service>
...
</wsdl:definitions>
--
*/